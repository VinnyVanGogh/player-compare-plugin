# Compliance notes: menu entry

Checked against the Jagex third-party client rules and the RuneLite rejected-features list. Preflight flags menu APIs; this use is allowed, with precedent.

| Use | Where | Verdict | Precedent |
|---|---|---|---|
| Adds a "Compare" entry next to the player options in chat, the friends list and the clan lists. The entry is type `MenuAction.RUNELITE`, so it sends nothing to the server; clicking it opens the plugin's own panel for that one name. | `PlayerComparePlugin.java` (`onMenuEntryAdded`) | Allowed | The base Hiscores plugin's "Lookup" entry uses the same hooks and entry type |

Each location is behind its own setting. Nothing is looked up until the player clicks the entry.
