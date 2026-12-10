package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.menus.MenuManager;
import net.runelite.client.party.PartyService;
import net.runelite.client.ui.ClientToolbar;
import org.junit.Test;

/**
 * End-to-end tests for live in-game self stats, lazy cached hiscores,
 * tick-throttled StatChanged updates, and account status detection.
 */
public class LiveSelfCompareTest
{
	private static final long TTL_MS = 600_000L;

	private static PlayerStats makeStats(String name, long overallXp, int attackLevel, long attackXp,
		long attackRank, long zulrahKc)
	{
		Map<HiscoreSkill, PlayerStats.Stat> map = new EnumMap<>(HiscoreSkill.class);
		map.put(HiscoreSkill.OVERALL, new PlayerStats.Stat(5000, 1500, overallXp));
		map.put(HiscoreSkill.ATTACK, new PlayerStats.Stat(attackRank, attackLevel, attackXp));
		map.put(HiscoreSkill.STRENGTH, new PlayerStats.Stat(4000, 80, 2_000_000L));
		map.put(HiscoreSkill.DEFENCE, new PlayerStats.Stat(4000, 75, 1_250_000L));
		map.put(HiscoreSkill.HITPOINTS, new PlayerStats.Stat(4000, 82, 2_500_000L));
		map.put(HiscoreSkill.RANGED, new PlayerStats.Stat(4000, 80, 2_000_000L));
		map.put(HiscoreSkill.PRAYER, new PlayerStats.Stat(4000, 70, 750_000L));
		map.put(HiscoreSkill.MAGIC, new PlayerStats.Stat(4000, 80, 2_000_000L));
		if (zulrahKc >= 0)
		{
			map.put(HiscoreSkill.ZULRAH, new PlayerStats.Stat(9000, zulrahKc, -1));
		}
		return new PlayerStats(name, map, 0);
	}

	private static PlayerStats makeLiveSelf(String name, int attackLevel, long attackXp, int constructionLevel, long constructionXp)
	{
		Map<HiscoreSkill, PlayerStats.Stat> map = new EnumMap<>(HiscoreSkill.class);
		map.put(HiscoreSkill.ATTACK, new PlayerStats.Stat(-1, attackLevel, attackXp));
		map.put(HiscoreSkill.STRENGTH, new PlayerStats.Stat(-1, 75, 1_250_000L));
		map.put(HiscoreSkill.DEFENCE, new PlayerStats.Stat(-1, 70, 750_000L));
		map.put(HiscoreSkill.HITPOINTS, new PlayerStats.Stat(-1, 78, 1_650_000L));
		map.put(HiscoreSkill.RANGED, new PlayerStats.Stat(-1, 75, 1_250_000L));
		map.put(HiscoreSkill.PRAYER, new PlayerStats.Stat(-1, 60, 280_000L));
		map.put(HiscoreSkill.MAGIC, new PlayerStats.Stat(-1, 75, 1_250_000L));
		map.put(HiscoreSkill.CONSTRUCTION, new PlayerStats.Stat(-1, constructionLevel, constructionXp));
		map.put(HiscoreSkill.OVERALL, new PlayerStats.Stat(-1, 1400, 10_000_000L));
		return new PlayerStats(name, map, 1_000_000L);
	}

	private static void flushSwing() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> { });
		SwingUtilities.invokeAndWait(() -> { });
	}

	private static List<JLabel> labelsIn(Container root)
	{
		List<JLabel> out = new ArrayList<>();
		for (Component c : root.getComponents())
		{
			if (c instanceof JLabel)
			{
				out.add((JLabel) c);
			}
			if (c instanceof Container)
			{
				out.addAll(labelsIn((Container) c));
			}
		}
		return out;
	}

	private static List<JComboBox<?>> comboBoxesIn(Container root)
	{
		List<JComboBox<?>> out = new ArrayList<>();
		for (Component c : root.getComponents())
		{
			if (c instanceof JComboBox)
			{
				out.add((JComboBox<?>) c);
			}
			if (c instanceof Container)
			{
				out.addAll(comboBoxesIn((Container) c));
			}
		}
		return out;
	}

	private static PlayerComparePanel createPanel(LookupService lookups)
	{
		PlayerCompareConfig config = new PlayerCompareConfig()
		{
		};
		return new PlayerComparePanel(lookups, config, mock(ConfigManager.class),
			new EnumMap<>(Skill.class), () -> { });
	}

	@Test
	public void loggedOutShowsLogInMessageWithZeroLookups() throws Exception
	{
		List<String> requested = new ArrayList<>();
		LookupService lookups = new LookupService((name, ep) ->
		{
			requested.add(name + "|" + ep.name());
			return makeStats(name, 10_000_000L, 80, 2_000_000L, 100, 50);
		}, (task, delay) -> task.run(), () -> 1_000_000L, TTL_MS, 0, 50);

		PlayerComparePanel[] holder = new PlayerComparePanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = createPanel(lookups);
			holder[0] = panel;
			panel.setRoster(Roster.EMPTY);
			List<JComboBox<?>> boxes = comboBoxesIn(panel);
			boxes.get(0).setSelectedItem("You");
			boxes.get(1).setSelectedItem("PlayerB");
		});
		flushSwing();

		String[] status = new String[1];
		SwingUtilities.invokeAndWait(() -> status[0] = holder[0].compareStatusText());
		assertEquals("Log in to compare yourself.", status[0]);
		assertTrue("no hiscores lookup when logged out", requested.isEmpty());
	}

	@Test
	public void skillsOnlyViewMakesZeroHiscoresRequestsForYouAndShowsLiveTagAndTooltip() throws Exception
	{
		List<String> requested = new ArrayList<>();
		LookupService lookups = new LookupService((name, ep) ->
		{
			requested.add(name + "|" + ep.name());
			if ("PlayerB".equals(name) && ep == HiscoreEndpoint.NORMAL)
			{
				return makeStats("PlayerB", 20_000_000L, 90, 5_500_000L, 2500, 300);
			}
			throw new IOException("404");
		}, (task, delay) -> task.run(), () -> 1_000_000L, TTL_MS, 0, 50);

		PlayerComparePanel[] holder = new PlayerComparePanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = createPanel(lookups);
			holder[0] = panel;
			panel.setSelfStats(makeLiveSelf("PlayerA", 85, 3_300_000L, 17, 3_200L),
				AccountDetector.Status.fromVarbit(3));
			panel.setRoster(Roster.of("PlayerA", Collections.singletonList("PlayerB"), Collections.emptyList()));
			List<JComboBox<?>> boxes = comboBoxesIn(panel);
			boxes.get(0).setSelectedItem("You");
			boxes.get(1).setSelectedItem("PlayerB");
		});
		flushSwing();

		// Zero requests for PlayerA on Skills-only view.
		assertTrue("no hiscores requests for self on Skills view: " + requested,
			requested.stream().noneMatch(r -> r.startsWith("PlayerA|")));
		assertTrue("other player looked up", requested.contains("PlayerB|NORMAL"));

		boolean[] checks = new boolean[4];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = holder[0];
			// Self account status came from varbit (3 = HCIM) without any request.
			assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, panel.comparedStatuses().get(0).endpoint);
			assertEquals("Hardcore Ironman", panel.comparedStatuses().get(0).label());

			List<JLabel> labels = labelsIn(panel.compareRowsPanel());
			for (JLabel l : labels)
			{
				if ("live".equals(l.getText()))
				{
					checks[0] = true;
				}
				// Unranked skill (Construction level 17) shows real level.
				if ("17".equals(l.getText()))
				{
					checks[1] = true;
				}
				String tip = l.getToolTipText();
				if (tip != null && tip.contains("as of your last logout or hop"))
				{
					checks[2] = true;
				}
				if ("85".equals(l.getText()))
				{
					checks[3] = true;
				}
			}
		});
		assertTrue("column header shows 'live' tag", checks[0]);
		assertTrue("unranked skill shows real level 17", checks[1]);
		assertTrue("tooltip notes hiscores value is as of last logout or hop", checks[2]);
		assertTrue("live Attack level 85 displayed", checks[3]);
	}

	@Test
	public void lookupFailsForYouShowsDashInBossesKeepsLiveSkillsAndNoErrorBanner() throws Exception
	{
		List<String> requested = new ArrayList<>();
		LookupService lookups = new LookupService((name, ep) ->
		{
			requested.add(name + "|" + ep.name());
			if ("PlayerB".equals(name) && ep == HiscoreEndpoint.NORMAL)
			{
				return makeStats("PlayerB", 20_000_000L, 90, 5_500_000L, 2500, 420);
			}
			// PlayerA hiscores fail (e.g. brand-new account or hiscores error)
			throw new IOException("hiscores unavailable");
		}, (task, delay) -> task.run(), () -> 1_000_000L, TTL_MS, 0, 50);

		PlayerComparePanel[] holder = new PlayerComparePanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = createPanel(lookups);
			holder[0] = panel;
			panel.setSelfStats(makeLiveSelf("PlayerA", 72, 950_000L, 12, 1_600L),
				AccountDetector.Status.fromVarbit(1));
			panel.setRoster(Roster.of("PlayerA", Collections.singletonList("PlayerB"), Collections.emptyList()));
			List<JComboBox<?>> boxes = comboBoxesIn(panel);
			boxes.get(0).setSelectedItem("You");
			boxes.get(1).setSelectedItem("PlayerB");
		});
		flushSwing();

		// Still zero self requests on Skills view.
		assertTrue(requested.stream().noneMatch(r -> r.startsWith("PlayerA|")));

		// Switch to Bosses -> triggers 1 lookup on your varbit endpoint (IRONMAN), which fails.
		SwingUtilities.invokeAndWait(() -> holder[0].selectCompareCategory(Metric.Category.BOSSES));
		flushSwing();

		assertEquals("only single lookup on self's varbit endpoint",
			1, requested.stream().filter(r -> r.startsWith("PlayerA|")).count());
		assertTrue("used self's IRONMAN endpoint from varbit", requested.contains("PlayerA|IRONMAN"));

		boolean[] foundDash = new boolean[1];
		boolean[] foundOtherKc = new boolean[1];
		String[] status = new String[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = holder[0];
			status[0] = panel.compareStatusText();
			for (JLabel l : labelsIn(panel.compareRowsPanel()))
			{
				if ("-".equals(l.getText()))
				{
					foundDash[0] = true;
				}
				if ("420".equals(l.getText()))
				{
					foundOtherKc[0] = true;
				}
			}
		});
		assertFalse("no error banner on self hiscores failure: " + status[0],
			status[0].contains("No hiscores"));
		assertTrue("failed self boss cell shows '-'", foundDash[0]);
		assertTrue("other player boss KC still displayed", foundOtherKc[0]);

		// Switch back to Skills -> live skill rows stay intact with no extra request.
		int countBefore = requested.size();
		SwingUtilities.invokeAndWait(() -> holder[0].selectCompareCategory(Metric.Category.SKILLS));
		flushSwing();
		assertEquals(countBefore, requested.size());

		boolean[] foundLiveSkill = new boolean[1];
		SwingUtilities.invokeAndWait(() ->
		{
			for (JLabel l : labelsIn(holder[0].compareRowsPanel()))
			{
				if ("72".equals(l.getText()))
				{
					foundLiveSkill[0] = true;
				}
			}
		});
		assertTrue("live skill rows stay after hiscores failure", foundLiveSkill[0]);
	}

	@Test
	public void inGameNumbersWinOverStaleHiscoresWhileHiscoresFillsBossesAndRanks() throws Exception
	{
		LookupService lookups = new LookupService((name, ep) ->
		{
			if ("PlayerA".equals(name) && ep == HiscoreEndpoint.NORMAL)
			{
				// Stale hiscores: Attack 70, Zulrah 125
				return makeStats("PlayerA", 9_000_000L, 70, 750_000L, 42_000, 125);
			}
			if ("PlayerB".equals(name) && ep == HiscoreEndpoint.NORMAL)
			{
				return makeStats("PlayerB", 11_000_000L, 74, 1_100_000L, 30_000, 80);
			}
			throw new IOException("404");
		}, (task, delay) -> task.run(), () -> 1_000_000L, TTL_MS, 0, 50);

		PlayerComparePanel[] holder = new PlayerComparePanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = createPanel(lookups);
			holder[0] = panel;
			// Live in-game: Attack 75 (higher than stale hiscores 70 AND higher than PlayerB's 74!)
			panel.setSelfStats(makeLiveSelf("PlayerA", 75, 1_250_000L, 30, 14_000L),
				AccountDetector.Status.fromVarbit(0));
			panel.setRoster(Roster.of("PlayerA", Collections.singletonList("PlayerB"), Collections.emptyList()));
			List<JComboBox<?>> boxes = comboBoxesIn(panel);
			boxes.get(0).setSelectedItem("You");
			boxes.get(1).setSelectedItem("PlayerB");
		});
		flushSwing();

		SwingUtilities.invokeAndWait(() -> holder[0].selectCompareCategory(Metric.Category.BOSSES));
		flushSwing();

		SwingUtilities.invokeAndWait(() ->
		{
			PlayerStats mergedSelf = holder[0].comparedStats().get(0);
			// In-game skill wins over stale hiscores (75 vs 70)
			assertEquals(75, mergedSelf.level(HiscoreSkill.ATTACK));
			assertEquals(1_250_000L, mergedSelf.score(HiscoreSkill.ATTACK));
			// Rank comes from hiscores
			assertEquals(42_000L, mergedSelf.rank(HiscoreSkill.ATTACK));
			// Boss KC comes from hiscores
			assertEquals(125L, mergedSelf.score(HiscoreSkill.ZULRAH));
			// Rank tooltip explains hiscores value is as of last logout or hop
			Metric attack = Metric.in(Metric.Category.SKILLS).stream()
				.filter(m -> m.skill == HiscoreSkill.ATTACK).findFirst().get();
			String tip = PlayerComparePanel.cellTooltip(attack, mergedSelf, true, false);
			assertTrue(tip.contains("42,000"));
			assertTrue(tip.contains("as of your last logout or hop"));
		});
	}

	@Test
	public void threeComparesInARowMakeAtMostOneRequestPerPlayerAndRefreshForcesLookup() throws Exception
	{
		Map<String, Integer> counts = new HashMap<>();
		LookupService lookups = new LookupService((name, ep) ->
		{
			String k = name + "|" + ep.name();
			counts.put(k, counts.getOrDefault(k, 0) + 1);
			if (ep == HiscoreEndpoint.NORMAL)
			{
				return makeStats(name, 15_000_000L, 80, 2_000_000L, 10_000, 150);
			}
			throw new IOException("404");
		}, (task, delay) -> task.run(), () -> 1_000_000L, TTL_MS, 0, 50);

		PlayerComparePanel[] holder = new PlayerComparePanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = createPanel(lookups);
			holder[0] = panel;
			panel.setSelfStats(makeLiveSelf("PlayerA", 80, 2_000_000L, 50, 105_000L),
				AccountDetector.Status.fromVarbit(0));
			panel.setRoster(Roster.of("PlayerA", Arrays.asList("PlayerB", "PlayerC"), Collections.emptyList()));
			// Run 3 compares in a row for You vs PlayerB on Skills, then Bosses
			panel.compareWith("PlayerB");
		});
		flushSwing();
		SwingUtilities.invokeAndWait(() -> holder[0].compareWith("PlayerB"));
		flushSwing();
		SwingUtilities.invokeAndWait(() -> holder[0].compareWith("PlayerB"));
		flushSwing();

		assertEquals("zero self requests on Skills", 0, counts.getOrDefault("PlayerA|NORMAL", 0).intValue());
		assertEquals("at most 1 NORMAL request for PlayerB across 3 compares",
			1, counts.getOrDefault("PlayerB|NORMAL", 0).intValue());
		assertEquals("at most 1 IRONMAN probe for PlayerB across 3 compares",
			1, counts.getOrDefault("PlayerB|IRONMAN", 0).intValue());

		// Open Bosses, then switch away and back 3 times: <= 1 request for PlayerA too!
		SwingUtilities.invokeAndWait(() -> holder[0].selectCompareCategory(Metric.Category.BOSSES));
		flushSwing();
		SwingUtilities.invokeAndWait(() -> holder[0].selectCompareCategory(Metric.Category.SKILLS));
		flushSwing();
		SwingUtilities.invokeAndWait(() -> holder[0].selectCompareCategory(Metric.Category.BOSSES));
		flushSwing();
		SwingUtilities.invokeAndWait(() -> holder[0].selectCompareCategory(Metric.Category.ACTIVITIES));
		flushSwing();

		assertEquals("at most 1 request for PlayerA across category switches",
			1, counts.getOrDefault("PlayerA|NORMAL", 0).intValue());
		assertEquals("still 1 NORMAL request for PlayerB",
			1, counts.getOrDefault("PlayerB|NORMAL", 0).intValue());

		// Refresh button forces a fresh lookup.
		SwingUtilities.invokeAndWait(() -> holder[0].refreshCompare());
		flushSwing();
		assertEquals("Refresh forces lookup for PlayerA on non-Skills view",
			2, counts.getOrDefault("PlayerA|NORMAL", 0).intValue());
		assertEquals("Refresh forces lookup for PlayerB",
			2, counts.getOrDefault("PlayerB|NORMAL", 0).intValue());
	}

	@Test
	public void otherVsOtherIsUnchangedAndShowsNoLiveTag() throws Exception
	{
		Map<String, Integer> counts = new HashMap<>();
		LookupService lookups = new LookupService((name, ep) ->
		{
			String k = name + "|" + ep.name();
			counts.put(k, counts.getOrDefault(k, 0) + 1);
			if ("PlayerB".equals(name))
			{
				if (ep == HiscoreEndpoint.NORMAL || ep == HiscoreEndpoint.IRONMAN)
				{
					return makeStats("PlayerB", 15_000_000L, 85, 3_300_000L, 1_500, 200);
				}
				if (ep == HiscoreEndpoint.HARDCORE_IRONMAN)
				{
					// Dead HCIM: frozen at 8M XP
					return makeStats("PlayerB", 8_000_000L, 75, 1_200_000L, 3_000, 50);
				}
			}
			if ("PlayerC".equals(name) && ep == HiscoreEndpoint.NORMAL)
			{
				return makeStats("PlayerC", 18_000_000L, 88, 4_500_000L, 1_000, 310);
			}
			throw new IOException("404");
		}, (task, delay) -> task.run(), () -> 1_000_000L, TTL_MS, 0, 50);

		PlayerComparePanel[] holder = new PlayerComparePanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = createPanel(lookups);
			holder[0] = panel;
			panel.setSelfStats(makeLiveSelf("PlayerA", 70, 750_000L, 10, 1_200L),
				AccountDetector.Status.fromVarbit(0));
			panel.setRoster(Roster.of("PlayerA", Arrays.asList("PlayerB", "PlayerC"), Collections.emptyList()));
			List<JComboBox<?>> boxes = comboBoxesIn(panel);
			boxes.get(0).setSelectedItem("PlayerB");
			boxes.get(1).setSelectedItem("PlayerC");
		});
		flushSwing();

		boolean[] hasLiveTag = new boolean[1];
		boolean[] hasFormerHcimTooltip = new boolean[1];
		SwingUtilities.invokeAndWait(() ->
		{
			PlayerComparePanel panel = holder[0];
			assertEquals(2, panel.comparedStats().size());
			assertEquals("PlayerB", panel.comparedStats().get(0).name());
			assertEquals("PlayerC", panel.comparedStats().get(1).name());
			assertEquals("Ironman (was HCIM)", panel.comparedStatuses().get(0).label());
			assertEquals("Normal", panel.comparedStatuses().get(1).label());
			for (JLabel l : labelsIn(panel.compareRowsPanel()))
			{
				if ("live".equals(l.getText()))
				{
					hasLiveTag[0] = true;
				}
				String tip = l.getToolTipText();
				if (tip != null && tip.contains("Ironman (was HCIM)"))
				{
					hasFormerHcimTooltip[0] = true;
				}
			}
		});
		assertFalse("other vs other has no live tag", hasLiveTag[0]);
		assertTrue("dead HCIM header tooltip shows Ironman (was HCIM)", hasFormerHcimTooltip[0]);
		assertEquals("self never looked up", 0, counts.getOrDefault("PlayerA|NORMAL", 0).intValue());
	}

	@Test
	public void xpGainUpdatesWithinOneTickWithZeroHiscoresRequests() throws Exception
	{
		PlayerComparePlugin plugin = new PlayerComparePlugin();
		Client client = mock(Client.class);
		ClientThread clientThread = mock(ClientThread.class);
		HiscoreClient hiscoreClient = mock(HiscoreClient.class);
		ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
		SkillIconManager icons = mock(SkillIconManager.class);
		when(icons.getSkillImage(any(Skill.class), anyBoolean()))
			.thenReturn(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));

		Player local = mock(Player.class);
		when(local.getName()).thenReturn("PlayerA");
		when(local.getCombatLevel()).thenReturn(95);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getLocalPlayer()).thenReturn(local);
		when(client.getVarbitValue(VarbitID.IRONMAN)).thenReturn(3);
		when(client.getVarbitValue(VarbitID.IRONMAN_HARDCORE_DEAD)).thenReturn(0);

		AtomicInteger attackLevel = new AtomicInteger(70);
		AtomicInteger attackXp = new AtomicInteger(750_000);
		AtomicInteger tick = new AtomicInteger(10);
		when(client.getTickCount()).thenAnswer(inv -> tick.get());
		when(client.getRealSkillLevel(any(Skill.class))).thenAnswer(inv ->
		{
			Skill s = inv.getArgument(0, Skill.class);
			return s == Skill.ATTACK ? attackLevel.get() : 50;
		});
		when(client.getSkillExperience(any(Skill.class))).thenAnswer(inv ->
		{
			Skill s = inv.getArgument(0, Skill.class);
			return s == Skill.ATTACK ? attackXp.get() : 105_000;
		});
		when(client.getTotalLevel()).thenAnswer(inv -> 1200 + attackLevel.get());
		when(client.getOverallExperience()).thenAnswer(inv -> 5_000_000L + attackXp.get());

		doAnswer(inv ->
		{
			inv.getArgument(0, Runnable.class).run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));

		List<Runnable> scheduled = new ArrayList<>();
		when(executor.schedule(any(Runnable.class), anyLong(), any(TimeUnit.class))).thenAnswer(inv ->
		{
			scheduled.add(inv.getArgument(0, Runnable.class));
			return null;
		});
		when(hiscoreClient.lookupAsync(anyString(), any(HiscoreEndpoint.class))).thenAnswer(inv ->
		{
			String who = inv.getArgument(0, String.class);
			HiscoreEndpoint ep = inv.getArgument(1, HiscoreEndpoint.class);
			if ("PlayerB".equals(who) && ep == HiscoreEndpoint.NORMAL)
			{
				Map<HiscoreSkill, net.runelite.client.hiscore.Skill> m = new EnumMap<>(HiscoreSkill.class);
				m.put(HiscoreSkill.OVERALL, new net.runelite.client.hiscore.Skill(100, 1500, 12_000_000L));
				m.put(HiscoreSkill.ATTACK, new net.runelite.client.hiscore.Skill(100, 71, 820_000L));
				return CompletableFuture.completedFuture(new HiscoreResult("PlayerB", m));
			}
			return CompletableFuture.completedFuture(null);
		});

		setField(plugin, "client", client);
		setField(plugin, "clientThread", clientThread);
		setField(plugin, "config", mock(PlayerCompareConfig.class));
		setField(plugin, "configManager", mock(ConfigManager.class));
		setField(plugin, "clientToolbar", mock(ClientToolbar.class));
		setField(plugin, "skillIconManager", icons);
		setField(plugin, "hiscoreClient", hiscoreClient);
		setField(plugin, "executor", executor);
		setField(plugin, "menuManager", mock(MenuManager.class));
		setField(plugin, "eventBus", mock(EventBus.class));
		setField(plugin, "partyService", mock(PartyService.class));

		plugin.startUp();
		flushSwing();

		Field panelField = PlayerComparePlugin.class.getDeclaredField("panel");
		panelField.setAccessible(true);
		PlayerComparePanel panel = (PlayerComparePanel) panelField.get(plugin);

		SwingUtilities.invokeAndWait(() -> panel.compareWith("PlayerB"));
		flushSwing();
		while (!scheduled.isEmpty())
		{
			scheduled.remove(0).run();
		}
		flushSwing();

		// Verify initial live Attack level is 70 and HCIM from varbit, zero requests for PlayerA.
		SwingUtilities.invokeAndWait(() ->
		{
			assertEquals(70, panel.comparedStats().get(0).level(HiscoreSkill.ATTACK));
			assertEquals(750_000L, panel.comparedStats().get(0).score(HiscoreSkill.ATTACK));
			assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, panel.comparedStatuses().get(0).endpoint);
		});
		verify(hiscoreClient, never()).lookupAsync(eq("PlayerA"), any());

		// Gain Attack level on the SAME tick (10): buffered until next GameTick (throttled to <=1/tick).
		attackLevel.set(71);
		attackXp.set(850_000);
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 850_000, 71, 71));
		// Another StatChanged on the same tick is also coalesced.
		attackLevel.set(72);
		attackXp.set(900_000);
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 900_000, 72, 72));
		flushSwing();
		// Still 70 before tick advances (throttled within tick 10)
		SwingUtilities.invokeAndWait(() ->
			assertEquals(70, panel.comparedStats().get(0).level(HiscoreSkill.ATTACK)));

		// Next tick flushes once -> panel reflects level 72, XP 900,000 immediately with zero requests!
		tick.set(11);
		plugin.onGameTick(new GameTick());
		flushSwing();
		assertTrue("no scheduled hiscores tasks on XP gain", scheduled.isEmpty());
		verify(hiscoreClient, never()).lookupAsync(eq("PlayerA"), any());

		SwingUtilities.invokeAndWait(() ->
		{
			assertEquals(72, panel.comparedStats().get(0).level(HiscoreSkill.ATTACK));
			assertEquals(900_000L, panel.comparedStats().get(0).score(HiscoreSkill.ATTACK));
		});

		// On a new tick (12), StatChanged updates immediately without waiting for another tick.
		tick.set(12);
		attackLevel.set(73);
		attackXp.set(999_000);
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 999_000, 73, 73));
		flushSwing();
		SwingUtilities.invokeAndWait(() ->
		{
			assertEquals(73, panel.comparedStats().get(0).level(HiscoreSkill.ATTACK));
			assertEquals(999_000L, panel.comparedStats().get(0).score(HiscoreSkill.ATTACK));
		});
		verify(hiscoreClient, never()).lookupAsync(eq("PlayerA"), any());

		plugin.shutDown();
	}

	private static void setField(Object target, String name, Object value) throws Exception
	{
		Field f = target.getClass().getDeclaredField(name);
		f.setAccessible(true);
		f.set(target, value);
	}
}
