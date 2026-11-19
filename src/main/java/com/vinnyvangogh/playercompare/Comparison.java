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
