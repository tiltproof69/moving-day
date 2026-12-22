# Compatibility with real mods

Moving Day has no code for any particular mod: it uses the loader's standard item interfaces. This page records
what happened when it packed real mods' storage. Each test filled the blocks with known items, ran a real
`/movingday pack loaded`, and then counted every crate and parcel independently of Moving Day's own report.

## Every build on a real server (1.1.0, 2026-12-22)

The release jar on a normal dedicated server (not a development one). Each block was filled with known items (48 through a
hopper, or through its saved data where hoppers don't work), the server restarted, then: mark the mod as leaving,
`/movingday pack loaded`, count the items in the vanilla barrels, stop, **remove the mod**, start and count again, install
the mod again, start and count a third time. Every count matched every time.

Versions: 1.19.2, 1.20.1, 1.21.1, 26.1.2, 26.3, 26.4 (and 26.4.1). A dash means the mod has no file for that version.

| Mod | Forge | NeoForge | Fabric | Blocks |
|---|---|---|---|---|
| Create | 1.19.2, 1.20.1 | 1.21.1 | 1.20.1 | Item Vault, Depot, Fluid Tank with water, Creative Motor |
| Traveler's Backpack | 1.19.2, 1.20.1 | 1.21.1, 26.1.2, 26.3, 26.4, 26.4.1 | 1.20.1, 1.21.1, 26.1.2, 26.3, 26.4, 26.4.1 | placed backpack |
| Mekanism | 1.19.2, 1.20.1 | 1.21.1 | - | Bin, Personal Chest, Fluid Tank with lava, charged Energy Cube, Enrichment Chamber with items |
| Iron Chests | 1.19.2, 1.20.1 | 1.21.1, 26.1.2, 26.3 | - | Iron, Gold, Diamond Chest |
| Storage Drawers | 1.19.2, 1.20.1 | 1.21.1, 26.1.2, 26.3 | 1.20.1, 1.21.1, 26.1.2, 26.3 | Oak Drawers 1x1, 1x2 |
| Sophisticated Storage | 1.19.2, 1.20.1 | 1.21.1, 26.1.2, 26.3, 26.4.1 | - | Chest, Barrel |
| Functional Storage | 1.19.2, 1.20.1 | 1.21.1, 26.1.2 | - | Oak Drawers 1x1, 1x2 |
| Applied Energistics 2 | 1.19.2, 1.20.1 | 1.21.1, 26.1.2, 26.3, 26.4.1 | 1.20.1 | Sky Stone Chests (ME networks and drives were not tested) |
| Nether Chested, Echo Chest | 1.19.2, 1.20.1 | 1.21.1, 26.1.2, 26.3, 26.4, 26.4.1 | 1.20.1, 1.21.1, 26.1.2, 26.3, 26.4, 26.4.1 | the chest |
| Reinforced Chests | - | - | 1.20.1, 1.21.1 | Iron, Gold, Diamond and one more chest |
| Sophisticated Backpacks | 1.19.2, 1.20.1 | 1.21.1, 26.1.2, 26.3, 26.4.1 | - | placed backpack: **left in place** (it has no block item), nothing deleted. Pick backpacks up yourself |

**Liquids, energy and machine slots:** a barrel can't hold them, so they stay saved inside the block parcel (checked: the
exact amounts were still in the parcel after each restart). They come back when the parcel is opened with the mod
installed. The same goes for items in machine slots the mod doesn't let anyone take out.

**Singleplayer:** a real game client on each of the 11 builds opened a world, warned the player, scanned, packed everything
and opened parcels; after closing the game a server counted the items in the saved world.

The oldest loader versions Moving Day accepts were tested on a real server with vanilla blocks marked as leaving. The tests are in
`tools/prod-smoke` and run in the `prod-smoke` and `singleplayer` workflows.

**Found and fixed: storage that saves late.** On 26.1.2 NeoForge, Sophisticated Storage only updates its saved data once a
transfer is finished. Moving Day looked too early, thought the items were stored somewhere else, and left them sealed in
the block parcel. It now moves one item for real, looks again, and empties the block. This affected the Fabric builds and
26.x NeoForge.

## Minecraft 1.21.1, NeoForge 21.1.268 (2026-12-13)

| Mod (version) | Blocks tested | Items in | Items in crates | Result |
|---|---|---|---|---|
| Iron Chests 1.21-neoforge-16.0.7 | Iron, Gold, Diamond Chest | 7,220 | 7,220 | ✅ All moved. The Diamond Chest filled 3 crates stacked in its column. An enchanted sword and a shulker box (with its contents) kept their data |
| Sophisticated Storage 1.6.28 | Barrel, Chest, Limited Barrel I | 444 | 444 | ✅ All moved |
| Storage Drawers 13.11.4 | Oak Drawers 1×1, 2×2 | 313 | 313 | ✅ All moved |
| Create 6.0.10 | Item Vault (single and 2-block), Depot | 381 | 381 | ✅ All moved. The 2-block vault shares one inventory: Moving Day emptied it through the first block and sealed the second whole (by design) |
| Mekanism 10.7.19 | Basic Bin, Advanced Bin, Personal Chest, Enrichment Chamber (empty) | 678 | 678 | ✅ All moved, after the fix below |
| Traveler's Backpack 10.1.42 | Placed Standard backpack | 190 | 190 | ✅ All moved |
| Sophisticated Backpacks 3.26.27 | Placed backpack | – | – | ⚠️ Left in place, nothing deleted: the placed backpack has no block item, so Moving Day does not touch it. Players should pick backpacks up; contents of Sophisticated backpacks live in the mod's own save data and are listed by the scan, not moved (v1.0 limit) |

In every test: no item was dropped on the ground, every leaving block became a block parcel, and Moving Day's
report matched the independent count.

### Found and fixed: Mekanism

The first Mekanism run moved nothing: the blocks were removed into block parcels with all their items still
inside (safe, but useless if Mekanism is gone for good), and the report said "0 items lost" without saying so.
Mekanism shows a block's inventory read-only when asked without a side, and only lets items out through a side.
Since this test, Moving Day also extracts through each side when the side-less view still shows items, with the
same conservation check and rollback (1.19.2 and 1.20.1 Forge, 1.21.1, 26.1.2 and 26.4 NeoForge). Reports now also
say how many items stayed inside packed blocks, if any.

### Not covered yet

- Applied Energistics 2 networks (drives, cells) and Refined Storage.
- Fabric 1.21.1 and newer have no Create or Mekanism to test with.
