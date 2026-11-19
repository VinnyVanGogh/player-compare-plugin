package com.vinnyvangogh.playercompare;

/** Who is ahead on one row. Pure. */
enum Comparison
{
	A_AHEAD,
	B_AHEAD,
	TIE,
	/** One or both values unknown: nothing honest to tint. */
	UNKNOWN;

	static Comparison of(long a, long b)
	{
		if (a < 0 || b < 0)
		{
			return UNKNOWN;
		}
		return a > b ? A_AHEAD : a < b ? B_AHEAD : TIE;
	}
}
