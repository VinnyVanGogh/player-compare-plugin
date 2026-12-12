package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Skill;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.InterfaceID;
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
	private Client client;
	private ClientToolbar toolbar;
	private SkillIconManager icons;
	private PlayerCompareConfig config;
	private MenuManager menus;
	private HiscoreClient hiscoreClient;
	private ScheduledExecutorService executor;

	@Before
	public void setUp() throws Exception
	{
		plugin = new PlayerComparePlugin();
		toolbar = mock(ClientToolbar.class);
		icons = mock(SkillIconManager.class);
		client = mock(Client.class);
		config = mock(PlayerCompareConfig.class);
		menus = mock(MenuManager.class);
		hiscoreClient = mock(HiscoreClient.class);
		executor = mock(ScheduledExecutorService.class);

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
		set("hiscoreClient", hiscoreClient);
		set("executor", executor);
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
	public void navButtonUsesFixedPriority() throws Exception
	{
		plugin.startUp();
		ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(toolbar).addNavigation(button.capture());
		assertEquals(7, button.getValue().getPriority());

		// A stale player-compare.sidebarPosition change must not touch the button.
		net.runelite.client.events.ConfigChanged ev = new net.runelite.client.events.ConfigChanged();
		ev.setGroup("player-compare");
		ev.setKey("sidebarPosition");
		ev.setNewValue("-3");
		plugin.onConfigChanged(ev);
		verify(toolbar, never()).removeNavigation(any());
		verify(toolbar, org.mockito.Mockito.times(1)).addNavigation(any());
	}

	@Test
	public void sidebarPositionKeyNeverComesBack() throws Exception
	{
		for (String file : new String[] {"PlayerCompareConfig.java", "PlayerComparePlugin.java"})
		{
			java.nio.file.Path p = java.nio.file.Paths.get(
				"src/main/java/com/vinnyvangogh/playercompare", file);
			String src = new String(java.nio.file.Files.readAllBytes(p),
				java.nio.charset.StandardCharsets.UTF_8);
			assertFalse(file + " must not declare keyName sidebarPosition",
				src.contains("sidebarPosition") || src.contains("SIDEBAR_POSITION"));
		}
	}

	@Test
	public void otherKeyChangesDoNotRebuildTheButton() throws Exception
	{
		plugin.startUp();
		net.runelite.client.events.ConfigChanged ev = new net.runelite.client.events.ConfigChanged();
		ev.setGroup("player-compare");
		ev.setKey("pageSize");
		plugin.onConfigChanged(ev);
		verify(toolbar, never()).removeNavigation(any());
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

	@Test
	public void lookupsUseAsyncHiscoreClientWithoutBlockingExecutor() throws Exception
	{
		java.util.List<Runnable> scheduled = new java.util.ArrayList<>();
		when(executor.schedule(any(Runnable.class), anyLong(), any(TimeUnit.class))).thenAnswer(inv ->
		{
			scheduled.add(inv.getArgument(0));
			return null;
		});

		CompletableFuture<HiscoreResult> pending = new CompletableFuture<>();
		when(hiscoreClient.lookupAsync("Zezima", HiscoreEndpoint.NORMAL)).thenReturn(pending);

		plugin.startUp();
		Field lookupsField = PlayerComparePlugin.class.getDeclaredField("lookups");
		lookupsField.setAccessible(true);
		LookupService lookups = (LookupService) lookupsField.get(plugin);

		CompletableFuture<PlayerStats> statsFuture = lookups.lookup("Zezima", HiscoreEndpoint.NORMAL, false);
		assertEquals(1, scheduled.size());

		// Running the executor task returns immediately without blocking on pending.
		scheduled.remove(0).run();
		assertFalse(statsFuture.isDone());
		verify(hiscoreClient).lookupAsync("Zezima", HiscoreEndpoint.NORMAL);
		verify(hiscoreClient, never()).lookup(anyString(), any(HiscoreEndpoint.class));

		Map<HiscoreSkill, net.runelite.client.hiscore.Skill> skills = new EnumMap<>(HiscoreSkill.class);
		skills.put(HiscoreSkill.ATTACK, new net.runelite.client.hiscore.Skill(1, 99, 13_034_431L));
		pending.complete(new HiscoreResult("Zezima", skills));

		assertTrue(statsFuture.isDone());
		assertEquals(99, statsFuture.get().level(HiscoreSkill.ATTACK));
		assertEquals(13_034_431L, statsFuture.get().score(HiscoreSkill.ATTACK));
	}

	@Test
	public void asyncLookupReportsMissingAndFailedResultsAsIOException() throws Exception
	{
		java.util.List<Runnable> scheduled = new java.util.ArrayList<>();
		when(executor.schedule(any(Runnable.class), anyLong(), any(TimeUnit.class))).thenAnswer(inv ->
		{
			scheduled.add(inv.getArgument(0));
			return null;
		});

		when(hiscoreClient.lookupAsync("Ghost", HiscoreEndpoint.NORMAL))
			.thenReturn(CompletableFuture.completedFuture(null));
		CompletableFuture<HiscoreResult> boom = new CompletableFuture<>();
		boom.completeExceptionally(new IOException("hiscores unavailable"));
		when(hiscoreClient.lookupAsync("Broken", HiscoreEndpoint.NORMAL)).thenReturn(boom);

		plugin.startUp();
		Field lookupsField = PlayerComparePlugin.class.getDeclaredField("lookups");
		lookupsField.setAccessible(true);
		LookupService lookups = (LookupService) lookupsField.get(plugin);

		CompletableFuture<PlayerStats> ghost = lookups.lookup("Ghost", HiscoreEndpoint.NORMAL, false);
		CompletableFuture<PlayerStats> broken = lookups.lookup("Broken", HiscoreEndpoint.NORMAL, false);
		while (!scheduled.isEmpty())
		{
			scheduled.remove(0).run();
		}

		try
		{
			ghost.get();
			throw new AssertionError("expected missing player to fail");
		}
		catch (ExecutionException e)
		{
			assertTrue(e.getCause() instanceof IOException);
			assertTrue(e.getCause().getMessage().contains("Ghost"));
		}

		try
		{
			broken.get();
			throw new AssertionError("expected failed lookup to fail");
		}
		catch (ExecutionException e)
		{
			assertTrue(e.getCause() instanceof IOException);
			assertEquals("hiscores unavailable", e.getCause().getMessage());
		}
	}

	@Test
	@SuppressWarnings("deprecation")
	public void menuEntryAddedUsesClientGetMenu()
	{
		Menu menu = mock(Menu.class);
		MenuEntry entry = mock(MenuEntry.class);
		when(client.getMenu()).thenReturn(menu);
		when(menu.createMenuEntry(-2)).thenReturn(entry);
		when(entry.setOption(anyString())).thenReturn(entry);
		when(entry.setTarget(anyString())).thenReturn(entry);
		when(entry.setType(any(MenuAction.class))).thenReturn(entry);
		when(config.compareInChat()).thenReturn(true);

		MenuEntryAdded event = mock(MenuEntryAdded.class);
		when(event.getOption()).thenReturn("Message");
		when(event.getActionParam1()).thenReturn(InterfaceID.CHATBOX << 16);
		when(event.getTarget()).thenReturn("<col=ffffff>Zezima");

		plugin.onMenuEntryAdded(event);

		verify(client).getMenu();
		verify(menu).createMenuEntry(-2);
		verify(entry).setOption("Compare");
		verify(entry).setType(MenuAction.RUNELITE);
		verify(client, never()).createMenuEntry(anyInt());
	}
}
