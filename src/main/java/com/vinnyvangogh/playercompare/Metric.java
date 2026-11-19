package com.vinnyvangogh.playercompare;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;

/** One comparable row: a hiscores skill, boss or activity, or the derived combat level. */
final class Metric
{
	enum Category
	{
		SKILLS("Skills"),
		BOSSES("Bossing"),
		ACTIVITIES("Activities");

		final String label;

		Category(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	static final Metric COMBAT = new Metric(null, "Combat", Category.SKILLS);

	private static final Map<Category, List<Metric>> BY_CATEGORY = build();

	/** Null for the derived combat level. */
	final HiscoreSkill skill;
	final String label;
	final Category category;

	private Metric(HiscoreSkill skill, String label, Category category)
	{
		this.skill = skill;
		this.label = label;
		this.category = category;
	}

	static List<Metric> in(Category category)
	{
		return BY_CATEGORY.get(category);
	}

	boolean isSkill()
	{
		return skill != null && PlayerStats.usesXp(skill);
	}

	/** The comparable number, or {@link PlayerStats#UNKNOWN}. */
	long score(PlayerStats stats)
	{
		return skill == null ? stats.combatLevel() : stats.score(skill);
	}

	/** The text for a cell: "99 (13.0M)" for skills, the plain count elsewhere, "?" when unknown. */
	String display(PlayerStats stats)
	{
		long score = score(stats);
		if (score < 0)
		{
			return Fmt.UNKNOWN;
		}
		if (isSkill())
		{
			long level = stats.level(skill);
			return level < 0 ? Fmt.compact(score) : level + " (" + Fmt.compact(score) + ")";
		}
		return Fmt.grouped(score);
	}

	@Override
	public String toString()
	{
		return label;
	}

	private static Map<Category, List<Metric>> build()
	{
		Map<Category, List<Metric>> map = new EnumMap<>(Category.class);
		for (Category c : Category.values())
		{
			map.put(c, new ArrayList<>());
		}
		for (HiscoreSkill s : HiscoreSkill.values())
		{
			Category c = categoryOf(s.getType());
			if (c != null)
			{
				map.get(c).add(new Metric(s, s.getName(), c));
			}
		}
		map.get(Category.SKILLS).add(COMBAT);
		return map;
	}

	private static Category categoryOf(HiscoreSkillType type)
	{
		if (type == HiscoreSkillType.SKILL || type == HiscoreSkillType.OVERALL)
		{
			return Category.SKILLS;
		}
		if (type == HiscoreSkillType.BOSS)
		{
			return Category.BOSSES;
		}
		if (type == HiscoreSkillType.ACTIVITY)
		{
			return Category.ACTIVITIES;
		}
		return null;
	}
}
