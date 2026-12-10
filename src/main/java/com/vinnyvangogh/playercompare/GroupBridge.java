package com.vinnyvangogh.playercompare;

import java.util.LinkedHashMap;
import java.util.Map;
import net.runelite.client.events.PluginMessage;

/**
 * Player Compare's side of the GIM Utilities group contract, v1 (docs/contracts/player-compare-group-v1.md, shared
 * with GIM Utilities): GIM decides who is in the group and what each member shared, and hands it over as RuneLite
 * {@link PluginMessage}s on the injected event bus; this plugin does the maths, the lookups and the drawing as its
 * Group source. No reflection, no shared classes, no dependency.
 *
 * <p>The builders are pure and static, so {@code GroupContractTest} checks each against the shared fixtures.
 */
final class GroupBridge
{
	static final String NAMESPACE = "player-compare";
	static final int VERSION = 1;
	/** What this plugin puts in {@code source}. */
	static final String SOURCE = "player-compare";

	// Any other plugin to Player Compare (optional richer figures or a player lookup).
	static final String HELLO = "hello";
	static final String SNAPSHOT = "snapshot";
	static final String OPEN = "open";
	static final String LOOKUP = "lookup";
	/** Both ways: the sender is stopping. */
	static final String BYE = "bye";
	// Player Compare to the other plugin.
	static final String READY = "ready";
	static final String REQUEST = "request";

	/** What an incoming message asks for. */
	enum Kind
	{
		/** Not for us: another namespace, our own message, an unknown version or name. */
		IGNORE, HELLO, SNAPSHOT, OPEN, LOOKUP, BYE
	}

	private GroupBridge()
	{
	}

	private static Map<String, Object> envelope()
	{
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("v", VERSION);
		m.put("source", SOURCE);
		return m;
	}

	static Map<String, Object> ready(String version)
	{
		Map<String, Object> m = envelope();
		m.put("version", version);
		return m;
	}

	static Map<String, Object> request()
	{
		return envelope();
	}

	static Map<String, Object> bye()
	{
		return envelope();
	}

	static PluginMessage message(String name, Map<String, Object> data)
	{
		return new PluginMessage(NAMESPACE, name, data);
	}

	/** Reads a message off the bus: any other plugin, only a version this plugin knows (any {@code Number} for {@code v}). */
	static Kind kind(PluginMessage m)
	{
		Map<String, Object> data = m == null ? null : m.getData();
		if (data == null || !NAMESPACE.equals(m.getNamespace()))
		{
			return Kind.IGNORE;
		}
		// Any other plugin may send; only a message without a sender, or our own echo, is dropped.
		Object source = data.get("source");
		if (!(source instanceof String))
		{
			return Kind.IGNORE;
		}
		String sender = ((String) source).trim();
		if (sender.isEmpty() || SOURCE.equals(sender))
		{
			return Kind.IGNORE;
		}
		Object v = data.get("v");
		if (!(v instanceof Number) || ((Number) v).doubleValue() != VERSION)
		{
			return Kind.IGNORE;
		}
		switch (String.valueOf(m.getName()))
		{
			case HELLO:
				return Kind.HELLO;
			case SNAPSHOT:
				return Kind.SNAPSHOT;
			case OPEN:
				return Kind.OPEN;
			case LOOKUP:
				return Kind.LOOKUP;
			case BYE:
				return Kind.BYE;
			default:
				return Kind.IGNORE;
		}
	}

	/** Validates and normalizes the target name of a {@code lookup} message, or null when missing or invalid. */
	static String lookupName(Map<?, ?> data)
	{
		Object raw = data == null ? null : data.get("name");
		if (!(raw instanceof String))
		{
			return null;
		}
		return PlayerName.normalize((String) raw);
	}
}
