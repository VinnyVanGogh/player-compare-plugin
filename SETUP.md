# Player Compare: setup and development

The README is for players and stays short. Build commands, Plugin Hub packaging,
in-client message contracts, and repo conventions live here.

## Building and running

Requires a JDK (11 or newer). The build compiles to Java 11 bytecode
(`options.release.set(11)`) against the pinned `runelite-client` version in
`build.gradle` (`1.13.7`), matching `.github/workflows/build.yml`. Runtime
dependencies (`Gson`, `Guice`, `OkHttp`) come transitively from
`runelite-client` and are `@Inject`ed, never declared in `build.gradle`.

```sh
./gradlew build                            # compile and run headless unit tests (HubRulesTest, HubAssetsTest, contracts)
./gradlew test -Pheadful                   # run unit tests with java.awt.headless=false
./gradlew run                              # launch a developer client (--developer-mode --debug)
./gradlew run -PaltHome=/path/to/alt-home  # launch a second client with an isolated .runelite directory
python3 tools/tokens.py                    # Plugin Hub token estimate (warns >= 190k; --check fails > 200k)
scripts/preflight.sh --build               # mechanical Plugin Hub checks + Gradle build
```

On macOS, `./gradlew run` adds `--add-exports java.desktop/com.apple.eawt=ALL-UNNAMED`
automatically so `OSXFullScreenAdapter` starts cleanly on JDK 11+.

Logging in to the developer client with a Jagex account:
<https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts>

## Plugin Hub packaging and frozen config keys

`runelite-plugin.properties` uses `build=standard` and leaves `version=` empty
(the Hub sets the version and substitutes its own `build.gradle` and
`settings.gradle` when packaging).

Once published on the Plugin Hub, the plugin slug, `@PluginDescriptor`
`internalName` (`"player-compare"`), `@ConfigGroup("player-compare")`, and every
`@ConfigItem` `keyName` in `PlayerCompareConfig` are frozen — renaming any of
them resets existing users' settings:

- `leaderboardSource` (*Leaderboard from*, default `BOTH`), `pageSize` (*Players per load*, default `20`, range `5`–`50`)
- `compareInChat`, `compareInFriends`, `compareInClan`, `comparePlayers` (right-click *Compare* toggles, default `true`)
- `compareStats` (*Stats that count*) and `compareCategories` (*Item categories*) under `@ConfigSection` `group` (blank = all; copied read-only once from `gimutilities` on startup when unset)
- `showUpdateNotes` (*Show update notes*, default `true`) and hidden `lastUpdateNotes` (records the last `UpdateNotes.VERSION` shown in chat)
- `sidebarPosition` (*Sidebar position*, default `7`, range `-99`–`99`; changing it removes and re-adds the `NavigationButton` at the new priority immediately, keeping the same panel)

## Cross-plugin `PluginMessage` contracts

Companion plugins communicate in-process over RuneLite's `PluginMessage` on the
injected `EventBus` (namespace `"player-compare"`), with no reflection, shared
classes, or compile dependency:

- [docs/contracts/player-compare-group-v1.md](docs/contracts/player-compare-group-v1.md) —
  `hello` / `ready` / `request` / `snapshot` / `open` / `bye` handshake for
  merging optional shared group figures (levels, quest points, personal bests,
  equipment, inventory, bank, group storage) on top of `PartyService` and
  hiscores (`GroupContractTest`).
- [docs/contracts/player-compare-lookup-v1.md](docs/contracts/player-compare-lookup-v1.md) —
  `lookup` (`{v: 1, source, name}`) allowing any plugin to open the Compare tab
  for a validated player name on an explicit user click (`LookupMessageTest`).

## Plugin Hub watcher

To track a `runelite/plugin-hub` submission PR and watch for the plugin
appearing in the live Hub index:

```sh
python3 scripts/hub-watch.py --init         # create .hubwatch.json
python3 scripts/hub-watch.py --test-notify  # verify macOS notifications work
python3 scripts/hub-watch.py --peek         # inspect PR and Hub index without writing state
scripts/install-watcher.sh                  # install 30-min launchd poller (--uninstall to remove)
python3 scripts/pr-dash.py                  # read-only terminal dashboard (requires pip install textual)
```

## Files on disk

The plugin writes no files of its own (`HubRulesTest` forbids `java.io.File` and
`RUNELITE_DIR`; settings use RuneLite's `ConfigManager`). Lookup results and
detected account statuses are held in memory for 10 minutes (up to 200 entries)
and dropped on `shutDown()`. Bundled OSRS Wiki tables (`item-requirements.txt`,
`banked-xp.txt`) are loaded via `getResourceAsStream` and attributed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Local watcher state (`.hubwatch.state.json`), raw live-client measurement
captures (`docs/measurements/*.csv`), `.staypoint/`, and local agent instruction
files (`CLAUDE.md`, `AGENTS.md`, `GEMINI.md`, `.claude/`, `.cursor/`) are
gitignored so account names and local tooling never enter the repository.

## Screenshots

README images live in `docs/images/`. Use placeholder account names (`GIM1`,
`GIM2`, ...), never a real player's name, redact any names visible in panels,
chat, overheads, or the minimap, and strip PNG metadata before committing.
`HubAssetsTest` verifies `icon.png` (`32–48 × 32–72 px`, currently `48×48`) and
checks that `docs/images/compare.png` and `docs/images/leaderboard.png` exist at
`450 px` wide (`2×` the `225 px` `PluginPanel.PANEL_WIDTH`, height `> 200 px`).
See [docs/screenshots-todo.md](docs/screenshots-todo.md) for the capture
checklist.
