# Player Compare: setup and development

The README is for players and stays short. Everything else lives here.

## Building

```sh
./gradlew build         # compiles and runs the tests, including HubRulesTest and HubAssetsTest
./gradlew run           # launches a developer client with the plugin side-loaded
./gradlew run -PaltHome=/path/to/alt-home  # second client profile for party testing
python3 tools/tokens.py # Plugin Hub token count (automatic review skips > 200k)
scripts/preflight.sh    # mechanical Plugin Hub checks before a PR (pass --build to run Gradle)
```

Logging in to the developer client uses a Jagex account:
<https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts>

## Files on disk

The plugin writes no files of its own (settings are stored through RuneLite's
`ConfigManager`). Lookup results are held in memory for ten minutes (up to 200
entries) and dropped on shutdown.

## Sidebar position

`player-compare.sidebarPosition` (default 7, range -99 to 99) sets the
sidebar icon's priority. Lower sits nearer the top. Changing it removes and
re-adds the navigation button at once, with the same panel.

## Screenshots

README images live in `docs/images/`. Use placeholder account names (`GIM1`,
`GIM2`), never a real player's name. `HubAssetsTest` verifies that
`docs/images/compare.png` and `docs/images/leaderboard.png` exist and are 450 px
wide (2× the 225 px panel width). See [docs/screenshots-todo.md](docs/screenshots-todo.md)
for the capture checklist.
