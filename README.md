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

Adds a side panel with three tabs: Compare, Leaderboard and Group (the Group
tab is described below and appears while you are in a RuneLite Party). The top
row starts with **Auto** (detects each player's account type on Compare; uses
Normal on Leaderboard) followed by icons to pick a specific hiscores list:
Normal, Ironman, Hardcore, Ultimate (and Group Ironman where your client has
it), like the base Hiscores plugin.

**Compare.** Two players side by side, and **+ Add a third player** for a third:
you, someone from your friends list or clan chat, or type any name and press
Enter. Right-click *Compare* on a player in chat, your friends list, the clan
lists or the world opens the panel with that player picked. Your own skills,
total and combat come live from the game client (tagged *live*, including
unranked skills), and your hiscores are only looked up when you open Bossing,
Clues and activities, or Minigames. The icons above the table switch categories;
*All*, *Behind* and *Ahead* show every row, or only where player 1 trails or leads.

**Leaderboard.** Choose whose names to draw from (your friends, your clan chat,
or both), select who to load, and rank them for any skill, boss or activity.
Each player keeps one colour whichever row you look at. With more than eight
players loaded, colours give way to rank shading, and your own row stays
highlighted. Tap a skill tile to rank that skill; bosses and activities come
from a list. The buttons: *Load* looks up the names you selected (and you),
*Next* loads the next page, *Stats* looks the loaded players up again, *Lists*
re-reads your friends list and clan chat.

### Group (RuneLite Party)

The **Group** tab compares the members of your **RuneLite Party**. It works on
its own: join a party (you click to join, the plugin never does) and the tab
appears with everyone in it, filled in from the public hiscores while the tab
is open. With no party (and no shared data from another plugin) the tab is
hidden. Other plugins can also send richer shared figures (banked items, quest
points, personal bests) inside the client; when they do, those are used on top
of the hiscores.

- **Leaderboard**: a grid of skill tiles with the group's best in the leader's
  colour; tap one to rank everyone. Bossing, Activities and Minigames list the
  hiscore counts that were read.
- **Compare**: two members side by side, with boss personal bests.
- **Group**: your group's summed hiscore experience against another group's
  (type up to 5 names). Looks up both groups on the public hiscores when you
  press *Compare with this group*.
- **Item**: search an item and see who in the group benefits most from it.
- **Banked XP**: what each member's bank and inventory would give in
  experience, and the group total with shared storage counted once.

Each member keeps one colour everywhere, in party order. Anything not known
for a member shows `?` and never counts as a loss.

## Data

Your own skills, total, combat level and account type on Compare come straight
from the game client. Other players' stats (and your own bosses, clues and
activities when opened) come from the **public OSRS hiscores**, through
RuneLite's own hiscores client (the one the base Hiscores plugin uses). Nothing
else is contacted. A name is looked up only when you pick or type it, load it on
the leaderboard, press *Compare with this group* on the Group tab, or (while the
Group tab is open) is in the RuneLite Party you joined; nearby players are never
read, and nothing is saved to disk.

Richer Group figures another plugin sends arrive inside the client (RuneLite's
plugin messages), not from the internet. The item and banked-experience tables
are bundled, from the Old School RuneScape Wiki; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| Leaderboard from | Friends and clan | Whose names the leaderboard offers: friends, clan chat or both |
| Players per load | 20 | How many players one *Next* press looks up (5 to 50) |
| Sidebar position (`player-compare.sidebarPosition`) | 7 | Where the icon sits in the sidebar, -99 to 99. Lower is nearer the top. Applies at once |
| Compare in chat | On | Adds a right-click *Compare* to player names in chat |
| Compare in friends list | On | Adds *Compare* to names in your friends list |
| Compare in clan | On | Adds *Compare* to names in the clan member lists |
| Compare on players | On | Adds *Compare* when you right-click a player in the world |
| Show update notes | On | Prints what's new in chat once after the plugin updates |
| Group: Stats that count | all | Which stats *Item* adds up (copied once from an older settings group if you had one) |
| Group: Item categories | all | Which item slots *Item* ranks (copied once from an older settings group if you had one) |

## Limitations

- **Lookups are throttled.** Compare, leaderboard and party lookups run one at a
  time, about one a second, so 20 players take around 20 seconds. A big clan is
  loaded a page at a time, or by picking names.
- **Results are remembered for 10 minutes**, in memory only (up to 200 entries).
  The refresh button and *Stats* look again. The panel shows how old the numbers
  are.
- **Unranked shows `?`.** The hiscores omit skills and bosses below their
  threshold, and an unknown value is never tinted or ranked.
- **Skills compare by experience** (the table shows each skill's level), so two
  99s still have a leader. Combat level is worked out from the seven combat
  skills.
- **No quest points from hiscores**: Compare and Leaderboard do not show them,
  and the Group tab shows `?` unless another plugin sends them.
- **Your clan list is the clan chat you are in** when the panel reads it; use
  *Lists* after joining or leaving.
- Never looks up nearby players and never shows PvP information. The
  right-click **Compare** entry (chat, friends list, clan lists, players in the
  world) works like the Hiscores plugin's *Lookup*: it only opens the panel and
  looks up that one name when you click it. Each place has its own setting.

Building and setup: [SETUP.md](SETUP.md). Licence: BSD-2-Clause ([LICENSE](LICENSE)).
