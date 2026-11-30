package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.client.hiscore.HiscoreSkill;
import org.junit.Test;

/** The Group tab's members come from the RuneLite Party alone; other plugins only add to them. */
public class PartySourceTest
{
	private static PlayerStats stats(String name, int attack, int zulrahKills)
	{
		Map<HiscoreSkill, PlayerStats.Stat> m = new HashMap<>();
		m.put(HiscoreSkill.ATTACK, new PlayerStats.Stat(1, attack, 1000));
		m.put(HiscoreSkill.ZULRAH, new PlayerStats.Stat(1, zulrahKills, -1));
		return new PlayerStats(name, m, 0);
	}

	private static GroupSnapshot sent(String self, Map<String, Object>... members)
	{
		Map<String, Object> data = new HashMap<>();
		data.put("self", self);
		data.put("members", Arrays.asList(members));
		return GroupSnapshot.parse(data);
	}

	private static Map<String, Object> member(String name, int qp)
	{
		Map<String, Object> m = new HashMap<>();
		m.put("name", name);
		m.put("questPoints", qp);
		m.put("levels", Collections.singletonMap("Attack", 99));
		return m;
	}

	@Test
	public void partyMembersAreTheGroupWithNoOtherPluginSending()
	{
		GroupSnapshot g = PartySource.build("Alice", PartySource.names(Arrays.asList("Alice", "Bob")),
			Collections.<String, PlayerStats>emptyMap(), null);
		assertEquals(Arrays.asList("Alice", "Bob"), g.names());
		assertEquals("Alice", g.self);
		assertTrue("nothing read yet means unknown, not zero", g.members.get(1).levels.isEmpty());
		assertEquals(-1, g.members.get(1).questPoints);
		assertNull(g.members.get(1).scores);
	}

	@Test
	public void partyNamesAreCleanedDeduplicatedAndCapped()
	{
		assertEquals(Arrays.asList("Alice", "Bob"),
			PartySource.names(Arrays.asList("<col=ff0000>Alice", "Bob", "BOB", null, "", "not a valid name!!")));
		assertTrue(PartySource.names(null).isEmpty());
		String[] many = new String[40];
		for (int i = 0; i < many.length; i++)
		{
			many[i] = "P" + i;
		}
		assertEquals(GroupSnapshot.MAX_MEMBERS, PartySource.names(Arrays.asList(many)).size());
	}

	@Test
	public void hiscoreLookupsFillTheMembersLevelsAndCounts()
	{
		Map<String, PlayerStats> read = new HashMap<>();
		read.put("bob", stats("Bob", 60, 140));
		GroupSnapshot g = PartySource.build("Alice", Arrays.asList("Alice", "Bob"), read, null);
		GroupSnapshot.Member bob = g.members.get(1);
		assertEquals(60, (int) bob.levels.get("Attack"));
		assertEquals(140, (int) bob.scores.get("Zulrah"));
		assertTrue("Alice has not been read", g.members.get(0).levels.isEmpty());
		assertFalse(bob.carried);
	}

	@Test
	public void theTabIsHiddenWithNoPartyAndNoSentData()
	{
		assertFalse(PartySource.available(false, null));
		assertFalse(PartySource.available(false, GroupSnapshot.EMPTY));
		assertFalse(PartySource.available(false, GroupSnapshot.parse(null)));
		assertTrue(PartySource.available(true, null));
		assertTrue(PartySource.available(false, sent("Alice", member("Alice", 10))));
	}

	@SuppressWarnings("unchecked")
	@Test
	public void richerFiguresFromAMessageAreMergedOntoThePartyMembers()
	{
		Map<String, PlayerStats> read = new HashMap<>();
		read.put("bob", stats("Bob", 60, 140));
		GroupSnapshot richer = sent("Alice", member("bob", 112), member("Cara", 5));
		GroupSnapshot g = PartySource.build("Alice", Arrays.asList("Alice", "Bob"), read, richer);
		assertEquals("matched by name ignoring case, party spelling kept; extra sender members follow",
			Arrays.asList("Alice", "Bob", "Cara"), g.names());
		GroupSnapshot.Member bob = g.members.get(1);
		assertEquals(112, bob.questPoints);
		assertEquals("the richer level wins", 99, (int) bob.levels.get("Attack"));
		assertEquals("hiscore counts the sender left out stay", 140, (int) bob.scores.get("Zulrah"));
		assertEquals(-1, g.members.get(0).questPoints);
	}

	@SuppressWarnings("unchecked")
	@Test
	public void sentDataAloneStillMakesAGroupAndTheSendersSelfWins()
	{
		GroupSnapshot g = PartySource.build("", Collections.<String>emptyList(), Collections.<String, PlayerStats>emptyMap(),
			sent("Alice", member("Alice", 10)));
		assertEquals(Collections.singletonList("Alice"), g.names());
		assertEquals("Alice", g.self);
	}

	@Test
	public void theFingerprintChangesOnlyWhenWhatIsShownChanges()
	{
		List<String> names = Arrays.asList("Alice", "Bob");
		GroupSnapshot a = PartySource.build("Alice", names, Collections.<String, PlayerStats>emptyMap(), null);
		GroupSnapshot b = PartySource.build("Alice", names, Collections.<String, PlayerStats>emptyMap(), null);
		assertEquals(PartySource.fingerprint(true, a), PartySource.fingerprint(true, b));
		assertFalse(PartySource.fingerprint(true, a).equals(PartySource.fingerprint(false, a)));
		Map<String, PlayerStats> read = new HashMap<>();
		read.put("bob", stats("Bob", 60, 1));
		assertFalse(PartySource.fingerprint(true, a).equals(PartySource.fingerprint(true,
			PartySource.build("Alice", names, read, null))));
	}
}
