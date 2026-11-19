package com.vinnyvangogh.playercompare;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Turns whatever the player typed (or the client handed us) into the form the
 * hiscores expect, or rejects it. Pure, so it is unit tested without a client.
 *
 * <p>Same normalisation the base Hiscores plugin applies: tags and
 * non-breaking spaces removed, underscores and hyphens read as spaces, runs of
 * spaces collapsed.
 */
final class PlayerName
{
	static final int MAX_LENGTH = 12;

	private static final Pattern TAGS = Pattern.compile("<[^>]*>");
	private static final Pattern SEPARATORS = Pattern.compile("[\\u00A0_\\-\\s]+");
	private static final Pattern VALID = Pattern.compile("[A-Za-z0-9 ]+");

	private PlayerName()
	{
	}

	/** The normalised name, or null when it cannot be a player name. */
	static String normalize(String raw)
	{
		if (raw == null)
		{
			return null;
		}
		String name = SEPARATORS.matcher(TAGS.matcher(raw).replaceAll("")).replaceAll(" ").trim();
		if (name.isEmpty() || name.length() > MAX_LENGTH || !VALID.matcher(name).matches())
		{
			return null;
		}
		return name;
	}

	/** Cache/dedupe key: names are case-insensitive. */
	static String key(String normalized)
	{
		return normalized.toLowerCase(Locale.ROOT);
	}
}
