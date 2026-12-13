# Manual test — real world, Minecraft 1.21.1 (Expanded Storage → Sophisticated Storage)

Goal: a server that used **Expanded Storage** moves to **Sophisticated Storage**; Moving Day must get every item
out of the Expanded Storage blocks into vanilla barrels/parcels before the mod is removed, and nothing may be lost.
Do it once on NeoForge and once on Fabric (both mods exist for both loaders on 1.21.1; check the exact versions you
download and note them below).

Keep a copy of the world before each step marked 💾 — this is a test, not production.

## 0. Setup
- [ ] Dedicated server 1.21.1 (NeoForge 21.1.x or Fabric Loader ≥ 0.16 + Fabric API), Moving Day jar from
      `build/dist/`, Expanded Storage (+ its library if the version needs one). Note versions: ______________
- [ ] Join with a **vanilla** client once with only Moving Day installed (no other mods): joining works, no
      "missing registry" or disconnect. (Server-side only.)
- [ ] Join with a client that has Expanded Storage (needed to place its blocks). Set your client language to
      Polish for part of the test (`pl_pl`) to check the server-side translations.

## 1. Build the test base
- [ ] Place several Expanded Storage chests/barrels of different tiers (wood/iron/gold/diamond/obsidian/netherite),
      at least one **double** chest, at least one straddling a chunk border (F3 + G shows chunk borders).
- [ ] Fill them: full stacks, partial stacks, enchanted items, named items, written books, a shulker box with items
      inside, a bundle with items, potions, a filled map.
- [ ] Put a few Expanded Storage blocks **inside** a vanilla chest/shulker as items (items that are leaving).
- [ ] Put Expanded Storage items in your own inventory and ender chest.
- [ ] Optional: place a hopper under one Expanded Storage chest (should be reported as a draining neighbour).
- [ ] 💾 Stop the server, copy the world.

## 2. Plan
- [ ] `/movingday` — shows version line and "nothing is marked as leaving".
- [ ] `/movingday plan add mod expandedstorage 1.21.1-next` — confirmation, buttons [Scan loaded] [Pack loaded].
      (Use the real mod id from `/movingday plan validate` if it complains about an unknown mod.)
- [ ] `config/movingday/plan.json` now contains the entry; `/movingday plan list` shows it.
- [ ] `/movingday plan validate` — valid. Edit `plan.json` by hand to add a typo (`"blocks": "pakc"`), then
      `/movingday reload` → error shown with the path, nothing crashes; fix it again.
- [ ] Re-join: after ~2 s the **"Leaving soon"** card appears in your language (English, then Polish after
      switching the client language and re-joining after the cooldown or after `reminderCooldownMinutes`).
      Buttons [What do I have?] and [Pack my stuff] work.
- [ ] Right-click / place / break an Expanded Storage block: action-bar warning (rate-limited, ~3 s).

## 3. Scan
- [ ] `/movingday scan me` — lists your Expanded Storage items (inventory, ender chest, inside shulkers).
- [ ] `/movingday scan here 16` — lists blocks to pack, item counts, examples with clickable coordinates
      (ops: click teleports; non-ops: click copies).
- [ ] `/movingday scan loaded` (op) — same over all loaded chunks; "can't be saved automatically" section lists
      anything sealed/handled specially (should be empty or explain why).

## 4. Pack the player
- [ ] `/movingday pack me` → preview + [Confirm]; confirm.
- [ ] Your Expanded Storage items became **parcels** (structure-block icon, glint, name "Parcel: … ×n", lore).
      Items inside shulkers: the parcel came out into your inventory; the shulker keeps everything else.
- [ ] Full inventory case: fill your inventory first, run again → extra parcels drop at your feet, glowing items
      that do not despawn and cannot be destroyed by lava/cactus.

## 5. Pack the world
- [ ] `/movingday pack loaded` (op) → scan result + instruction to type
      `/movingday pack loaded confirm i-have-a-backup`. Do it.
- [ ] Action bar shows progress; `/movingday jobs` lists the job; TPS stays normal.
- [ ] Result card: "Moving Day packed N items from M containers into K crates. 0 items lost." Hover shows top
      items; [Details] lists every place; `world/movingday/reports/<date>-<batch>.md` exists.
- [ ] Each Expanded Storage block is replaced by **Moving Crate** barrels (named, facing up) in the same chunk
      column; slot 0 holds a **packing slip** (written book) listing the contents; the block itself is a parcel
      in the crate.
- [ ] Double chest: both halves packed, totals right. Chunk-border case: packed or sealed with a clear reason.
- [ ] Hopper case: the report mentions it (the crate sits on a hopper — empty the hopper/move the crate).
- [ ] Spot-check 3 crates against the photos/notes of what you put in (counts, enchantments, names, book text,
      shulker contents, bundle contents).
- [ ] 💾 Stop the server (`stop`), copy the world.

## 6. Change mods
- [ ] Remove Expanded Storage, add **Sophisticated Storage** (+ its dependency). Start the server.
- [ ] Log shows no errors about Moving Day; vanilla barrels and parcels are intact (they are vanilla items/blocks).
- [ ] Parcels of Expanded Storage blocks/items: right-click → "This parcel needs Expanded Storage. It stays
      sealed…" — nothing is lost, the parcel stays.
- [ ] Update the plan for the new state, e.g. remove the entry (`/movingday plan remove mod:expandedstorage`).
- [ ] Move items from the crates into Sophisticated Storage chests by hand (or with hoppers). Count a few against
      the slips.
- [ ] `/movingday report` shows the last batch again.

## 7. Parcels round trip (optional, if you want the Expanded Storage items back)
- [ ] Put Expanded Storage back temporarily. Right-click a parcel → the original item/block comes back with its
      data (for a block parcel: place it, the contents left inside are still there).
- [ ] Copy a parcel in creative (middle-click) before opening the original → the copy refuses to open
      ("already opened" / "being opened").
- [ ] `/movingday unpack me` opens all parcels you carry.

## 8. Crash safety spot-check
- [ ] Start `/movingday pack loaded` on the saved copy from step 1 and kill the server process (Task Manager →
      End task / `kill -9`) halfway. Restart: `/movingday reconcile` lists the batch (applied / not applied /
      needs a look); every Expanded Storage block is either untouched with all its items, or a crate with all its
      items — never both, never neither. Re-run `pack loaded` to finish.

## 9. Report back
- [ ] Versions used, anything that looked wrong, the report `.md` files, and `world/movingday/journal/*.jsonl` of
      any batch that surprised you.
