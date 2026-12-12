# Player Compare

Look up any player and compare skills, bosses and activities, with friends and clan leaderboards.

| Compare | Leaderboard | Group |
| --- | --- | --- |
| ![Compare tab: two players side by side, the leader of each skill tinted in their colour](docs/images/compare.png) | ![Leaderboard tab: friends list, skill tiles and ranked players with your row highlighted](docs/images/leaderboard.png) | ![Group tab: party member skill tiles and ranked progress bars](docs/images/group.png) |

| Group — Bossing | Settings |
| --- | --- |
| ![Group tab in Bossing view: boss kill counts coloured by group leader](docs/images/group-bossing.png) | ![Player Compare settings panel](docs/images/settings.png) |

The screenshots are from a real client, with player names replaced by placeholders.

## What it shows

Adds a side panel with three tabs: **Compare**, **Leaderboard**, and **Group** (shown while you
are in a RuneLite Party or another plugin shares group data). The top row starts with **Auto**
(on Compare, reads your own mode from the client and detects others' active mode across hiscores
by matching overall XP, marking fallen hardcores *Ironman (was HCIM)*; on Leaderboard, uses
*Normal*) followed by override icons: *Normal*, *Ironman*, *Hardcore Ironman*, *Ultimate Ironman*
(and Group Ironman if the client exposes it). Switching clears loaded leaderboard rows and re-runs Compare.

**Compare.** Pick two players across slots `1` and `2` (slot `1` defaults to *You*), or click
**+ Add a third player** (`-` removes it): pick *You*, a friend or clan member, or type any name
and press Enter. Right-click *Compare* on a player in chat, your friends list, clan lists, or the
world (or a lookup action from another plugin) opens the panel with that player picked. Once two
players are chosen, one table fills automatically with each row's leader tinted in their colour.
Your own skills, total, and combat level come live from the client (tagged *live*, including
unranked skills); your hiscores are fetched only when you open *Bossing*, *Clues and activities*,
or *Minigames* (showing `-` there if unavailable). Above the table, four icons switch categories,
*All* / *Behind* / *Ahead* filter relative to Player 1, and the refresh button bypasses the cache.

**Leaderboard.** Pick *Friends*, *Clan chat*, or *Friends and clan*, select names (or page through
them), and rank loaded players across **Skills**, **Bossing**, **Activities**, or **Minigames**.
Under *Skills*, a 3-column tile grid covers every skill plus *Overall*, *Combat*, and *Clue
Scrolls (all)* (showing your live levels first, then each tile's best loaded value; tap a tile to
rank it); other categories use a metric dropdown. Up to eight loaded players keep fixed colours
across every metric; past eight, rows switch to rank shading while your own row stays highlighted.
Buttons: *Load* looks up selected names (and you on first load), *Next* loads the next page,
*Stats* re-fetches loaded players, and *Lists* re-reads your friends list and clan chat.

### Group (RuneLite Party)

The **Group** tab compares the members of your **RuneLite Party**. Join a party yourself (the
plugin never joins automatically) and the tab appears with everyone in it, filled from the public
hiscores while open; with no party (and no shared data from another plugin) the tab is hidden.
Other plugins can also send richer shared figures (banked items, quest points, personal bests)
inside the client, which merge on top of the hiscores.

- **Leaderboard**: skill tiles showing the group's best in the leader's colour (tap to rank), plus Bossing, Activities, and Minigames counts.
- **Compare**: two members side by side, including boss personal bests.
- **Group**: your group's summed hiscore XP against another group's (up to 5 names) when you press *Compare with this group*.
- **Item**: search an item and press *Who benefits most?* to rank members by upgrade value.
- **Banked XP**: what each member's bank and inventory would give in XP, plus the group total with shared storage counted once.

Each member keeps one colour everywhere, in party order. Unknown figures show `?` and never count as a loss.

## Data

Your own skills, total, combat level, and account type on Compare come straight from the game
client. Other players' stats (and your own bosses, clues, activities, and minigames when opened)
come from the **public OSRS hiscores** through RuneLite's own `HiscoreClient` (the one the base
Hiscores plugin uses). Nothing else is contacted. A name is looked up only when you pick or type
it, click *Compare* (or another plugin's lookup action), load it on the leaderboard, press
*Compare with this group*, or (while the Group tab is open) is in the RuneLite Party you joined;
nearby players are never read, and nothing is saved to disk.

Richer Group figures and lookup requests from other plugins arrive inside the client (RuneLite's
`PluginMessage`), not from the internet. Bundled item-requirement and banked-experience tables come
from the Old School RuneScape Wiki; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| Leaderboard from | Friends and clan | Whose names the leaderboard offers: *Friends*, *Clan chat*, or *Friends and clan* |
| Players per load | 20 | How many players one *Next* press looks up (5 to 50) |
| Compare in chat | On | Adds a right-click *Compare* option to player names in chat |
| Compare in friends list | On | Adds *Compare* to names in your friends list |
| Compare in clan | On | Adds *Compare* to names in the clan member lists |
| Compare on players | On | Adds *Compare* when you right-click a player in the world |
| Stats that count *(Group)* | *(blank = all)* | Comma-separated stats *Who benefits most?* adds up (`melee_attack`, `melee_strength`, `ranged_attack`, `ranged_strength`, `magic_attack`, `magic_damage`, `defence`, `prayer`; copied once from an older settings group if set) |
| Item categories *(Group)* | *(blank = all)* | Comma-separated slots *Who benefits most?* ranks (`head`, `cape`, `neck`, `ammo`, `weapon`, `body`, `shield`, `legs`, `hands`, `feet`, `ring`, `inventory`; copied once from an older settings group if set) |
| Show update notes | On | Prints what's new in chat once after the plugin updates |
| Sidebar position | 7 | Where the icon sits in the sidebar (-99 to 99; lower is nearer the top, applies at once) |

## Limitations

- **Lookups are throttled.** Compare, leaderboard, group-vs-group, and party lookups share one queue (at least 1.1 s apart, around 22 s for 20 players). Load big clans in pages with *Next* or by picking names.
- **Results stay in memory for 10 minutes** (up to 200 entries, plus detected account modes) and clear on shutdown. The refresh button and *Stats* look again; both tabs show how old the numbers are.
- **Unranked values.** The hiscores omit skills and counts below their threshold, showing `?` (never tinted or ranked). On Compare, your own skills always show live client levels.
- **Skills compare by experience while cells show levels** (counts above `99,999` compact to `K`/`M`/`B`), so two 99s still have a leader. Combat level comes from the seven combat skills (or live client combat for you).
- **Group Ironman hiscores** index teams rather than individual players, so look up Group Ironman characters under *Normal*.
- **No quest points from hiscores**: Compare and Leaderboard omit them, and the Group tab shows `?` unless another plugin shares them.
- **Lists follow login and clan chat.** Joining or leaving a clan channel refreshes automatically; press *Lists* after adding or removing friends.
- **No scouting or PvP info.** Nearby scene players are never read. Right-click *Compare* works like the Hiscores plugin's *Lookup*: it only opens the panel for the one name you clicked, and each menu location has its own setting.

Building and setup: [SETUP.md](SETUP.md). Licence: BSD-2-Clause ([LICENSE](LICENSE)).
