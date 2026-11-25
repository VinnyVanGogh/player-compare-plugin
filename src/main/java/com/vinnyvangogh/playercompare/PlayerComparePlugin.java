package com.vinnyvangogh.playercompare;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.inject.Named;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.Player;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.menus.MenuManager;
import net.runelite.api.Skill;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

/**
 * Player Compare: look up any player on the official hiscores, compare two
 * players, and rank your own friends and clan chat.
 *
 * <p>Network: only {@link HiscoreClient} (RuneLite's hiscores lookup, the one
 * the base Hiscores plugin uses), and only for a name the player typed,
 * picked or loaded themselves, one at a time through {@link LookupService}.
 * Nothing is looked up automatically, no other player in the scene is ever
 * read, and nothing is stored or sent anywhere.
 */
@Slf4j
@PluginDescriptor(
	name = "Player Compare",
	// The Plugin Hub name. Frozen like the config group.
	internalName = "player-compare",
	description = "Look up any player and compare skills, bosses and activities, with friends and clan leaderboards",
	tags = {"hiscores", "compare", "leaderboard", "friends", "clan"}
)
public class PlayerComparePlugin extends Plugin
{
	/** Hiscores asks are throttled: about one a second, results kept ten minutes. */
	private static final long SPACING_MS = 1_100;
	private static final long TTL_MS = TimeUnit.MINUTES.toMillis(10);
	private static final int MAX_CACHED = 200;

	private static final String COMPARE = "Compare";
	/** The player options the base Hiscores plugin puts its "Lookup" after. */
	private static final java.util.Set<String> AFTER_OPTIONS =
		java.util.Set.of("Message", "Add ignore", "Remove friend", "Delete", "Kick User");

	@Inject
	private MenuManager menuManager;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private PlayerCompareConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private SkillIconManager skillIconManager;

	@Inject
	private HiscoreClient hiscoreClient;

	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	@Named("developerMode")
	private boolean developerMode;

	/** Notes show once per client session, not on every relog. */
	private boolean notesShownThisSession;

	private LookupService lookups;
	private PlayerComparePanel panel;
	private NavigationButton navButton;

	@Provides
	PlayerCompareConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PlayerCompareConfig.class);
	}

	@Override
	protected void startUp()
	{
		lookups = new LookupService(this::fetch,
			(task, delayMs) -> executor.schedule(task, delayMs, TimeUnit.MILLISECONDS),
			System::currentTimeMillis, TTL_MS, SPACING_MS, MAX_CACHED);

		Map<Skill, BufferedImage> icons = new EnumMap<>(Skill.class);
		for (Skill s : Skill.values())
		{
			if (s == Skill.OVERALL)
			{
				// No icon for it in the client; asking crashes startUp.
				continue;
			}
			BufferedImage img = skillIconManager.getSkillImage(s, true);
			if (img != null)
			{
				icons.put(s, img);
			}
		}
		panel = new PlayerComparePanel(lookups, config, configManager, icons, this::refreshRoster);

		navButton = NavigationButton.builder()
			.tooltip("Player Compare")
			.icon(NavIcon.create())
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		syncPlayerOption();

		refreshRoster();
	}

	@Override
	protected void shutDown()
	{
		menuManager.removePlayerMenuItem(COMPARE);
		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
		}
		// Cancels queued lookups and drops the in-memory cache. Does not block.
		if (lookups != null)
		{
			lookups.close();
		}
		notesShownThisSession = false;
		panel = null;
		navButton = null;
		lookups = null;
	}

	/** Blocking hiscores fetch, run by {@link LookupService} off the client thread. */
	private PlayerStats fetch(String name, net.runelite.client.hiscore.HiscoreEndpoint endpoint) throws java.io.IOException
	{
		HiscoreResult result = hiscoreClient.lookup(name, endpoint);
		if (result == null)
		{
			throw new java.io.IOException("No hiscores entry for " + name);
		}
		Map<HiscoreSkill, PlayerStats.Stat> stats = new EnumMap<>(HiscoreSkill.class);
		for (HiscoreSkill s : HiscoreSkill.values())
		{
			net.runelite.client.hiscore.Skill row = result.getSkill(s);
			if (row != null)
			{
				stats.put(s, new PlayerStats.Stat(row.getRank(), row.getLevel(), row.getExperience()));
			}
		}
		return new PlayerStats(name, stats, 0);
	}

	/** Reads your friends list and clan chat on the client thread, then hands the names to the panel. */
	private void refreshRoster()
	{
		clientThread.invoke(() ->
		{
			if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
			{
				publish(Roster.EMPTY);
				return;
			}
			List<String> friends = new ArrayList<>();
			Friend[] members = client.getFriendContainer() == null ? null : client.getFriendContainer().getMembers();
			if (members != null)
			{
				for (Friend f : members)
				{
					friends.add(f.getName());
				}
			}
			List<String> clan = new ArrayList<>();
			ClanChannel channel = client.getClanChannel();
			if (channel != null)
			{
				for (ClanChannelMember m : channel.getMembers())
				{
					clan.add(m.getName());
				}
			}
			publish(Roster.of(client.getLocalPlayer().getName(), friends, clan));

			// Your own levels, read from the game client (no lookup), so the leaderboard tiles are never empty.
			Map<String, Integer> levels = new java.util.LinkedHashMap<>();
			for (Skill s : Skill.values())
			{
				if (s != Skill.OVERALL)
				{
					levels.put(s.name(), client.getRealSkillLevel(s));
				}
			}
			levels.put(HiscoreSkill.OVERALL.name(), client.getTotalLevel());
			levels.put("COMBAT", client.getLocalPlayer().getCombatLevel());
			PlayerComparePanel p = panel;
			if (p != null)
			{
				SwingUtilities.invokeLater(() -> p.setSelfLevels(levels));
			}
		});
	}

	private void publish(Roster roster)
	{
		PlayerComparePanel p = panel;
		if (p != null)
		{
			SwingUtilities.invokeLater(() -> p.setRoster(roster));
		}
	}

	/** Prints the "what's new" notes in chat once after an update (every login in a dev build). */
	private void showUpdateNotes()
	{
		if (!config.showUpdateNotes())
		{
			return;
		}
		String lastSeen = config.lastUpdateNotes();
		List<String> lines = UpdateNotes.pending(lastSeen, developerMode);
		if (lines.isEmpty())
		{
			return;
		}
		for (String line : lines)
		{
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(line)
				.build());
		}
		if (UpdateNotes.shouldRecord(lastSeen, developerMode))
		{
			configManager.setConfiguration(PlayerCompareConfig.GROUP, PlayerCompareConfig.LAST_NOTES_KEY, UpdateNotes.VERSION);
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN || event.getGameState() == GameState.LOGIN_SCREEN)
		{
			refreshRoster();
		}
		if (event.getGameState() == GameState.LOGGED_IN && !notesShownThisSession)
		{
			notesShownThisSession = true;
			showUpdateNotes();
		}
	}

	/**
	 * Right-click "Compare" on another player. The entry only exists so a click
	 * can hand that one name to this plugin's own panel (MenuAction.RUNELITE);
	 * nothing is looked up until the player clicks it, and no player is read
	 * from the scene except the one whose menu is open.
	 */
	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		// Same hooks as the base Hiscores plugin's "Lookup": the entry sits next
		// to the player options of chat lines, the friends list and the clan lists.
		if (!AFTER_OPTIONS.contains(event.getOption()))
		{
			return;
		}
		int component = event.getActionParam1();
		if (!locationEnabled(WidgetUtil.componentToInterface(component), component))
		{
			return;
		}
		String name = PlayerName.fromMenuTarget(event.getTarget());
		if (name == null)
		{
			return;
		}
		client.createMenuEntry(-2)
			.setOption(COMPARE)
			.setTarget(event.getTarget())
			.setType(MenuAction.RUNELITE)
			.onClick(e -> compare(name));
	}

	/** Chat, friends list or clan lists, each behind its own setting. */
	private boolean locationEnabled(int group, int component)
	{
		switch (group)
		{
			case InterfaceID.CHATBOX:
			case InterfaceID.PM_CHAT:
			case InterfaceID.CHATCHANNEL_CURRENT:
				return config.compareInChat();
			case InterfaceID.FRIENDS:
				return config.compareInFriends();
			default:
				return config.compareInClan()
					&& (component == InterfaceID.ClansSidepanel.PLAYERLIST
					|| component == InterfaceID.ClansGuestSidepanel.PLAYERLIST);
		}
	}

	/** Players in the world: the client's own player menu mechanism, as the base Hiscores plugin does. */
	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (event.getMenuAction() != MenuAction.RUNELITE_PLAYER || !COMPARE.equals(event.getMenuOption()))
		{
			return;
		}
		Player player = event.getMenuEntry().getPlayer();
		String name = player == null ? null : PlayerName.normalize(player.getName());
		if (name != null)
		{
			compare(name);
		}
	}

	/** Adds or removes the world-player entry to match the setting. */
	private void syncPlayerOption()
	{
		menuManager.removePlayerMenuItem(COMPARE);
		if (config.comparePlayers())
		{
			menuManager.addPlayerMenuItem(COMPARE);
		}
	}

	private void compare(String name)
	{
		PlayerComparePanel p = panel;
		if (p == null)
		{
			return;
		}
		SwingUtilities.invokeLater(() ->
		{
			p.compareWith(name);
			clientToolbar.openPanel(navButton);
		});
	}

	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		refreshRoster();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (PlayerCompareConfig.GROUP.equals(event.getGroup()))
		{
			syncPlayerOption();
		}
		if (PlayerCompareConfig.GROUP.equals(event.getGroup()) && panel != null)
		{
			SwingUtilities.invokeLater(() -> panel.onConfigChanged());
		}
	}
}
