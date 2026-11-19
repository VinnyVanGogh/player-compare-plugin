package com.vinnyvangogh.playercompare;

import java.text.NumberFormat;
import java.util.Locale;

/** Number and time text. Pure. */
final class Fmt
{
	static final String UNKNOWN = "?";

	private Fmt()
	{
	}

	static String grouped(long v)
	{
		return v < 0 ? UNKNOWN : NumberFormat.getIntegerInstance(Locale.US).format(v);
	}

	/** 950, 12.3K, 4.5M, 1.2B. */
	static String compact(long v)
	{
		if (v < 0)
		{
			return UNKNOWN;
		}
		if (v < 1_000)
		{
			return Long.toString(v);
		}
		if (v < 1_000_000)
		{
			return String.format(Locale.US, "%.1fK", v / 1_000.0);
		}
		if (v < 1_000_000_000)
		{
			return String.format(Locale.US, "%.1fM", v / 1_000_000.0);
		}
		return String.format(Locale.US, "%.1fB", v / 1_000_000_000.0);
	}

	/** "just now", "5m ago", "2h ago". */
	static String age(long ageMs)
	{
		long minutes = Math.max(0, ageMs) / 60_000;
		if (minutes < 1)
		{
			return "just now";
		}
		return minutes < 60 ? minutes + "m ago" : minutes / 60 + "h ago";
	}
}
