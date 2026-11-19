package com.vinnyvangogh.playercompare;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import net.runelite.api.Experience;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;

/**
 * One player's hiscores at one moment. Immutable; replaced, never edited.
 * Everything unknown (unranked, or below the hiscores' threshold) is
 * {@link #UNKNOWN}, shown as "?".
 */
final class PlayerStats
{
	static final long UNKNOWN = -1;

	/** One hiscores row. Skills: level and xp. Bosses and activities: the count is in {@code level}. */
	static final class Stat
	{
		final long rank;
		final long level;
		final long xp;

		Stat(long rank, long level, long xp)
		{
			this.rank = rank;
			this.level = level;
			this.xp = xp;
		}
	}

	private final String name;
	private final Map<HiscoreSkill, Stat> stats;
	private final long fetchedAtMs;

	PlayerStats(String name, Map<HiscoreSkill, Stat> stats, long fetchedAtMs)
	{
		this.name = name;
		this.stats = stats.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(new EnumMap<>(stats));
		this.fetchedAtMs = fetchedAtMs;
	}

	String name()
	{
		return name;
	}

	long fetchedAtMs()
	{
		return fetchedAtMs;
	}

	/** The same stats, stamped with the time they were fetched. */
	PlayerStats at(long fetchedAtMs)
	{
		return new PlayerStats(name, stats, fetchedAtMs);
	}

	/** Experience for skills (it separates two level-99s), the count for everything else. */
	long score(HiscoreSkill skill)
	{
		Stat s = stats.get(skill);
		if (s == null)
		{
			return UNKNOWN;
		}
		long v = usesXp(skill) ? s.xp : s.level;
		return v < 0 ? UNKNOWN : v;
	}

	/** Skills and the overall total are ranked by xp; bosses and activities by count. */
	static boolean usesXp(HiscoreSkill skill)
	{
		return skill.getType() == HiscoreSkillType.SKILL || skill.getType() == HiscoreSkillType.OVERALL;
	}

	/** The level shown beside a skill's xp, or UNKNOWN. */
	long level(HiscoreSkill skill)
	{
		Stat s = stats.get(skill);
		return s == null || s.level < 0 ? UNKNOWN : s.level;
	}

	/** Combat level worked out from the seven combat skills, or UNKNOWN if any is missing. */
	long combatLevel()
	{
		long att = level(HiscoreSkill.ATTACK);
		long str = level(HiscoreSkill.STRENGTH);
		long def = level(HiscoreSkill.DEFENCE);
		long hp = level(HiscoreSkill.HITPOINTS);
		long mag = level(HiscoreSkill.MAGIC);
		long rng = level(HiscoreSkill.RANGED);
		long pray = level(HiscoreSkill.PRAYER);
		if (att < 0 || str < 0 || def < 0 || hp < 0 || mag < 0 || rng < 0 || pray < 0)
		{
			return UNKNOWN;
		}
		return Experience.getCombatLevel((int) att, (int) str, (int) def, (int) hp, (int) mag, (int) rng, (int) pray);
	}
}
