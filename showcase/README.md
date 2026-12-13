# Showcase world (Minecraft 1.21.1)

Builds the world used for the project page's screenshots and GIF: a small storage room of filled **Iron Chests**
(the mod that is leaving), two **Sophisticated Storage** barrels (its replacement), and a player carrying leaving
items loose, in a shulker box with mixed items and in the ender chest. Everything is filmed for real; see
[SHOTLIST.md](SHOTLIST.md).

Why Iron Chests: it is the best-known storage mod, and it is installable on 1.21.1. (The original hero example,
Expanded Storage, is no longer available on CurseForge or Modrinth.)

## Instance

A 1.21.1 NeoForge client with:

- Moving Day (`movingday-neoforge-1.21.1-<version>.jar`)
- Iron Chests `ironchest-1.21-neoforge-16.0.7.jar` (CurseForge)
- Sophisticated Storage and Sophisticated Core for 1.21.1 (Modrinth)
- Traveler's Backpack for 1.21.1, only for shot 5 (Modrinth)

These are the versions tested in [docs/COMPATIBILITY.md](../docs/COMPATIBILITY.md). Copy [plan.json](plan.json) to
`config/movingday/plan.json` in the instance.

## Build

1. Create a world: **Superflat** (Classic preset), **Allow Cheats: ON**, game mode Creative.
2. Copy [datapack/movingday_showcase](datapack/movingday_showcase) into `saves/<world>/datapacks/`, then run
   `/reload` (or add it on the world creation screen under **Data Packs**).
3. Run `/function movingday_showcase:build`.

The room is built at x 0–10, z 0–8 on the superflat ground (floor at y −61; you stand at y −60), open to the
north. It fills 9 Iron, Gold and Diamond Chests with 5,305 vanilla items in total (one barrel's worth each, so every
chest becomes exactly one crate), places two Sophisticated Storage barrels in the front corners, and replaces your
inventory with the player kit. To film again from scratch, run `/function movingday_showcase:build` again (it resets
the area first).

## How it was checked

- The datapack (room, filled containers, player kit, shulker contents, ender chest) was run on a 1.21.1 NeoForge
  dev server, with Moving Day's test mod in place of the storage mod (`/function movingday_showcase:test_with_testmod`),
  and `/movingday scan here 12` and `scan me` found everything.
- The ids in `build.mcfunction` (`ironchest:iron_chest`, `gold_chest`, `diamond_chest`,
  `sophisticatedstorage:barrel`) were placed and filled on a 1.21.1 NeoForge server with those mods, and Iron Chests
  were packed with nothing lost (docs/COMPATIBILITY.md).
