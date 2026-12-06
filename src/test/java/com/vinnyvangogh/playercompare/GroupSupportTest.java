package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.runelite.client.hiscore.HiscoreSkill;
import org.junit.Test;

public class GroupSupportTest
{
	private static final long TTL = 600_000;
	private static final long SPACING = 1_100;

	private static PlayerStats stats(String name, long attackXp, long magicXp, long overallXp, long zulrahKc)
	{
		Map<HiscoreSkill, PlayerStats.Stat> map = new EnumMap<>(HiscoreSkill.class);
		map.put(HiscoreSkill.ATTACK, new PlayerStats.Stat(1, 70, attackXp));
		map.put(HiscoreSkill.MAGIC, new PlayerStats.Stat(1, 70, magicXp));
		map.put(HiscoreSkill.OVERALL, new PlayerStats.Stat(1, 140, overallXp));
		map.put(HiscoreSkill.ZULRAH, new PlayerStats.Stat(1, zulrahKc, -1));
		return new PlayerStats(name, map, 0);
	}

	@Test
	public void groupExperienceThrottlesOneAtATimeAndSumsSkillXpOnly()
	{
		LookupServiceTest.Manual clock = new LookupServiceTest.Manual();
		List<String> fetched = new ArrayList<>();
		LookupService lookups = new LookupService((name, ep) ->
		{
			fetched.add(name);
			if ("Alice".equals(name))
			{
				return stats(name, 1_000, 500, 1_500, 42);
			}
			if ("Bob".equals(name))
			{
				return stats(name, 2_000, 0, 2_000, 10);
			}
			return stats(name, 300, 700, 1_000, 5);
		}, clock, () -> clock.now, TTL, SPACING, 200);

		AtomicReference<Map<String, Long>> out = new AtomicReference<>();
		GroupSupport.groupExperience(lookups, Arrays.asList("Alice", "Bob", "Cara"), out::set);

		// Queued through LookupService: nothing runs concurrently.
		assertTrue(fetched.isEmpty());
		assertEquals(1, clock.tasks.size());
		assertNull(out.get());

		assertTrue(clock.runOne());
		assertEquals(Collections.singletonList("Alice"), fetched);
		assertNull(out.get());

		assertTrue(clock.runOne());
		assertEquals(Arrays.asList("Alice", "Bob"), fetched);
		assertNull(out.get());

		assertTrue(clock.runOne());
		assertEquals(Arrays.asList("Alice", "Bob", "Cara"), fetched);
		assertNotNull(out.get());
		assertEquals(Long.valueOf(3_300L), out.get().get("Attack"));
		assertEquals(Long.valueOf(1_200L), out.get().get("Magic"));
		assertEquals("only skills are summed (no Overall or bosses)", 2, out.get().size());
		for (int i = 1; i < clock.delays.size(); i++)
		{
			assertTrue("follow-up must wait at least spacingMs", clock.delays.get(i)[0] >= SPACING);
		}
	}

	@Test
	public void groupExperienceUsesLookupServiceCacheWithinTenMinutes()
	{
		LookupServiceTest.Manual clock = new LookupServiceTest.Manual();
		List<String> fetched = new ArrayList<>();
		LookupService lookups = new LookupService((name, ep) ->
		{
			fetched.add(name);
			return stats(name, 1_000, 250, 1_250, 0);
		}, clock, () -> clock.now, TTL, SPACING, 200);

		AtomicReference<Map<String, Long>> first = new AtomicReference<>();
		GroupSupport.groupExperience(lookups, Arrays.asList("Alice", "Bob"), first::set);
		clock.runAll();
		assertEquals(2, fetched.size());
		assertEquals(Long.valueOf(2_000L), first.get().get("Attack"));

		// Second call within TTL answers from cache with zero new fetches.
		clock.now += 60_000;
		AtomicReference<Map<String, Long>> second = new AtomicReference<>();
		GroupSupport.groupExperience(lookups, Arrays.asList("alice", "bob"), second::set);
		assertTrue(clock.tasks.isEmpty());
		assertEquals(2, fetched.size());
		assertEquals(first.get(), second.get());
	}

	@Test
	public void groupExperienceSkipsMissingPlayersAndReturnsNullWhenEmptyOrAllFail()
	{
		LookupServiceTest.Manual clock = new LookupServiceTest.Manual();
		LookupService lookups = new LookupService((name, ep) ->
		{
			if ("Ghost".equals(name))
			{
				throw new IOException("not on hiscores");
			}
			return stats(name, 5_000, 0, 5_000, 0);
		}, clock, () -> clock.now, TTL, SPACING, 200);

		AtomicReference<Map<String, Long>> empty = new AtomicReference<>(Collections.singletonMap("Attack", 1L));
		GroupSupport.groupExperience(lookups, Collections.emptyList(), empty::set);
		assertNull(empty.get());

		AtomicReference<Map<String, Long>> mixed = new AtomicReference<>();
		GroupSupport.groupExperience(lookups, Arrays.asList("Ghost", "Alice"), mixed::set);
		clock.runAll();
		assertEquals(Collections.singletonMap("Attack", 5_000L), mixed.get());

		AtomicReference<Map<String, Long>> allMissing = new AtomicReference<>(Collections.singletonMap("Attack", 1L));
		GroupSupport.groupExperience(lookups, Collections.singletonList("Ghost"), allMissing::set);
		clock.runAll();
		assertNull(allMissing.get());
	}
}
