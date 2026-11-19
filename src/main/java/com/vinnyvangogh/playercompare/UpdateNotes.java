package com.vinnyvangogh.playercompare;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The "what's new" notes shown once in chat after the plugin updates.
 *
 * <p>Bump {@link #VERSION} and rewrite {@link #NOTES} with each release. The
 * last version a player saw is stored in their config; when it differs from
 * {@link #VERSION} the notes are shown once. Dev builds show them on every
 * login so the message can be checked without clearing config.
 */
final class UpdateNotes
{
	/** Bump with every release that has notes to show. */
	static final String VERSION = "1.1.0";

	/** One chat line each. Keep them short. */
	static final List<String> NOTES = Collections.unmodifiableList(Arrays.asList(
		"Compare now fits in one compact table.",
		"Account-type and skill icons added.",
		"New filters, and leaderboard tiles show numbers."
	));

	private UpdateNotes()
	{
	}

	/**
	 * The chat lines to show now, or an empty list when there is nothing new.
	 *
	 * @param lastSeen the version recorded the last time notes were shown; null or empty for a first run
	 * @param dev      true in a dev build, which shows the notes every time
	 */
	static List<String> pending(String lastSeen, boolean dev)
	{
		if (!dev && VERSION.equals(lastSeen))
		{
			return Collections.emptyList();
		}
		return NOTES;
	}

	/** True when the shown version should be recorded, so the next login stays quiet. Dev builds never record it. */
	static boolean shouldRecord(String lastSeen, boolean dev)
	{
		return !dev && !VERSION.equals(lastSeen);
	}
}
