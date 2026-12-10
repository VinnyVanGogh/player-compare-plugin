package com.vinnyvangogh.playercompare;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.client.events.PluginMessage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The GIM Utilities group contract, v1 (docs/contracts/player-compare-group-v1.md): every message Player Compare
 * sends matches its shared fixture in src/test/resources/contracts/player-compare-group-v1 (copied byte for byte
 * from GIM Utilities, which runs the same fixtures from its side), and GIM's fixtures read as the contract says.
 */
public class GroupContractTest
{
	private static final Gson GSON = new GsonBuilder().serializeNulls().create();

	private static JsonObject fixture(String name)
	{
		String path = "/contracts/player-compare-group-v1/" + name + ".json";
		try (InputStream in = GroupContractTest.class.getResourceAsStream(path))
		{
			assertNotNull("missing fixture " + path, in);
			try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				return new JsonParser().parse(r).getAsJsonObject();
			}
		}
		catch (java.io.IOException e)
		{
			throw new AssertionError(e);
		}
	}

	private static void matches(String fixture, String name, Map<String, Object> data)
	{
		PluginMessage m = GroupBridge.message(name, data);
		JsonObject want = fixture(fixture);
		assertEquals(want.get("namespace").getAsString(), m.getNamespace());
		assertEquals(want.get("name").getAsString(), m.getName());
		JsonElement got = GSON.toJsonTree(m.getData());
		assertEquals("fixture " + fixture + " differs; Player Compare sends:\n" + GSON.toJson(got), want.get("data"),
			got);
	}

	/**
	 * GIM's message as it would arrive. Gson reads every number as a Double, which is exactly the "a receiver must
	 * accept any Number" case.
	 */
	private static PluginMessage incoming(String fixture)
	{
		JsonObject f = fixture(fixture);
		Map<String, Object> data = GSON.fromJson(f.get("data"), new TypeToken<Map<String, Object>>()
		{
		}.getType());
		return new PluginMessage(f.get("namespace").getAsString(), f.get("name").getAsString(), data);
	}

	// ---- What Player Compare sends ----

	@Test
	public void readyMatchesTheFixture()
	{
		matches("ready", GroupBridge.READY, GroupBridge.ready("1.0.0"));
	}

	@Test
	public void requestMatchesTheFixture()
	{
		matches("request", GroupBridge.REQUEST, GroupBridge.request());
	}

	@Test
	public void byeMatchesTheFixture()
	{
		matches("bye-from-player-compare", GroupBridge.BYE, GroupBridge.bye());
	}

	// ---- What GIM sends ----

	@Test
	public void gimsMessagesReadAsTheContractSays()
	{
		assertEquals(GroupBridge.Kind.HELLO, GroupBridge.kind(incoming("hello")));
		assertEquals(GroupBridge.Kind.SNAPSHOT, GroupBridge.kind(incoming("snapshot")));
		assertEquals(GroupBridge.Kind.OPEN, GroupBridge.kind(incoming("open")));
		assertEquals(GroupBridge.Kind.BYE, GroupBridge.kind(incoming("bye")));
	}

	@Test
	public void ourOwnMessagesAreIgnoredWhenTheyComeBackOffTheBus()
	{
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(incoming("ready")));
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(incoming("request")));
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(incoming("bye-from-player-compare")));
	}

	@Test
	public void anUnknownVersionNamespaceOrNameIsIgnored()
	{
		Map<String, Object> v2 = new LinkedHashMap<>(incoming("hello").getData());
		v2.put("v", 2);
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "hello", v2)));
		Map<String, Object> noV = new LinkedHashMap<>(incoming("hello").getData());
		noV.remove("v");
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "hello", noV)));
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("other", "hello",
			incoming("hello").getData())));
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "dance",
			incoming("hello").getData())));
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(null));
	}

	// ---- lookup-v1 ----

	@Test
	public void lookupFixtureReadsAndValidatesName()
	{
		JsonObject f = fixtureAt("/contracts/player-compare-lookup-v1/lookup.json");
		Map<String, Object> data = GSON.fromJson(f.get("data"), new TypeToken<Map<String, Object>>()
		{
		}.getType());
		PluginMessage msg = new PluginMessage(f.get("namespace").getAsString(), f.get("name").getAsString(), data);
		assertEquals(GroupBridge.Kind.LOOKUP, GroupBridge.kind(msg));
		assertEquals("GIM2", GroupBridge.lookupName(msg.getData()));
	}

	@Test
	public void lookupAcceptsAnyOtherSourceAndRejectsBadVersionOrSelf()
	{
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("v", 1);
		data.put("source", "any-other-plugin");
		data.put("name", "GIM2");
		assertEquals(GroupBridge.Kind.LOOKUP, GroupBridge.kind(new PluginMessage("player-compare", "lookup", data)));

		Map<String, Object> selfEcho = new LinkedHashMap<>(data);
		selfEcho.put("source", "player-compare");
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "lookup", selfEcho)));

		Map<String, Object> blankSource = new LinkedHashMap<>(data);
		blankSource.put("source", "   ");
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "lookup", blankSource)));

		Map<String, Object> wrongVersion = new LinkedHashMap<>(data);
		wrongVersion.put("v", 2);
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "lookup", wrongVersion)));

		Map<String, Object> stringVersion = new LinkedHashMap<>(data);
		stringVersion.put("v", "1");
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "lookup", stringVersion)));

		Map<String, Object> missingVersion = new LinkedHashMap<>(data);
		missingVersion.remove("v");
		assertEquals(GroupBridge.Kind.IGNORE, GroupBridge.kind(new PluginMessage("player-compare", "lookup", missingVersion)));
	}

	@Test
	public void lookupNameEnforcesRuneLiteNameRules()
	{
		assertEquals("GIM2", GroupBridge.lookupName(Collections.singletonMap("name", "GIM2")));
		assertEquals("Iron Man", GroupBridge.lookupName(Collections.singletonMap("name", "Iron_Man")));
		assertEquals("Iron Man", GroupBridge.lookupName(Collections.singletonMap("name", "  Iron-Man  ")));
		assertEquals("abcdefghijkl", GroupBridge.lookupName(Collections.singletonMap("name", "abcdefghijkl")));

		assertNull(GroupBridge.lookupName(null));
		assertNull(GroupBridge.lookupName(Collections.emptyMap()));
		assertNull(GroupBridge.lookupName(Collections.singletonMap("name", null)));
		assertNull(GroupBridge.lookupName(Collections.singletonMap("name", "")));
		assertNull(GroupBridge.lookupName(Collections.singletonMap("name", "   ")));
		assertNull(GroupBridge.lookupName(Collections.singletonMap("name", "thirteenchars")));
		assertNull(GroupBridge.lookupName(Collections.singletonMap("name", "bad!name")));
		assertNull(GroupBridge.lookupName(Collections.singletonMap("name", 12345)));
	}

	private static JsonObject fixtureAt(String path)
	{
		try (InputStream in = GroupContractTest.class.getResourceAsStream(path))
		{
			assertNotNull("missing fixture " + path, in);
			try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				return new JsonParser().parse(r).getAsJsonObject();
			}
		}
		catch (java.io.IOException e)
		{
			throw new AssertionError(e);
		}
	}

	@Test
	public void theSnapshotFixtureReadsMemberByMemberInGimsOrder()
	{
		GroupSnapshot s = GroupSnapshot.parse(incoming("snapshot").getData());
		assertEquals("Alice", s.self);
		assertEquals("the order picks the colours", Arrays.asList("Alice", "Bob"), s.names());
		GroupSnapshot.Member alice = s.members.get(0);
		assertEquals(70, (int) alice.levels.get("Attack"));
		assertEquals(61, (int) alice.levels.get("Woodcutting"));
		assertEquals(112, alice.questPoints);
		assertEquals(75.6, alice.bests.get("Zulrah"), 1e-9);
		assertEquals(140, (int) alice.scores.get("Zulrah"));
		assertTrue(alice.carried);
		assertEquals(Collections.singletonMap(4151, 1), alice.worn);
		assertEquals(27, (int) alice.inventory.get(1511));
		assertEquals(Collections.singletonMap(1511, 300), alice.bank);
		assertEquals(Collections.singletonMap(1513, 50), s.storage);
	}

	@Test
	public void unknownIsNeverALoss()
	{
		GroupSnapshot.Member bob = GroupSnapshot.parse(incoming("snapshot").getData()).members.get(1);
		assertEquals(-1, bob.questPoints);
		assertNull("never read hiscores", bob.scores);
		assertFalse(bob.carried);
		assertNull("never shared a bank", bob.bank);
		assertTrue(bob.bests.isEmpty());
		GroupCompare.Figures f = GroupSnapshot.parse(incoming("snapshot").getData()).figures().get(1);
		assertNull(SkillBoard.value(f, "Zulrah"));
		assertNull(SkillBoard.value(f, SkillBoard.QUEST_POINTS));
	}

	@Test
	public void bankedXpCountsBankPlusInventoryPerMemberAndStorageOnce()
	{
		GroupSnapshot s = GroupSnapshot.parse(incoming("snapshot").getData());
		Map<String, Map<String, Double>> banked = s.banked();
		// 300 logs banked and 27 carried, 40 xp each; Bob shared neither, so he has no block at all.
		assertEquals(327 * 40.0, banked.get("Alice").get("Firemaking"), 1e-6);
		assertFalse(banked.containsKey("Bob"));
		// 50 magic logs in group storage, counted once for the group.
		assertEquals(50 * 303.8, s.storageBanked().get("Firemaking"), 1e-6);
	}

	@Test
	public void itemRankingSeesWhatEachMemberShares()
	{
		List<BenefitFinder.Member> m = GroupSnapshot.parse(incoming("snapshot").getData()).benefitMembers();
		assertTrue(m.get(0).gearSynced);
		assertTrue(m.get(0).worn.contains(4151));
		assertTrue(m.get(0).carried.contains(385));
		assertFalse("Bob's empty gear means unknown", m.get(1).gearSynced);
	}

	@Test
	public void theInProcessFormWithIntegersReadsTheSame()
	{
		// What GIM's PlayerCompare.snapshot builds in-process: Integer values and String item ids.
		Map<String, Object> member = new LinkedHashMap<>();
		member.put("name", "Alice");
		member.put("levels", Collections.singletonMap("Attack", 70));
		member.put("questPoints", 112);
		member.put("bests", Collections.singletonMap("Zulrah", 75.6));
		member.put("scores", null);
		member.put("carried", true);
		member.put("worn", Collections.singletonMap("4151", 1));
		member.put("inventory", Collections.emptyMap());
		member.put("bank", null);
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("v", 1);
		data.put("source", "gim-utilities");
		data.put("self", "Alice");
		data.put("members", Collections.singletonList(member));
		data.put("storage", Collections.emptyMap());
		assertEquals(GroupBridge.Kind.SNAPSHOT, GroupBridge.kind(new PluginMessage("player-compare", "snapshot", data)));
		GroupSnapshot s = GroupSnapshot.parse(data);
		assertEquals(112, s.members.get(0).questPoints);
		assertEquals(Collections.singletonMap(4151, 1), s.members.get(0).worn);
	}

	// ---- Adversarial: a malformed or hostile snapshot never throws and never invents figures ----

	@Test
	public void wrongTypesReadAsUnknownInsteadOfThrowing()
	{
		Map<String, Object> member = new HashMap<>();
		member.put("name", "Eve");
		member.put("levels", "not a map");
		member.put("questPoints", "lots");
		member.put("bests", Collections.singletonMap("Zulrah", "fast"));
		member.put("scores", Arrays.asList(1, 2));
		member.put("carried", "yes");
		member.put("worn", Collections.singletonMap("4151", 1));
		member.put("bank", Collections.singletonMap("not an id", 5));
		Map<String, Object> data = new HashMap<>();
		data.put("self", 42);
		data.put("members", Arrays.asList(member, "junk", null, Collections.singletonMap("name", "")));
		data.put("storage", Collections.singletonMap("-3.5", 9));
		GroupSnapshot s = GroupSnapshot.parse(data);
		assertEquals("", s.self);
		assertEquals("unnamed and non-map members are dropped", 1, s.members.size());
		GroupSnapshot.Member eve = s.members.get(0);
		assertTrue(eve.levels.isEmpty());
		assertEquals(-1, eve.questPoints);
		assertTrue(eve.bests.isEmpty());
		assertNull(eve.scores);
		assertFalse("only a real true counts as sharing", eve.carried);
		assertTrue("not carried means worn is unknown, not read", eve.worn.isEmpty());
		assertTrue(eve.bank.isEmpty());
		assertTrue(s.storage.isEmpty());
		assertTrue(GroupSnapshot.parse(null).members.isEmpty());
	}

	@Test
	public void hostileBestsAndOversizedGroupsAreCapped()
	{
		List<Object> members = new ArrayList<>();
		for (int i = 0; i < 50; i++)
		{
			Map<String, Object> m = new HashMap<>();
			m.put("name", "M" + i);
			m.put("bests", Collections.singletonMap("Zulrah", Double.NaN));
			members.add(m);
		}
		Map<String, Object> data = new HashMap<>();
		data.put("members", members);
		GroupSnapshot s = GroupSnapshot.parse(data);
		assertEquals(GroupSnapshot.MAX_MEMBERS, s.members.size());
		assertTrue(s.members.get(0).bests.isEmpty());
	}

	@Test
	public void itemIdsMayArriveAsDecimalStringsOrNumbers()
	{
		Map<Object, Object> in = new LinkedHashMap<>();
		in.put("4151", 1);
		in.put("385.0", 12.0);
		in.put(1511, 27L);
		in.put("12.5", 1);
		in.put("999", 0);
		Map<Integer, Integer> out = GroupSnapshot.items(in);
		assertEquals(3, out.size());
		assertEquals(12, (int) out.get(385));
		assertEquals(27, (int) out.get(1511));
	}
}
