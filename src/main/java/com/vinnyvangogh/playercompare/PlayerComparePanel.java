package com.vinnyvangogh.playercompare;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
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
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

/**
 * The side panel: a Compare tab (any two players) and a Leaderboard tab (your
 * friends and clan chat). All Swing work happens on the event thread; lookups
 * go through {@link LookupService}. Redrawing only reads data already held, so
 * it never causes a request.
 */
class PlayerComparePanel extends PluginPanel
{
	private static final String YOU = "You";
	private static final Color YOU_ROW = new Color(0x3A3F27);
	private static final int TINT_ALPHA = 110;

	private final LookupService lookups;
	private final PlayerCompareConfig config;
	private final ConfigManager configManager;
	private final Map<Skill, BufferedImage> icons;
	private final Runnable rosterRefresh;

	private final JComboBox<HiscoreEndpoint> endpointBox = new JComboBox<>();
	private Roster roster = Roster.EMPTY;

	// Compare tab
	private static final int SLOTS = 3;
	private final List<JComboBox<String>> sides = new ArrayList<>();
	private final JLabel compareStatus = new JLabel(" ");
	private final JPanel compareRows = new JPanel();

	// Leaderboard tab
	private final JComboBox<SourceMode> sourceBox = new JComboBox<>(SourceMode.values());
	private final javax.swing.DefaultListModel<String> rosterModel = new javax.swing.DefaultListModel<>();
	private final JList<String> rosterList = new JList<>(rosterModel);
	private final JComboBox<Metric.Category> categoryBox = new JComboBox<>(Metric.Category.values());
	private final JComboBox<Metric> metricBox = new JComboBox<>();
	private final JPanel skillGrid = new JPanel(new GridLayout(0, 3, 2, 2));
	private final JPanel boardRows = new JPanel();
	private final JLabel boardStatus = new JLabel(" ");
	private final Map<String, PlayerStats> loaded = new LinkedHashMap<>();
	private Metric metric = Metric.in(Metric.Category.SKILLS).get(0);

	PlayerComparePanel(LookupService lookups, PlayerCompareConfig config, ConfigManager configManager,
		Map<Skill, BufferedImage> icons, Runnable rosterRefresh)
	{
		this.lookups = lookups;
		this.config = config;
		this.configManager = configManager;
		this.icons = icons;
		this.rosterRefresh = rosterRefresh;

		setLayout(new BorderLayout(0, 4));
		setBorder(BorderFactory.createEmptyBorder(8, 6, 8, 6));

		for (HiscoreEndpoint e : HiscoreEndpoint.values())
		{
			if (isOffered(e))
			{
				endpointBox.addItem(e);
			}
		}
		endpointBox.setRenderer((list, value, index, selected, focus) ->
			new JLabel(value == null ? "" : endpointLabel(value)));
		endpointBox.setToolTipText("Which hiscores to look in");

		JPanel top = new JPanel(new BorderLayout(4, 0));
		top.add(new JLabel("Hiscores"), BorderLayout.WEST);
		top.add(endpointBox, BorderLayout.CENTER);
		add(top, BorderLayout.NORTH);

		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("Compare", compareTab());
		tabs.addTab("Leaderboard", leaderboardTab());
		add(tabs, BorderLayout.CENTER);

		setRoster(Roster.EMPTY);
	}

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

	private HiscoreEndpoint endpoint()
	{
		HiscoreEndpoint e = (HiscoreEndpoint) endpointBox.getSelectedItem();
		return e == null ? HiscoreEndpoint.NORMAL : e;
	}

	// ------------------------------------------------------------------ roster

	/** Event thread. Called when the friends list or clan chat is re-read. */
	void setRoster(Roster newRoster)
	{
		roster = newRoster;
		for (int i = 0; i < sides.size(); i++)
		{
			JComboBox<String> box = sides.get(i);
			String keep = selected(box);
			fillSide(box, keep == null ? (i == 0 ? YOU : "") : keep);
		}
		sourceBox.setSelectedItem(config.leaderboardSource());
		fillRosterList();
		// Names that left the lists (or a different login) must not linger.
		loaded.clear();
		renderBoard();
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
	}

	// ----------------------------------------------------------------- compare

	private JPanel compareTab()
	{
		JPanel p = new JPanel(new BorderLayout(0, 4));
		p.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));

		for (int i = 0; i < SLOTS; i++)
		{
			JComboBox<String> box = new JComboBox<>();
			box.setEditable(true);
			box.setToolTipText("You, a friend or clan member, or type any name. Leave one empty to compare two.");
			sides.add(box);
		}

		JButton go = new JButton("Compare");
		go.addActionListener(e -> compare(false));
		JButton refresh = new JButton("Refresh");
		refresh.setToolTipText("Look both players up again instead of using the last result");
		refresh.addActionListener(e -> compare(true));
		JPanel buttons = new JPanel(new GridLayout(1, 2, 4, 0));
		buttons.add(go);
		buttons.add(refresh);

		JPanel form = new JPanel();
		form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
		for (int i = 0; i < SLOTS; i++)
		{
			form.add(labelled("Player " + (i + 1) + (i == SLOTS - 1 ? " (optional)" : ""), sides.get(i), Palette.colourFor(i)));
			form.add(Box.createVerticalStrut(4));
		}
		form.add(buttons);
		form.add(compareStatus);
		p.add(form, BorderLayout.NORTH);

		// Horizontal scroll lives inside the table only; the panel itself never scrolls sideways.
		JScrollPane tableScroll = new JScrollPane(compareRows,
			ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		tableScroll.setBorder(BorderFactory.createEmptyBorder());
		JPanel rowsHolder = new JPanel(new BorderLayout());
		rowsHolder.add(tableScroll, BorderLayout.NORTH);
		p.add(rowsHolder, BorderLayout.CENTER);
		return p;
	}

	private static JPanel labelled(String text, JComboBox<String> box, Color colour)
	{
		JLabel l = new JLabel(text);
		l.setForeground(colour);
		JPanel p = new JPanel(new BorderLayout(4, 0));
		p.add(l, BorderLayout.NORTH);
		p.add(box, BorderLayout.CENTER);
		return p;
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

	private void compare(boolean force)
	{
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
			compareStatus.setText("Pick or type at least two different players.");
			return;
		}
		HiscoreEndpoint ep = endpoint();
		compareStatus.setText("Looking up " + String.join(", ", names) + "...");
		List<CompletableFuture<PlayerStats>> futures = new ArrayList<>();
		for (String n : names)
		{
			futures.add(lookups.lookup(n, ep, force));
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
			long oldest = Long.MAX_VALUE;
			for (CompletableFuture<PlayerStats> f : futures)
			{
				PlayerStats s = f.join();
				stats.add(s);
				oldest = Math.min(oldest, s.fetchedAtMs());
			}
			compareStatus.setText("Updated " + Fmt.age(System.currentTimeMillis() - oldest));
			renderCompare(stats);
		}));
	}

	private static String failure(String name)
	{
		return "Could not look up " + name + ". Check the spelling and the hiscores type.";
	}

	private void renderCompare(List<PlayerStats> players)
	{
		int n = players.size();
		compareRows.removeAll();
		compareRows.setLayout(new GridLayout(0, n + 1, 4, 2));
		compareRows.add(header(""));
		for (int i = 0; i < n; i++)
		{
			compareRows.add(columnHead(players.get(i).name(), Palette.colourFor(i)));
		}
		for (Metric.Category c : Metric.Category.values())
		{
			boolean headed = false;
			for (Metric m : Metric.in(c))
			{
				long[] scores = new long[n];
				boolean anyKnown = false;
				for (int i = 0; i < n; i++)
				{
					scores[i] = m.score(players.get(i));
					anyKnown |= scores[i] >= 0;
				}
				if (!anyKnown)
				{
					continue;
				}
				if (!headed)
				{
					compareRows.add(header(c.label));
					for (int i = 0; i < n; i++)
					{
						compareRows.add(header(""));
					}
					headed = true;
				}
				int lead = Comparison.leader(scores);
				compareRows.add(new JLabel(m.label));
				for (int i = 0; i < n; i++)
				{
					compareRows.add(cell(m.display(players.get(i)), i == lead ? Palette.colourFor(i) : null));
				}
			}
		}
		compareRows.revalidate();
		compareRows.repaint();
	}

	private static JLabel header(String text)
	{
		JLabel l = new JLabel(text);
		l.setForeground(ColorScheme.BRAND_ORANGE);
		return l;
	}

	/** Short coloured header; the full name is on hover. */
	private static JLabel columnHead(String fullName, Color c)
	{
		JLabel l = new JLabel(Comparison.shortName(fullName), SwingConstants.RIGHT);
		l.setForeground(c);
		l.setToolTipText(fullName);
		return l;
	}

	private static JLabel cell(String text, Color tint)
	{
		JLabel l = new JLabel(text, SwingConstants.RIGHT);
		if (tint != null)
		{
			l.setOpaque(true);
			l.setBackground(Palette.tint(tint, TINT_ALPHA));
		}
		return l;
	}

	// ------------------------------------------------------------- leaderboard

	private JPanel leaderboardTab()
	{
		JPanel p = new JPanel(new BorderLayout(0, 4));
		p.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));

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
		rosterList.setVisibleRowCount(6);
		JScrollPane rosterScroll = new JScrollPane(rosterList);
		rosterScroll.setPreferredSize(new Dimension(0, 110));

		JButton loadSelected = new JButton("Load selected");
		loadSelected.addActionListener(e -> load(rosterList.getSelectedValuesList(), false));
		JButton loadNext = new JButton("Load next");
		loadNext.addActionListener(e -> loadNext());
		JButton refreshRoster = new JButton("Re-read lists");
		refreshRoster.addActionListener(e -> rosterRefresh.run());
		JButton refreshStats = new JButton("Refresh stats");
		refreshStats.addActionListener(e -> load(new ArrayList<>(loaded.keySet()), true));
		JPanel buttons = new JPanel(new GridLayout(2, 2, 4, 4));
		buttons.add(loadSelected);
		buttons.add(loadNext);
		buttons.add(refreshStats);
		buttons.add(refreshRoster);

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
		form.add(new JLabel("Players from"));
		form.add(sourceBox);
		form.add(Box.createVerticalStrut(4));
		form.add(rosterScroll);
		form.add(Box.createVerticalStrut(4));
		form.add(buttons);
		form.add(boardStatus);
		form.add(Box.createVerticalStrut(4));
		form.add(categoryBox);
		form.add(metricBox);
		form.add(skillGrid);
		p.add(form, BorderLayout.NORTH);

		boardRows.setLayout(new BoxLayout(boardRows, BoxLayout.Y_AXIS));
		JPanel holder = new JPanel(new BorderLayout());
		holder.add(boardRows, BorderLayout.NORTH);
		p.add(holder, BorderLayout.CENTER);
		return p;
	}

	private void buildSkillGrid()
	{
		ButtonGroup group = new ButtonGroup();
		for (Metric m : Metric.in(Metric.Category.SKILLS))
		{
			JToggleButton b = new JToggleButton();
			b.setToolTipText(m.label);
			BufferedImage img = m.skill == null ? null : iconFor(m);
			if (img != null)
			{
				b.setIcon(new ImageIcon(img));
			}
			else
			{
				b.setText(m.label.substring(0, 3));
			}
			b.setSelected(m == metric);
			b.addActionListener(e ->
			{
				metric = m;
				renderBoard();
			});
			group.add(b);
			skillGrid.add(b);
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
		else if (!metric.isSkill() && metric != Metric.COMBAT)
		{
			metric = Metric.in(c).get(0);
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
		HiscoreEndpoint ep = endpoint();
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
		boardStatus.setText("Loading " + wanted.size() + " players, about one a second...");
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
		boardRows.add(header(metric.label));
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
				+ (lookups.pending() > 0 ? ", " + lookups.pending() + " waiting" : "")
				+ ", updated " + Fmt.age(System.currentTimeMillis() - oldest));
		}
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
		JPanel row = new JPanel(new BorderLayout(4, 0));
		JLabel rank = new JLabel(r.rank == Ranker.UNRANKED ? Fmt.UNKNOWN : Integer.toString(r.rank));
		rank.setPreferredSize(new Dimension(22, 16));
		JLabel name = new JLabel(r.player);
		name.setForeground(colour);
		JLabel value = new JLabel(metric.display(stats));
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
