package com.vinnyvangogh.playercompare;

import java.util.EnumMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/**
 * The account's levels and experience, read once and then held.
 *
 * <p>Immutable. Rebuilt on the events that can change it and published as a
 * whole, so anything rendering sees a consistent set rather than a mix of two
 * moments.
 *
 * <p><b>Boosted versus real.</b> {@code getBoostedSkillLevel} is what the
 * stats tab shows right now, potion included; {@code getRealSkillLevel} is
 * what the account actually is. Requirements are checked against the real
 * level except where the game explicitly allows a boost, and getting this
 * backwards produces a plugin that says you qualify for something you do not.
 * Both are kept here so a caller has to choose rather than guess.
 */
final class StatSnapshot
{
	private final Map<Skill, Integer> realLevels = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> boostedLevels = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> experience = new EnumMap<>(Skill.class);

	private StatSnapshot()
	{
	}

	/**
	 * Reads every skill from the client.
	 *
	 * <p><b>Must run on the client thread.</b> Call it from a tick or a
	 * {@code StatChanged} handler, never from an overlay.
	 */
	static StatSnapshot of(Client client)
	{
		final StatSnapshot snapshot = new StatSnapshot();
		for (Skill skill : Skill.values())
		{
			snapshot.realLevels.put(skill, client.getRealSkillLevel(skill));
			snapshot.boostedLevels.put(skill, client.getBoostedSkillLevel(skill));
			snapshot.experience.put(skill, client.getSkillExperience(skill));
		}
		return snapshot;
	}

	/** The account's actual level, ignoring any boost. */
	int realLevel(Skill skill)
	{
		return realLevels.getOrDefault(skill, 1);
	}

	/** The level right now, potions and drains included. */
	int boostedLevel(Skill skill)
	{
		return boostedLevels.getOrDefault(skill, 1);
	}

	int experience(Skill skill)
	{
		return experience.getOrDefault(skill, 0);
	}

	/**
	 * Experience still needed to reach {@code targetLevel}, or 0 if already
	 * there.
	 *
	 * <p>Uses the client's own {@link Experience} table rather than a copy of
	 * it. A second table in this repo is a second table to get wrong, and this
	 * one is already correct.
	 */
	int experienceToLevel(Skill skill, int targetLevel)
	{
		final int capped = Math.min(targetLevel, Experience.MAX_VIRT_LEVEL);
		final int needed = Experience.getXpForLevel(capped) - experience(skill);
		return Math.max(0, needed);
	}

	/**
	 * How far through the current level this skill is, as 0..1.
	 *
	 * <p>At and past the last real level there is no next level to be partway
	 * to, so this reports 1 rather than dividing by a span that does not
	 * exist.
	 */
	double levelProgress(Skill skill)
	{
		final int level = realLevel(skill);
		if (level >= Experience.MAX_REAL_LEVEL)
		{
			return 1;
		}

		final int start = Experience.getXpForLevel(level);
		final int end = Experience.getXpForLevel(level + 1);
		final int span = end - start;
		if (span <= 0)
		{
			return 1;
		}
		return Math.max(0, Math.min(1, (experience(skill) - start) / (double) span));
	}
}
