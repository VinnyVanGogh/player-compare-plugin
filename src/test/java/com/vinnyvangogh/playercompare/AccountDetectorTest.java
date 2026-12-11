package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreSkill;
import org.junit.Test;

public class AccountDetectorTest
{
	private static final long TTL_MS = 600_000L;

	private final List<String> asked = new ArrayList<>();
	private long now = 1_000_000L;

	private static PlayerStats statsWithOverallXp(String name, long overallXp)
	{
		Map<HiscoreSkill, PlayerStats.Stat> map = new EnumMap<>(HiscoreSkill.class);
		map.put(HiscoreSkill.OVERALL, new PlayerStats.Stat(1000, 1500, overallXp));
		return new PlayerStats(name, map, 0);
	}

	private LookupService service(Map<HiscoreEndpoint, PlayerStats> byEndpoint)
	{
		return new LookupService((name, ep) ->
		{
			asked.add(ep.name());
			PlayerStats s = byEndpoint.get(ep);
			if (s == null)
			{
				throw new IOException("404");
			}
			return s;
		}, (task, delay) -> task.run(), () -> now, TTL_MS, 0, 20);
	}

	private LookupService service(HiscoreEndpoint... listedOn)
	{
		Map<HiscoreEndpoint, PlayerStats> map = new EnumMap<>(HiscoreEndpoint.class);
		for (HiscoreEndpoint ep : listedOn)
		{
			map.put(ep, statsWithOverallXp("PlayerA", 5_000_000L));
		}
		return service(map);
	}

	@Test
	public void normalAccountIsTwoCalls() throws Exception
	{
		AccountDetector.Cache cache = new AccountDetector.Cache();
		AccountDetector.Found f = AccountDetector.detect(service(HiscoreEndpoint.NORMAL), "PlayerA", cache, false).get();
		assertEquals(HiscoreEndpoint.NORMAL, f.endpoint);
		assertFalse(f.formerHardcore);
		assertEquals("Normal", f.statusLabel());
		assertEquals(Arrays.asList("NORMAL", "IRONMAN"), asked);
	}

	@Test
	public void plainIronmanStopsAfterTheHardcoreAndUltimateMiss() throws Exception
	{
		AccountDetector.Found f = AccountDetector.detect(
			service(HiscoreEndpoint.NORMAL, HiscoreEndpoint.IRONMAN), "PlayerA", new AccountDetector.Cache(), false).get();
		assertEquals(HiscoreEndpoint.IRONMAN, f.endpoint);
		assertFalse(f.formerHardcore);
		assertEquals("Ironman", f.statusLabel());
		assertEquals(Arrays.asList("NORMAL", "IRONMAN", "HARDCORE_IRONMAN", "ULTIMATE_IRONMAN"), asked);
	}

	@Test
	public void liveHardcoreIronmanMatchesIronmanOverallXp() throws Exception
	{
		Map<HiscoreEndpoint, PlayerStats> eps = new EnumMap<>(HiscoreEndpoint.class);
		eps.put(HiscoreEndpoint.NORMAL, statsWithOverallXp("LiveHC", 12_000_000L));
		eps.put(HiscoreEndpoint.IRONMAN, statsWithOverallXp("LiveHC", 12_000_000L));
		eps.put(HiscoreEndpoint.HARDCORE_IRONMAN, statsWithOverallXp("LiveHC", 12_000_000L));

		AccountDetector.Found f = AccountDetector.detect(service(eps), "LiveHC", new AccountDetector.Cache(), false).get();
		assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, f.endpoint);
		assertFalse(f.formerHardcore);
		assertEquals("Hardcore Ironman", f.statusLabel());
		assertEquals(Arrays.asList("NORMAL", "IRONMAN", "HARDCORE_IRONMAN"), asked);
	}

	@Test
	public void deadHardcoreIronmanResolvesToIronmanWasHcim() throws Exception
	{
		Map<HiscoreEndpoint, PlayerStats> eps = new EnumMap<>(HiscoreEndpoint.class);
		eps.put(HiscoreEndpoint.NORMAL, statsWithOverallXp("DeadHC", 15_000_000L));
		eps.put(HiscoreEndpoint.IRONMAN, statsWithOverallXp("DeadHC", 15_000_000L));
		// Frozen HCIM entry from before death
		eps.put(HiscoreEndpoint.HARDCORE_IRONMAN, statsWithOverallXp("DeadHC", 8_000_000L));

		AccountDetector.Found f = AccountDetector.detect(service(eps), "DeadHC", new AccountDetector.Cache(), false).get();
		assertEquals(HiscoreEndpoint.IRONMAN, f.endpoint);
		assertTrue(f.formerHardcore);
		assertEquals("Ironman (was HCIM)", f.statusLabel());
		assertEquals(15_000_000L, f.stats.score(HiscoreSkill.OVERALL));
		assertEquals(Arrays.asList("NORMAL", "IRONMAN", "HARDCORE_IRONMAN"), asked);
	}

	@Test
	public void deIronedAccountResolvesToNormal() throws Exception
	{
		Map<HiscoreEndpoint, PlayerStats> eps = new EnumMap<>(HiscoreEndpoint.class);
		eps.put(HiscoreEndpoint.NORMAL, statsWithOverallXp("ExIron", 25_000_000L));
		// Frozen ironman entry from before de-ironing
		eps.put(HiscoreEndpoint.IRONMAN, statsWithOverallXp("ExIron", 10_000_000L));
		eps.put(HiscoreEndpoint.HARDCORE_IRONMAN, statsWithOverallXp("ExIron", 10_000_000L));

		AccountDetector.Found f = AccountDetector.detect(service(eps), "ExIron", new AccountDetector.Cache(), false).get();
		assertEquals(HiscoreEndpoint.NORMAL, f.endpoint);
		assertFalse(f.formerHardcore);
		assertEquals("Normal", f.statusLabel());
		assertEquals(25_000_000L, f.stats.score(HiscoreSkill.OVERALL));
		assertEquals(Arrays.asList("NORMAL", "IRONMAN"), asked);
	}

	@Test
	public void liveUltimateIronmanMatchesIronmanOverallXp() throws Exception
	{
		Map<HiscoreEndpoint, PlayerStats> eps = new EnumMap<>(HiscoreEndpoint.class);
		eps.put(HiscoreEndpoint.NORMAL, statsWithOverallXp("LiveUIM", 9_000_000L));
		eps.put(HiscoreEndpoint.IRONMAN, statsWithOverallXp("LiveUIM", 9_000_000L));
		eps.put(HiscoreEndpoint.ULTIMATE_IRONMAN, statsWithOverallXp("LiveUIM", 9_000_000L));

		AccountDetector.Found f = AccountDetector.detect(service(eps), "LiveUIM", new AccountDetector.Cache(), false).get();
		assertEquals(HiscoreEndpoint.ULTIMATE_IRONMAN, f.endpoint);
		assertFalse(f.formerHardcore);
		assertEquals("Ultimate Ironman", f.statusLabel());
		assertEquals(Arrays.asList("NORMAL", "IRONMAN", "HARDCORE_IRONMAN", "ULTIMATE_IRONMAN"), asked);
	}

	@Test
	public void downgradedUltimateIronmanResolvesToIronman() throws Exception
	{
		Map<HiscoreEndpoint, PlayerStats> eps = new EnumMap<>(HiscoreEndpoint.class);
		eps.put(HiscoreEndpoint.NORMAL, statsWithOverallXp("ExUIM", 9_000_000L));
		eps.put(HiscoreEndpoint.IRONMAN, statsWithOverallXp("ExUIM", 9_000_000L));
		eps.put(HiscoreEndpoint.ULTIMATE_IRONMAN, statsWithOverallXp("ExUIM", 4_000_000L));

		AccountDetector.Found f = AccountDetector.detect(service(eps), "ExUIM", new AccountDetector.Cache(), false).get();
		assertEquals(HiscoreEndpoint.IRONMAN, f.endpoint);
		assertFalse(f.formerHardcore);
		assertEquals(9_000_000L, f.stats.score(HiscoreSkill.OVERALL));
	}

	@Test
	public void freshCacheAnswersWithZeroRequestsAndRedetectsWhenExpired() throws Exception
	{
		Map<HiscoreEndpoint, PlayerStats> eps = new EnumMap<>(HiscoreEndpoint.class);
		eps.put(HiscoreEndpoint.NORMAL, statsWithOverallXp("HcPlayer", 10_000_000L));
		eps.put(HiscoreEndpoint.IRONMAN, statsWithOverallXp("HcPlayer", 10_000_000L));
		eps.put(HiscoreEndpoint.HARDCORE_IRONMAN, statsWithOverallXp("HcPlayer", 10_000_000L));

		LookupService ls = service(eps);
		AccountDetector.Cache cache = new AccountDetector.Cache();

		AccountDetector.Found first = AccountDetector.detect(ls, "HcPlayer", cache, false).get();
		assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, first.endpoint);
		int callsAfterFirst = asked.size();

		// Within 10-minute TTL: cached detection answers with zero additional requests.
		now += TTL_MS - 1_000L;
		AccountDetector.Found second = AccountDetector.detect(ls, "HcPlayer", cache, false).get();
		assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, second.endpoint);
		assertEquals(callsAfterFirst, asked.size());

		// Player dies as HCIM and gains XP on Ironman/Normal; once cache expires, status re-detects.
		eps.put(HiscoreEndpoint.NORMAL, statsWithOverallXp("HcPlayer", 10_500_000L));
		eps.put(HiscoreEndpoint.IRONMAN, statsWithOverallXp("HcPlayer", 10_500_000L));
		now += 1_000L;

		AccountDetector.Found afterExpiry = AccountDetector.detect(ls, "HcPlayer", cache, false).get();
		assertEquals(HiscoreEndpoint.IRONMAN, afterExpiry.endpoint);
		assertTrue(afterExpiry.formerHardcore);
		assertEquals("Ironman (was HCIM)", afterExpiry.statusLabel());
		assertEquals(10_500_000L, afterExpiry.stats.score(HiscoreSkill.OVERALL));
	}

	@Test
	public void varbitMapsAccountTypesWithoutNetworkRequests()
	{
		assertEquals(HiscoreEndpoint.NORMAL, AccountDetector.Status.fromVarbit(0).endpoint);
		assertEquals("Normal", AccountDetector.Status.fromVarbit(0).label());

		assertEquals(HiscoreEndpoint.IRONMAN, AccountDetector.Status.fromVarbit(1).endpoint);
		assertFalse(AccountDetector.Status.fromVarbit(1).formerHardcore);
		assertEquals("Ironman", AccountDetector.Status.fromVarbit(1).label());

		AccountDetector.Status deadHc = AccountDetector.Status.fromVarbit(1, 1);
		assertEquals(HiscoreEndpoint.IRONMAN, deadHc.endpoint);
		assertTrue(deadHc.formerHardcore);
		assertEquals("Ironman (was HCIM)", deadHc.label());

		assertEquals(HiscoreEndpoint.ULTIMATE_IRONMAN, AccountDetector.Status.fromVarbit(2).endpoint);
		assertEquals("Ultimate Ironman", AccountDetector.Status.fromVarbit(2).label());

		assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, AccountDetector.Status.fromVarbit(3).endpoint);
		assertEquals("Hardcore Ironman", AccountDetector.Status.fromVarbit(3).label());

		assertEquals(HiscoreEndpoint.NORMAL, AccountDetector.Status.fromVarbit(4).endpoint);
	}

	@Test
	public void failsWhenNoHiscoresHaveThem()
	{
		CompletableFuture<AccountDetector.Found> f = AccountDetector.detect(
			service(), "Nobody", new AccountDetector.Cache(), false);
		assertTrue(f.isCompletedExceptionally());
		assertEquals(Collections.singletonList("NORMAL"), asked);
	}
}
