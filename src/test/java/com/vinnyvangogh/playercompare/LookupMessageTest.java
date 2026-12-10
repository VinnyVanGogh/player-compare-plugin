package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.menus.MenuManager;
import net.runelite.client.party.PartyService;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/**
 * Verifies the {@code lookup} plugin message (lookup-v1): a valid name opens
 * the Compare tab with the name filled in and runs the lookup; empty, bad or
 * wrong-version messages are ignored; and nothing fires on its own.
 */
public class LookupMessageTest
{
	private PlayerComparePlugin plugin;
	private Client client;
	private ClientThread clientThread;
	private ClientToolbar toolbar;
	private HiscoreClient hiscoreClient;
	private ScheduledExecutorService executor;
	private EventBus eventBus;
	private final List<Runnable> scheduled = new ArrayList<>();

	@Before
	public void setUp() throws Exception
	{
		plugin = new PlayerComparePlugin();
		client = mock(Client.class);
		clientThread = mock(ClientThread.class);
		toolbar = mock(ClientToolbar.class);
		hiscoreClient = mock(HiscoreClient.class);
		executor = mock(ScheduledExecutorService.class);
		eventBus = mock(EventBus.class);

		SkillIconManager icons = mock(SkillIconManager.class);
		when(icons.getSkillImage(any(Skill.class), anyBoolean()))
			.thenReturn(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));

		Player local = mock(Player.class);
		when(local.getName()).thenReturn("GIM1");
		when(local.getCombatLevel()).thenReturn(100);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getLocalPlayer()).thenReturn(local);
		doAnswer(inv ->
		{
			inv.getArgument(0, Runnable.class).run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));

		scheduled.clear();
		when(executor.schedule(any(Runnable.class), anyLong(), any(TimeUnit.class))).thenAnswer(inv ->
		{
			scheduled.add(inv.getArgument(0, Runnable.class));
			return null;
		});
		when(hiscoreClient.lookupAsync(anyString(), any(HiscoreEndpoint.class))).thenAnswer(inv ->
		{
			String who = inv.getArgument(0, String.class);
			HiscoreEndpoint ep = inv.getArgument(1, HiscoreEndpoint.class);
			if (ep != HiscoreEndpoint.NORMAL)
			{
				return CompletableFuture.completedFuture(null);
			}
			Map<HiscoreSkill, net.runelite.client.hiscore.Skill> skills = new EnumMap<>(HiscoreSkill.class);
			skills.put(HiscoreSkill.ATTACK, new net.runelite.client.hiscore.Skill(1, 99, 13_034_431L));
			return CompletableFuture.completedFuture(new HiscoreResult(who, skills));
		});

		set("client", client);
		set("clientThread", clientThread);
		set("config", mock(PlayerCompareConfig.class));
		set("configManager", mock(ConfigManager.class));
		set("clientToolbar", toolbar);
		set("skillIconManager", icons);
		set("hiscoreClient", hiscoreClient);
		set("executor", executor);
		set("menuManager", mock(MenuManager.class));
		set("eventBus", eventBus);
		set("partyService", mock(PartyService.class));
	}

	private void set(String field, Object value) throws Exception
	{
		Field f = PlayerComparePlugin.class.getDeclaredField(field);
		f.setAccessible(true);
		f.set(plugin, value);
	}

	private PlayerComparePanel panel() throws Exception
	{
		Field f = PlayerComparePlugin.class.getDeclaredField("panel");
		f.setAccessible(true);
		return (PlayerComparePanel) f.get(plugin);
	}

	private static void flushSwing() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
		});
		SwingUtilities.invokeAndWait(() ->
		{
		});
	}

	private void drainScheduled()
	{
		while (!scheduled.isEmpty())
		{
			scheduled.remove(0).run();
		}
	}

	private static PluginMessage lookup(Object version, Object source, Object name)
	{
		Map<String, Object> data = new LinkedHashMap<>();
		if (version != null)
		{
			data.put("v", version);
		}
		if (source != null)
		{
			data.put("source", source);
		}
		if (name != null)
		{
			data.put("name", name);
		}
		return new PluginMessage("player-compare", "lookup", data);
	}

	@Test
	public void validNameOpensCompareTabFillsNameAndRunsLookup() throws Exception
	{
		plugin.startUp();
		flushSwing();

		// Switch away to the Group tab first to verify lookup brings Compare back to the front.
		PlayerComparePanel p = panel();
		SwingUtilities.invokeAndWait(p::showGroupTab);

		plugin.onPluginMessage(lookup(1, "bh-mate", "GIM2"));
		flushSwing();
		drainScheduled();
		flushSwing();

		verify(toolbar, times(1)).openPanel(any(NavigationButton.class));
		boolean[] compareActive = new boolean[1];
		String[] filled = new String[1];
		SwingUtilities.invokeAndWait(() ->
		{
			compareActive[0] = p.compareSelected();
			filled[0] = p.sideText(1);
		});
		assertTrue("Compare tab should be selected", compareActive[0]);
		assertEquals("GIM2", filled[0]);
		verify(hiscoreClient).lookupAsync("GIM2", HiscoreEndpoint.NORMAL);
	}

	@Test
	public void lookupAcceptsAnyOtherSourceAndNormalizesName() throws Exception
	{
		plugin.startUp();
		flushSwing();

		plugin.onPluginMessage(lookup(1.0, "some-other-plugin", "Iron_Man"));
		flushSwing();
		drainScheduled();
		flushSwing();

		verify(toolbar, times(1)).openPanel(any(NavigationButton.class));
		PlayerComparePanel p = panel();
		String[] filled = new String[1];
		SwingUtilities.invokeAndWait(() -> filled[0] = p.sideText(1));
		assertEquals("Iron Man", filled[0]);
		verify(hiscoreClient).lookupAsync("Iron Man", HiscoreEndpoint.NORMAL);
	}

	@Test
	public void emptyOrBadNameIsIgnored() throws Exception
	{
		plugin.startUp();
		flushSwing();

		plugin.onPluginMessage(lookup(1, "bh-mate", ""));
		plugin.onPluginMessage(lookup(1, "bh-mate", "   "));
		plugin.onPluginMessage(lookup(1, "bh-mate", "thirteenchars"));
		plugin.onPluginMessage(lookup(1, "bh-mate", "bad!name"));
		plugin.onPluginMessage(lookup(1, "bh-mate", 12345));
		plugin.onPluginMessage(lookup(1, "bh-mate", null));
		flushSwing();
		drainScheduled();

		verify(toolbar, never()).openPanel(any());
		verify(hiscoreClient, never()).lookupAsync(anyString(), any());
	}

	@Test
	public void wrongVersionOrSelfSourceIsIgnored() throws Exception
	{
		plugin.startUp();
		flushSwing();

		plugin.onPluginMessage(lookup(2, "bh-mate", "GIM2"));
		plugin.onPluginMessage(lookup(0, "bh-mate", "GIM2"));
		plugin.onPluginMessage(lookup("1", "bh-mate", "GIM2"));
		plugin.onPluginMessage(lookup(null, "bh-mate", "GIM2"));
		plugin.onPluginMessage(lookup(1, "player-compare", "GIM2"));
		plugin.onPluginMessage(lookup(1, "", "GIM2"));
		plugin.onPluginMessage(new PluginMessage("other-namespace", "lookup", lookup(1, "bh-mate", "GIM2").getData()));
		flushSwing();
		drainScheduled();

		verify(toolbar, never()).openPanel(any());
		verify(hiscoreClient, never()).lookupAsync(anyString(), any());
	}

	@Test
	public void lookupNeverFiresOnItsOwn() throws Exception
	{
		plugin.startUp();
		GameStateChanged loggedIn = new GameStateChanged();
		loggedIn.setGameState(GameState.LOGGED_IN);
		plugin.onGameStateChanged(loggedIn);

		Map<String, Object> hello = new LinkedHashMap<>();
		hello.put("v", 1);
		hello.put("source", "bh-mate");
		plugin.onPluginMessage(new PluginMessage("player-compare", "hello", hello));

		Map<String, Object> bye = new LinkedHashMap<>();
		bye.put("v", 1);
		bye.put("source", "bh-mate");
		plugin.onPluginMessage(new PluginMessage("player-compare", "bye", bye));
		flushSwing();
		drainScheduled();

		verify(toolbar, never()).openPanel(any());
		verify(hiscoreClient, never()).lookupAsync(anyString(), any());

		ArgumentCaptor<Object> posted = ArgumentCaptor.forClass(Object.class);
		verify(eventBus, org.mockito.Mockito.atLeast(0)).post(posted.capture());
		for (Object event : posted.getAllValues())
		{
			if (event instanceof PluginMessage)
			{
				PluginMessage m = (PluginMessage) event;
				assertTrue("Player Compare must never emit lookup itself", !"lookup".equals(m.getName()));
			}
		}
	}

	@Test
	public void lookupAfterShutDownIsIgnored() throws Exception
	{
		plugin.startUp();
		flushSwing();
		plugin.shutDown();

		plugin.onPluginMessage(lookup(1, "bh-mate", "GIM2"));
		flushSwing();
		drainScheduled();

		verify(toolbar, never()).openPanel(any());
		verify(hiscoreClient, never()).lookupAsync(anyString(), any());
	}
}
