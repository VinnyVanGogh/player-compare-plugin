package com.vinnyvangogh.playercompare;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A copy of GIM Utilities' {@code snapshot} message (player-compare-group-v1), read defensively: any wrong-typed or
 * missing field reads as "unknown" rather than failing, numbers may be any {@code Number}, and item ids are decimal
 * strings. Immutable once built, so it can cross from the bus thread to Swing.
 *
 * <p>Unknown is never a loss: {@code scores == null}, {@code questPoints == -1}, {@code carried == false} and
 * {@code bank == null} all mean "not shared".
 */
final class GroupSnapshot
{
	/** A GIM group has at most five members, plus this player when not listed. More is not a group. */
	static final int MAX_MEMBERS = 10;

	static final GroupSnapshot EMPTY = new GroupSnapshot("", Collections.emptyList(), Collections.emptyMap());

	static final class Member
	{
		final String name;
		final Map<String, Integer> levels;
		final int questPoints;
		final PersonalBests bests;
		final Map<String, Integer> scores;
		final boolean carried;
		final Map<Integer, Integer> worn;
		final Map<Integer, Integer> inventory;
		final Map<Integer, Integer> bank;

		Member(String name, Map<String, Integer> levels, int questPoints, PersonalBests bests,
			Map<String, Integer> scores, boolean carried, Map<Integer, Integer> worn, Map<Integer, Integer> inventory,
			Map<Integer, Integer> bank)
		{
			this.name = name;
			this.levels = levels;
			this.questPoints = questPoints;
			this.bests = bests;
			this.scores = scores;
			this.carried = carried;
			this.worn = worn;
			this.inventory = inventory;
			this.bank = bank;
		}
	}

	final String self;
	/** In GIM's order, which picks each member's colour. */
	final List<Member> members;
	final Map<Integer, Integer> storage;

	private GroupSnapshot(String self, List<Member> members, Map<Integer, Integer> storage)
	{
		this.self = self;
		this.members = Collections.unmodifiableList(members);
		this.storage = Collections.unmodifiableMap(storage);
	}

	static GroupSnapshot parse(Map<String, Object> data)
	{
		if (data == null)
		{
			return EMPTY;
		}
		Object self = data.get("self");
		List<Member> members = new ArrayList<>();
		Object list = data.get("members");
		if (list instanceof List)
		{
			for (Object o : (List<?>) list)
			{
				Member m = o instanceof Map ? member((Map<?, ?>) o) : null;
				if (m != null && members.size() < MAX_MEMBERS)
				{
					members.add(m);
				}
			}
		}
		return new GroupSnapshot(self instanceof String ? (String) self : "", members, items(data.get("storage")));
	}

	private static Member member(Map<?, ?> m)
	{
		Object name = m.get("name");
		if (!(name instanceof String) || ((String) name).trim().isEmpty())
		{
			return null;
		}
		Object qp = m.get("questPoints");
		Map<String, Double> bests = new TreeMap<>();
		Object b = m.get("bests");
		if (b instanceof Map)
		{
			((Map<?, ?>) b).forEach((k, v) ->
			{
				if (k instanceof String && v instanceof Number)
				{
					bests.put((String) k, ((Number) v).doubleValue());
				}
			});
		}
		boolean carried = Boolean.TRUE.equals(m.get("carried"));
		Object bank = m.get("bank");
		Object scores = m.get("scores");
		return new Member((String) name, counts(m.get("levels")), qp instanceof Number ? ((Number) qp).intValue() : -1,
			PersonalBests.of(bests), scores instanceof Map ? counts(scores) : null, carried,
			carried ? items(m.get("worn")) : Collections.emptyMap(),
			carried ? items(m.get("inventory")) : Collections.emptyMap(), bank instanceof Map ? items(bank) : null);
	}

	/** Name to whole number; anything else is dropped. */
	private static Map<String, Integer> counts(Object o)
	{
		Map<String, Integer> out = new TreeMap<>();
		if (o instanceof Map)
		{
			((Map<?, ?>) o).forEach((k, v) ->
			{
				if (k instanceof String && v instanceof Number)
				{
					out.put((String) k, ((Number) v).intValue());
				}
			});
		}
		return Collections.unmodifiableMap(out);
	}

	/** Item id (decimal string, or a number) to a positive quantity; anything else is dropped. */
	static Map<Integer, Integer> items(Object o)
	{
		Map<Integer, Integer> out = new LinkedHashMap<>();
		if (o instanceof Map)
		{
			((Map<?, ?>) o).forEach((k, v) ->
			{
				Integer id = itemId(k);
				if (id != null && v instanceof Number && ((Number) v).intValue() > 0)
				{
					out.put(id, ((Number) v).intValue());
				}
			});
		}
		return Collections.unmodifiableMap(out);
	}

	private static Integer itemId(Object k)
	{
		if (k instanceof Number)
		{
			return ((Number) k).intValue();
		}
		if (!(k instanceof String))
		{
			return null;
		}
		try
		{
			// "4151", or "4151.0" from a sender that stored the id as a double.
			double d = Double.parseDouble(((String) k).trim());
			return d >= 0 && d <= Integer.MAX_VALUE && d == Math.floor(d) ? (int) d : null;
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	/** The members' names in GIM's order. */
	List<String> names()
	{
		List<String> out = new ArrayList<>();
		members.forEach(m -> out.add(m.name));
		return out;
	}

	/** What the Leaderboard and Compare views read. */
	List<GroupCompare.Figures> figures()
	{
		List<GroupCompare.Figures> out = new ArrayList<>();
		for (Member m : members)
		{
			out.add(new GroupCompare.Figures(m.name, m.levels, m.bests, m.questPoints, m.scores));
		}
		return out;
	}

	/** What "who benefits most" reads of each member. */
	List<BenefitFinder.Member> benefitMembers()
	{
		List<BenefitFinder.Member> out = new ArrayList<>();
		for (Member m : members)
		{
			out.add(new BenefitFinder.Member(m.name, m.levels, m.worn.keySet(), m.inventory.keySet(), m.carried));
		}
		return out;
	}

	/** Each member's banked experience from their last bank plus what they carry; absent when neither was shared. */
	Map<String, Map<String, Double>> banked()
	{
		Map<String, Map<String, Double>> out = new LinkedHashMap<>();
		for (Member m : members)
		{
			if (m.bank != null || m.carried)
			{
				out.put(m.name, BankedXp.bundled().xp(BankedXp.combine(m.bank, m.inventory)));
			}
		}
		return out;
	}

	/** What the shared group storage would give, once. */
	Map<String, Double> storageBanked()
	{
		return BankedXp.bundled().xp(storage);
	}
}
