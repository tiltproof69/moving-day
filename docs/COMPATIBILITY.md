# Compatibility with real mods

Moving Day has no code for any particular mod: it uses the loader's standard item interfaces. This page records
what happened when it packed real mods' storage. Each test filled the blocks with known items, ran a real
`/movingday pack loaded`, and then counted every crate and parcel independently of Moving Day's own report.

## Every build on a real server (1.0.0, 2026-12-22)

The release jar on a normal dedicated server (not a development one). Each mod block got 48 items through a hopper, then:
mark the mod as leaving, `/movingday pack loaded`, count the items in the vanilla barrels, stop, **remove the mod**, start
again and count once more. Every count was 48 of 48, before and after the removal.

| Minecraft | Loader | Mods packed and removed |
|---|---|---|
| 1.19.2 | Forge 43.5.2 | Storage Drawers, Sophisticated Storage, Mekanism (bin, personal chest) |
| 1.20.1 | Forge 47.4.32 | Iron Chests, Storage Drawers, Sophisticated Storage, Mekanism (bin, personal chest) |
| 1.20.1 | Fabric | Storage Drawers |
| 1.21.1 | NeoForge 21.1.268 | Iron Chests, Storage Drawers, Sophisticated Storage, Mekanism (bin, personal chest) |
| 1.21.1 | Fabric | Storage Drawers |
| 26.1.2 | NeoForge 26.1.2.130 | Iron Chests, Storage Drawers, Sophisticated Storage |
| 26.1.2 | Fabric | Storage Drawers |
| 26.4 | NeoForge 26.4.0.25-beta and 26.4.1.5-beta | Nether Chested, Echo Chest |
| 26.4 | Fabric | Nether Chested, Echo Chest |

The oldest loader versions Moving Day accepts were tested the same way with vanilla blocks marked as leaving. The test is
`tools/prod-smoke/prod_smoke.py`, run by the `prod-smoke` workflow.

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

- The Mekanism machine was tested empty (it accepts no hopper input until its sides are configured).
- Blocks with fluids or energy were not part of this run; the pre-report lists them as staying in the block parcel.
- Create and Traveler's Backpack were only tested on 1.21.1 NeoForge.
