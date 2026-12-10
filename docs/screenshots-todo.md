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

*(Done: `docs/images/leaderboard.png`, `docs/images/group.png`, `docs/images/group-bossing.png`, and `docs/images/settings.png` are captured, cleaned with `GIM1`–`GIM6` placeholders, cropped to 450 px wide, metadata-stripped, and added to [README.md](../README.md).)*

1. **Compare tab — `docs/images/compare.png`** *(refresh recommended: your column now shows the `live` tag beneath your name)*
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
     / `Ahead` + refresh button, `updated ...` status line, the `live` tag under
     your column header, and the side-by-side skill level table with leaders
     tinted in their colour.
   - **Placeholders:** Replace both header names and any visible slot name with
     `GIM1` and `GIM2`. Resize to 450 px wide and strip PNG metadata.

2. **Right-click Compare menu — `docs/images/compare-menu.png`** *(optional)*
   - **Where to stand:** Quiet spot with one test player visible (or with the
     Friends / Chat / Clan panel open).
   - **What to open:** Right-click a player in the world (or a name in Friends,
     Chat, or Clan) with the matching **Compare ...** setting enabled so the
     **Compare** menu entry is shown.
   - **Must show:** Tight crop of the context menu showing **Compare**.
   - **Placeholders:** Replace the target name in the menu with `GIM2`, crop
     out or redact any other names in the viewport or chat, and strip PNG
     metadata.

## After capturing

1. Update [README.md](../README.md) if adding a new image file (such as `compare-menu.png`).
2. Run `./gradlew build` to confirm `HubAssetsTest` passes.
3. Inspect every PNG in `docs/images/` to verify no real player, friend, clan,
   or group names remain and PNG metadata is stripped.
