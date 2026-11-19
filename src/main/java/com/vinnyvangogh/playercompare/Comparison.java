package com.vinnyvangogh.playercompare;

/** Who is ahead on one row. Pure. */
enum Comparison
{
	A_AHEAD,
	B_AHEAD,
	TIE,
	/** One or both values unknown: nothing honest to tint. */
	UNKNOWN;

	/** Index of the single highest known score, or -1 when tied at the top, fewer than two are known, or none. Negative = unknown. */
	static int leader(long... scores)
	{
		int best = -1;
		int known = 0;
		boolean tied = false;
		for (int i = 0; i < scores.length; i++)
		{
			if (scores[i] < 0)
			{
				continue;
			}
			known++;
			if (best < 0 || scores[i] > scores[best])
			{
				best = i;
				tied = false;
			}
			else if (scores[i] == scores[best])
			{
				tied = true;
			}
		}
		return known < 2 || tied ? -1 : best;
	}

	/** True when player 0 has a known score and some other player's known score is higher. */
	static boolean behind(long... scores)
	{
		if (scores.length < 2 || scores[0] < 0)
		{
			return false;
		}
		for (int i = 1; i < scores.length; i++)
		{
			if (scores[i] > scores[0])
			{
				return true;
			}
		}
		return false;
	}

	/** True when player 0 has a known score strictly above every other known score, and at least one other is known. */
	static boolean ahead(long... scores)
	{
		if (scores.length < 2 || scores[0] < 0)
		{
			return false;
		}
		boolean other = false;
		for (int i = 1; i < scores.length; i++)
		{
			if (scores[i] >= scores[0])
			{
				return false;
			}
			other |= scores[i] >= 0;
		}
		return other;
	}

	/** Short column header: the first three characters of the name. */
	static String shortName(String name)
	{
		return name.length() <= 3 ? name : name.substring(0, 3);
	}

	static Comparison of(long a, long b)
	{
		if (a < 0 || b < 0)
		{
			return UNKNOWN;
		}
		return a > b ? A_AHEAD : a < b ? B_AHEAD : TIE;
	}
}
