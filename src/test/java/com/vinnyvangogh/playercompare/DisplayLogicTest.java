package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.client.hiscore.HiscoreSkill;
import org.junit.Test;

/** Comparison, colours, number formatting, metrics and stats: the pure display logic. */
public class DisplayLogicTest
{
	@Test
	public void comparisonPicksTheHigherAndNeverTintsUnknown()
	{
		assertEquals(Comparison.A_AHEAD, Comparison.of(10, 5));
		assertEquals(Comparison.B_AHEAD, Comparison.of(5, 10));
		assertEquals(Comparison.TIE, Comparison.of(7, 7));
		assertEquals(Comparison.TIE, Comparison.of(0, 0));
		assertEquals(Comparison.UNKNOWN, Comparison.of(-1, 5));
		assertEquals(Comparison.UNKNOWN, Comparison.of(5, -1));
		assertEquals(Comparison.UNKNOWN, Comparison.of(-1, -1));
	}

	@Test
	public void threeWayLeaderIsTheUniqueHighest()
	{
		assertEquals(0, Comparison.leader(30, 20, 10));
		assertEquals(1, Comparison.leader(10, 30, 20));
		assertEquals(2, Comparison.leader(10, 20, 30));
		assertEquals(1, Comparison.leader(10, 30));
	}

	@Test
	public void threeWayTieAtTheTopTintsNobody()
	{
		assertEquals(-1, Comparison.leader(7, 7, 7));
		assertEquals(-1, Comparison.leader(30, 30, 10));
		assertEquals(-1, Comparison.leader(10, 30, 30));
		assertEquals(-1, Comparison.leader(0, 0));
		// a tie below the top does not stop the leader
		assertEquals(0, Comparison.leader(30, 10, 10));
	}

	@Test
	public void unknownValuesNeverWinAndNeedTwoKnownToCompare()
	{
		assertEquals(-1, Comparison.leader(-1, -1, -1));
		assertEquals(-1, Comparison.leader(5, -1, -1));
		assertEquals(-1, Comparison.leader(-1, 5, -1));
		assertEquals(2, Comparison.leader(-1, 5, 9));
		assertEquals(-1, Comparison.leader(-1, 9, 9));
	}

	@Test
	public void shortHeadersAreFirstThreeLetters()
	{
		assertEquals("Zez", Comparison.shortName("Zezima"));
		assertEquals("Ab", Comparison.shortName("Ab"));
	}

	@Test
	public void eightPlayersGetDistinctColoursThenNone()
	{
		Set<Color> seen = new HashSet<>();
		for (int i = 0; i < Palette.MAX_COLOURED; i++)
		{
			Color c = Palette.colourFor(i);
			assertNotNull(c);
			assertTrue("duplicate colour at " + i, seen.add(c));
		}
		assertNull(Palette.colourFor(Palette.MAX_COLOURED));
		assertNull(Palette.colourFor(-1));
		assertEquals(Palette.colourFor(3), Palette.colourFor(3));
	}

	@Test
	public void rankShadeRunsFromTopToBottom()
	{
		assertEquals(Palette.rankShade(1, 20), Palette.rankShade(1, 1));
		assertNotEquals(Palette.rankShade(1, 20), Palette.rankShade(20, 20));
		assertEquals(Palette.rankShade(20, 20), Palette.rankShade(99, 20));
	}

	@Test
	public void numbersFormat()
	{
		assertEquals("?", Fmt.grouped(-1));
		assertEquals("1,234,567", Fmt.grouped(1_234_567));
		assertEquals("?", Fmt.compact(-1));
		assertEquals("950", Fmt.compact(950));
		assertEquals("12.3K", Fmt.compact(12_300));
		assertEquals("13.0M", Fmt.compact(13_034_431));
		assertEquals("2.1B", Fmt.compact(2_100_000_000L));
	}

	@Test
	public void ageText()
	{
		assertEquals("just now", Fmt.age(30_000));
		assertEquals("just now", Fmt.age(-5));
		assertEquals("5m ago", Fmt.age(5 * 60_000L));
		assertEquals("2h ago", Fmt.age(2 * 3_600_000L));
	}

	private static PlayerStats stats(Object... pairs)
	{
		Map<HiscoreSkill, PlayerStats.Stat> m = new EnumMap<>(HiscoreSkill.class);
		for (int i = 0; i < pairs.length; i += 4)
		{
			m.put((HiscoreSkill) pairs[i],
				new PlayerStats.Stat((long) (int) pairs[i + 1], (long) (int) pairs[i + 2], (long) (int) pairs[i + 3]));
		}
		return new PlayerStats("P", m, 0);
	}

	@Test
	public void skillsScoreByExperienceOthersByCount()
	{
		PlayerStats s = stats(HiscoreSkill.ATTACK, 5, 99, 13_000_000, HiscoreSkill.ZULRAH, 9, 250, -1);
		assertEquals(13_000_000, s.score(HiscoreSkill.ATTACK));
		assertEquals(99, s.level(HiscoreSkill.ATTACK));
		assertEquals(250, s.score(HiscoreSkill.ZULRAH));
	}

	@Test
	public void missingAndNegativeValuesAreUnknown()
	{
		PlayerStats s = stats(HiscoreSkill.ZULRAH, -1, -1, -1);
		assertEquals(PlayerStats.UNKNOWN, s.score(HiscoreSkill.ZULRAH));
		assertEquals(PlayerStats.UNKNOWN, s.score(HiscoreSkill.VORKATH));
		assertEquals(PlayerStats.UNKNOWN, new PlayerStats("e", Collections.emptyMap(), 0).score(HiscoreSkill.ATTACK));
	}

	@Test
	public void combatLevelNeedsAllSevenSkills()
	{
		PlayerStats maxed = stats(
			HiscoreSkill.ATTACK, 1, 99, 1, HiscoreSkill.STRENGTH, 1, 99, 1, HiscoreSkill.DEFENCE, 1, 99, 1,
			HiscoreSkill.HITPOINTS, 1, 99, 1, HiscoreSkill.MAGIC, 1, 99, 1, HiscoreSkill.RANGED, 1, 99, 1,
			HiscoreSkill.PRAYER, 1, 99, 1);
		assertEquals(126, maxed.combatLevel());
		assertEquals(PlayerStats.UNKNOWN, stats(HiscoreSkill.ATTACK, 1, 99, 1).combatLevel());
	}

	@Test
	public void metricsAreGroupedAndDisplayed()
	{
		List<Metric> skills = Metric.in(Metric.Category.SKILLS);
		assertTrue(skills.contains(Metric.COMBAT));
		assertTrue(skills.stream().anyMatch(m -> m.skill == HiscoreSkill.OVERALL));
		assertTrue(Metric.in(Metric.Category.BOSSES).stream().anyMatch(m -> m.skill == HiscoreSkill.ZULRAH));

		PlayerStats s = stats(HiscoreSkill.ATTACK, 5, 99, 13_034_431, HiscoreSkill.ZULRAH, 9, 1250, -1);
		Metric attack = skills.stream().filter(m -> m.skill == HiscoreSkill.ATTACK).findFirst().get();
		assertEquals("99 (13.0M)", attack.display(s));
		Metric zulrah = Metric.in(Metric.Category.BOSSES).stream()
			.filter(m -> m.skill == HiscoreSkill.ZULRAH).findFirst().get();
		assertEquals("1,250", zulrah.display(s));
		assertEquals("?", zulrah.display(stats()));
		assertEquals("?", Metric.COMBAT.display(s));
	}

	@Test
	public void worstIsNeverTheWord()
	{
		for (Metric.Category c : Metric.Category.values())
		{
			assertTrue(!c.label.toLowerCase().contains("worst"));
		}
		assertTrue(Arrays.stream(SourceMode.values()).noneMatch(m -> m.toString().toLowerCase().contains("worst")));
	}
}
