# Player Compare — research & build brief

The authoritative record of what was decided and why. Findings go **in this
file**, under the phase that produced them, so nothing has to be re-derived
later. If a claim here is a measurement, say what was measured and how.

## What this plugin is

A side panel that looks any player up on the official hiscores and compares
them with you (or with anyone else), and ranks your own friends list and clan
chat for any skill, boss or activity. Origin: the GIM Utilities group asked for
"the hiscores plugin, but with the two numbers and colours of the GIM compare".
Requested by the Board 2026-11-18 (task RUNELITE-258).

## What this plugin is not

Deliberately not built (Board, 2026-11-18). Each was considered and cut, so
none of these is "we never thought of it":

- **Auto-lookup of nearby/visible players.** Reading other players out of the
  scene and fetching their stats is PvP target scouting / player group
  summaries territory. Every lookup here is a name the player typed, picked or
  loaded themselves.
- **PvP stats of opponents**, and any lookup keyed to the Wilderness or PvP worlds.
- **Sharing, uploading or crowdsourcing comparisons.** Nothing leaves the
  client except the hiscores request, and nothing is stored: results live in
  memory for 10 minutes. No lookup history is kept.
- **Right-click "Compare" on chat / friends-list names.** Optional in the brief,
  allowed only if it matches the base Hiscores plugin's "Lookup" entry
  exactly. The base plugin's source was not available to read in this build
  session, so the precedent could not be confirmed; cut rather than guessed.
  Revisit by reading `HiscorePlugin` in runelite-client and copying its menu
  handling.
- **Quest points** (in the design mockup): not on the hiscores, so there is
  nothing honest to compare for other players.
- **Minigames as a fourth category.** RuneLite's `HiscoreSkillType` has only
  Skill / Boss / Activity (+ Overall); minigames such as Soul Wars and LMS are
  Activities there, so they are here too.
- **Copying GIM Utilities' Compare code.** The compare/leaderboard code was
  rewritten from the design, not copied: the GIM checkout was outside what this
  build session could read. GIM keeps its own group-only Compare.

---

## Phase 0 — compliance

Read, in order:

1. `AGENTS.md` in this repo (the forbidden-features list at the bottom).
2. <https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features>
3. <https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1>

Then, for each feature in scope, write down: which rule it lands near, and the
precedent in the base client or an accepted hub plugin that shows it is
allowed. A feature with no precedent and no clean rule is not a feature yet.

### Phase 0 findings (completed 2026-11-18, Board session; recorded by the build agent)

| Feature | Rule it lands near | Precedent / verdict |
| --- | --- | --- |
| Look up any player by name, compare against you or anyone | Third-party client guidelines: no scouting players | **Allowed.** The base client Hiscores plugin looks up any name (panel box and menu Lookup). Data only from the official hiscores through RuneLite's `HiscoreClient`; no other HTTP, no new HTTP client. |
| Endpoint picker (Normal / Ironman / HCIM / UIM / GIM) | none | Same as the base Hiscores plugin's endpoint picker. |
| Friends and clan leaderboards | Player-group summaries / PvP scouting | **Allowed, no exact precedent.** Outside every rule because it uses only the player's own friends and clan names plus public hiscores, shown to that player. |
| Right-click "Compare" on a player (Board task-87232dff) | Menu-entry rules (R24) | **Built, precedent unconfirmed from source.** Same shape as the base Hiscores "Lookup": a `MenuAction.RUNELITE` entry for the plugin's own UI, one name, user click only, no auto-lookup. Added next to "Trade with" on scene players. Must be checked in game; if Hub review wants an exact match with `HiscorePlugin`, copy its menu handling. |

Hard limits that keep the friends/clan feature inside the verdict:

- No auto-lookup of nearby or visible players, or of anyone in the Wilderness / PvP worlds.
- Nothing stored or sent anywhere; no crowdsourcing; no lookup history of non-friends beyond the in-memory cache (10 minutes, 200 entries, dropped on shutdown).
- No reflection, no `java.io.File` / `RUNELITE_DIR` (`HubRulesTest` enforces).
- Rate limit: `LookupService` queues lookups, one at a time, at least 1.1 s apart; results cached 10 minutes; the panel shows "updated Xm ago"; redrawing reads held data and never fetches. A 400-member clan is loaded a page at a time (setting "Players per load", default 20) or by picking names.

Config: no "enable lookups" toggle. Every lookup is a direct result of a click on a name the player chose, through the same client the base Hiscores plugin uses. If Hub review asks for the third-party-server toggle from `AGENTS.md`, add `lookupEnabled` (default false) with the exact warning string.

### Out of scope — do not implement, do not propose workarounds

- Auto-lookup of nearby players (PvP scouting / player group summaries).
- PvP stats of opponents.
- Sharing or uploading comparisons, any crowdsourcing.

---

## Phase 0.5 — measure before building

If the plugin makes a claim about a number the client does not hand you
directly, measure it before designing around it. An estimate written into a
README becomes a promise you cannot keep.

### Phase 0.5 findings (completed YYYY-MM-DD)

<!-- Method, sample size, result, and the error bars. Raw captures stay in
     docs/measurements/ which is gitignored; conclusions live here. -->

---

## Phase 1 — reference reading

Which base-client plugin or hub plugin already does the closest thing, and
what does its source do? Copying the shape of something already accepted is
the cheapest compliance argument there is.

### Phase 1 findings (completed YYYY-MM-DD)

---

## Phase 2 — scope

What ships in v1, what is cut, and what the config surface is.

---

## Phase 3 — quality bar

- Pure logic separated from client access, and unit tested.
- `startUp` / `shutDown` symmetric: everything registered is unregistered.
- Nothing computed in an overlay that could be computed once per tick.
- No unused config keys, fields or imports.

---

## Phase 4 — getting it installed

See the `runelite-hub-submit` skill. Manifest, checklist, PR, stale bot.
