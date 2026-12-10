package com.vinnyvangogh.playercompare;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreSkill;

/**
 * Finds which hiscores a player is actively on by comparing overall XP across
 * endpoints: a specific endpoint counts only when its overall XP matches the
 * general one's (so a dead HCIM's frozen entry resolves to Ironman (was HCIM)
 * and a de-ironed player's frozen ironman entry resolves to Normal). Every
 * request goes through {@link LookupService}, and the detected status expires
 * with the lookup cache's TTL rather than living forever.
 */
final class AccountDetector
{
	static final String FORMER_HCIM_LABEL = "Ironman (was HCIM)";

	/** Account type plus whether a current Ironman used to be a Hardcore Ironman. */
	static final class Status
	{
		final HiscoreEndpoint endpoint;
		final boolean formerHardcore;

		Status(HiscoreEndpoint endpoint, boolean formerHardcore)
		{
			this.endpoint = endpoint;
			this.formerHardcore = formerHardcore && endpoint == HiscoreEndpoint.IRONMAN;
		}

		static Status of(HiscoreEndpoint endpoint)
		{
			return new Status(endpoint, false);
		}

		/** Maps the OSRS account-type varbit (1777) and optional HCIM-dead varbit (5403) without any network request. */
		static Status fromVarbit(int accountType)
		{
			return fromVarbit(accountType, 0);
		}

		static Status fromVarbit(int accountType, int hardcoreDead)
		{
			switch (accountType)
			{
				case 1:
					return new Status(HiscoreEndpoint.IRONMAN, hardcoreDead != 0);
				case 2:
					return new Status(HiscoreEndpoint.ULTIMATE_IRONMAN, false);
				case 3:
					return new Status(HiscoreEndpoint.HARDCORE_IRONMAN, false);
				default:
					return new Status(HiscoreEndpoint.NORMAL, false);
			}
		}

		String label()
		{
			if (endpoint == HiscoreEndpoint.IRONMAN && formerHardcore)
			{
				return FORMER_HCIM_LABEL;
			}
			return labelFor(endpoint);
		}

		@Override
		public boolean equals(Object o)
		{
			if (this == o)
			{
				return true;
			}
			if (!(o instanceof Status))
			{
				return false;
			}
			Status other = (Status) o;
			return formerHardcore == other.formerHardcore && endpoint == other.endpoint;
		}

		@Override
		public int hashCode()
		{
			return Objects.hash(endpoint, formerHardcore);
		}
	}

	/** A player's stats and the active account status they were detected as. */
	static final class Found
	{
		final PlayerStats stats;
		final HiscoreEndpoint endpoint;
		final boolean formerHardcore;

		Found(PlayerStats stats, HiscoreEndpoint endpoint)
		{
			this(stats, endpoint, false);
		}

		Found(PlayerStats stats, HiscoreEndpoint endpoint, boolean formerHardcore)
		{
			this.stats = stats;
			this.endpoint = endpoint;
			this.formerHardcore = formerHardcore && endpoint == HiscoreEndpoint.IRONMAN;
		}

		Status status()
		{
			return new Status(endpoint, formerHardcore);
		}

		String statusLabel()
		{
			return status().label();
		}
	}

	/**
	 * Bounded, TTL-expiring cache of detected account statuses. Shares the same
	 * clock and TTL as {@link LookupService} so status re-detects once the cache
	 * expires instead of being remembered forever.
	 */
	static final class Cache
	{
		private static final int DEFAULT_MAX = 200;

		private static final class Cached
		{
			final Status status;
			final long detectedAtMs;

			Cached(Status status, long detectedAtMs)
			{
				this.status = status;
				this.detectedAtMs = detectedAtMs;
			}
		}

		private final Map<String, Cached> entries;
		private final Map<String, CompletableFuture<Found>> inFlight = new HashMap<>();

		Cache()
		{
			this(DEFAULT_MAX);
		}

		Cache(int maxEntries)
		{
			this.entries = new LinkedHashMap<String, Cached>(16, 0.75f, true)
			{
				@Override
				protected boolean removeEldestEntry(Map.Entry<String, Cached> eldest)
				{
					return size() > maxEntries;
				}
			};
		}

		synchronized Status getFresh(String key, long nowMs, long ttlMs)
		{
			Cached e = entries.get(key);
			if (e == null || nowMs - e.detectedAtMs >= ttlMs)
			{
				return null;
			}
			return e.status;
		}

		/** Removes an expired entry if present, returning true when one was evicted. */
		synchronized boolean evictIfExpired(String key, long nowMs, long ttlMs)
		{
			Cached e = entries.get(key);
			if (e != null && nowMs - e.detectedAtMs >= ttlMs)
			{
				entries.remove(key);
				return true;
			}
			return false;
		}

		synchronized void put(String key, Status status, long detectedAtMs)
		{
			entries.put(key, new Cached(status, detectedAtMs));
		}

		synchronized CompletableFuture<Found> getInFlight(String key)
		{
			return inFlight.get(key);
		}

		synchronized void putInFlight(String key, CompletableFuture<Found> future)
		{
			inFlight.put(key, future);
		}

		synchronized void clearInFlight(String key, CompletableFuture<Found> future)
		{
			inFlight.remove(key, future);
		}

		synchronized void clear()
		{
			entries.clear();
			inFlight.clear();
		}
	}

	private AccountDetector()
	{
	}

	static String labelFor(HiscoreEndpoint e)
	{
		switch (e.name())
		{
			case "HARDCORE_IRONMAN":
				return "Hardcore Ironman";
			case "ULTIMATE_IRONMAN":
				return "Ultimate Ironman";
			default:
				String lower = e.name().toLowerCase(Locale.ROOT).replace('_', ' ');
				return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
		}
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
	 * A specific endpoint (HCIM/UIM over Ironman, or Ironman over Normal) counts
	 * only when its overall XP equals the general endpoint's overall XP. When the
	 * general endpoint itself is unranked on overall (below rank threshold), there
	 * is no divergence evidence so the specific endpoint still counts.
	 */
	static boolean overallMatches(PlayerStats specific, PlayerStats general)
	{
		long specXp = specific.score(HiscoreSkill.OVERALL);
		long genXp = general.score(HiscoreSkill.OVERALL);
		if (specXp >= 0 && genXp >= 0)
		{
			return specXp == genXp;
		}
		return genXp < 0;
	}

	/**
	 * Detects a player's active account status, reusing a fresh cached detection
	 * (within {@link LookupService#ttlMs()}) unless {@code force} is true.
	 */
	static CompletableFuture<Found> detect(LookupService lookups, String name, Cache cache, boolean force)
	{
		String key = PlayerName.key(name);
		boolean forceEndpoints = force;
		if (!force && cache != null)
		{
			Status fresh = cache.getFresh(key, lookups.nowMs(), lookups.ttlMs());
			if (fresh != null)
			{
				Optional<PlayerStats> hit = lookups.cached(name, fresh.endpoint);
				if (hit.isPresent())
				{
					return CompletableFuture.completedFuture(new Found(hit.get(), fresh.endpoint, fresh.formerHardcore));
				}
			}
			// If a previous detection expired, force fresh reads across all endpoints
			// so staggered cache expirations cannot compare stale XP against fresh XP.
			if (cache.evictIfExpired(key, lookups.nowMs(), lookups.ttlMs()))
			{
				forceEndpoints = true;
			}
			CompletableFuture<Found> pending = cache.getInFlight(key);
			if (pending != null)
			{
				return pending;
			}
		}

		CompletableFuture<Found> result = detectFresh(lookups, name, cache, forceEndpoints);
		if (!force && cache != null)
		{
			cache.putInFlight(key, result);
			result.whenComplete((v, err) -> cache.clearInFlight(key, result));
		}
		return result;
	}

	private static CompletableFuture<Found> detectFresh(LookupService lookups, String name,
		Cache cache, boolean force)
	{
		HiscoreEndpoint normal = HiscoreEndpoint.NORMAL;
		return lookups.lookup(name, normal, force).thenCompose(normalStats ->
		{
			Found asNormal = new Found(normalStats, normal, false);
			HiscoreEndpoint iron = endpoint("IRONMAN");
			if (iron == null)
			{
				return CompletableFuture.completedFuture(asNormal);
			}
			return lookups.lookup(name, iron, force).handle((ironStats, err) ->
			{
				if (err != null || !overallMatches(ironStats, normalStats))
				{
					// Not on ironman hiscores, or frozen ironman XP != normal XP (de-ironed).
					return CompletableFuture.completedFuture(asNormal);
				}
				return narrowIronman(lookups, name, new Found(ironStats, iron, false), force);
			}).thenCompose(f -> f).thenApply(found ->
			{
				if (cache != null)
				{
					long detectedAt = Math.min(normalStats.fetchedAtMs(), found.stats.fetchedAtMs());
					cache.put(PlayerName.key(name), found.status(), detectedAt);
				}
				return found;
			});
		});
	}

	/**
	 * An active ironman rank exists (iron overall == normal overall): check
	 * Hardcore and Ultimate hiscores, requiring their overall XP to match the
	 * Ironman total so frozen dead-HCIM / downgraded-UIM entries do not win.
	 */
	private static CompletableFuture<Found> narrowIronman(LookupService lookups, String name, Found iron, boolean force)
	{
		HiscoreEndpoint hc = endpoint("HARDCORE_IRONMAN");
		if (hc != null)
		{
			return lookups.lookup(name, hc, force).<CompletableFuture<Found>>handle((hcStats, err) ->
			{
				if (err == null)
				{
					if (overallMatches(hcStats, iron.stats))
					{
						return CompletableFuture.completedFuture(new Found(hcStats, hc, false));
					}
					// Frozen HCIM entry with lower XP than current Ironman: dead HCIM.
					return CompletableFuture.completedFuture(new Found(iron.stats, iron.endpoint, true));
				}
				return checkUltimate(lookups, name, iron, force);
			}).thenCompose(f -> f);
		}
		return checkUltimate(lookups, name, iron, force);
	}

	private static CompletableFuture<Found> checkUltimate(LookupService lookups, String name, Found iron, boolean force)
	{
		HiscoreEndpoint uim = endpoint("ULTIMATE_IRONMAN");
		if (uim == null)
		{
			return CompletableFuture.completedFuture(iron);
		}
		return lookups.lookup(name, uim, force).handle((uimStats, err) ->
		{
			if (err == null && overallMatches(uimStats, iron.stats))
			{
				return new Found(uimStats, uim, false);
			}
			return iron;
		});
	}
}
