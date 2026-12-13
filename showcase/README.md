# Showcase world (Minecraft 1.21.1)

Builds the world used for the project page's screenshots and GIF: a small storage room of filled Expanded Storage
chests, two Sophisticated Storage barrels (the replacement mod), and a player carrying leaving items loose, in a
shulker box with mixed items and in the ender chest. Everything is filmed for real; see [SHOTLIST.md](SHOTLIST.md).

## Instance

A 1.21.1 NeoForge client with:

- Moving Day (`movingday-neoforge-1.21.1-<version>.jar`)
- Expanded Storage for NeoForge 1.21.1
- Sophisticated Storage and Sophisticated Core for NeoForge 1.21.1
- optional, only for shot 5's fallback: Sophisticated Backpacks

Copy [plan.json](plan.json) to `config/movingday/plan.json` in the instance.

## Build

1. Create a world: **Superflat** (Classic preset), **Allow Cheats: ON**, game mode Creative.
2. Copy [datapack/movingday_showcase](datapack/movingday_showcase) into `saves/<world>/datapacks/`, then run
   `/reload` (or add it on the world creation screen under **Data Packs**).
3. Run `/function movingday_showcase:build`.

The room is built at x 0–10, z 0–8 on the superflat ground (floor at y −61; you stand at y −60), open to the
north. It fills 9 chests with 5,305 vanilla items in total (one barrel's worth each, so every chest becomes exactly
one crate), places two `sophisticatedstorage:barrel` blocks in the front corners, and replaces your inventory with
the player kit. To film again from scratch, run `/function movingday_showcase:build` again (it resets the area first).

## Ids that are not checked yet

The datapack itself was tested on a 1.21.1 NeoForge dev server, with Moving Day's testmod standing in for Expanded
Storage (`/function movingday_showcase:test_with_testmod`): room, 9 filled containers, corner blocks, player kit,
shulker contents and ender chest all came out as intended, and `/movingday scan here 12` / `scan me` found
everything.

The Expanded Storage and Sophisticated Storage ids in `build.mcfunction` (`expandedstorage:wood_chest`,
`iron_chest`, `gold_chest`, `diamond_chest`, `obsidian_chest`, `netherite_chest`, `sophisticatedstorage:barrel`) have
not been checked against those mods' jars. If one is wrong, that `function movingday_showcase:chest` line fails with
"Unknown block"; fix the id in `build.mcfunction` (`/setblock ~ ~ ~ expandedstorage:` and Tab lists the real ones).
The chests are filled with `/item replace block`, which needs the chest's block entity to be a vanilla container;
if a chest stays empty, fill it by hand.
