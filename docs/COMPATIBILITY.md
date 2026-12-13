# Compatibility with real mods

Moving Day has no code for any particular mod: it uses the loader's standard item interfaces. This page records
what happened when it packed real mods' storage. Each test filled the blocks with known items, ran a real
`/movingday pack loaded`, and then counted every crate and parcel independently of Moving Day's own report.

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

- The Mekanism machine was tested empty (it accepts no hopper input until its sides are configured).
- Blocks with fluids or energy were not part of this run; the pre-report lists them as staying in the block parcel.
- Other Minecraft versions were tested with Moving Day's own test mod (GameTests), not with these mods.
