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

	private AccountDetector()
	{
	}

	/** The endpoint, or null when this client's HiscoreEndpoint lacks that name. */
	private static HiscoreEndpoint endpoint(String name)
	{
		try
		{
			return HiscoreEndpoint.valueOf(name);
		}
		catch (IllegalArgumentException missing)
		{
			return null;
		}
	}

	/**
	 * Normal first (almost everyone), then Ironman; the hardcore and ultimate
	 * hiscores are only asked when the account has an ironman rank.
	 *
	 * @param known per-session memory, keyed by {@link PlayerName#key}; updated on success
	 * @param force skip the remembered type and the lookup cache
	 */
	static CompletableFuture<Found> detect(LookupService lookups, String name, Map<String, HiscoreEndpoint> known, boolean force)
	{
		String key = PlayerName.key(name);
		HiscoreEndpoint remembered = force ? null : known.get(key);
		if (remembered != null)
		{
			return lookups.lookup(name, remembered, false)
				.thenApply(stats -> new Found(stats, remembered))
				.handle((found, err) -> err == null
					? CompletableFuture.completedFuture(found)
					: detectFresh(lookups, name, known, false))
				.thenCompose(f -> f);
		}
		return detectFresh(lookups, name, known, force);
	}

	private static CompletableFuture<Found> detectFresh(LookupService lookups, String name,
		Map<String, HiscoreEndpoint> known, boolean force)
	{
		HiscoreEndpoint normal = HiscoreEndpoint.NORMAL;
		return lookups.lookup(name, normal, force).thenCompose(normalStats ->
		{
			Found asNormal = new Found(normalStats, normal);
			HiscoreEndpoint iron = endpoint("IRONMAN");
			if (iron == null)
			{
				return CompletableFuture.completedFuture(asNormal);
			}
			return lookups.lookup(name, iron, force).handle((ironStats, err) ->
			{
				if (err != null)
				{
					return CompletableFuture.completedFuture(asNormal);
				}
				return narrowIronman(lookups, name, new Found(ironStats, iron), force);
			}).thenCompose(f -> f);
		}).thenApply(found ->
		{
			known.put(PlayerName.key(name), found.endpoint);
			return found;
		});
	}

	/** An ironman rank exists: see whether it is the hardcore or ultimate one. */
	private static CompletableFuture<Found> narrowIronman(LookupService lookups, String name, Found iron, boolean force)
	{
		List<HiscoreEndpoint> specific = new ArrayList<>();
		for (String n : new String[] {"HARDCORE_IRONMAN", "ULTIMATE_IRONMAN"})
		{
			HiscoreEndpoint ep = endpoint(n);
			if (ep != null)
			{
				specific.add(ep);
			}
		}
		return askSpecific(lookups, name, iron, specific, 0, force);
	}

	/** One request at a time: the next endpoint is only asked when the previous missed. */
	private static CompletableFuture<Found> askSpecific(LookupService lookups, String name, Found iron,
		List<HiscoreEndpoint> specific, int i, boolean force)
	{
		if (i >= specific.size())
		{
			return CompletableFuture.completedFuture(iron);
		}
		HiscoreEndpoint ep = specific.get(i);
		return lookups.lookup(name, ep, force)
			.<CompletableFuture<Found>>handle((stats, err) -> err == null
				? CompletableFuture.completedFuture(new Found(stats, ep))
				: askSpecific(lookups, name, iron, specific, i + 1, force))
			.thenCompose(f -> f);
	}
}
