# RuneLite Plugin Hub submission guide: Player Compare

**Status: Not submitted.** Complete in-game testing, screenshot capture
([docs/screenshots-todo.md](screenshots-todo.md)), and the code-fix items below
before opening a PR against `runelite/plugin-hub`.

---

## 1. Hub rules audit (`origin/main` @ `0037a3bf`)

Checked against the `runelite/plugin-hub` README requirements, Jagex's
Third-Party Client Guidelines, RuneLite's Rejected-or-Rolled-Back Features, and
automated checks (`scripts/preflight.sh`, `tools/tokens.py`, `./gradlew test`).

### Mechanical checks passed

- `scripts/preflight.sh`: **0 failures, 1 expected warning** (R24 menu entry;
  see item 5 below).
- `./gradlew test`: **165 tests in 24 classes, 0 failures, 0 errors, 0 skipped**
  (includes `HubRulesTest`, `HubAssetsTest`, `GroupContractTest`,
  `NoGimWordingTest`).
- `python3 tools/tokens.py`: **~40,183 tokens** (limit: 200,000 for automatic
  review).
- `runelite-plugin.properties`: `displayName`, `author`, `description`, `tags`,
  `plugins=com.vinnyvangogh.playercompare.PlayerComparePlugin`, `version=`
  (blank), `build=standard`.
- `LICENSE`: BSD 2-Clause (`LICENSE:1-24`).
- `icon.png`: 48×48 RGBA PNG, 3,136 bytes (max 48×72).
- `build.gradle`: Java 11 (`options.release.set(11)`), zero non-RuneLite
  runtime dependencies (`compileOnly` `runelite-client:1.13.7` and Lombok only).
- `THIRD_PARTY_NOTICES.md`: CC BY-NC-SA 3.0 attribution for bundled OSRS Wiki
  tables (`item-requirements.txt`, `banked-xp.txt`).
- Forbidden language / API rules: no reflection, no subprocess/`Desktop`, no
  JNI/Unsafe/serialization/classloading, no `javax.sound`, no `java.io.File` /
  `RUNELITE_DIR` / `java.nio.file` in `src/main/`, no `Class.getResource(`, no
  custom HTTP client or `new Gson()`, no `Thread.sleep` / `awaitTermination`, no
  input automation, no `System.out`/`System.err`/`log.info`, specific
  `@ConfigGroup("player-compare")`.

### Failures, blockers, and recommended fixes (`file:line`)

1. **Dead template leftover class (`HealthRecovery`) — code fix needed**
   - `src/main/java/com/vinnyvangogh/playercompare/HealthRecovery.java:1-126`
   - `src/test/java/com/vinnyvangogh/playercompare/HealthRecoveryTest.java:1-121`
   - Unused class left over from an earlier scaffold (health-bar quantisation
     inversion); unreferenced anywhere in `src/main/java`. Delete both files
     before submitting so reviewers do not see dead combat-health code in a
     hiscores plugin.

2. **Deprecated RuneLite API call (`Client.createMenuEntry`) — code fix recommended**
   - `src/main/java/com/vinnyvangogh/playercompare/PlayerComparePlugin.java:637`
   - Calls deprecated `client.createMenuEntry(-2)` directly on `Client` (causes
     a `:compileJava` deprecation warning). Replace with
     `client.getMenu().createMenuEntry(-2)`.

3. **Blocking `HiscoreClient.lookup` on RuneLite's shared `ScheduledExecutorService` — code fix recommended**
   - `src/main/java/com/vinnyvangogh/playercompare/PlayerComparePlugin.java:120` (`@Inject ScheduledExecutorService`), `PlayerComparePlugin.java:171`, `PlayerComparePlugin.java:497` (`hiscoreClient.lookup(name, endpoint)`).
   - Synchronous `hiscoreClient.lookup(...)` performs blocking OkHttp I/O on
     RuneLite's shared executor, which can stall other plugins' scheduled tasks
     when the OSRS hiscores server is slow. Switch to non-blocking
     `hiscoreClient.lookupAsync(name, endpoint)` (as `GroupSupport.java:130`
     already does).

4. **Unthrottled burst hiscore lookups in Group vs Group — code fix recommended**
   - `src/main/java/com/vinnyvangogh/playercompare/GroupSupport.java:118-145`
     (called from `PlayerComparePlugin.java:233` and `GroupTab.java:748-755`).
   - Fires up to 5 concurrent `lookupAsync` calls per group (up to 10 total in
     two bursts) directly on `HiscoreClient`, bypassing `LookupService`'s 1.1 s
     spacing and 10-minute cache (contradicting `LookupService.java:16-17`).
     Route `groupExperience` through `LookupService` so all hiscore requests
     share the single throttled queue and cache.

5. **Restricted menu-entry hook (`preflight.sh` WARN — compliant, document in PR)**
   - `src/main/java/com/vinnyvangogh/playercompare/PlayerComparePlugin.java:619-642`
     (`onMenuEntryAdded` / `createMenuEntry`) and
     `PlayerComparePlugin.java:664-686` (`onMenuOptionClicked` /
     `menuManager.addPlayerMenuItem`).
   - Compliant: mirrors the base `Hiscore` plugin's `Lookup` option using
     `MenuAction.RUNELITE` / `MenuAction.RUNELITE_PLAYER`, only opens this
     plugin's own panel with that player's name, sends no server actions, never
     removes or reorders existing options, and each place has its own setting.

6. **Screenshots status for Hub readiness**
   - `docs/images/leaderboard.png` (populated ranked rows, `GIM1`–`GIM6`),
     `docs/images/group.png` (Group tab Skilling leaderboard and rank bars,
     `GIM1`–`GIM5`), `docs/images/group-bossing.png` (Group tab Bossing counts),
     and `docs/images/settings.png` (settings panel) are cropped to 450 px wide,
     metadata-stripped, and shown in `README.md`.
   - `docs/images/compare.png` (Dec 3) already shows the current populated
     Compare panel with placeholder names (`Player A`/`Player B`).
   - Only optional follow-up shots remain in
     [docs/screenshots-todo.md](screenshots-todo.md) (`compare-menu.png`, or
     refreshing `compare.png` to `GIM1`/`GIM2`).

7. **Repo hygiene & missing mechanical doc gate**
   - `tools/hub_ready.py` is not present in this repository (only
     `tools/tokens.py` is).
   - Stale/internal planning documents (`HUB-READY.md:1-72`, `BRIEF.md:1-123`,
     `docs/design/README.md:5-18`) and local tooling config are tracked in the
     repo. Review and remove or clean up before making the repository public.

8. **Minor non-blocking code hygiene notes**
   - `src/main/java/com/vinnyvangogh/playercompare/BankedXp.java:230-241`:
     recomputes the XP table instead of using `net.runelite.api.Experience.getXpForLevel`.
   - `src/main/java/com/vinnyvangogh/playercompare/SkillBoard.java:87-103`:
     recomputes combat level instead of calling `Experience.getCombatLevel` (as
     `PlayerStats.java:100` does).
   - `src/main/java/com/vinnyvangogh/playercompare/GroupTab.java:329,335`:
     loads `combat.png`/`overall.png` from `SkillIconManager.class` while
     `PlayerComparePanel.java:79-80` loads its own bundled copies via `Icons`.
   - `src/main/java/com/vinnyvangogh/playercompare/Metric.java:73-86`
     (`display`) and `Comparison.java:75-78` (`shortName`): unused in production
     code (tests only).

### Pre-submission checks (manual)

1. Check the slug `player-compare` is still free on the live Hub index:
   ```sh
   VERSION=$(curl -s https://raw.githubusercontent.com/runelite/plugin-hub/master/runelite.version)
   curl -s "https://api.runelite.net/runelite-$VERSION/pluginhub" \
     | python3 -c "import json,sys; print(json.load(sys.stdin).get('player-compare', 'not live yet'))"
   ```
   (`not live yet` confirms the slug is available.)
2. Finish in-game testing on `./gradlew run` at the exact commit SHA to be
   submitted, capture any optional shots in `docs/screenshots-todo.md` if
   desired, and run `scripts/preflight.sh --build`.
3. Confirm `https://github.com/VinnyVanGogh/player-compare-plugin` is public
   before opening the PR on `runelite/plugin-hub`.

---

## 2. Plugin Hub manifest

File path in `runelite/plugin-hub`: `plugins/player-compare` (no extension).
Leave `commit=` blank until the final tested commit is pushed to `main`, then
fill in the full 40-character SHA (`git rev-parse origin/main`). No `warning=`
line is required because the plugin contacts only RuneLite's built-in
`HiscoreClient` and makes no third-party network requests.

```properties
repository=https://github.com/VinnyVanGogh/player-compare-plugin.git
commit=
```

---

## 3. Plugin Hub PR body draft

> **Before pasting into `runelite/plugin-hub`:** re-verify the Technical section
> (test count, token count, and threading summary) against the exact commit SHA
> placed in `plugins/player-compare`.

**PR title:** `Add Player Compare`

```markdown
Adds **Player Compare**, a side-panel plugin for comparing 2–3 players side by side on the official OSRS hiscores, ranking your friends list and clan chat on any skill, boss, activity or minigame, and comparing members of a RuneLite Party.

- Repository: https://github.com/VinnyVanGogh/player-compare-plugin
- README: https://github.com/VinnyVanGogh/player-compare-plugin#readme

### Why this isn't a PR to an existing plugin

- **Core RuneLite `Hiscore` plugin:** The built-in Hiscores plugin is intentionally fast and focused on single-player lookups. Adding a multi-player side-by-side comparison table (`All` / `Behind` / `Ahead` filters, 2–3 slots, account-type auto-detection), a paginated friends/clan leaderboard with skill-tile rankings, and a RuneLite Party group view would substantially expand the UI and maintenance scope of a core plugin.
- **Wise Old Man:** A strong existing Hub plugin for tracking XP gains, clan competitions and managed groups, but it relies on an external third-party backend (`wiseoldman.net`) and registered groups. Player Compare contacts no third-party servers at all—it uses only RuneLite's built-in `HiscoreClient` against the official OSRS hiscores and works ad-hoc with any player name, your own friends/clan lists, or any RuneLite Party.
- **Niche leaderboard plugins (e.g. Kill Clog, Boss Milestones: Rank Among Friends, Noot's Rank Ladder):** These focus on collection logs, boss-only milestones, or surrounding hiscore ladder positions rather than general side-by-side comparison across all skills, bosses, activities and minigames plus friends/clan and Party leaderboards with zero external services.

### What it does

- **Compare tab:** Compare two players side by side (with **+ Add a third player** for a third) across Skilling, Bossing, Clues and activities, and Minigames. Filter by **All**, **Behind**, or **Ahead** relative to Player 1, with the leader of each row tinted in their colour. Skills compare by XP so two 99s still have a leader.
- **Account-type selector:** Defaults to **Auto** (detects Normal / Ironman / Hardcore / Ultimate on Compare; uses Normal on Leaderboard) with manual override icons matching the base Hiscores plugin.
- **Right-click `Compare`:** Optional menu entry on player names in chat, friends list, clan lists, and players in the world (each behind its own config toggle, mirroring the base Hiscores plugin's `Lookup`).
- **Leaderboard tab:** Load players from your friends list, clan chat, or both (selected names or paginated via **Next**, configurable 5–50 per load), tap any skill tile or choose a boss/activity/minigame, and view colour-coded rankings (switching to rank shading above 8 players, with your own row highlighted).
- **Group tab (RuneLite Party):** Appears automatically while you are in a RuneLite Party (and hides when you are not). Compares party members from public hiscores across Leaderboard, Compare, Group vs Group (up to 5 names per side), Item ("Who benefits most"), and Banked XP views. Optionally merges richer in-process figures if another plugin sends them over RuneLite's `PluginMessage` (`player-compare` namespace).

### Compliance

- **Network gate:** Uses only RuneLite's injected `HiscoreClient`—no third-party servers, no custom HTTP client, and no IP address submitted to external hosts. Every lookup is triggered by an explicit player action (picking/typing a name, clicking right-click `Compare`, pressing Load/Next/Stats, pressing *Compare with this group*, or opening the Group tab while in a RuneLite Party the player joined). Compare, leaderboard and party lookups are queued through `LookupService` (~1.1 s spacing, 10-minute in-memory cache capped at 200 entries).
- **Menu entries:** Adds `MenuAction.RUNELITE` entries in chat/friends/clan (`onMenuEntryAdded`) and a `MenuAction.RUNELITE_PLAYER` entry on world players (`MenuManager.addPlayerMenuItem("Compare")`), matching the base `Hiscore` plugin's `Lookup` pattern. Clicking only opens this plugin's side panel with that name; it never sends a game action and never removes or deprioritises existing menu entries. Each location has its own config toggle.
- **Cross-plugin communication:** Optional in-process `net.runelite.client.events.PluginMessage` on the injected `EventBus` (namespace `player-compare`) plus a one-time read-only `ConfigManager.getConfiguration` import for two Group filter keys. Zero reflection and zero shared classes.
- **Storage & bundled data:** Writes no files to disk (no `java.io.File` or `RUNELITE_DIR`, enforced by `HubRulesTest`). Settings use RuneLite's `ConfigManager` under `@ConfigGroup("player-compare")`. Bundled OSRS Wiki tables (`item-requirements.txt`, `banked-xp.txt`) are loaded via `getResourceAsStream` and attributed under CC BY-NC-SA 3.0 in `THIRD_PARTY_NOTICES.md`.
- **Deliberately not built:**
  - No automatic lookup of nearby/visible scene players (PvP target scouting / player group summaries).
  - No PvP opponent stats or Wilderness/PvP-world triggers (PvP target scouting).
  - No uploading, sharing, or crowdsourcing of lookups (data & privacy restrictions).
  - No automatic party joining (user joins parties via RuneLite's own Party plugin).

### Technical

- **Dependencies:** None beyond `runelite-client` (`compileOnly`) and Lombok (`compileOnly` / `annotationProcessor`).
- **Java / build:** Java 11 (`options.release.set(11)`), `build=standard`, `icon.png` 48×48 RGBA PNG (3,136 bytes).
- **Licence:** BSD-2-Clause (`LICENSE`), plus CC BY-NC-SA 3.0 notices (`THIRD_PARTY_NOTICES.md`).
- **Threading & lifecycle:** Swing updates run on the EDT (`SwingUtilities.invokeLater`), client/item reads on `ClientThread`, and hiscore lookups off the client thread. `startUp()` and `shutDown()` are symmetric: navigation button and player menu option are unregistered, the Group polling future is cancelled with `cancel(false)`, and the in-memory lookup cache is cleared without blocking.
- **Size & tests:** ~40k tokens (well under the 200k automatic-review limit); 165 unit tests across 24 test classes (`./gradlew test`), including `HubRulesTest`, `HubAssetsTest`, `GroupContractTest`, and `NoGimWordingTest`.
```
