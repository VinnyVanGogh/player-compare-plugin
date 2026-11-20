package com.vinnyvangogh.playercompare;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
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

	/** Frozen with the group: whether the "what's new" chat notes are shown. */
	String SHOW_NOTES_KEY = "showUpdateNotes";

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
}
