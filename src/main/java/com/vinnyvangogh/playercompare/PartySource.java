package com.vinnyvangogh.playercompare;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;

/**
 * Where the Group tab's members come from, with no Swing and no client. The members are the RuneLite Party's: their
 * display names, filled in with the plugin's own hiscores lookups. Richer figures another plugin sends over
 * PluginMessage (see {@link GroupBridge}) are merged on top, matched by name, and never replace a member the party
 * does not have unless there is room. Unknown stays unknown; nothing is invented.
 */
final class PartySource
{
	private PartySource()
	{
	}

	/** Party display names, cleaned and deduplicated, in party order, at most {@link GroupSnapshot#MAX_MEMBERS}. */
	static List<String> names(List<String> raw)
	{
		List<String> out = new ArrayList<>();
		if (raw == null)
		{
			return out;
		}
		for (String r : raw)
		{
			String n = PlayerName.normalize(r);
			if (n != null && out.size() < GroupSnapshot.MAX_MEMBERS && indexOf(out, n) < 0)
			{
				out.add(n);
			}
		}
		return out;
	}

	/** Whether the Group tab has anything to show: you are in a party, or another plugin has sent members. */
	static boolean available(boolean inParty, GroupSnapshot sent)
	{
		return inParty || sent != null && !sent.members.isEmpty();
	}

	/**
	 * The group to draw: the party's members (hiscores figures where a lookup has landed), with {@code sent}'s richer
	 * figures merged in by name. {@code sent} may be null; {@code stats} is keyed by {@link PlayerName#key}.
	 */
	static GroupSnapshot build(String self, List<String> partyNames, Map<String, PlayerStats> stats,
		GroupSnapshot sent)
	{
		List<GroupSnapshot.Member> members = new ArrayList<>();
		List<String> order = new ArrayList<>();
		for (String name : partyNames)
		{
			PlayerStats s = stats == null ? null : stats.get(PlayerName.key(name));
			members.add(fromHiscores(name, s));
			order.add(name);
		}
		Map<Integer, Integer> storage = Collections.emptyMap();
		String who = self == null ? "" : self;
		if (sent != null)
		{
			for (GroupSnapshot.Member r : sent.members)
			{
				int at = indexOf(order, r.name);
				if (at >= 0)
				{
					members.set(at, merge(members.get(at), r));
				}
				else if (members.size() < GroupSnapshot.MAX_MEMBERS)
				{
					members.add(r);
					order.add(r.name);
				}
			}
			storage = sent.storage;
			who = sent.self.isEmpty() ? who : sent.self;
		}
		return new GroupSnapshot(who, members, storage);
	}

	/** One party member as the public hiscores list them; a bare name when nothing was read. */
	static GroupSnapshot.Member fromHiscores(String name, PlayerStats s)
	{
		if (s == null)
		{
			return new GroupSnapshot.Member(name, Collections.emptyMap(), -1, PersonalBests.EMPTY, null, false,
				Collections.emptyMap(), Collections.emptyMap(), null);
		}
		Map<String, Integer> levels = new TreeMap<>();
		Map<String, Integer> scores = new TreeMap<>();
		for (HiscoreSkill skill : HiscoreSkill.values())
		{
			if (skill.getType() == HiscoreSkillType.SKILL)
			{
				String skillName = GroupSupport.skillName(skill);
				long level = s.level(skill);
				if (skillName != null && level > 0)
				{
					levels.put(skillName, (int) level);
				}
			}
			else if (skill.getType() != HiscoreSkillType.OVERALL)
			{
				long count = s.score(skill);
				if (count > 0)
				{
					scores.put(skill.getName(), (int) Math.min(count, Integer.MAX_VALUE));
				}
			}
		}
		return new GroupSnapshot.Member(name, Collections.unmodifiableMap(levels), -1, PersonalBests.EMPTY,
			Collections.unmodifiableMap(scores), false, Collections.emptyMap(), Collections.emptyMap(), null);
	}

	/** The richer figures win where they exist; what they leave out stays what the hiscores said. */
	static GroupSnapshot.Member merge(GroupSnapshot.Member base, GroupSnapshot.Member richer)
	{
		return new GroupSnapshot.Member(base.name,
			richer.levels.isEmpty() ? base.levels : richer.levels,
			richer.questPoints >= 0 ? richer.questPoints : base.questPoints,
			richer.bests.isEmpty() ? base.bests : richer.bests,
			richer.scores != null ? richer.scores : base.scores,
			richer.carried, richer.worn, richer.inventory, richer.bank);
	}

	private static int indexOf(List<String> names, String name)
	{
		for (int i = 0; i < names.size(); i++)
		{
			if (names.get(i).equalsIgnoreCase(name))
			{
				return i;
			}
		}
		return -1;
	}

	/** A cheap fingerprint of what a redraw would show, so an unchanged group is not redrawn every few seconds. */
	static String fingerprint(boolean available, GroupSnapshot g)
	{
		Map<String, Object> key = new LinkedHashMap<>();
		key.put("available", available);
		key.put("self", g.self);
		for (GroupSnapshot.Member m : g.members)
		{
			key.put(m.name, m.levels.hashCode() + ":" + m.questPoints + ":" + m.bests.hashCode() + ":"
				+ (m.scores == null ? "-" : m.scores.hashCode()) + ":" + m.carried + ":" + m.worn.hashCode() + ":"
				+ m.inventory.hashCode() + ":" + (m.bank == null ? "-" : m.bank.hashCode()));
		}
		key.put("storage", g.storage.hashCode());
		return key.toString();
	}
}
