package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.menus.MenuManager;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.ui.ClientToolbar;
import org.junit.Before;
import org.junit.Test;

/** The Group tab works over the RuneLite Party alone, and only exists while there is a group. */
public class PartyGroupPluginTest
{
	private PlayerComparePlugin plugin;
	private PartyService party;

	@Before
	public void setUp() throws Exception
	{
		plugin = new PlayerComparePlugin();
		SkillIconManager icons = mock(SkillIconManager.class);
		when(icons.getSkillImage(any(Skill.class), anyBoolean()))
			.thenReturn(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));
		party = mock(PartyService.class);
		set("client", mock(Client.class));
		set("clientThread", mock(ClientThread.class));
		set("config", mock(PlayerCompareConfig.class));
		set("configManager", mock(ConfigManager.class));
		set("clientToolbar", mock(ClientToolbar.class));
		set("skillIconManager", icons);
		set("hiscoreClient", mock(HiscoreClient.class));
		set("executor", mock(ScheduledExecutorService.class));
		set("menuManager", mock(MenuManager.class));
		set("eventBus", mock(EventBus.class));
		set("partyService", party);
	}

	private void set(String field, Object value) throws Exception
	{
		Field f = PlayerComparePlugin.class.getDeclaredField(field);
		f.setAccessible(true);
		f.set(plugin, value);
	}

	private static PartyMember member(String name)
	{
		PartyMember m = mock(PartyMember.class);
		when(m.getDisplayName()).thenReturn(name);
		return m;
	}

	private void joinParty(String self, String... names)
	{
		java.util.List<PartyMember> members = new java.util.ArrayList<>();
		for (String n : names)
		{
			members.add(member(n));
		}
		PartyMember local = member(self);
		when(party.isInParty()).thenReturn(true);
		when(party.getMembers()).thenReturn(members);
		when(party.getLocalMember()).thenReturn(local);
	}

	private static void swingIdle() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
		});
	}

	@Test
	public void theGroupListsPartyMembersWithNoOtherPluginInstalled() throws Exception
	{
		joinParty("Alice", "Alice", "Bob", "Cara");
		plugin.startUp();
		assertTrue(plugin.groupAvailable());
		assertEquals(Arrays.asList("Alice", "Bob", "Cara"), plugin.currentGroup().names());
		assertEquals("Alice", plugin.currentGroup().self);
	}

	@Test
	public void theTabIsHiddenWithNoParty() throws Exception
	{
		when(party.isInParty()).thenReturn(false);
		plugin.startUp();
		swingIdle();
		assertFalse(plugin.groupAvailable());
		assertTrue(plugin.currentGroup().members.isEmpty());
		assertFalse(plugin.panelHasGroupTab());
	}

	@Test
	public void theTabAppearsInAPartyAndGoesWhenYouLeave() throws Exception
	{
		plugin.startUp();
		joinParty("Alice", "Alice", "Bob");
		plugin.refreshGroup();
		swingIdle();
		assertTrue(plugin.panelHasGroupTab());

		when(party.isInParty()).thenReturn(false);
		plugin.refreshGroup();
		swingIdle();
		assertFalse(plugin.panelHasGroupTab());
	}

	@Test
	public void richerStatsFromAnotherPluginsMessageAreMergedIn() throws Exception
	{
		joinParty("Alice", "Alice", "Bob");
		plugin.startUp();
		Map<String, Object> bob = new HashMap<>();
		bob.put("name", "Bob");
		bob.put("questPoints", 112);
		Map<String, Object> data = new HashMap<>();
		data.put("v", 1);
		data.put("source", "some-other-plugin");
		data.put("self", "Alice");
		data.put("members", Collections.singletonList(bob));
		plugin.onPluginMessage(new PluginMessage("player-compare", "snapshot", data));
		assertEquals(112, plugin.currentGroup().members.get(1).questPoints);
		assertEquals(Arrays.asList("Alice", "Bob"), plugin.currentGroup().names());
	}

	@Test
	public void sentDataAloneShowsTheTabWithNoParty() throws Exception
	{
		when(party.isInParty()).thenReturn(false);
		plugin.startUp();
		Map<String, Object> bob = new HashMap<>();
		bob.put("name", "Bob");
		Map<String, Object> data = new HashMap<>();
		data.put("v", 1);
		data.put("source", "some-other-plugin");
		data.put("members", Collections.singletonList(bob));
		plugin.onPluginMessage(new PluginMessage("player-compare", "snapshot", data));
		swingIdle();
		assertTrue(plugin.groupAvailable());
		assertTrue(plugin.panelHasGroupTab());

		data.put("members", Collections.emptyList());
		plugin.onPluginMessage(new PluginMessage("player-compare", "bye", data));
		swingIdle();
		assertFalse(plugin.panelHasGroupTab());
	}
}
