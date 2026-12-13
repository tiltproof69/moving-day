# Plan cookbook

Five ready-to-adapt plans. Each goes in `config/movingday/plan.json` (or, for recipe 3, on a web server). After
editing, run `/movingday plan validate` and `/movingday plan reload` (or restart). The full field list is in the
[README](../README.md#the-plan-file) and the [schema](../schema/plan.schema.json).

Golden rule for every recipe: **ship the plan in a version that still contains the leaving mod**, give players time,
and remove the mod in a later version. Moving Day can only move things while the mod is loaded.

---

## 1. Remove a storage mod

You are replacing Expanded Storage with Sophisticated Storage in pack version 6.0.

```json
{
  "$schema": "https://raw.githubusercontent.com/Marvvinekk/moving-day/main/schema/plan.schema.json",
  "formatVersion": 1,
  "pack": { "name": "My Pack", "version": "5.3" },
  "notice": "Expanded Storage leaves in 6.0. Click [Pack my stuff] or ask an admin.",
  "leaving": [
    { "match": "mod:expandedstorage", "removedIn": "6.0",
      "reason": "Replaced by Sophisticated Storage",
      "blocks": "pack", "items": "parcel",
      "message": "Your chests become labelled barrels; nothing is lost." }
  ]
}
```

What players get: a login card with the reason and two buttons; `[Pack my stuff]` parcels their Expanded Storage
items and offers `pack here` for chests around them (blocks they could break, radius `playerRadius`).

What the admin does before 6.0:

```
/movingday scan loaded
/movingday pack loaded
/movingday pack loaded confirm i-have-a-backup
```

`pack loaded` shows the dry run first (including what cannot be saved), then asks for the backup phrase. Areas
nobody has loaded since can be handled with recipe 5.

## 2. Swap one mod's ingots for another's

Two mods add tin; you keep one. Items with `swap` are replaced in place by the other item with the same count.

```json
{
  "formatVersion": 1,
  "pack": { "name": "My Pack", "version": "2.1" },
  "leaving": [
    { "match": "mod:oldmetals", "removedIn": "2.2", "reason": "Merged into Thermal Series",
      "blocks": "pack", "items": "parcel" },
    { "match": "item:oldmetals:tin_ingot", "removedIn": "2.2",
      "items": "swap", "replacement": "thermal:tin_ingot" },
    { "match": "item:oldmetals:tin_block", "removedIn": "2.2",
      "items": "swap", "replacement": "thermal:tin_block" }
  ]
}
```

- The specific `item:` entries override the `mod:` entry for those two items; everything else from `oldmetals`
  becomes parcels.
- The replacement must exist and must not be leaving itself; otherwise `plan validate` reports an error and the
  entry falls back to `parcel`.
- Only the item and count carry over (no item data). Use `parcel` for tools or anything with data.
- Ore blocks in the world have no block entity, so their default is `warn`. To move them, add
  `"blocks": "pack"` to a `block:` entry (each block's item, as a parcel, goes into one crate per chunk).

## 3. Warn players on older pack versions (remote plan)

You decided to drop a mod in 7.0, but players are still on 6.x, which shipped long ago. If 6.x already had a
`remote` section, you can reach them now.

In every pack version you ship (local `plan.json`):

```json
{
  "formatVersion": 1,
  "pack": { "name": "My Pack", "version": "6.2" },
  "remote": { "url": "https://raw.githubusercontent.com/you/mypack/main/movingday.json", "refreshHours": 6 },
  "leaving": []
}
```

Later, publish `movingday.json` at that URL:

```json
{
  "formatVersion": 1,
  "leaving": [
    { "match": "mod:travelersbackpack", "removedIn": "7.0",
      "reason": "Removed for performance", "blocks": "pack", "items": "parcel" }
  ]
}
```

Servers and singleplayer worlds on 6.x pick it up at the next start or refresh and start warning players, who can
pack before they update. Notes:

- HTTPS only, 256 KiB limit, 10 s timeout, `User-Agent: MovingDay/<version>`, no player or server identifiers.
- The last good copy is cached in `config/movingday/remote-cache.json`; if the URL fails, the cache (or the local
  plan) is used and a warning is written to the server log.
- Local entries win when both name the same `match`.
- No remote URL, no network traffic. Say in your pack's description that the plan is fetched from your repository.

## 4. Remove a mod from my own singleplayer world

No JSON needed. Open the world with cheats enabled (or **Open to LAN → Allow Cheats: ON** for this session), with
the mod you want to remove still installed.

```
/movingday plan add mod mysterymod
/movingday scan me
/movingday scan loaded
/movingday pack loaded
/movingday pack loaded confirm i-have-a-backup
/movingday pack me
/movingday report
```

1. `plan add mod` writes the entry to `config/movingday/plan.json` for you.
2. Visit the places where you keep that mod's blocks so their chunks are loaded (or use `pack here` while standing
   there), then `pack loaded`.
3. `pack me` turns the items in your inventory and ender chest into parcels.
4. Save and quit, remove the mod's jar, and load the world. Your things are in barrels named
   `Moving Crate: <block> from x y z` and in parcels.

Keep Moving Day installed if you might bring the mod back: parcels open again when it is installed. Back up the
world first (the backup phrase is there to remind you).

## 5. Auto mode for big packs

For servers with many players and a large world, let Moving Day work in the background.

```json
{
  "formatVersion": 1,
  "pack": { "name": "Big Pack", "version": "10.4" },
  "leaving": [
    { "match": "mod:expandedstorage", "removedIn": "11.0", "blocks": "pack", "items": "parcel" },
    { "match": "mod:hyperbox", "removedIn": "11.0", "blocks": "warn", "items": "keep",
      "message": "Empty your Hyperboxes by hand: their contents live in another dimension." }
  ],
  "auto": { "packInventoriesOnJoin": true, "packBlocksOnChunkLoad": true },
  "reminders": { "onLogin": true, "cooldownMinutes": 120 }
}
```

- `packInventoriesOnJoin`: when a player joins, leaving items in their inventory and ender chest become parcels (or
  swaps); they get a one-line summary.
- `packBlocksOnChunkLoad`: chunks are queued as they load and packed by the throttled job; each chunk is done once.
- Tune the job in `config/movingday/settings.json`: `tickBudgetMs` (2), `maxBlocksPerTick` (16) and `minTps` (18;
  jobs pause below it).
- Contents that Moving Day cannot move (another dimension, other mods' save data) need a manual step: use `warn`
  with a clear `message`, as for Hyperbox above.
- On Minecraft 26.x, a dedicated server pauses when nobody is online (`pause-when-empty-seconds`, default 60), and
  auto mode waits with it. That is fine for chunk-load packing, which only happens while players are around.
