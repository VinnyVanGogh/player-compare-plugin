# Player Compare lookup contract, v1 (lookup-v1)

Any RuneLite plugin may ask Player Compare to look up a single player in its
Compare view by posting an in-process `net.runelite.client.events.PluginMessage`
on the injected `EventBus`. No reflection, no shared classes, no dependency.

## Transport

| | |
|---|---|
| Event | `net.runelite.client.events.PluginMessage("player-compare", "lookup", data)` |
| Namespace | `player-compare` |
| Name | `lookup` |
| Data | `Map<String, Object>` holding `{v, source, name}` |
| Thread | `EventBus.post` runs on the caller's thread. Player Compare validates `data` on the bus thread and hands UI updates and panel opening to Swing (`SwingUtilities.invokeLater`). |

## Message: `lookup`

Fixture: `src/test/resources/contracts/player-compare-lookup-v1/lookup.json`.

| Key | Type | Meaning |
|---|---|---|
| `v` | number | Contract version (`1`). Any other value (or non-number) is ignored. |
| `source` | string | Non-empty sender identifier (for example `"bh-mate"`). Any sender other than `"player-compare"` is accepted; blank, non-string, or self-echo messages are ignored. |
| `name` | string | Player display name to look up. Normalized and validated against RuneLite name rules (`[A-Za-z0-9 ]+`, length 1 to 12 after stripping tags and normalizing separators). Missing, non-string, empty, or invalid names are ignored. |

## Behaviour

- On a valid `lookup`, Player Compare selects its **Compare** tab, fills the
  normalized name into the compare input, triggers the same throttled hiscore
  lookup as typing the name, and opens its sidebar panel.
- On an invalid `v`, `source`, or `name`, Player Compare ignores the message
  without opening the panel or queuing any lookup.
- Player Compare never emits `lookup` itself and never triggers a lookup without
  an incoming message or direct player action.
- Discovery reuses the existing `hello` / `ready` / `bye` handshake in
  `player-compare-group-v1.md`: Player Compare posts `ready` on start-up and in
  reply to any `hello`, and posts `bye` on shut-down.

## Compliance

Senders must only emit `lookup` in response to an explicit player click (such as
a menu action), never automatically on game events or nearby players.
