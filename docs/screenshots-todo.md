# Screenshots checklist

Capture these shots manually in a live developer client before submitting to the
RuneLite Plugin Hub. Never automate game input.

## Before you capture

- Launch the client with `./gradlew run` (see [SETUP.md](../SETUP.md)). For the
  Group tab shot, you can open a second client profile with
  `./gradlew run -PaltHome=/path/to/alt-home` to populate a RuneLite Party.
- **Placeholder names only:** every player name visible anywhere in a shot (side
  panel, roster list, rank rows, headers, right-click menu, chat, minimap, or
  overheads) must be replaced with **`GIM1`**, **`GIM2`** (and `GIM3`, `GIM4`,
  `GIM5` when more than two rows are shown). Never commit a real player, friend,
  clan, or group name.
- **Width requirement:** crop side-panel shots to the Player Compare panel and
  resize to **450 px wide** (2× the 225 px panel width, height > 200 px).
  `HubAssetsTest` enforces exact 450 px width for `compare.png` and
  `leaderboard.png`; match the same width for `group.png`.

## Shot list

1. **Compare tab — `docs/images/compare.png`**
   - **Where to stand:** Any quiet spot with no other players nearby (e.g. a
     quiet bank or player-owned house) and public chat cleared or hidden.
   - **What to open:** Click the **Player Compare** sidebar icon and select the
     **Compare** tab. Keep **Auto** selected in the top account-type row (or
     select an account-type icon so the endpoint badge is visible). Put `You` in
     slot `1` and a second player in slot `2`. Select the **Skilling** category
     icon and the **All** diff filter so the `Behind N` / `Ahead N` counts and
     tinted winning cells show clearly.
   - **Must show:** Top account-type row (`Auto` + hiscores icons), tab bar,
     both player slots, `+ Add a third player`, category icons, `All` / `Behind`
     / `Ahead` + refresh button, `updated ...` status line, and the side-by-side
     skill level table with leaders tinted in their colour.
   - **Placeholders:** Replace both header names and any visible slot name with
     `GIM1` and `GIM2`. Resize to 450 px wide.

2. **Leaderboard tab — `docs/images/leaderboard.png`**
   - **Where to stand:** Same quiet spot (only the side panel is cropped).
   - **What to open:** Switch to the **Leaderboard** tab. Pick `Friends` or
     `Friends and clan` in the source dropdown, select 2–5 entries (or press
     **Load** / **Next**), and wait for the lookups to finish so ranked rows
     appear under the skill grid. Tap a skill tile (such as **Overall** or a
     skill with a spread of levels) so the ranked list below is populated.
   - **Must show:** Source dropdown, roster list, `Load` / `Next` / `Stats` /
     `Lists` buttons, `Skills` dropdown, the 3-column skill tile grid with
     leader figures in each leader's colour, and **populated ranked rows** below
     (rank number, player name in colour, value, and your own row highlighted).
     *(The current `leaderboard.png` shows an empty ranking area under `Overall`
     and should be replaced with a populated ranking.)*
   - **Placeholders:** Replace every name in the roster list and ranked rows
     with `GIM1`, `GIM2` (plus `GIM3`, `GIM4`, `GIM5` as needed). Resize to
     450 px wide.

3. **Group tab — `docs/images/group.png`** *(missing — required so every tab is shown)*
   - **Where to stand:** Same quiet spot while joined to a **RuneLite Party**
     (open RuneLite's built-in **Party** plugin and join a party with at least
     one other member so the **Group** tab appears).
   - **What to open:** Switch to the **Group** tab, choose **Leaderboard** mode
     and the **Skilling** category. Wait for the party hiscores lookups to
     populate the tiles, then tap a skill tile (e.g. **Total level** or a skill
     with distinct levels) so the rank card below shows coloured bars.
   - **Must show:** `Group` tab active, mode toggle buttons (`Leaderboard`,
     `Compare`, `Group`, `Item`, `Banked XP`), category toggles, member colour
     legend, 3-column skill grid with leader colours, and the rank card with
     coloured progress bars.
   - **Placeholders:** Replace member names in the legend and rank card with
     `GIM1` and `GIM2`. Make sure no party passphrase is visible. Resize to
     450 px wide.

4. **Right-click Compare menu — `docs/images/compare-menu.png`** *(optional)*
   - **Where to stand:** Quiet spot with one test player visible (or with the
     Friends / Chat / Clan panel open).
   - **What to open:** Right-click a player in the world (or a name in Friends,
     Chat, or Clan) with the matching **Compare ...** setting enabled so the
     **Compare** menu entry is shown.
   - **Must show:** Tight crop of the context menu showing **Compare**.
   - **Placeholders:** Replace the target name in the menu with `GIM2` and crop
     out or redact any other names in the viewport or chat.

## After capturing

1. Add `docs/images/group.png` to the screenshot table in [README.md](../README.md).
2. Run `./gradlew build` to confirm `HubAssetsTest` passes.
3. Inspect every PNG in `docs/images/` to verify no real player, friend, clan,
   or group names remain.
