package com.vinnyvangogh.playercompare;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

/**
 * Settings for Player Compare.
 *
 * <p>The group name and every {@code keyName} below are frozen once a version
 * is live on the Plugin Hub: renaming one silently resets that setting for
 * every user who has it.
 */
@ConfigGroup(PlayerCompareConfig.GROUP)
public interface PlayerCompareConfig extends Config
{
	/** Frozen. See the class javadoc. */
	String GROUP = "player-compare";

	/** Frozen with the group: the panel writes this key. */
	String SOURCE_KEY = "leaderboardSource";

	/** Frozen with the group: the plugin records the last update notes shown here. */
	String LAST_NOTES_KEY = "lastUpdateNotes";

	/** Frozen with the group: whether the "what's new" chat notes are shown. */
	String SHOW_NOTES_KEY = "showUpdateNotes";

	/**
	 * Frozen with the group. Same names as GIM Utilities used, so the one-time copy from its group
	 * ({@link #GIM_GROUP}, player-compare-group-v1 "Config migration") is key for key.
	 */
	String GROUP_STATS_KEY = "compareStats";
	String GROUP_CATEGORIES_KEY = "compareCategories";

	/** GIM Utilities' config group, read only, to copy the two Group settings above once. */
	String GIM_GROUP = "gimutilities";

	/** Frozen with the group: where the sidebar icon sits (lower is nearer the top). */
	String SIDEBAR_POSITION_KEY = "sidebarPosition";

	@ConfigItem(
		keyName = SIDEBAR_POSITION_KEY,
		name = "Sidebar position",
		description = "Where the Player Compare icon sits in the sidebar. Lower numbers sit nearer the top",
		position = 100
	)
	@Range(min = -99, max = 99)
	default int sidebarPosition()
	{
		return 7;
	}

	@ConfigItem(
		keyName = SOURCE_KEY,
		name = "Leaderboard from",
		description = "Whose names the leaderboard offers: your friends list, your clan chat, or both",
		position = 0
	)
	default SourceMode leaderboardSource()
	{
		return SourceMode.BOTH;
	}

	@ConfigItem(
		keyName = "pageSize",
		name = "Players per load",
		description = "How many players one 'Load next' press looks up. Lookups go one at a time, about one a second, so a big clan is loaded in pages",
		position = 1
	)
	@Range(min = 5, max = 50)
	default int pageSize()
	{
		return 20;
	}

	@ConfigItem(
		keyName = "compareInChat",
		name = "Compare in chat",
		description = "Adds a Compare option to player names in chat",
		position = 2
	)
	default boolean compareInChat()
	{
		return true;
	}

	@ConfigItem(
		keyName = "compareInFriends",
		name = "Compare in friends list",
		description = "Adds a Compare option to names in your friends list",
		position = 3
	)
	default boolean compareInFriends()
	{
		return true;
	}

	@ConfigItem(
		keyName = "compareInClan",
		name = "Compare in clan",
		description = "Adds a Compare option to names in the clan member lists",
		position = 4
	)
	default boolean compareInClan()
	{
		return true;
	}

	@ConfigItem(
		keyName = "comparePlayers",
		name = "Compare on players",
		description = "Adds a Compare option when you right-click a player in the world, like the Hiscores plugin's Lookup",
		position = 5
	)
	default boolean comparePlayers()
	{
		return true;
	}

	@ConfigSection(
		name = "Group",
		description = "The Group tab, which compares the members of your RuneLite Party",
		position = 50
	)
	String groupSection = "group";

	@ConfigItem(
		keyName = GROUP_STATS_KEY,
		name = "Stats that count",
		description = "Which stats the Group tab's \"Who benefits most\" adds up, comma separated: melee_attack,"
			+ " melee_strength, ranged_attack, ranged_strength, magic_attack, magic_damage, defence, prayer."
			+ " Blank counts them all",
		position = 51,
		section = groupSection
	)
	default String compareStats()
	{
		return "";
	}

	@ConfigItem(
		keyName = GROUP_CATEGORIES_KEY,
		name = "Item categories",
		description = "Which item categories the Group tab's \"Who benefits most\" ranks, comma separated: head, cape,"
			+ " neck, ammo, weapon, body, shield, legs, hands, feet, ring, inventory. Blank ranks them all",
		position = 52,
		section = groupSection
	)
	default String compareCategories()
	{
		return "";
	}

	@ConfigItem(
		keyName = LAST_NOTES_KEY,
		name = "",
		description = "",
		hidden = true
	)
	default String lastUpdateNotes()
	{
		return "";
	}

	@ConfigItem(
		keyName = SHOW_NOTES_KEY,
		name = "Show update notes",
		description = "Print what's new in the chat once after the plugin updates",
		position = 99
	)
	default boolean showUpdateNotes()
	{
		return true;
	}
}
