# Player Compare

Look up any player and compare skills, bosses and activities, with friends and clan leaderboards

## What it does

Adds a side panel with two tabs.

**Compare.** Pick two players: you, someone from your friends list or clan
chat, or type any name. Press *Compare* and you get a two-column table of
every skill, boss and activity the hiscores have for them, with the higher
number tinted in that player's colour. The *Hiscores* box at the top picks
Normal, Ironman, Hardcore, Ultimate (and Group Ironman where your client has
it), like the base Hiscores plugin.

**Leaderboard.** Choose whose names to draw from (your friends, your clan
chat, or both), select who to load, and rank them for any skill, boss or
activity. Each player keeps one colour whichever row you look at. With more
than eight players loaded, colours give way to rank shading, and your own row
stays highlighted. Tap a skill icon to rank a skill; bosses and activities come
from a list.

Everything comes from the official hiscores, one lookup at a time. Nothing is
looked up until you ask, and nothing is saved.

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| Leaderboard from | Friends and clan | Whose names the leaderboard offers: friends, clan chat or both |
| Players per load | 20 | How many players one *Load next* press looks up (5 to 50) |

## Limitations

- **Lookups are throttled.** About one a second, so 20 players take around
  20 seconds. A big clan is loaded a page at a time, or by picking names.
- **Results are remembered for 10 minutes**, in memory only. *Refresh* looks
  again. The panel shows how old the numbers are.
- **Unranked shows `?`.** The hiscores omit skills and bosses below their
  threshold, and an unknown value is never tinted or ranked.
- **Skills compare by experience** (shown as `99 (13.0M)`), so two 99s still
  have a leader. Combat level is worked out from the seven combat skills.
- **No quest points**: the hiscores do not carry them.
- **Minigames are listed under Activities**, as RuneLite's hiscores do.
- **Your clan list is the clan chat you are in** when the panel reads it; use
  *Re-read lists* after joining or leaving.
- Never looks up nearby players, never shows PvP information, and has no
  right-click entry.

Building and setup: [SETUP.md](SETUP.md).

## License

BSD-2-Clause. See [LICENSE](LICENSE).
