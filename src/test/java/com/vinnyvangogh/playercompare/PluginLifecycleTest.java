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
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.menus.MenuManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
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
	public void navIconIsDrawn()
	{
		BufferedImage img = NavIcon.create();
		assertNotNull(img);
		assertEquals(NavIcon.SIZE, img.getWidth());
	}
}
