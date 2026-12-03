package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.ImageUtil;
import org.junit.Test;

/**
 * The Plugin Hub listing assets: {@code icon.png} and the README screenshots in
 * {@code docs/images/}.
 *
 * <p>The screenshots are the real panel, rendered headless against made-up
 * players (GIM1, GIM2, ...). No real account name is ever used, and nothing
 * here touches the network: the lookups are answered from a fixed table.
 *
 * <p>Each file is written only when it is missing (the scaffold's 1x1
 * placeholder counts as missing for the icon). To refresh one after a UI
 * change, delete it and run the tests. Whatever is on disk is then checked, so
 * a bad asset fails the build rather than the Hub review.
 */
public class HubAssetsTest
{
	private static final Path ICON = Paths.get("icon.png");
	private static final Path COMPARE = Paths.get("docs", "images", "compare.png");
	private static final Path LEADERBOARD = Paths.get("docs", "images", "leaderboard.png");
	private static final int SHOT_SCALE = 2;
	private static final int ICON_SIZE = 48;
	private static final int SHOT_SLACK_PX = 20;

	@Test
	public void iconAndScreenshotsExistAndAreSane() throws Exception
	{
		if (needsIcon())
		{
			ImageIO.write(drawIcon(), "png", ICON.toFile());
		}
		if (!Files.exists(COMPARE) || !Files.exists(LEADERBOARD))
		{
			Files.createDirectories(COMPARE.getParent());
			BufferedImage[] shots = renderShots();
			ImageIO.write(shots[0], "png", COMPARE.toFile());
			ImageIO.write(shots[1], "png", LEADERBOARD.toFile());
		}

		BufferedImage icon = ImageIO.read(ICON.toFile());
		assertNotNull("icon.png is not a readable image", icon);
		// The Hub shows icons at up to 48x72; a 1x1 scaffold placeholder is not an icon.
		assertTrue("icon too small: " + icon.getWidth(), icon.getWidth() >= 32 && icon.getWidth() <= 48);
		assertTrue("icon too tall: " + icon.getHeight(), icon.getHeight() >= 32 && icon.getHeight() <= 72);

		for (Path shot : Arrays.asList(COMPARE, LEADERBOARD))
		{
			BufferedImage img = ImageIO.read(shot.toFile());
			assertNotNull(shot + " is not a readable image", img);
			// Headless renders are exactly the panel width; a screenshot of the live client also
			// carries the sidebar scrollbar, so allow up to SHOT_SLACK_PX of extra 1x width.
			int min = PluginPanel.PANEL_WIDTH * SHOT_SCALE;
			int max = (PluginPanel.PANEL_WIDTH + SHOT_SLACK_PX) * SHOT_SCALE;
			assertTrue(shot + " width " + img.getWidth() + " not in [" + min + ", " + max + "]",
				img.getWidth() >= min && img.getWidth() <= max);
			assertTrue(shot + " is blank", img.getHeight() > 100 * SHOT_SCALE);
		}
	}

	private static boolean needsIcon() throws IOException
	{
		if (!Files.exists(ICON))
		{
			return true;
		}
		try
		{
			BufferedImage current = ImageIO.read(ICON.toFile());
			return current == null || current.getWidth() < 16;
		}
		catch (IOException unreadable)
		{
			// The scaffold's placeholder is not even a decodable PNG.
			return true;
		}
	}

	// ------------------------------------------------------------------- icon

	/** The sidebar button's two bars and baseline (see NavIcon), on a dark rounded tile. */
	private static BufferedImage drawIcon()
	{
		BufferedImage img = new BufferedImage(ICON_SIZE, ICON_SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(0x2B2B2B));
			g.fillRoundRect(0, 0, ICON_SIZE, ICON_SIZE, 10, 10);
			g.setColor(new Color(0x4A4A4A));
			g.drawRoundRect(0, 0, ICON_SIZE - 1, ICON_SIZE - 1, 10, 10);
			g.setColor(new Color(240, 190, 40));
			g.fillRoundRect(9, 19, 11, 20, 3, 3);
			g.setColor(new Color(70, 160, 230));
			g.fillRoundRect(28, 8, 11, 31, 3, 3);
			g.setColor(new Color(200, 200, 200));
			g.fillRect(6, 40, 36, 3);
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	// ------------------------------------------------------------ screenshots

	private BufferedImage[] renderShots() throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		BufferedImage[] out = new BufferedImage[2];
		PlayerComparePanel[] holder = new PlayerComparePanel[1];

		SwingUtilities.invokeAndWait(() ->
		{
			installRuneLiteLook();
			LookupService lookups = new LookupService(HubAssetsTest::fetch, (task, delayMs) -> task.run(),
				System::currentTimeMillis, 600_000, 0, 50);
			PlayerCompareConfig config = new PlayerCompareConfig()
			{
			};
			PlayerComparePanel panel = new PlayerComparePanel(lookups, config, mock(ConfigManager.class),
				skillIcons(), () -> { });
			holder[0] = panel;
			panel.setRoster(Roster.of("GIM1", Arrays.asList("GIM2", "GIM3", "GIM4"), Arrays.asList("GIM5", "GIM6")));
			panel.setSelfLevels(new LinkedHashMap<>());

			List<JComboBox<?>> sides = comboBoxes(panel);
			sides.get(0).setSelectedItem("You");
			sides.get(1).setSelectedItem("GIM2");
		});
		flush();

		SwingUtilities.invokeAndWait(() -> out[0] = render(holder[0]));

		SwingUtilities.invokeAndWait(() ->
		{
			button(holder[0], "Next").doClick();
			((JTabbedPane) find(holder[0], JTabbedPane.class).get(0)).setSelectedIndex(1);
		});
		flush();
		SwingUtilities.invokeAndWait(() -> out[1] = render(holder[0]));
		return out;
	}

	/** Lets queued invokeLater work (lookup results arriving) run before the next step. */
	private static void flush() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> { });
		SwingUtilities.invokeAndWait(() -> { });
	}

	private static void installRuneLiteLook()
	{
		try
		{
			UIManager.setLookAndFeel("net.runelite.client.ui.laf.RuneLiteLAF");
		}
		catch (Exception | LinkageError e)
		{
			// Falls back to the stock look; the screenshots just look plainer.
			System.err.println("RuneLite look and feel unavailable: " + e);
			try
			{
				UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
			}
			catch (Exception ignored)
			{
				throw new AssertionError(ignored);
			}
			darken();
		}
	}

	/** The client's own look needs a display; this gets the stock look close to RuneLite's dark theme. */
	private static void darken()
	{
		Color dark = ColorScheme.DARK_GRAY_COLOR;
		Color mid = ColorScheme.DARKER_GRAY_COLOR;
		for (String key : new String[] {"control", "Panel.background", "TabbedPane.background", "TabbedPane.selected",
			"TabbedPane.contentAreaColor", "Button.background", "ToggleButton.background", "ComboBox.background",
			"List.background", "ScrollPane.background", "TextField.background", "ToggleButton.select", "TabbedPane.light",
			"TabbedPane.highlight", "TabbedPane.darkShadow", "TabbedPane.focus", "TabbedPane.shadow"})
		{
			UIManager.put(key, key.equals("control") || key.startsWith("Panel") ? dark : mid);
		}
		for (String key : new String[] {"text", "Label.foreground", "Button.foreground", "ToggleButton.foreground",
			"ComboBox.foreground", "List.foreground", "TabbedPane.foreground", "TextField.foreground"})
		{
			UIManager.put(key, Color.WHITE);
		}
	}

	private static Map<Skill, BufferedImage> skillIcons()
	{
		Map<Skill, BufferedImage> icons = new EnumMap<>(Skill.class);
		for (Skill s : Skill.values())
		{
			if (s == Skill.OVERALL)
			{
				continue;
			}
			try
			{
				icons.put(s, ImageUtil.loadImageResource(SkillIconManager.class,
					"/skill_icons_small/" + s.getName().toLowerCase() + ".png"));
			}
			catch (RuntimeException missing)
			{
				// that skill just has no icon in the image
			}
		}
		return icons;
	}

	private static BufferedImage render(PlayerComparePanel panel)
	{
		Container c = panel;
		c.setSize(PluginPanel.PANEL_WIDTH, 10);
		layoutAll(c);
		int height = c.getPreferredSize().height;
		c.setSize(PluginPanel.PANEL_WIDTH, height);
		layoutAll(c);

		BufferedImage img = new BufferedImage(PluginPanel.PANEL_WIDTH * SHOT_SCALE, height * SHOT_SCALE,
			BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.scale(SHOT_SCALE, SHOT_SCALE);
			g.setColor(ColorScheme.DARK_GRAY_COLOR);
			g.fillRect(0, 0, PluginPanel.PANEL_WIDTH, height);
			c.printAll(g);
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	/**
	 * Lays out a panel that has no window. Nothing is ever shown, so nothing
	 * validates it; every layout manager's cached sizes are dropped first,
	 * otherwise a label whose text changed keeps the width of its old text.
	 */
	private static void layoutAll(Container root)
	{
		invalidateAll(root);
		doLayoutAll(root);
	}

	/** validate() does nothing without a native peer, so run each layout by hand. */
	private static void doLayoutAll(Container box)
	{
		box.doLayout();
		for (Component child : box.getComponents())
		{
			if (child instanceof Container)
			{
				doLayoutAll((Container) child);
			}
		}
	}

	private static void invalidateAll(Component c)
	{
		c.invalidate();
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				invalidateAll(child);
			}
		}
	}

	private static List<JComboBox<?>> comboBoxes(Container root)
	{
		List<JComboBox<?>> all = new ArrayList<>();
		for (Component c : find(root, JComboBox.class))
		{
			all.add((JComboBox<?>) c);
		}
		return all;
	}

	private static JButton button(Container root, String text)
	{
		for (Component c : find(root, JButton.class))
		{
			if (text.equals(((JButton) c).getText()))
			{
				return (JButton) c;
			}
		}
		throw new AssertionError("no button " + text);
	}

	private static List<Component> find(Container root, Class<? extends Component> type)
	{
		List<Component> found = new ArrayList<>();
		for (Component c : root.getComponents())
		{
			if (type.isInstance(c))
			{
				found.add(c);
			}
			if (c instanceof Container)
			{
				found.addAll(find((Container) c, type));
			}
		}
		return found;
	}

	// ------------------------------------------------------- made-up hiscores

	/** Answers any GIM name with stable, plausible numbers. Never a real player. */
	private static PlayerStats fetch(String name, HiscoreEndpoint endpoint) throws IOException
	{
		if (!name.matches("GIM[0-9]+"))
		{
			throw new IOException("only the made-up GIM players exist here");
		}
		int seed = Integer.parseInt(name.substring(3));
		Map<HiscoreSkill, PlayerStats.Stat> stats = new EnumMap<>(HiscoreSkill.class);
		long totalLevel = 0;
		long totalXp = 0;
		for (HiscoreSkill s : HiscoreSkill.values())
		{
			if (s.getType() == HiscoreSkillType.SKILL)
			{
				int level = Math.max(1, Math.min(99, 55 + (s.ordinal() * 7 + seed * 13) % 45));
				long xp = Experience.getXpForLevel(level) + (s.ordinal() * 3_001L * seed) % 9_000;
				stats.put(s, new PlayerStats.Stat(10_000L * seed + s.ordinal(), level, xp));
				totalLevel += level;
				totalXp += xp;
			}
			else if (s.getType() == HiscoreSkillType.BOSS)
			{
				long kills = (s.ordinal() * 11L + seed * 29L) % 400;
				stats.put(s, kills < 25 ? new PlayerStats.Stat(-1, -1, -1)
					: new PlayerStats.Stat(5_000L * seed, kills, -1));
			}
		}
		stats.put(HiscoreSkill.OVERALL, new PlayerStats.Stat(1_000L * seed, totalLevel, totalXp));
		return new PlayerStats(name, stats, 0);
	}
}
