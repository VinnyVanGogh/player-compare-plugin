package com.vinnyvangogh.playercompare;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

/**
 * The side panel: a Compare tab (up to three players) and a Leaderboard tab
 * (your friends and clan chat). All Swing work happens on the event thread;
 * lookups go through {@link LookupService}. Redrawing only reads data already
 * held, so it never causes a request. Sized for the 225px panel: small fonts,
 * icons instead of words, nothing wider than the panel.
 */
class PlayerComparePanel extends PluginPanel
{
	private static final String YOU = "You";
	private static final Color YOU_ROW = new Color(0x3A3F27);
	private static final int TINT_ALPHA = 90;
	private static final float TEXT = 11f;
	private static final float TINY = 10f;
	static final String EMPTY_BOARD = "Press Load to rank your friends";
	private static final int SLOTS = 3;
	private static final int ICON_COL = 22;
	private static final int NAME_COL = 84;
	private static final int PANEL_WIDTH = 217;

	private enum Diff
	{
		ALL("All"), BEHIND("Behind"), AHEAD("Ahead");

		final String label;

		Diff(String label)
		{
			this.label = label;
		}
	}

	private final LookupService lookups;
	private final PlayerCompareConfig config;
	private final ConfigManager configManager;
	private final Map<Skill, BufferedImage> icons;
	private final Runnable rosterRefresh;
	private final BufferedImage overallIcon = Icons.load("overall", "Σ", new Color(0xC8B27A));
	private final BufferedImage combatIcon = Icons.load("combat", "CB", new Color(0xB03A3A));
	private final BufferedImage clueIcon = Icons.clue();

	/** The manual override; null means detect each player's account type. */
	private HiscoreEndpoint endpoint;
	private final Map<String, HiscoreEndpoint> known = new java.util.concurrent.ConcurrentHashMap<>();
	private Roster roster = Roster.EMPTY;
	private Map<String, Integer> selfLevels = new LinkedHashMap<>();
	private boolean suppress;

	// Compare tab
	private final List<JComboBox<String>> sides = new ArrayList<>();
	private JPanel thirdLine;
	private JButton addThird;
	private final JLabel compareStatus = small(new JLabel(" "), TINY);
	private final JPanel compareRows = new JPanel(new GridBagLayout());
	private Metric.Category compareCategory = Metric.Category.SKILLS;
	private Diff diff = Diff.ALL;
	private final Map<Diff, JToggleButton> diffButtons = new LinkedHashMap<>();
	private List<PlayerStats> compared = new ArrayList<>();
	private List<HiscoreEndpoint> comparedEndpoints = new ArrayList<>();

	// Leaderboard tab
	private final JComboBox<SourceMode> sourceBox = small(new JComboBox<>(SourceMode.values()), TEXT);
	private final javax.swing.DefaultListModel<String> rosterModel = new javax.swing.DefaultListModel<>();
	private final JList<String> rosterList = new JList<>(rosterModel);
	private final JScrollPane rosterScroll = new JScrollPane(rosterList);
	private final JComboBox<Metric.Category> categoryBox = small(new JComboBox<>(Metric.Category.values()), TEXT);
	private final JComboBox<Metric> metricBox = small(new JComboBox<>(), TEXT);
	private final JPanel skillGrid = new JPanel(new GridLayout(0, 3, 2, 2));
	private final Map<Metric, JToggleButton> tiles = new LinkedHashMap<>();
	private final ButtonGroup tileGroup = new ButtonGroup();
	private final JPanel boardRows = new JPanel();
	private final JLabel boardStatus = small(new JLabel(" "), TINY);
	private final Map<String, PlayerStats> loaded = new LinkedHashMap<>();
	private Metric metric = Metric.in(Metric.Category.SKILLS).get(0);

	// Group tab
	private final JTabbedPane tabs = new JTabbedPane();
	private JComponent compareTab;
	private JComponent groupTab;
	private Runnable groupShown;
	private volatile boolean active;
	private volatile boolean groupSelected;
	private boolean groupAnnounced;

	PlayerComparePanel(LookupService lookups, PlayerCompareConfig config, ConfigManager configManager,
		Map<Skill, BufferedImage> icons, Runnable rosterRefresh)
	{
		this.lookups = lookups;
		this.config = config;
		this.configManager = configManager;
		this.icons = icons;
		this.rosterRefresh = rosterRefresh;

		setLayout(new BorderLayout(0, 3));
		setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));

		add(accountRow(), BorderLayout.NORTH);

		tabs.setFont(tabs.getFont().deriveFont(TEXT));
		compareTab = compareTab();
		tabs.addTab("Compare", compareTab);
		tabs.addTab("Leaderboard", leaderboardTab());
		tabs.addChangeListener(e -> groupTabChanged());
		add(tabs, BorderLayout.CENTER);

		setRoster(Roster.EMPTY);
	}

	// ----------------------------------------------------------- group tab

	/**
	 * Registers the Group tab, hidden until {@link #setGroupAvailable} says there is a group. {@code onShown} runs on
	 * the Swing thread each time the tab comes into view, so the plugin can refresh the figures.
	 */
	void addGroupTab(JComponent content, Runnable onShown)
	{
		groupTab = content;
		groupShown = onShown;
	}

	/** Shows the Group tab while there is a group (a party, or members another plugin sent), hides it otherwise. */
	void setGroupAvailable(boolean available)
	{
		if (groupTab == null)
		{
			return;
		}
		boolean present = tabs.indexOfComponent(groupTab) >= 0;
		if (available && !present)
		{
			tabs.addTab("Group", groupTab);
		}
		else if (!available && present)
		{
			tabs.remove(groupTab);
			groupTabChanged();
		}
	}

	/** Whether the Group tab is among the tabs, for tests. */
	boolean hasGroupTab()
	{
		return groupTab != null && tabs.indexOfComponent(groupTab) >= 0;
	}

	/** Brings the Compare tab to the front. */
	void showCompareTab()
	{
		if (compareTab != null)
		{
			tabs.setSelectedComponent(compareTab);
		}
	}

	/** Whether the Compare tab is currently selected, for tests. */
	boolean compareSelected()
	{
		return compareTab != null && tabs.getSelectedComponent() == compareTab;
	}

	/** Text currently in a compare slot, for tests. */
	String sideText(int index)
	{
		return index >= 0 && index < sides.size() ? selected(sides.get(index)) : null;
	}

	/** Brings the Group tab to the front when another plugin asks to open it. */
	void showGroupTab()
	{
		if (groupTab != null)
		{
			setGroupAvailable(true);
			tabs.setSelectedComponent(groupTab);
		}
	}

	/** Whether the Group tab is what the player sees: this panel open and that tab selected. Any thread. */
	boolean groupVisible()
	{
		return active && groupSelected;
	}

	@Override
	public void onActivate()
	{
		active = true;
		groupTabChanged();
	}

	@Override
	public void onDeactivate()
	{
		active = false;
		groupAnnounced = false;
	}

	private void groupTabChanged()
	{
		boolean before = groupAnnounced;
		groupSelected = hasGroupTab() && tabs.getSelectedComponent() == groupTab;
		groupAnnounced = groupSelected && active;
		if (groupAnnounced && !before && groupShown != null)
		{
			groupShown.run();
		}
	}

	private static <T extends JComponent> T small(T c, float size)
	{
		c.setFont(c.getFont().deriveFont(size));
		return c;
	}

	// ----------------------------------------------------------- account type

	/** The hiscores the base plugin offers for ordinary accounts: Normal, Ironman, HCIM, UIM, and Group Ironman if this client has it. */
	private static boolean isOffered(HiscoreEndpoint e)
	{
		String n = e.name();
		return n.equals("NORMAL") || n.equals("IRONMAN") || n.equals("HARDCORE_IRONMAN")
			|| n.equals("ULTIMATE_IRONMAN") || n.contains("GROUP");
	}

	private static String endpointLabel(HiscoreEndpoint e)
	{
		switch (e.name())
		{
			case "HARDCORE_IRONMAN":
				return "Hardcore Ironman";
			case "ULTIMATE_IRONMAN":
				return "Ultimate Ironman";
			default:
				String lower = e.name().toLowerCase(Locale.ROOT).replace('_', ' ');
				return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
		}
	}

	/** A row of account-type icons, like the base Hiscores plugin's endpoint buttons. */
	private JPanel accountRow()
	{
		List<HiscoreEndpoint> offered = new ArrayList<>();
		for (HiscoreEndpoint e : HiscoreEndpoint.values())
		{
			if (isOffered(e))
			{
				offered.add(e);
			}
		}
		JPanel row = new JPanel(new GridLayout(1, offered.size() + 1, 2, 0));
		ButtonGroup group = new ButtonGroup();
		JToggleButton auto = small(new JToggleButton("Auto"), TINY);
		auto.setToolTipText("Detect each player's account type (override with an icon)");
		auto.setMargin(new Insets(1, 1, 1, 1));
		auto.setFocusable(false);
		auto.setSelected(true);
		auto.addActionListener(ev ->
		{
			endpoint = null;
			loaded.clear();
			renderBoard();
			autoCompare(false);
		});
		group.add(auto);
		row.add(auto);
		for (HiscoreEndpoint e : offered)
		{
			JToggleButton b = new JToggleButton(new ImageIcon(Icons.account(e.name())));
			b.setToolTipText("Hiscores: " + endpointLabel(e));
			b.setMargin(new Insets(1, 1, 1, 1));
			b.setFocusable(false);
			b.addActionListener(ev ->
			{
				endpoint = e;
				loaded.clear();
				renderBoard();
				autoCompare(false);
			});
			group.add(b);
			row.add(b);
		}
		return row;
	}

	// ------------------------------------------------------------------ roster

	/** Event thread. Called when the friends list or clan chat is re-read. */
	void setRoster(Roster newRoster)
	{
		roster = newRoster;
		suppress = true;
		try
		{
			for (int i = 0; i < sides.size(); i++)
			{
				JComboBox<String> box = sides.get(i);
				String keep = selected(box);
				fillSide(box, keep == null ? (i == 0 ? YOU : "") : keep);
			}
		}
		finally
		{
			suppress = false;
		}
		sourceBox.setSelectedItem(config.leaderboardSource());
		fillRosterList();
		// Names that left the lists (or a different login) must not linger.
		loaded.clear();
		renderBoard();
	}

	/** Event thread. Your own levels from the game client, so tiles are never empty before anyone is loaded. */
	void setSelfLevels(Map<String, Integer> levels)
	{
		selfLevels = levels == null ? new LinkedHashMap<>() : levels;
		refreshTiles();
	}

	void onConfigChanged()
	{
		sourceBox.setSelectedItem(config.leaderboardSource());
		fillRosterList();
	}

	private static String selected(JComboBox<String> box)
	{
		Object o = box.getEditor().getItem();
		return o == null ? null : o.toString();
	}

	private void fillSide(JComboBox<String> box, String keep)
	{
		box.removeAllItems();
		box.addItem(YOU);
		for (String n : roster.names(SourceMode.BOTH))
		{
			box.addItem(n);
		}
		box.setSelectedItem(keep);
	}

	private void fillRosterList()
	{
		rosterModel.clear();
		for (String n : roster.names(config.leaderboardSource()))
		{
			rosterModel.addElement(n);
		}
		// An empty list box is wasted space in a 225px panel.
		rosterScroll.setVisible(!rosterModel.isEmpty());
		rosterScroll.revalidate();
	}

	// ----------------------------------------------------------------- compare

	private JPanel compareTab()
	{
		JPanel p = new JPanel(new BorderLayout(0, 3));
		p.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));

		JPanel form = new JPanel();
		form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
		for (int i = 0; i < SLOTS; i++)
		{
			JComboBox<String> box = small(new JComboBox<>(), TEXT);
			box.setEditable(true);
			box.setToolTipText("Player " + (i + 1)
				+ ": you, a friend or clan member, or type a name and press Enter");
			box.addActionListener(e -> autoCompare(false));
			sides.add(box);
			JLabel num = small(new JLabel(Integer.toString(i + 1)), TEXT);
			num.setForeground(Palette.colourFor(i));
			num.setPreferredSize(new Dimension(10, 18));
			JPanel line = new JPanel(new BorderLayout(3, 0));
			line.add(num, BorderLayout.WEST);
			line.add(box, BorderLayout.CENTER);
			form.add(line);
			if (i == SLOTS - 1)
			{
				JButton drop = small(new JButton("-"), TINY);
				drop.setMargin(new Insets(1, 4, 1, 4));
				drop.setFocusable(false);
				drop.setToolTipText("Remove the third player");
				drop.addActionListener(e -> setThirdVisible(false));
				line.add(drop, BorderLayout.EAST);
				thirdLine = line;
				thirdLine.setVisible(false);
				addThird = small(new JButton("+ Add a third player"), TINY);
				addThird.setMargin(new Insets(1, 4, 1, 4));
				addThird.setFocusable(false);
				addThird.addActionListener(e -> setThirdVisible(true));
				form.add(addThird);
			}
			form.add(Box.createVerticalStrut(2));
		}

		// Category icon tabs.
		JPanel cats = new JPanel(new GridLayout(1, 4, 2, 0));
		ButtonGroup catGroup = new ButtonGroup();
		String[] labels = {"Skilling", "Bossing", "Clues and activities", "Minigames"};
		Metric.Category[] values = {Metric.Category.SKILLS, Metric.Category.BOSSES, Metric.Category.ACTIVITIES, Metric.Category.MINIGAMES};
		BufferedImage[] catIcons = {Icons.skilling(), Icons.boss(), clueIcon, Icons.minigame()};
		for (int i = 0; i < values.length; i++)
		{
			Metric.Category c = values[i];
			JToggleButton b = new JToggleButton(new ImageIcon(catIcons[i]));
			b.setToolTipText(labels[i]);
			b.setMargin(new Insets(1, 1, 1, 1));
			b.setFocusable(false);
			b.setSelected(c == compareCategory);
			b.addActionListener(e ->
			{
				compareCategory = c;
				renderCompare();
			});
			catGroup.add(b);
			cats.add(b);
		}
		form.add(cats);
		form.add(Box.createVerticalStrut(2));

		// Behind / Ahead / All relative to Player 1, and the refresh icon.
		JPanel filters = new JPanel(new GridLayout(1, 3, 2, 0));
		ButtonGroup diffGroup = new ButtonGroup();
		for (Diff d : Diff.values())
		{
			JToggleButton b = small(new JToggleButton(d.label), TINY);
			b.setMargin(new Insets(1, 2, 1, 2));
			b.setFocusable(false);
			b.setToolTipText(d == Diff.ALL ? "Every row"
				: "Only rows where Player 1 is " + d.label.toLowerCase(Locale.ROOT));
			b.setSelected(d == diff);
			b.addActionListener(e ->
			{
				diff = d;
				renderCompare();
			});
			diffButtons.put(d, b);
			diffGroup.add(b);
			filters.add(b);
		}
		JButton refresh = new JButton(new ImageIcon(Icons.refresh()));
		refresh.setToolTipText("Look the players up again instead of using the last result");
		refresh.setMargin(new Insets(1, 4, 1, 4));
		refresh.setFocusable(false);
		refresh.addActionListener(e -> autoCompare(true));
		JPanel filterLine = new JPanel(new BorderLayout(3, 0));
		filterLine.add(filters, BorderLayout.CENTER);
		filterLine.add(refresh, BorderLayout.EAST);
		form.add(filterLine);
		form.add(compareStatus);
		p.add(form, BorderLayout.NORTH);

		JPanel rowsHolder = new JPanel(new BorderLayout());
		rowsHolder.add(compareRows, BorderLayout.NORTH);
		p.add(rowsHolder, BorderLayout.CENTER);
		return p;
	}

	/** Compare is 1-to-1 by default; the "+" button reveals a third slot, "-" clears and hides it. */
	private void setThirdVisible(boolean visible)
	{
		thirdLine.setVisible(visible);
		addThird.setVisible(!visible);
		if (!visible)
		{
			suppress = true;
			try
			{
				sides.get(SLOTS - 1).setSelectedItem("");
			}
			finally
			{
				suppress = false;
			}
			autoCompare(false);
		}
		revalidate();
		repaint();
	}

	/**
	 * Event thread. The right-click "Compare" entry: you on the left, the
	 * clicked player on the right. If you are already comparing two other
	 * players, the clicked one fills (and reveals) the third slot instead.
	 */
	void compareWith(String rawName)
	{
		String name = PlayerName.normalize(rawName);
		if (name == null)
		{
			return;
		}
		showCompareTab();
		for (JComboBox<String> box : sides)
		{
			String have = selected(box);
			if (have != null && PlayerName.key(have.trim()).equals(PlayerName.key(name)))
			{
				autoCompare(false);
				return;
			}
		}
		suppress = true;
		try
		{
			int slot = slotFor(selected(sides.get(1)), selected(sides.get(2)), thirdLine.isVisible());
			String first = selected(sides.get(0));
			if (roster.self != null && (first == null || first.trim().isEmpty()))
			{
				sides.get(0).setSelectedItem(YOU);
			}
			sides.get(slot).setSelectedItem(name);
		}
		finally
		{
			suppress = false;
		}
		revalidate();
		autoCompare(false);
	}

	/**
	 * Which slot a right-clicked name goes in: the second (1-to-1), unless the
	 * player has opened the third slot and it is empty while the second is full.
	 */
	static int slotFor(String second, String third, boolean thirdShown)
	{
		boolean secondSet = second != null && !second.trim().isEmpty();
		boolean thirdSet = third != null && !third.trim().isEmpty();
		return thirdShown && secondSet && !thirdSet ? 2 : 1;
	}

	/** Resolves a side to a normalised name; "You" is the logged-in player. Null (with a message) when it cannot be. */
	private String resolve(JComboBox<String> box, String[] problem)
	{
		String raw = selected(box);
		if (raw == null || raw.trim().isEmpty())
		{
			return null;
		}
		if (raw.equals(YOU))
		{
			if (roster.self == null)
			{
				problem[0] = "Log in to compare yourself.";
			}
			return roster.self;
		}
		String name = PlayerName.normalize(raw);
		if (name == null)
		{
			problem[0] = "'" + raw.trim() + "' is not a valid player name.";
		}
		return name;
	}

	/** Runs the comparison as soon as two usable players are picked. Quiet until then. */
	private void autoCompare(boolean force)
	{
		if (suppress)
		{
			return;
		}
		String[] problem = new String[1];
		List<String> names = new ArrayList<>();
		for (JComboBox<String> box : sides)
		{
			String n = resolve(box, problem);
			if (problem[0] != null)
			{
				compareStatus.setText(problem[0]);
				return;
			}
			if (n != null && names.stream().noneMatch(x -> x.equalsIgnoreCase(n)))
			{
				names.add(n);
			}
		}
		if (names.size() < 2)
		{
			compareStatus.setText("Pick two or more players.");
			return;
		}
		HiscoreEndpoint override = endpoint;
		compareStatus.setText("Looking up " + names.size() + " players...");
		List<CompletableFuture<AccountDetector.Found>> futures = new ArrayList<>();
		for (String n : names)
		{
			futures.add(override == null
				? AccountDetector.detect(lookups, n, known, force)
				: lookups.lookup(n, override, force).thenApply(s -> new AccountDetector.Found(s, override)));
		}
		CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0])).whenComplete((v, err) -> SwingUtilities.invokeLater(() ->
		{
			if (err != null)
			{
				String bad = names.get(0);
				for (int i = 0; i < futures.size(); i++)
				{
					if (futures.get(i).isCompletedExceptionally())
					{
						bad = names.get(i);
						break;
					}
				}
				compareStatus.setText(failure(bad));
				return;
			}
			List<PlayerStats> stats = new ArrayList<>();
			List<HiscoreEndpoint> eps = new ArrayList<>();
			long oldest = Long.MAX_VALUE;
			for (CompletableFuture<AccountDetector.Found> f : futures)
			{
				AccountDetector.Found found = f.join();
				stats.add(found.stats);
				eps.add(found.endpoint);
				oldest = Math.min(oldest, found.stats.fetchedAtMs());
			}
			compared = stats;
			comparedEndpoints = eps;
			compareStatus.setText("updated " + Fmt.age(System.currentTimeMillis() - oldest));
			renderCompare();
		}));
	}

	private static String failure(String name)
	{
		return "No hiscores for " + name + " (check name/type).";
	}

	private BufferedImage rowIcon(Metric m)
	{
		if (m.skill == null)
		{
			return combatIcon;
		}
		if (m.skill == HiscoreSkill.OVERALL)
		{
			return overallIcon;
		}
		return iconFor(m);
	}

	/** One table: [icon] [P1] [P2] [P3]. Skills show just their icon; bosses and activities have none, so their name is clipped small. */
	private void renderCompare()
	{
		compareRows.removeAll();
		List<PlayerStats> players = compared;
		int n = players.size();
		if (n < 2)
		{
			diffButtons.get(Diff.BEHIND).setText(Diff.BEHIND.label);
			diffButtons.get(Diff.AHEAD).setText(Diff.AHEAD.label);
			compareRows.revalidate();
			compareRows.repaint();
			return;
		}
		boolean skilling = compareCategory == Metric.Category.SKILLS;
		int row = 0;
		int behindCount = 0;
		int aheadCount = 0;
		for (Metric m : Metric.in(compareCategory))
		{
			long[] scores = new long[n];
			for (int i = 0; i < n; i++)
			{
				scores[i] = m.score(players.get(i));
			}
			behindCount += Comparison.behind(scores) ? 1 : 0;
			aheadCount += Comparison.ahead(scores) ? 1 : 0;
		}
		diffButtons.get(Diff.BEHIND).setText("Behind " + behindCount);
		diffButtons.get(Diff.AHEAD).setText("Ahead " + aheadCount);

		cellAt(new JLabel(), 0, row, skilling ? ICON_COL : NAME_COL, false);
		for (int i = 0; i < n; i++)
		{
			String full = players.get(i).name();
			HiscoreEndpoint ep = i < comparedEndpoints.size() ? comparedEndpoints.get(i) : HiscoreEndpoint.NORMAL;
			JLabel head = new JLabel("", new ImageIcon(Icons.account(ep.name())), SwingConstants.LEFT);
			head.setIconTextGap(2);
			head.setForeground(Palette.colourFor(i));
			head.setToolTipText(full + " (" + endpointLabel(ep) + ")");
			int avail = (PANEL_WIDTH - ICON_COL) / n - Icons.SIZE - 6;
			headerText(head, full, avail);
			cellAt(head, i + 1, row, 0, true);
		}
		row++;

		int shown = 0;
		for (Metric m : Metric.in(compareCategory))
		{
			long[] scores = new long[n];
			boolean anyKnown = false;
			for (int i = 0; i < n; i++)
			{
				scores[i] = m.score(players.get(i));
				anyKnown |= scores[i] >= 0;
			}
			if (!anyKnown
				|| (diff == Diff.BEHIND && !Comparison.behind(scores))
				|| (diff == Diff.AHEAD && !Comparison.ahead(scores)))
			{
				continue;
			}
			int lead = Comparison.leader(scores);
			BufferedImage img = rowIcon(m);
			JLabel name = small(new JLabel(), TINY);
			if (skilling && img != null)
			{
				name.setIcon(new ImageIcon(img));
			}
			else
			{
				name.setText(clip(m.label, 14));
			}
			name.setToolTipText(m.label);
			cellAt(name, 0, row, skilling ? ICON_COL : NAME_COL, false);
			for (int i = 0; i < n; i++)
			{
				JLabel cell = small(new JLabel(m.compactDisplay(players.get(i)), SwingConstants.RIGHT), TEXT);
				if (i == lead)
				{
					cell.setForeground(Palette.colourFor(i));
					cell.setOpaque(true);
					cell.setBackground(Palette.tint(Palette.colourFor(i), TINT_ALPHA));
				}
				cellAt(cell, i + 1, row, 0, true);
			}
			row++;
			shown++;
		}
		if (shown == 0)
		{
			JLabel none = small(new JLabel("Nothing to show here."), TINY);
			none.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			GridBagConstraints c = new GridBagConstraints();
			c.gridx = 0;
			c.gridy = row;
			c.gridwidth = n + 1;
			c.anchor = GridBagConstraints.WEST;
			compareRows.add(none, c);
		}
		compareRows.revalidate();
		compareRows.repaint();
	}

	/** Shows the whole name: one line if it fits, else two lines at a space, else a smaller font. */
	private static void headerText(JLabel head, String name, int avail)
	{
		java.awt.Font base = head.getFont().deriveFont(TINY);
		head.setFont(base);
		if (head.getFontMetrics(base).stringWidth(name) <= avail)
		{
			head.setText(name);
			return;
		}
		int space = name.indexOf(' ', name.length() / 2 - 2);
		if (space < 0)
		{
			space = name.lastIndexOf(' ');
		}
		if (space > 0)
		{
			head.setText("<html>" + esc(name.substring(0, space)) + "<br>" + esc(name.substring(space + 1)) + "</html>");
			head.setPreferredSize(new Dimension(0, 28));
			return;
		}
		java.awt.Font f = base;
		while (f.getSize2D() > 7f && head.getFontMetrics(f).stringWidth(name) > avail)
		{
			f = f.deriveFont(f.getSize2D() - 1f);
		}
		head.setFont(f);
		head.setText(name);
	}

	private static String esc(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private void cellAt(JComponent comp, int col, int row, int fixedWidth, boolean grow)
	{
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = col;
		c.gridy = row;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = grow ? 1 : 0;
		c.insets = new Insets(1, 1, 1, 1);
		// Zero minimum width: a cell shrinks (and clips) rather than pushing the panel wider.
		int height = Math.max(16, comp.isPreferredSizeSet() ? comp.getPreferredSize().height : 16);
		comp.setMinimumSize(new Dimension(0, height));
		comp.setPreferredSize(new Dimension(fixedWidth, height));
		compareRows.add(comp, c);
	}

	private static String clip(String s, int max)
	{
		return s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}

	// ------------------------------------------------------------- leaderboard

	private JPanel leaderboardTab()
	{
		JPanel p = new JPanel(new BorderLayout(0, 3));
		p.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));

		sourceBox.setSelectedItem(config.leaderboardSource());
		sourceBox.addActionListener(e ->
		{
			SourceMode m = (SourceMode) sourceBox.getSelectedItem();
			if (m != null && m != config.leaderboardSource())
			{
				configManager.setConfiguration(PlayerCompareConfig.GROUP, PlayerCompareConfig.SOURCE_KEY, m);
			}
		});

		rosterList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		rosterList.setVisibleRowCount(4);
		rosterList.setFont(rosterList.getFont().deriveFont(TEXT));
		rosterScroll.setPreferredSize(new Dimension(0, 70));
		rosterScroll.setVisible(false);

		JPanel buttons = new JPanel(new GridLayout(1, 4, 2, 0));
		buttons.add(smallButton("Load", "Load the players selected in the list (and you)",
			e -> load(rosterList.getSelectedValuesList(), false)));
		buttons.add(smallButton("Next", "Load the next page of players from the list", e -> loadNext()));
		buttons.add(smallButton("Stats", "Look the loaded players up again", e -> load(new ArrayList<>(loaded.keySet()), true)));
		buttons.add(smallButton("Lists", "Re-read your friends list and clan chat", e -> rosterRefresh.run()));

		categoryBox.addActionListener(e -> categoryChanged());
		metricBox.addActionListener(e ->
		{
			Metric m = (Metric) metricBox.getSelectedItem();
			if (m != null)
			{
				metric = m;
				renderBoard();
			}
		});
		buildSkillGrid();
		categoryChanged();

		JPanel form = new JPanel();
		form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
		form.add(sourceBox);
		form.add(Box.createVerticalStrut(2));
		form.add(rosterScroll);
		form.add(Box.createVerticalStrut(2));
		form.add(buttons);
		form.add(boardStatus);
		form.add(categoryBox);
		form.add(metricBox);
		form.add(Box.createVerticalStrut(2));
		form.add(skillGrid);
		p.add(form, BorderLayout.NORTH);

		boardRows.setLayout(new BoxLayout(boardRows, BoxLayout.Y_AXIS));
		JPanel holder = new JPanel(new BorderLayout());
		holder.add(boardRows, BorderLayout.NORTH);
		p.add(holder, BorderLayout.CENTER);
		return p;
	}

	private static JButton smallButton(String text, String tip, java.awt.event.ActionListener l)
	{
		JButton b = small(new JButton(text), TINY);
		b.setMargin(new Insets(1, 1, 1, 1));
		b.setFocusable(false);
		b.setToolTipText(tip);
		b.addActionListener(l);
		return b;
	}

	/** Skills first, then the Overall, Combat and Clue scrolls (all) tiles on the last row. */
	private List<Metric> tileMetrics()
	{
		List<Metric> list = new ArrayList<>();
		Metric overall = null;
		for (Metric m : Metric.in(Metric.Category.SKILLS))
		{
			if (m.skill == HiscoreSkill.OVERALL)
			{
				overall = m;
			}
			else if (m.skill != null)
			{
				list.add(m);
			}
		}
		if (overall != null)
		{
			list.add(overall);
		}
		list.add(Metric.COMBAT);
		for (Metric m : Metric.in(Metric.Category.ACTIVITIES))
		{
			if (m.skill == HiscoreSkill.CLUE_SCROLL_ALL)
			{
				list.add(m);
			}
		}
		return list;
	}

	private void buildSkillGrid()
	{
		for (Metric m : tileMetrics())
		{
			JToggleButton b = small(new JToggleButton("?"), TINY);
			b.setToolTipText(m.label);
			b.setMargin(new Insets(1, 2, 1, 2));
			b.setFocusable(false);
			b.setIconTextGap(3);
			b.setHorizontalAlignment(SwingConstants.CENTER);
			BufferedImage img = tileIcon(m);
			if (img != null)
			{
				b.setIcon(new ImageIcon(img));
			}
			b.setSelected(m == metric);
			b.addActionListener(e ->
			{
				metric = m;
				renderBoard();
			});
			tileGroup.add(b);
			tiles.put(m, b);
			skillGrid.add(b);
		}
		refreshTiles();
	}

	private BufferedImage tileIcon(Metric m)
	{
		if (m.skill == HiscoreSkill.CLUE_SCROLL_ALL)
		{
			return clueIcon;
		}
		return rowIcon(m);
	}

	/** Each tile shows the best value among loaded players in the leader's colour, or yours until anyone is loaded. */
	private void refreshTiles()
	{
		List<PlayerStats> players = new ArrayList<>(loaded.values());
		for (Map.Entry<Metric, JToggleButton> e : tiles.entrySet())
		{
			Metric m = e.getKey();
			JToggleButton b = e.getValue();
			long best = PlayerStats.UNKNOWN;
			Color colour = null;
			if (!players.isEmpty())
			{
				long[] scores = new long[players.size()];
				for (int i = 0; i < scores.length; i++)
				{
					scores[i] = m.score(players.get(i));
					best = Math.max(best, m.tileValue(players.get(i)));
				}
				int lead = Comparison.leader(scores);
				if (lead >= 0)
				{
					colour = players.size() <= Palette.MAX_COLOURED ? Palette.colourFor(indexOf(players, players.get(lead).name())) : null;
				}
			}
			else
			{
				Integer mine = selfLevels.get(m.skill == null ? "COMBAT" : m.skill.name());
				best = mine == null ? PlayerStats.UNKNOWN : mine;
			}
			b.setText(best < 0 ? Fmt.UNKNOWN : Fmt.compact(best));
			b.setForeground(colour == null ? ColorScheme.LIGHT_GRAY_COLOR : colour);
		}
	}

	private BufferedImage iconFor(Metric m)
	{
		try
		{
			return icons.get(Skill.valueOf(m.skill.name()));
		}
		catch (IllegalArgumentException notASkill)
		{
			return null;
		}
	}

	private void categoryChanged()
	{
		Metric.Category c = (Metric.Category) categoryBox.getSelectedItem();
		if (c == null)
		{
			return;
		}
		boolean skills = c == Metric.Category.SKILLS;
		skillGrid.setVisible(skills);
		metricBox.setVisible(!skills);
		if (!skills)
		{
			metricBox.removeAllItems();
			for (Metric m : Metric.in(c))
			{
				metricBox.addItem(m);
			}
		}
		else
		{
			if (!tiles.containsKey(metric))
			{
				metric = Metric.in(c).get(0);
			}
			JToggleButton t = tiles.get(metric);
			if (t != null)
			{
				t.setSelected(true);
			}
		}
		renderBoard();
	}

	private void loadNext()
	{
		List<String> next = new ArrayList<>();
		for (int i = 0; i < rosterModel.size() && next.size() < config.pageSize(); i++)
		{
			String n = rosterModel.get(i);
			if (!loaded.containsKey(PlayerName.key(n)))
			{
				next.add(n);
			}
		}
		load(next, false);
	}

	/** Queues the lookups; each result is added as it arrives. The first load also brings in you. */
	private void load(List<String> names, boolean force)
	{
		List<String> wanted = new ArrayList<>(names);
		if (roster.self != null && !loaded.containsKey(PlayerName.key(roster.self)) && !wanted.contains(roster.self))
		{
			wanted.add(0, roster.self);
		}
		if (wanted.isEmpty())
		{
			boardStatus.setText("Nothing to load.");
			return;
		}
		// The Normal hiscores list every account type, so the board needs no detection.
		HiscoreEndpoint ep = endpoint == null ? HiscoreEndpoint.NORMAL : endpoint;
		Consumer<String> missing = n -> boardStatus.setText(failure(n));
		for (String n : wanted)
		{
			lookups.lookup(n, ep, force).whenComplete((stats, err) -> SwingUtilities.invokeLater(() ->
			{
				if (err != null)
				{
					missing.accept(n);
				}
				else
				{
					loaded.put(PlayerName.key(n), stats);
					renderBoard();
				}
			}));
		}
		boardStatus.setText("Loading " + wanted.size() + "...");
	}

	private void renderBoard()
	{
		boardRows.removeAll();
		List<PlayerStats> players = new ArrayList<>(loaded.values());
		// Colour follows the order players were loaded, so a name keeps its colour whichever row is open.
		List<Ranker.Entry> entries = new ArrayList<>();
		for (PlayerStats s : players)
		{
			entries.add(new Ranker.Entry(s.name(), metric.score(s)));
		}
		long oldest = Long.MAX_VALUE;
		for (PlayerStats s : players)
		{
			oldest = Math.min(oldest, s.fetchedAtMs());
		}
		if (players.isEmpty())
		{
			boardRows.add(small(new JLabel(EMPTY_BOARD), TEXT));
		}
		else
		{
			JLabel title = small(new JLabel(metric.label), TEXT);
			title.setForeground(ColorScheme.BRAND_ORANGE);
			boardRows.add(title);
		}
		for (Ranker.Ranked r : Ranker.rank(entries))
		{
			int index = indexOf(players, r.player);
			Color colour = players.size() <= Palette.MAX_COLOURED
				? Palette.colourFor(index)
				: Palette.rankShade(r.rank == Ranker.UNRANKED ? players.size() : r.rank, players.size());
			boardRows.add(boardRow(r, players.get(index), colour));
		}
		if (!players.isEmpty())
		{
			boardStatus.setText(players.size() + " loaded"
				+ (lookups.pending() > 0 ? ", " + lookups.pending() + " left" : "")
				+ " · " + Fmt.age(System.currentTimeMillis() - oldest));
		}
		refreshTiles();
		boardRows.revalidate();
		boardRows.repaint();
	}

	private static int indexOf(List<PlayerStats> players, String name)
	{
		for (int i = 0; i < players.size(); i++)
		{
			if (players.get(i).name().equals(name))
			{
				return i;
			}
		}
		return 0;
	}

	private JPanel boardRow(Ranker.Ranked r, PlayerStats stats, Color colour)
	{
		JPanel row = new JPanel(new BorderLayout(3, 0));
		JLabel rank = small(new JLabel(r.rank == Ranker.UNRANKED ? Fmt.UNKNOWN : Integer.toString(r.rank)), TEXT);
		rank.setPreferredSize(new Dimension(18, 16));
		JLabel name = small(new JLabel(r.player), TEXT);
		name.setForeground(colour);
		name.setMinimumSize(new Dimension(0, 16));
		JLabel value = small(new JLabel(metric.compactDisplay(stats)), TEXT);
		row.add(rank, BorderLayout.WEST);
		row.add(name, BorderLayout.CENTER);
		row.add(value, BorderLayout.EAST);
		if (roster.self != null && roster.self.equalsIgnoreCase(r.player))
		{
			row.setOpaque(true);
			row.setBackground(YOU_ROW);
		}
		return row;
	}
}
