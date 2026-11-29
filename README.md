# Player Compare

Look up any player and compare skills, bosses and activities, with friends and clan leaderboards.

| Compare | Leaderboard |
| --- | --- |
| ![Compare tab: three players side by side, the leader of each skill tinted in their colour](docs/images/compare.png) | ![Leaderboard tab: skill tiles and a ranked list of friends and clan members](docs/images/leaderboard.png) |

The screenshots use made-up players (GIM1, GIM2, ...), not real accounts.

## What it shows

Adds a side panel with three tabs: Compare, Leaderboard and Group (the Group
tab is described below and needs the GIM Utilities plugin). The row of icons at the top picks which
hiscores to read: Normal, Ironman, Hardcore, Ultimate (and Group Ironman where
your client has it), like the base Hiscores plugin.

**Compare.** Two players side by side, and a **+** for a third: you, someone
from your friends list or clan chat, or type any name and press Enter. Right-click
*Compare* on a player in chat, your friends list, the clan lists or the world
opens the panel with that player picked. As soon as two are picked you get
one table of every skill, boss or activity the hiscores have for them, with the
highest number tinted in that player's colour. The icons above the table switch
between Skilling, Bossing, Activities and Minigames. *All*, *Behind* and
*Ahead* show every row, or only the rows where player 1 trails or leads.

**Leaderboard.** Choose whose names to draw from (your friends, your clan chat,
or both), select who to load, and rank them for any skill, boss or activity.
Each player keeps one colour whichever row you look at. With more than eight
players loaded, colours give way to rank shading, and your own row stays
highlighted. Tap a skill tile to rank that skill; bosses and activities come
from a list. The buttons: *Load* looks up the names you selected (and you),
*Next* loads the next page, *Stats* looks the loaded players up again, *Lists*
re-reads your friends list and clan chat.

### Group (with GIM Utilities)

If you also run the **GIM Utilities** plugin, the **Group** tab compares your
Group Ironman group: GIM Utilities decides who is in the group and what each
member shares, and hands it to this plugin inside the client. GIM's own
Compare tab has an *Open group compare* button that jumps here.

- **Leaderboard**: a grid of skill tiles with the group's best in the leader's
  colour; tap one to rank everyone. Bossing, Activities and Minigames list the
  hiscore counts GIM Utilities has read.
- **Compare**: two members side by side, with boss personal bests.
- **Group**: your group's summed hiscore experience against another group's
  (type up to 5 names). This is the only Group view that looks anything up,
  and only when you press its button.
- **Item**: search an item and see who in the group benefits most from it.
- **Banked XP**: what each member's bank and inventory would give in
  experience, and the group total with shared storage counted once.

Each member keeps one colour everywhere, in GIM's member order. Anything a
member has not shared shows `?` and never counts as a loss. Without GIM
Utilities the tab just says there is no group.

## Data

Everything comes from the **public OSRS hiscores**, through RuneLite's own
hiscores client (the one the base Hiscores plugin uses). Nothing else is
contacted. A name is looked up only when you pick or type it, or load it on the
leaderboard; nothing is looked up on its own, nearby players are never read,
and nothing is saved to disk.

The Group tab's figures come from GIM Utilities inside the client (RuneLite's
plugin messages), not from the internet. The item and banked-experience tables
are bundled, from the Old School RuneScape Wiki; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| Leaderboard from | Friends and clan | Whose names the leaderboard offers: friends, clan chat or both |
| Players per load | 20 | How many players one *Next* press looks up (5 to 50) |
| Compare in chat | On | Adds a right-click *Compare* to player names in chat |
| Compare in friends list | On | Adds *Compare* to names in your friends list |
| Compare in clan | On | Adds *Compare* to names in the clan member lists |
| Compare on players | On | Adds *Compare* when you right-click a player in the world |
| Show update notes | On | Prints what's new in chat once after the plugin updates |
| Group: Stats that count | all | Which stats *Item* adds up (copied once from GIM Utilities' setting) |
| Group: Item categories | all | Which item slots *Item* ranks (copied once from GIM Utilities' setting) |

## Limitations

- **Lookups are throttled.** About one a second, so 20 players take around
  20 seconds. A big clan is loaded a page at a time, or by picking names.
- **Results are remembered for 10 minutes**, in memory only. The refresh button
  and *Stats* look again. The panel shows how old the numbers are.
- **Unranked shows `?`.** The hiscores omit skills and bosses below their
  threshold, and an unknown value is never tinted or ranked.
- **Skills compare by experience** (shown as `99 (13.0M)`), so two 99s still
  have a leader. Combat level is worked out from the seven combat skills.
- **No quest points**: the hiscores do not carry them.
- **Minigames are listed under Activities**, as RuneLite's hiscores do.
- **Your clan list is the clan chat you are in** when the panel reads it; use
  *Lists* after joining or leaving.
- Never looks up nearby players and never shows PvP information. The
  right-click **Compare** entry (chat, friends list, clan lists, players in the
  world) works like the Hiscores plugin's *Lookup*: it only opens the panel and
  looks up that one name when you click it. Each place has its own setting.

Building and setup: [SETUP.md](SETUP.md).

## License

BSD-2-Clause. See [LICENSE](LICENSE).
