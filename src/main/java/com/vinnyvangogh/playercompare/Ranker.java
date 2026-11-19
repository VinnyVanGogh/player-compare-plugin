package com.vinnyvangogh.playercompare;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Orders players for one metric. Pure. */
final class Ranker
{
	/** Rank of a player whose value is unknown. */
	static final int UNRANKED = 0;

	static final class Entry
	{
		final String player;
		final long value;

		Entry(String player, long value)
		{
			this.player = player;
			this.value = value;
		}
	}

	static final class Ranked
	{
		final String player;
		final long value;
		/** 1-based; equal values share a rank (1, 1, 3). {@link #UNRANKED} when the value is unknown. */
		final int rank;

		Ranked(String player, long value, int rank)
		{
			this.player = player;
			this.value = value;
			this.rank = rank;
		}
	}

	private Ranker()
	{
	}

	/** Highest first. Ties keep input order; unknown values go last and take no rank. */
	static List<Ranked> rank(List<Entry> entries)
	{
		List<Entry> sorted = new ArrayList<>(entries);
		sorted.sort(Comparator.comparingLong((Entry e) -> e.value < 0 ? Long.MIN_VALUE : e.value).reversed());

		List<Ranked> out = new ArrayList<>(sorted.size());
		int rank = 0;
		long previous = Long.MIN_VALUE;
		for (int i = 0; i < sorted.size(); i++)
		{
			Entry e = sorted.get(i);
			if (e.value < 0)
			{
				out.add(new Ranked(e.player, PlayerStats.UNKNOWN, UNRANKED));
				continue;
			}
			if (i == 0 || e.value != previous)
			{
				rank = i + 1;
			}
			previous = e.value;
			out.add(new Ranked(e.player, e.value, rank));
		}
		return out;
	}
}
