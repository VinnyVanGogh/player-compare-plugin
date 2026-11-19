package com.vinnyvangogh.playercompare;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.runelite.client.hiscore.HiscoreEndpoint;

/**
 * Finds which hiscores a player is on by asking the most specific first
 * (Ultimate, Hardcore, Ironman) and falling back to Normal. Every request goes
 * through {@link LookupService}, so the throttle and cache still apply, and the
 * winning result is already cached for the compare that follows. The answer
 * is remembered per name for the session.
 */
final class AccountDetector
{
	/** A player's stats and the hiscores they were found on. */
	static final class Found
	{
		final PlayerStats stats;
		final HiscoreEndpoint endpoint;

		Found(PlayerStats stats, HiscoreEndpoint endpoint)
		{
			this.stats = stats;
			this.endpoint = endpoint;
		}
	}

	private static final String[] ORDER = {"ULTIMATE_IRONMAN", "HARDCORE_IRONMAN", "IRONMAN", "NORMAL"};

	private AccountDetector()
	{
	}

	/** Most specific first; names this client's HiscoreEndpoint lacks are skipped. */
	static List<HiscoreEndpoint> order()
	{
		List<HiscoreEndpoint> list = new ArrayList<>();
		for (String n : ORDER)
		{
			try
			{
				list.add(HiscoreEndpoint.valueOf(n));
			}
			catch (IllegalArgumentException missing)
			{
				// not in this client version
			}
		}
		return list;
	}

	/**
	 * @param known per-session memory, keyed by {@link PlayerName#key}; updated on success
	 * @param force skip the remembered type and the lookup cache
	 */
	static CompletableFuture<Found> detect(LookupService lookups, String name, Map<String, HiscoreEndpoint> known, boolean force)
	{
		List<HiscoreEndpoint> tries = order();
		HiscoreEndpoint remembered = force ? null : known.get(PlayerName.key(name));
		if (remembered != null)
		{
			tries.remove(remembered);
			tries.add(0, remembered);
		}
		return attempt(lookups, name, tries, 0, known, force, null);
	}

	private static CompletableFuture<Found> attempt(LookupService lookups, String name, List<HiscoreEndpoint> tries,
		int i, Map<String, HiscoreEndpoint> known, boolean force, Throwable last)
	{
		if (i >= tries.size())
		{
			CompletableFuture<Found> none = new CompletableFuture<>();
			none.completeExceptionally(last != null ? last : new IllegalStateException("no hiscores"));
			return none;
		}
		HiscoreEndpoint ep = tries.get(i);
		return lookups.lookup(name, ep, force).handle((stats, err) ->
		{
			if (err == null)
			{
				known.put(PlayerName.key(name), ep);
				return CompletableFuture.completedFuture(new Found(stats, ep));
			}
			return attempt(lookups, name, tries, i + 1, known, force, err);
		}).thenCompose(f -> f);
	}
}
