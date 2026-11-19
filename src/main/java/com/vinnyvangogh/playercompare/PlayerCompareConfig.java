package com.vinnyvangogh.playercompare;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

/**
 * Settings for Player Compare.
 *
 * <p>The group name and every {@code keyName} below are frozen once a version
 * is live on the Plugin Hub: renaming one silently resets that setting for
 * every user who has it. Choose them as if they were permanent, because they
 * are.
 */
@ConfigGroup(PlayerCompareConfig.GROUP)
public interface PlayerCompareConfig extends Config
{
	/** Frozen. See the class javadoc. */
	String GROUP = "player-compare";

	@ConfigSection(
		name = "Display",
		description = "What is shown and where",
		position = 0
	)
	String displaySection = "display";

	@ConfigItem(
		keyName = "enabled",
		name = "Enabled",
		description = "Turns the readout on and off without disabling the plugin",
		section = displaySection,
		position = 0
	)
	default boolean enabled()
	{
		return true;
	}

	@ConfigSection(
		name = "Lookups",
		description = "Fetching information from outside the client",
		position = 90,
		closedByDefault = true
	)
	String lookupSection = "lookups";

	@ConfigItem(
		keyName = "lookupEnabled",
		name = "Enable lookups",
		description = "Look up information from a third-party service",
		section = lookupSection,
		position = 0,
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers"
	)
	default boolean lookupEnabled()
	{
		// Opt-in, and it must stay that way. AGENTS.md requires any toggle
		// that involves a third-party server to default to false and to carry
		// the warning string above verbatim. Both are checked at review.
		return false;
	}

}
