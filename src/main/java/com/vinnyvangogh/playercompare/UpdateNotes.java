package com.vinnyvangogh.playercompare;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;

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
	static final String VERSION = "1.2.0";

	/** The coloured first line of the notes. */
	static final String TITLE = "Player Compare " + VERSION + ". What's new:";

	/** One chat line each. Keep them short. */
	static final List<String> NOTES = Collections.unmodifiableList(Arrays.asList(
		"New Group tab: compare the members of your RuneLite Party.",
		"Group leaderboard, side by side, group vs group, items and banked XP."
	));

	/** Shown once on a fresh install instead of the update notes. */
	static final String WELCOME = "Welcome to Player Compare! Open its side panel to compare players.";

	private UpdateNotes()
	{
	}

	/** True when nothing has been recorded yet and this is not a dev build: a fresh install gets the welcome line. */
	static boolean isFreshInstall(String lastSeen, boolean dev)
	{
		return !dev && (lastSeen == null || lastSeen.isEmpty());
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
		if (isFreshInstall(lastSeen, dev))
		{
			return Collections.singletonList(WELCOME);
		}
		List<String> lines = new java.util.ArrayList<>();
		lines.add(TITLE);
		lines.addAll(NOTES);
		return lines;
	}

	/**
	 * One notes line as RuneLite-formatted chat text: the title in the HIGHLIGHT
	 * theme colour, every other line in NORMAL. Theme tags only, so the player's
	 * own chat colours apply; no colour is hard-coded.
	 */
	static String format(String line)
	{
		return new ChatMessageBuilder()
			.append(TITLE.equals(line) ? ChatColorType.HIGHLIGHT : ChatColorType.NORMAL)
			.append(line)
			.build();
	}

	/** True when the shown version should be recorded, so the next login stays quiet. Dev builds never record it. */
	static boolean shouldRecord(String lastSeen, boolean dev)
	{
		return !dev && !VERSION.equals(lastSeen);
	}
}
