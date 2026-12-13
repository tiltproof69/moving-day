# Shot list

Seven shots for CurseForge, Modrinth and GitHub. **All real captures, no edited or generated images** (Modrinth bans
AI-generated images on project pages). For the project icon use [assets/moving-day-icon-400.png](../assets/moving-day-icon-400.png)
(400×400, CurseForge) or the 512 px version; do not make new icon art with AI tools.

## Before every session

- Build the world as in [README.md](README.md); `config/movingday/plan.json` is [plan.json](plan.json)
  (`reminders.cooldownMinutes` is 1, so the login card comes back after a one-minute relog).
- Video settings: 1920×1080 window, GUI scale 3, FOV 70, render distance 8, smooth lighting on, brightness 50%.
  Game language English (US). F3+H (advanced tooltips) **off**.
- Clear the chat before each shot with `F3+D`.
- Camera positions are `/tp @s <x> <y> <z> <yaw> <pitch>`; yaw 0 looks south, into the room.
- Rebuild between takes: `/function movingday_showcase:build`.

## 1. GIF: the storage room is packed (10 s)

Storage room → `[Pack my stuff]` → chests turn into named barrels → result card "… 0 items lost".

| | |
|---|---|
| Camera | `/tp @s 5.5 -60 1.0 0 15` (inside the room, all 9 chests in view; every chest is within `pack here`'s default radius of 6) |
| Setup | `/function movingday_showcase:build`, then the camera command, then `F3+D` |
| Record | 1. `/movingday` (the card with its buttons). 2. Click **[Pack my stuff]**, then **[Confirm]** (your items become parcels). 3. Click the offered `pack here`, then **[Confirm]**. 4. The chests become barrels; the result card appears |
| Card to show | "Moving Day packed 5,305 items from 9 containers into 9 crates. 0 items lost." (if it scrolled away: `/movingday report`) |
| Edit | Cut to 10 s: about 2 s of the room, the clicks, the swap to barrels, about 3 s on the card. 15–20 fps, 960 px wide |

## 2. The login "leaving soon" card

| | |
|---|---|
| Camera | `/tp @s 5.5 -60 -3 0 10` (outside, the room in the background) |
| Setup | Save and quit to title, wait one minute, rejoin the world |
| Capture | The card arrives about 2 s after joining: "Leaving Showcase Pack soon:", Iron Chests (leaves in 6.0), the reason, the notice line and **[What do I have?]** **[Pack my stuff]**. Open chat (`T`) and hover **[Pack my stuff]** so its tooltip shows, then screenshot (F2) |

## 3. A Moving Crate with its packing slip

| | |
|---|---|
| Camera | `/tp @s 5.5 -60 5.5 0 30`, looking at the crate at 5 −60 7 (it was the Diamond Chest with the "tools" kit) |
| Setup | After shot 1 (the room already packed) |
| Capture A | Open the barrel; it is titled `Moving Crate: Diamond Chest from 5 -60 7`. Hover slot 0 (the packing slip) so its tooltip shows. F2 |
| Capture B | Take the slip, close the barrel, right-click the slip to read page 1 (the item list). F2. Put the slip back |

## 4. A parcel's tooltip in the inventory

| | |
|---|---|
| Setup | After shot 1 (your items are parcels now), or `/function movingday_showcase:build`, `/movingday pack me`, **[Confirm]** |
| Capture | Open the inventory (`E`) and hover the parcel "Parcel: Iron Chest ×4": it shows "From: Iron Chests", "Packed <date>" and "Right-click to open once Iron Chests is installed". F2 |

## 5. `/movingday scan me` with the "can't be saved" section

The "Can't be saved automatically" part comes from leaving items stored inside another mod's item.

| | |
|---|---|
| Setup | `/function movingday_showcase:build`, then give yourself a Traveler's Backpack holding 2 Iron Chests: `/give @s travelersbackpack:standard[travelersbackpack:backpack_container=[{slot:0,item:{id:"ironchest:iron_chest",count:2}}]]` (this item format is the one the placed backpack uses, read on the test server) |
| Command | `F3+D`, then `/movingday scan me` |
| Capture | Open chat (`T`) so all lines show: the leaving items found (loose, in "Mixed stuff", in the ender chest), "Items: to parcel …", and under **Can't be saved automatically:** "Iron Chest ← Traveler's Backpack". F2 |
| Checked | On 13 December 2026 the line appears as "Iron Chest ← Standard Traveler's Backpack (inside another item that can't be opened)" |

## 6. The Markdown report in a text editor

| | |
|---|---|
| Setup | After shot 1. The file is `saves/<world>/movingday/reports/<date>-<batch>.md` |
| Capture | Render it the way GitHub shows it: `gh api markdown -f mode=gfm -f text="$(cat <report>.md)"`, wrap it in a plain page, open that in a browser window and screenshot the page only (VS Code's Restricted Mode boxes every dash and × sign, and its title bar shows your folders) |

## 7. `plan.json` next to `/movingday plan validate`

| | |
|---|---|
| Layout | Editor with `config/movingday/plan.json` on the left half of the screen, Minecraft (windowed, 960×1080) on the right half |
| Take A (clean) | `/movingday plan validate` → "The moving plan is valid." |
| Take B (a caught mistake, recommended) | Add `{ "match": "item:ironchest:gold_chest", "removedIn": "6.0", "items": "swap", "replacement": "sophisticatedstorage:chestt" }` to `leaving`, run `/movingday plan reload` and `/movingday plan validate`: the error for the unknown replacement shows, and the entry falls back to `parcel`. Screenshot both windows. Undo the change afterwards |

## Taken

All shots were taken on 13 December 2026 and are in [shots/](shots/), plus `01b-packed-result.png` (the last frame of
shot 1 as a still). The scripts used (window capture, frame recorder, GIF maker) are in [tools/showcase](../tools/showcase/README.md).

## Optional

- A Polish set (shots 2 and 5 with the game language set to Polski) shows the server-side translation.
- Before/after pair for the gallery: shot 1's first and last frames as stills.
