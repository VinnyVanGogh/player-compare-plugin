package com.vinnyvangogh.playercompare;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The names a leaderboard can offer, built from the player's own friends list
 * and clan chat. Pure: the plugin reads the lists on the client thread and
 * hands the raw names here. Nothing here looks up anyone.
 */
final class Roster
{
	static final Roster EMPTY = new Roster(null, Collections.emptyList(), Collections.emptyList());

	/** The logged-in player's normalised name, or null before login. */
	final String self;
	final List<String> friends;
	final List<String> clan;

	private Roster(String self, List<String> friends, List<String> clan)
	{
		this.self = self;
		this.friends = friends;
		this.clan = clan;
	}

	static Roster of(String self, List<String> rawFriends, List<String> rawClan)
	{
		String me = PlayerName.normalize(self);
		return new Roster(me, clean(rawFriends, me), clean(rawClan, me));
	}

	/** Normalised, de-duplicated (case-insensitively), invalid names and the player themself dropped. */
	private static List<String> clean(List<String> raw, String self)
	{
		Set<String> seen = new HashSet<>();
		if (self != null)
		{
			seen.add(PlayerName.key(self));
		}
		List<String> out = new ArrayList<>();
		for (String r : raw)
		{
			String n = PlayerName.normalize(r);
			if (n != null && seen.add(PlayerName.key(n)))
			{
				out.add(n);
			}
		}
		return Collections.unmodifiableList(out);
	}

	/** The names for a source, friends before clan, without repeats, without the player. */
	List<String> names(SourceMode mode)
	{
		Set<String> seen = new HashSet<>();
		List<String> out = new ArrayList<>();
		if (mode != SourceMode.CLAN)
		{
			add(out, seen, friends);
		}
		if (mode != SourceMode.FRIENDS)
		{
			add(out, seen, clan);
		}
		return out;
	}

	private static void add(List<String> out, Set<String> seen, List<String> from)
	{
		for (String n : from)
		{
			if (seen.add(PlayerName.key(n)))
			{
				out.add(n);
			}
		}
	}
}
