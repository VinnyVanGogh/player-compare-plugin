package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.concurrent.ScheduledExecutorService;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.menus.MenuManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/** Guards the startUp crash: the plugin must switch on and off cleanly. */
public class PluginLifecycleTest
{
	private PlayerComparePlugin plugin;
	private ClientToolbar toolbar;
	private SkillIconManager icons;
	private PlayerCompareConfig config;
	private MenuManager menus;

	@Before
	public void setUp() throws Exception
	{
		plugin = new PlayerComparePlugin();
		toolbar = mock(ClientToolbar.class);
		icons = mock(SkillIconManager.class);
		Client client = mock(Client.class);
		config = mock(PlayerCompareConfig.class);
		menus = mock(MenuManager.class);

		// Like the real client: no icon exists for OVERALL, and asking for it
		// is what crashed startUp.
		when(icons.getSkillImage(any(Skill.class), anyBoolean()))
			.thenReturn(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));
		when(icons.getSkillImage(eq(Skill.OVERALL), anyBoolean()))
			.thenThrow(new NullPointerException("no overall icon"));

		set("client", client);
		set("clientThread", mock(ClientThread.class));
		set("config", config);
		set("configManager", mock(ConfigManager.class));
		set("clientToolbar", toolbar);
		set("skillIconManager", icons);
		set("hiscoreClient", mock(HiscoreClient.class));
		set("executor", mock(ScheduledExecutorService.class));
		set("menuManager", menus);
		bus = mock(EventBus.class);
		gimConfig = mock(ConfigManager.class);
		set("eventBus", bus);
		set("configManager", gimConfig);
	}

	private EventBus bus;
	private ConfigManager gimConfig;

	private java.util.List<PluginMessage> posted()
	{
		ArgumentCaptor<Object> sent = ArgumentCaptor.forClass(Object.class);
		verify(bus, org.mockito.Mockito.atLeast(0)).post(sent.capture());
		java.util.List<PluginMessage> out = new java.util.ArrayList<>();
		sent.getAllValues().forEach(o -> out.add((PluginMessage) o));
		return out;
	}

	private static PluginMessage fromGim(String name)
	{
		java.util.Map<String, Object> data = new java.util.HashMap<>();
		data.put("v", 1);
		data.put("source", "gim-utilities");
		return new PluginMessage("player-compare", name, data);
	}

	@Test
	public void startUpSaysReadyAndShutDownSaysByeToGim() throws Exception
	{
		plugin.startUp();
		java.util.List<PluginMessage> sent = posted();
		assertEquals(1, sent.size());
		assertEquals("player-compare", sent.get(0).getNamespace());
		assertEquals("ready", sent.get(0).getName());
		assertEquals("player-compare", sent.get(0).getData().get("source"));

		plugin.shutDown();
		sent = posted();
		assertEquals("bye", sent.get(sent.size() - 1).getName());
	}

	@Test
	public void gimsHelloIsAnsweredWithReadyAndOurOwnMessagesAreNot() throws Exception
	{
		plugin.startUp();
		plugin.onPluginMessage(fromGim("hello"));
		assertEquals(2, posted().size());
		assertEquals("ready", posted().get(1).getName());

		java.util.Map<String, Object> ours = new java.util.HashMap<>(fromGim("hello").getData());
		ours.put("source", "player-compare");
		plugin.onPluginMessage(new PluginMessage("player-compare", "hello", ours));
		assertEquals("an echo of our own message is ignored", 2, posted().size());
	}

	@Test
	public void gimsSettingsAreCopiedOnceReadOnlyWhenOursAreUnset() throws Exception
	{
		when(gimConfig.getConfiguration("gimutilities", "compareStats")).thenReturn("defence");
		when(gimConfig.getConfiguration("player-compare", "compareCategories")).thenReturn("weapon");
		when(gimConfig.getConfiguration("gimutilities", "compareCategories")).thenReturn("shield");
		plugin.startUp();
		verify(gimConfig).setConfiguration("player-compare", "compareStats", "defence");
		verify(gimConfig, never()).setConfiguration(eq("player-compare"), eq("compareCategories"), any(String.class));
		verify(gimConfig, never()).setConfiguration(eq("gimutilities"), any(String.class), any(String.class));
		verify(gimConfig, never()).unsetConfiguration(eq("gimutilities"), any(String.class));
	}

	@Test
	public void worldPlayerOptionFollowsTheSetting() throws Exception
	{
		when(config.comparePlayers()).thenReturn(true);
		plugin.startUp();
		verify(menus).addPlayerMenuItem("Compare");

		plugin.shutDown();
		verify(menus, org.mockito.Mockito.atLeastOnce()).removePlayerMenuItem("Compare");
	}

	@Test
	public void worldPlayerOptionIsNotAddedWhenSwitchedOff() throws Exception
	{
		when(config.comparePlayers()).thenReturn(false);
		plugin.startUp();
		verify(menus, never()).addPlayerMenuItem(any());
	}

	private void set(String field, Object value) throws Exception
	{
		Field f = PlayerComparePlugin.class.getDeclaredField(field);
		f.setAccessible(true);
		f.set(plugin, value);
	}

	@Test
	public void startUpAddsNavigationWithAnIcon() throws Exception
	{
		plugin.startUp();

		ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(toolbar).addNavigation(button.capture());
		assertNotNull(button.getValue().getIcon());
		verify(icons, never()).getSkillImage(eq(Skill.OVERALL), anyBoolean());
	}

	@Test
	public void shutDownRemovesTheButton() throws Exception
	{
		plugin.startUp();
		ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(toolbar).addNavigation(button.capture());

		plugin.shutDown();

		verify(toolbar).removeNavigation(button.getValue());
	}

	@Test
	public void shutDownAfterAFailedStartUpDoesNotThrow() throws Exception
	{
		plugin.shutDown();

		verify(toolbar, never()).removeNavigation(any());
	}

	@Test
	public void navIconResourceLoads()
	{
		assertNotNull(ImageUtil.loadImageResource(NavIcon.class, "icon.png"));
	}

	@Test
	public void navIconIsSidebarSized()
	{
		BufferedImage img = NavIcon.create();
		assertNotNull(img);
		assertEquals(16, img.getWidth());
		assertEquals(16, img.getHeight());
	}
}
