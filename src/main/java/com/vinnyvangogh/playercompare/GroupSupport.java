package com.vinnyvangogh.playercompare;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.runelite.api.Skill;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import net.runelite.http.api.item.ItemPrice;

/**
 * The game-facing side of the Group source: item data from RuneLite's {@link ItemManager} and group hiscore totals
 * queued through {@link LookupService} (throttled and cached, only when a button asks). Ported from GIM Utilities'
 * CompareSupport; the roster half now reads the snapshot instead.
 */
final class GroupSupport
{
	/** Most matches the item dropdown lists. */
	static final int MAX_HITS = 10;

	private GroupSupport()
	{
	}

	/** Items matching {@code query}, best first, at most {@link #MAX_HITS}. Call on the client thread. */
	static List<GroupTab.Hit> search(ItemManager items, String query)
	{
		List<GroupTab.Hit> hits = new ArrayList<>();
		for (ItemPrice p : items.search(query))
		{
			if (hits.size() >= MAX_HITS)
			{
				break;
			}
			hits.add(new GroupTab.Hit(p.getId(), p.getName()));
		}
		return hits;
	}

	/** Item data from the item manager. Call on the client thread: item compositions may only be read there. */
	static BenefitFinder.Source source(ItemManager items)
	{
		return new BenefitFinder.Source()
		{
			@Override
			public int find(String query)
			{
				for (ItemPrice p : items.search(query))
				{
					return p.getId();
				}
				return -1;
			}

			@Override
			public String name(int id)
			{
				return items.getItemComposition(id).getName();
			}

			@Override
			public int slot(int id)
			{
				ItemStats s = items.getItemStats(id);
				return s == null || s.getEquipment() == null ? -1 : s.getEquipment().getSlot();
			}

			@Override
			public Map<String, Integer> stats(int id)
			{
				ItemStats s = items.getItemStats(id);
				return s == null ? Collections.emptyMap() : statsOf(s.getEquipment());
			}

			@Override
			public Map<String, Integer> requirements(int id)
			{
				// RuneLite carries no level requirements: they come from the bundled table, empty when not in it.
				return ItemRequirements.bundled().of(id);
			}
		};
	}

	/** The equipment bonuses under {@link ItemBenefit#ALL_STATS} keys; melee attack is the best of the three styles. */
	static Map<String, Integer> statsOf(ItemEquipmentStats e)
	{
		Map<String, Integer> out = new HashMap<>();
		if (e == null)
		{
			return out;
		}
		out.put("melee_attack", Math.max(e.getAstab(), Math.max(e.getAslash(), e.getAcrush())));
		out.put("melee_strength", e.getStr());
		out.put("ranged_attack", e.getArange());
		out.put("ranged_strength", e.getRstr());
		out.put("magic_attack", e.getAmagic());
		out.put("magic_damage", (int) e.getMdmg());
		out.put("defence", e.getDstab() + e.getDslash() + e.getDcrush() + e.getDmagic() + e.getDrange());
		out.put("prayer", e.getPrayer());
		return out;
	}

	/**
	 * Summed hiscore experience per skill for {@code names}, routed through {@link LookupService} so the 1.1 s
	 * spacing and 10-minute cache apply. A player not on the hiscores counts as nothing; when none could be read at
	 * all the result is null.
	 */
	static void groupExperience(LookupService lookups, List<String> names, Consumer<Map<String, Long>> done)
	{
		List<String> valid = lookups == null ? Collections.emptyList() : normalizeNames(names);
		if (valid.isEmpty())
		{
			done.accept(null);
			return;
		}
		Map<String, Long> sum = new TreeMap<>();
		AtomicInteger left = new AtomicInteger(valid.size());
		AtomicInteger read = new AtomicInteger();
		for (String name : valid)
		{
			lookups.lookup(name, HiscoreEndpoint.NORMAL, false).whenComplete((stats, error) ->
			{
				if (error == null && stats != null)
				{
					synchronized (sum)
					{
						add(sum, stats);
					}
					read.incrementAndGet();
				}
				if (left.decrementAndGet() == 0)
				{
					done.accept(read.get() == 0 ? null : sum);
				}
			});
		}
	}

	private static List<String> normalizeNames(List<String> names)
	{
		if (names == null || names.isEmpty())
		{
			return Collections.emptyList();
		}
		List<String> valid = new ArrayList<>(names.size());
		for (String raw : names)
		{
			String normalized = PlayerName.normalize(raw);
			if (normalized != null)
			{
				valid.add(normalized);
			}
		}
		return valid;
	}

	private static void add(Map<String, Long> sum, PlayerStats stats)
	{
		for (HiscoreSkill skill : HiscoreSkill.values())
		{
			String name = skillName(skill);
			if (name == null)
			{
				continue;
			}
			long xp = stats.score(skill);
			if (xp > 0)
			{
				sum.merge(name, xp, Long::sum);
			}
		}
	}

	/** The game's name for a hiscore skill ("Attack"), or null for anything that is not a skill. */
	static String skillName(HiscoreSkill skill)
	{
		if (skill == null || skill.getType() != HiscoreSkillType.SKILL)
		{
			return null;
		}
		try
		{
			return Skill.valueOf(skill.name()).getName();
		}
		catch (IllegalArgumentException e)
		{
			// A skill the hiscores have and this client's API does not.
			return null;
		}
	}
}
