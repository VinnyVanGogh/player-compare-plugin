package com.vinnyvangogh.playercompare;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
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
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.menus.MenuManager;
import net.runelite.api.Skill;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.ItemManager;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.events.PartyChanged;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.events.UserJoin;
import net.runelite.client.party.events.UserPart;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

/**
 * Player Compare: look up any player on the official hiscores, compare two
 * players, and rank your own friends and clan chat.
 *
 * <p>Network: only {@link HiscoreClient} (RuneLite's hiscores lookup, the one
 * the base Hiscores plugin uses), one at a time through {@link LookupService},
 * and only for a name the player typed, picked or loaded themselves, or (while
 * the Group tab is open) a member of the RuneLite Party the player joined. No
 * other player in the scene is ever read, and nothing is stored or sent
 * anywhere.
 *
 * <p>Group tab: lists the members of your RuneLite Party (PartyService), shown
 * only while you are in one. Any plugin may also send richer shared figures
 * in-process over RuneLite's PluginMessage
 * (docs/contracts/player-compare-group-v1.md); they are merged on top. The only
 * other lookups are the group-vs-group button's, through the same
 * {@link LookupService}.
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

	@Inject
	private EventBus eventBus;

	@Inject
	private ItemManager itemManager;

	@Inject
	private PartyService partyService;

	/** How often the Group tab refreshes and asks any sender for fresh figures (player-compare-group-v1: at most 5s). */
	private static final long GROUP_POLL_SECONDS = 5;
	/** A party member the hiscores did not list is not asked again for this long. */
	private static final long MISS_MS = TimeUnit.MINUTES.toMillis(10);

	private GroupTab groupTab;
	private ScheduledFuture<?> groupPoll;
	/** The last snapshot another plugin sent; null before the first and after its bye. */
	private volatile GroupSnapshot groupSnapshot;
	/** One request soon after start-up, in case a sender's answer to our ready came before we were on the bus. */
	private volatile boolean firstRequestPending;
	/** Hiscores of the party's members, by {@link PlayerName#key}. */
	private final Map<String, PlayerStats> partyStats = new java.util.concurrent.ConcurrentHashMap<>();
	private final Map<String, Long> partyMisses = new java.util.concurrent.ConcurrentHashMap<>();
	private volatile String lastGroupDrawn = "";

	/** Notes show once per client session, not on every relog. */
	private boolean notesShownThisSession;
	/** Client-thread tick gate so StatChanged rebuilds selfStats at most once per tick. */
	private int lastSelfStatsTick = -1;
	private boolean selfStatsDirty;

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
		lookups = LookupService.async(this::fetchAsync,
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

		navButton = buildNavButton();
		clientToolbar.addNavigation(navButton);
		syncPlayerOption();

		refreshRoster();
		startGroup();
	}

	// ----------------------------------------------------------- group source (RuneLite Party)

	/**
	 * The Group tab: the RuneLite Party's members, filled in from the hiscores while the tab is in view, with richer
	 * figures merged in when another plugin sends them (player-compare-group-v1: say ready, then ask again whenever
	 * the tab is in view). The tab only exists while there is a party or sent data.
	 */
	private void startGroup()
	{
		migrateGroupSettings();
		groupTab = new GroupTab(new GroupTab.Actions()
		{
			@Override
			public void benefit(int itemId, List<BenefitFinder.Member> members, Consumer<BenefitFinder.Outcome> done)
			{
				ItemBenefit.Settings settings = ItemBenefit.Settings.parse(config.compareStats(),
					config.compareCategories());
				clientThread.invokeLater(() -> done.accept(BenefitFinder.runId(itemId,
					GroupSupport.source(itemManager), members, settings)));
			}

			@Override
			public void searchItems(String query, Consumer<List<GroupTab.Hit>> done)
			{
				clientThread.invokeLater(() -> done.accept(GroupSupport.search(itemManager, query)));
			}

			@Override
			public void groupExperience(List<String> names, Consumer<Map<String, Long>> done)
			{
				GroupSupport.groupExperience(lookups, names, done);
			}
		}, skillIconManager);
		panel.addGroupTab(groupTab.component(), this::requestGroup);
		lastGroupDrawn = "";
		refreshGroup();
		firstRequestPending = true;
		sendGroup(GroupBridge.READY, GroupBridge.ready(UpdateNotes.VERSION));
		groupPoll = executor.scheduleWithFixedDelay(this::pollGroup, GROUP_POLL_SECONDS, GROUP_POLL_SECONDS,
			TimeUnit.SECONDS);
	}

	private void stopGroup()
	{
		if (groupPoll != null)
		{
			groupPoll.cancel(false);
		}
		if (groupTab != null)
		{
			sendGroup(GroupBridge.BYE, GroupBridge.bye());
		}
		groupPoll = null;
		groupTab = null;
		groupSnapshot = null;
		partyStats.clear();
		partyMisses.clear();
		lastGroupDrawn = "";
	}

	/** Copies the two Group settings from the old settings group once, read only, when ours were never set. */
	private void migrateGroupSettings()
	{
		for (String key : new String[]{PlayerCompareConfig.GROUP_STATS_KEY, PlayerCompareConfig.GROUP_CATEGORIES_KEY})
		{
			if (configManager.getConfiguration(PlayerCompareConfig.GROUP, key) != null)
			{
				continue;
			}
			String old = configManager.getConfiguration(PlayerCompareConfig.GIM_GROUP, key);
			if (old != null && !old.trim().isEmpty())
			{
				configManager.setConfiguration(PlayerCompareConfig.GROUP, key, old.trim());
			}
		}
	}

	private void sendGroup(String name, Map<String, Object> data)
	{
		if (eventBus != null)
		{
			eventBus.post(GroupBridge.message(name, data));
		}
	}

	/** The Group tab came into view (Swing thread): ask any sender for fresh figures, and look the party up. */
	private void requestGroup()
	{
		sendGroup(GroupBridge.REQUEST, GroupBridge.request());
		lookupParty();
	}

	/** Every few seconds on the executor: redraw if the party changed, ask again while the tab is in view. */
	private void pollGroup()
	{
		PlayerComparePanel p = panel;
		refreshGroup();
		boolean first = firstRequestPending && groupSnapshot == null;
		firstRequestPending = false;
		if (first || p != null && p.groupVisible())
		{
			requestGroup();
		}
	}

	/** The party's members, display names cleaned; empty when not in a party. */
	private List<String> partyNames()
	{
		PartyService party = partyService;
		if (party == null || !party.isInParty())
		{
			return Collections.emptyList();
		}
		List<String> raw = new ArrayList<>();
		for (PartyMember m : party.getMembers())
		{
			raw.add(m.getDisplayName());
		}
		return PartySource.names(raw);
	}

	private String selfName()
	{
		PartyService party = partyService;
		PartyMember local = party == null ? null : party.getLocalMember();
		String name = local == null ? null : PlayerName.normalize(local.getDisplayName());
		return name == null ? "" : name;
	}

	/** The group the tab draws now: the party's members, with whatever another plugin sent merged in. */
	GroupSnapshot currentGroup()
	{
		return PartySource.build(selfName(), partyNames(), partyStats, groupSnapshot);
	}

	/** Whether the Group tab should exist: in a party, or another plugin has sent members. */
	boolean groupAvailable()
	{
		PartyService party = partyService;
		return PartySource.available(party != null && party.isInParty(), groupSnapshot);
	}

	/** Whether the panel currently has its Group tab, for tests. */
	boolean panelHasGroupTab()
	{
		PlayerComparePanel p = panel;
		return p != null && p.hasGroupTab();
	}

	/** Redraws the Group tab and shows or hides it, only when something it shows has changed. Any thread. */
	void refreshGroup()
	{
		GroupTab tab = groupTab;
		PlayerComparePanel p = panel;
		if (tab == null || p == null)
		{
			return;
		}
		boolean available = groupAvailable();
		GroupSnapshot group = currentGroup();
		String drawn = PartySource.fingerprint(available, group);
		if (drawn.equals(lastGroupDrawn))
		{
			return;
		}
		lastGroupDrawn = drawn;
		GroupTab.View view = available ? GroupTab.View.of(group) : GroupTab.View.note(GroupTab.NO_GROUP);
		SwingUtilities.invokeLater(() ->
		{
			tab.setView(view);
			p.setGroupAvailable(available);
		});
	}

	/**
	 * Looks the party's members up on the hiscores, one at a time through {@link LookupService}, only while the Group
	 * tab is in view. A member the hiscores do not list is not asked again for a while.
	 */
	private void lookupParty()
	{
		LookupService service = lookups;
		PlayerComparePanel p = panel;
		if (service == null || p == null || !p.groupVisible())
		{
			return;
		}
		long now = System.currentTimeMillis();
		for (String name : partyNames())
		{
			String key = PlayerName.key(name);
			Long miss = partyMisses.get(key);
			if (miss != null && now - miss < MISS_MS)
			{
				continue;
			}
			service.lookup(name, net.runelite.client.hiscore.HiscoreEndpoint.NORMAL, false)
				.whenComplete((stats, error) ->
				{
					if (error == null && stats != null)
					{
						partyStats.put(key, stats);
						partyMisses.remove(key);
					}
					else if (!(error instanceof java.util.concurrent.CancellationException))
					{
						partyMisses.put(key, System.currentTimeMillis());
					}
					refreshGroup();
				});
		}
	}

	@Subscribe
	public void onPartyChanged(PartyChanged event)
	{
		refreshGroup();
		lookupParty();
	}

	@Subscribe
	public void onUserJoin(UserJoin event)
	{
		refreshGroup();
		lookupParty();
	}

	@Subscribe
	public void onUserPart(UserPart event)
	{
		refreshGroup();
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		GroupBridge.Kind kind = GroupBridge.kind(message);
		GroupTab tab = groupTab;
		if (kind == GroupBridge.Kind.IGNORE || tab == null)
		{
			return;
		}
		switch (kind)
		{
			case HELLO:
				sendGroup(GroupBridge.READY, GroupBridge.ready(UpdateNotes.VERSION));
				break;
			case SNAPSHOT:
				// Copied off the bus thread's maps here, drawn on Swing.
				groupSnapshot = GroupSnapshot.parse(message.getData());
				refreshGroup();
				break;
			case OPEN:
				SwingUtilities.invokeLater(() ->
				{
					PlayerComparePanel p = panel;
					if (p != null && navButton != null)
					{
						p.showGroupTab();
						clientToolbar.openPanel(navButton);
					}
				});
				break;
			case LOOKUP:
				String name = GroupBridge.lookupName(message.getData());
				if (name != null)
				{
					compare(name);
				}
				break;
			case BYE:
				groupSnapshot = null;
				refreshGroup();
				break;
			default:
				break;
		}
	}

	@Override
	protected void shutDown()
	{
		stopGroup();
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
		lastSelfStatsTick = -1;
		selfStatsDirty = false;
		panel = null;
		navButton = null;
		lookups = null;
	}

	/** Non-blocking hiscores fetch, run by {@link LookupService} off the client thread without holding the executor. */
	private CompletableFuture<PlayerStats> fetchAsync(String name, net.runelite.client.hiscore.HiscoreEndpoint endpoint)
	{
		CompletableFuture<HiscoreResult> pending = hiscoreClient.lookupAsync(name, endpoint);
		if (pending == null)
		{
			CompletableFuture<PlayerStats> failed = new CompletableFuture<>();
			failed.completeExceptionally(new java.io.IOException("No hiscores entry for " + name));
			return failed;
		}
		return pending.thenApply(result ->
		{
			if (result == null)
			{
				throw new CompletionException(new java.io.IOException("No hiscores entry for " + name));
			}
			return toPlayerStats(name, result);
		});
	}

	private static PlayerStats toPlayerStats(String name, HiscoreResult result)
	{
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

	/** Builds live in-game stats for the logged-in player from client skill levels and XP (rank -1). */
	static PlayerStats buildSelfStats(Client client, String name, long nowMs)
	{
		Map<HiscoreSkill, PlayerStats.Stat> stats = new EnumMap<>(HiscoreSkill.class);
		long summedLevels = 0;
		long summedXp = 0;
		for (Skill s : Skill.values())
		{
			if (s == Skill.OVERALL)
			{
				continue;
			}
			int level = client.getRealSkillLevel(s);
			long xp = client.getSkillExperience(s);
			summedLevels += level;
			summedXp += xp;
			HiscoreSkill hs = toHiscoreSkill(s);
			if (hs != null)
			{
				stats.put(hs, new PlayerStats.Stat(PlayerStats.UNKNOWN, level, xp));
			}
		}
		long totalLevel = client.getTotalLevel();
		if (totalLevel <= 0 && summedLevels > 0)
		{
			totalLevel = summedLevels;
		}
		long totalXp = Math.max(summedXp, client.getOverallExperience());
		stats.put(HiscoreSkill.OVERALL, new PlayerStats.Stat(PlayerStats.UNKNOWN, totalLevel, totalXp));
		int combat = client.getLocalPlayer() == null ? -1 : client.getLocalPlayer().getCombatLevel();
		return new PlayerStats(name, stats, nowMs, combat);
	}

	private static HiscoreSkill toHiscoreSkill(Skill skill)
	{
		try
		{
			return HiscoreSkill.valueOf(skill.name());
		}
		catch (IllegalArgumentException missing)
		{
			return null;
		}
	}

	/** Reads your own account status from the client varbit (VarbitID.IRONMAN = 1777) with zero network calls. */
	static AccountDetector.Status readSelfAccount(Client client)
	{
		return AccountDetector.Status.fromVarbit(
			client.getVarbitValue(VarbitID.IRONMAN),
			client.getVarbitValue(VarbitID.IRONMAN_HARDCORE_DEAD));
	}

	private static Map<String, Integer> buildSelfLevels(Client client)
	{
		Map<String, Integer> levels = new java.util.LinkedHashMap<>();
		for (Skill s : Skill.values())
		{
			if (s != Skill.OVERALL)
			{
				levels.put(s.name(), client.getRealSkillLevel(s));
			}
		}
		levels.put(HiscoreSkill.OVERALL.name(), client.getTotalLevel());
		levels.put("COMBAT", client.getLocalPlayer() == null ? 0 : client.getLocalPlayer().getCombatLevel());
		return levels;
	}

	/** Client thread: rebuilds live selfStats and hands them to the panel on the Swing EDT. */
	private void publishSelfStats()
	{
		PlayerComparePanel p = panel;
		if (p == null)
		{
			return;
		}
		if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
		{
			SwingUtilities.invokeLater(() ->
			{
				p.setSelfStats(null, null);
				p.setSelfLevels(Collections.emptyMap());
			});
			return;
		}
		String selfName = PlayerName.normalize(client.getLocalPlayer().getName());
		if (selfName == null)
		{
			return;
		}
		PlayerStats self = buildSelfStats(client, selfName, System.currentTimeMillis());
		AccountDetector.Status status = readSelfAccount(client);
		Map<String, Integer> levels = buildSelfLevels(client);
		SwingUtilities.invokeLater(() ->
		{
			p.setSelfStats(self, status);
			p.setSelfLevels(levels);
		});
	}

	/** Reads your friends list, clan chat and live own stats on the client thread, then hands them to the panel. */
	private void refreshRoster()
	{
		clientThread.invoke(() ->
		{
			PlayerComparePanel p = panel;
			if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
			{
				lastSelfStatsTick = -1;
				selfStatsDirty = false;
				if (p != null)
				{
					SwingUtilities.invokeLater(() ->
					{
						p.setSelfStats(null, null);
						p.setSelfLevels(Collections.emptyMap());
						p.setRoster(Roster.EMPTY);
					});
				}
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
			Roster roster = Roster.of(client.getLocalPlayer().getName(), friends, clan);
			PlayerStats self = roster.self == null ? null
				: buildSelfStats(client, roster.self, System.currentTimeMillis());
			AccountDetector.Status status = readSelfAccount(client);
			Map<String, Integer> levels = buildSelfLevels(client);
			lastSelfStatsTick = client.getTickCount();
			selfStatsDirty = false;
			if (p != null)
			{
				SwingUtilities.invokeLater(() ->
				{
					p.setSelfStats(self, status);
					p.setSelfLevels(levels);
					p.setRoster(roster);
				});
			}
		});
	}

	/** Refreshes live selfStats on XP/level changes at most once per game tick. */
	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
		{
			return;
		}
		int tick = client.getTickCount();
		if (tick != lastSelfStatsTick)
		{
			lastSelfStatsTick = tick;
			selfStatsDirty = false;
			publishSelfStats();
		}
		else
		{
			selfStatsDirty = true;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!selfStatsDirty)
		{
			return;
		}
		selfStatsDirty = false;
		if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
		{
			return;
		}
		lastSelfStatsTick = client.getTickCount();
		publishSelfStats();
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarbitId() == VarbitID.IRONMAN || event.getVarbitId() == VarbitID.IRONMAN_HARDCORE_DEAD)
		{
			selfStatsDirty = true;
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
				.runeLiteFormattedMessage(UpdateNotes.format(line))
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
			lastSelfStatsTick = -1;
			selfStatsDirty = false;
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
		client.getMenu().createMenuEntry(-2)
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
		if (panel == null)
		{
			return;
		}
		SwingUtilities.invokeLater(() ->
		{
			PlayerComparePanel p = panel;
			NavigationButton nav = navButton;
			if (p != null && nav != null)
			{
				p.compareWith(name);
				clientToolbar.openPanel(nav);
			}
		});
	}

	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		refreshRoster();
	}

	private NavigationButton buildNavButton()
	{
		return NavigationButton.builder()
			.tooltip("Player Compare")
			.icon(NavIcon.create())
			.priority(config.sidebarPosition())
			.panel(panel)
			.build();
	}

	/** Swaps the sidebar button for one at the new position, same panel. */
	private void rebuildNavButton()
	{
		if (navButton == null || panel == null)
		{
			return;
		}
		clientToolbar.removeNavigation(navButton);
		navButton = buildNavButton();
		clientToolbar.addNavigation(navButton);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (PlayerCompareConfig.GROUP.equals(event.getGroup()))
		{
			syncPlayerOption();
		}
		if (PlayerCompareConfig.GROUP.equals(event.getGroup())
			&& PlayerCompareConfig.SIDEBAR_POSITION_KEY.equals(event.getKey()))
		{
			rebuildNavButton();
		}
		if (PlayerCompareConfig.GROUP.equals(event.getGroup()) && panel != null)
		{
			SwingUtilities.invokeLater(() -> panel.onConfigChanged());
		}
	}
}
