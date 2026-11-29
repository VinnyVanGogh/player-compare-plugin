# Plugin Hub readiness: Player Compare

Prepared 2026-11-29 (task RUNELITE-568). **Nothing has been submitted.** The Hub
freeze applies: this PR changes docs only, no features.

Legend: **done** = already true on main; **fixed** = fixed in this PR; **BOARD** = only the Board can do it.

## Checklist

| Item | Status | Evidence |
| --- | --- | --- |
| `runelite-plugin.properties`: displayName, author, description, tags, `plugins=`, `build=standard` | done | Matches `@PluginDescriptor`. `version=` is blank on purpose (the Hub ignores it). |
| Slug / `internalName` `player-compare` | done | Name collision on the live Hub index not checked (no network in the run). **BOARD**: run the index check below before submitting. |
| Config group `player-compare`, specific, not generic | done | `scripts/preflight.sh`. Group and every `keyName` are frozen once published. |
| Config names fit the settings panel | done | 7 visible items plus the Group section; names are short, descriptions one sentence. |
| README matches what ships | fixed | Said "two tabs" (there are three) and omitted five settings. Settings table now lists all of them. |
| Group tab screenshot | BOARD (optional) | `docs/images/` has Compare and Leaderboard only. The Group tab needs GIM Utilities running to capture. Not a Hub requirement. |
| SETUP.md matches | done | Build commands and "writes no files" are accurate. |
| Licence | done | BSD-2-Clause `LICENSE` at the root. |
| OSRS Wiki data (CC BY-NC-SA 3.0) | done | `THIRD_PARTY_NOTICES.md` credits both bundled tables (`item-requirements.txt`, `banked-xp.txt`) and README links it. |
| No reflection, processes, Unsafe, Gson/OkHttp construction, `Thread.sleep`, `Desktop` | done | `scripts/preflight.sh`: nothing failed. |
| Filepath API / no `java.io.File` | done | Plugin writes no files; bundled tables read via `getResourceAsStream`. `HubRulesTest` guards it. |
| Network | done | Only RuneLite's `HiscoreClient`. No third-party host, so no manifest `warning=` needed. |
| Menu entries (R24) | done | `MenuAction.RUNELITE` entries for the plugin's own panel plus `menuManager` player option; same pattern as the Hiscores plugin's Lookup. Preflight WARN is expected. |
| Cross-plugin messaging | done | `PluginMessage` on the injected EventBus; reads GIM Utilities' config with `ConfigManager.getConfiguration`. |
| Size vs 200k-token limit | done | `python3 tools/tokens.py`: about 38,043 tokens. |
| Dependencies | done | Only `runelite-client` (compileOnly, pinned 1.13.7) and Lombok. Nothing needing dependency verification. |
| `icon.png` | done | 48x48 RGBA PNG, 465 bytes. |
| Agent scaffolding not tracked | done with note | No `CLAUDE.md`/`AGENTS.md`/`.claude`. `BRIEF.md` and `.staypoint/deploy.toml` are tracked; harmless, but the Board may want them untracked before submitting. |
| `./gradlew build` | done | BUILD SUCCESSFUL. 148 tests in 21 classes, 0 failures, 0 errors, 0 skipped. |
| `tools/hub_ready.py` | n/a | The `runelite-hub-submit` skill names it, but this repo does not have it. README/SETUP/screenshot freshness was checked by hand instead. |
| Companion plugin: GIM Utilities | **BLOCKER?** | See Blockers. |

## In-game test steps (Board, before submitting)

Run `./gradlew run` (developer client, Jagex login per SETUP.md). No game input is automated.

1. Open the Player Compare panel from the sidebar. Confirm three tabs: Compare, Leaderboard, Group.
2. Compare: pick yourself and type a second name, press Enter. Table fills; leader tinted per row. Try the Skilling/Bossing/Activities/Minigames icons and All/Behind/Ahead. Add a third player with **+**.
3. Hiscores mode icons (Normal, Ironman, Hardcore, Ultimate): switch and confirm the numbers change.
4. Right-click **Compare** on a name in chat, the friends list, a clan list and a player in the world. Each opens the panel with that player picked. Turn each off in Settings and confirm the entry disappears.
5. Leaderboard: pick Friends, Clan, then Both; **Load**, **Next**, **Stats**, **Lists**. Tap a skill tile and pick a boss from the list. Check own-row highlight, and rank shading with more than 8 players.
6. Settings panel: all names and descriptions read well; Players per load limited to 5 to 50.
7. Group (needs GIM Utilities in a group): Leaderboard, Compare, Group (up to 5 names), Item, Banked XP. Without GIM Utilities the tab says there is no group.
8. Restart the client: settings persist; update notes appear once in chat (or not, if turned off).
9. Confirm no names other than placeholders are in committed screenshots.

## Manifest for the Hub PR

File `plugins/player-compare` in a fork of `runelite/plugin-hub`, branched from `upstream/master`:

```
repository=https://github.com/VinnyVanGogh/player-compare-plugin.git
commit=<full 40-char SHA of main after this PR is merged>
```

Get the commit with `git fetch origin && git rev-parse origin/main` after the merge, and confirm the Board's in-game testing was done at that exact SHA. No `warning=` line is needed (no non-RuneLite host). Open one PR only; push fixes to it.

Slug check before writing the manifest:

```sh
VERSION=$(curl -s https://raw.githubusercontent.com/runelite/plugin-hub/master/runelite.version)
curl -s "https://api.runelite.net/runelite-$VERSION/pluginhub" | python3 -c "import json,sys; print(json.load(sys.stdin).get('player-compare', 'not live yet'))"
```

`not live yet` means the slug is free.

## Blockers and risks

- **GIM Utilities (companion).** The Group tab only works when GIM Utilities is installed and sends its `PluginMessage`s, and GIM's Compare tab expects this plugin. I could not confirm in the run whether either is on the Hub. If GIM Utilities is not on the Hub, the Group tab is dead for Hub users, though the other tabs work and the plugin degrades to "no group". Decide: submit together, or GIM first, or ship as is. **BOARD.**
- Two-plugin config copy: Group settings are copied once from the `gimutilities` config group. Harmless if absent.
- Hub review is not FIFO; a `waiting for author` label starts a 7-day close timer.
