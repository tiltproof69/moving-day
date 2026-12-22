# Changelog

All notable changes to Moving Day. Versions follow [Semantic Versioning](https://semver.org/); the publishing
setup reads the section whose heading matches the version being released.

## [1.1.0]

- New: Minecraft 26.3, for NeoForge and Fabric.
- New: the Fabric 26.4 file also runs on 26.4.1 (it refused to start there before).
- Tested with many more mods on every version they exist for: Create, Traveler's Backpack, Mekanism, Iron Chests, Storage
  Drawers, Sophisticated Storage, Functional Storage, Applied Energistics 2 (chests), Nether Chested, Echo Chest and
  Reinforced Chests. The full table is in `docs/COMPATIBILITY.md`.
- Tested with blocks full of liquid or energy and with loaded machines: what can't go into a barrel stays inside the packed
  block and comes back with the mod.
- Tested in real singleplayer games on every version.
- The NeoForge 26.4 file stays marked as beta because NeoForge for 26.4 is itself still in beta.

## [1.0.0]

First full release.

- Fixed: storage that only saves its data after a transfer is finished was mistaken for "stored elsewhere" and its
  items stayed sealed inside the packed block (nothing was deleted). It is now emptied into crates like everything
  else. Seen with Sophisticated Storage on 26.1.2 NeoForge; the Fabric builds and 26.4 NeoForge had the same problem.
- Fabric Loader requirement corrected to what Fabric API itself needs: 0.18.4 on 26.1.2, 0.20.0 on 26.4.
- Every build is now also tested on a real dedicated server: pack, remove the other mod, start again, count the items.
- The NeoForge 26.4 file stays marked as beta because NeoForge for 26.4 is itself still in beta.

## [1.0.0-alpha.1]

First public test build.

- Warns players at login about mods that are leaving the pack (plan file `config/movingday/plan.json`), with
  clickable **What do I have?** and **Pack my stuff** buttons. Works with vanilla clients: the mod is server-side only.
- Packs blocks of leaving mods into named vanilla barrels and their items into parcels while the mod is still
  installed, and unpacks them again. Every step is journalled, parcels are stored in a crash-safe ledger, and a
  block is only removed after its contents are safely stored.
- `/movingday scan`, `/movingday pack`, `/movingday unpack`, `/movingday report` and op tools for plans, recovery
  and clean-up.
- Tested with real storage mods on 1.21.1 NeoForge: Iron Chests, Sophisticated Storage, Storage Drawers, Create,
  Mekanism and Traveler's Backpack (results in `docs/COMPATIBILITY.md`). Blocks that only release items through a
  side (Mekanism) are emptied too, and reports say when items stay inside a packed block.
- Reports note "a hopper or pipe is next to it" only for hoppers and pipe-like blocks, not for an ordinary chest
  standing next to a crate.
- Messages in English and Polish, chosen per player from the client language.
- Builds for Minecraft 1.19.2 (Forge), 1.20.1 (Forge, Fabric), 1.21.1 (NeoForge, Fabric), 26.1.2 (NeoForge,
  Fabric) and 26.4 (Fabric, NeoForge beta).
- Known limits: on 26.x a dedicated server with no players pauses after `pause-when-empty-seconds` (default 60), and
  scans and packing wait until someone joins; Moving Day tells ops when this applies.
