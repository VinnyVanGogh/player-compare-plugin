# Design reference

Mockup v2 (hiscores-style skill grid, two-column compare table, higher value
tinted in that player's colour):
<https://claude.ai/artifact/7DtAGr4RYbzGXQZ4sDYCTT>

The HTML source is `gim-compare-v2.html` under the Board's mockups scratchpad
(about 300 lines, mostly embedded skill icons). It was not copied here: the
plugin draws RuneLite's own skill icons at runtime, so the file adds nothing
the build needs. Copy it in if you want the design versioned with the code.

Where the plugin differs from the mockup, and why:

- **Quest points** row: not on the hiscores, so not shown.
- **Minigames** tab: RuneLite's hiscore types have no minigame class; they are
  under Activities.
- **Colours**: eight Okabe-Ito colours (the mockup shows five); past eight
  players the leaderboard switches to rank shading and highlights your row.
- Bosses and activities are real hiscores counts, not the mockup's sample data.
