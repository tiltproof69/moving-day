# Moving Day — Product & Technical Specification (v1.0, reviewed)

Author: Marvvinekk · Mod id: `movingday` · Java package: `com.marvvinekk.movingday` · License: MIT
Tagline: **"No item left behind when mods leave your pack."**
Summary (CurseForge/Modrinth, one sentence): *Remove a mod from your modpack, server or world without losing items: Moving Day warns players, then packs the leaving mod's chests, machines and backpacks into vanilla crates and parcels before the update.*

This spec was reviewed by an independent product red team (`docs/research/R1_product_review.md`) and an independent technical verifier (`docs/research/R2_tech_review.md`). **Where this spec and R2's API cheat-sheet (§b) disagree on an API name, R2 wins; where R2's corrections (§a) and this spec disagree on behaviour, this spec wins** (it already merges them).

---

## 1. Why this mod exists

- Modpacks regularly drop mods that hold items. Craftoria's changelog repeatedly tells players "empty your X before updating" (Traveler's Backpacks, Hyperboxes, Easy Villagers, Expanded Storage). In v1.17.0 Craftoria removed Expanded Storage and used Storage No Poof for one migration, then removed that mod in v1.20.0 as "Not needed anymore". ATM10 hand-writes KubeJS login announcements ("preparing to REMOVE Hyperbox") and right-click warnings.
- Existing tools work **after** the removal (Worldsure, Storage No Poof, RingoLib; Surrogate is abandoned), only **report** (PackForesight), or **remap ids** (KubeJS `addAlias`, Remap IDs, Forwarding Address). None **moves the contents out while the leaving mod is still loaded**, using that mod's own inventory APIs.
- Hero example for the page and the GIF: **Expanded Storage chests → crates, before switching to Sophisticated Storage** (the real Craftoria case). Do NOT use Hyperbox: its contents live in its own dimension (see v1.1 dimension evacuation).
- Honest scope: many real removals are announced in the same release that removes the mod. The **remote plan** (§4.2) exists so that older pack versions can act before the player updates; it is the feature that keeps Moving Day installed permanently.

## 2. Principles (non-negotiable)

1. **Never lose data. Prefer leaving a block in place over any risk.** Conservation check before any removal; exact rollback where the API allows; anything that cannot be re-inserted goes to a crate, never deleted.
2. **Act only while the leaving mod is loaded.** No deserialization mixins, no registry hacks. Mixins only where a loader lacks an event (listed in §7.3).
3. **Server-side.** Registers no items, blocks, menus or network payloads. Clients without the mod can join (as far as the rest of the pack allows). Singleplayer works through the integrated server, so the jar also goes in client packs. Fabric `"environment": "*"`.
4. **Zero cost when idle.** No per-tick scanning unless a job runs or auto mode is on.
5. **Only parcels carry data.** Never write lore/NBT onto ordinary items for warnings.
6. **No dependencies** beyond the loader (and Fabric API). No telemetry. The only network access is the opt-in remote plan fetch (§4.2).
7. **Honest numbers.** The "0 items lost" card appears only when every block in the batch passed conservation; otherwise it says exactly what was kept sealed or left in place.

## 3. Vocabulary

- **Plan** — `config/movingday/plan.json` (local) plus an optional remote plan.
- **Leaving entry** — a mod, item, block or tag that will be removed in a future pack version.
- **Moving Crate** — a vanilla barrel, named `Moving Crate · <block> · x y z`, placed where the leaving block stood (chained barrels above if needed, same chunk column), slot 0 = packing slip (signed written book listing contents).
- **Parcel** — a vanilla carrier item (default `minecraft:structure_block`) holding the full serialized data of one leaving stack, or of one leaving block (state + remaining block-entity data). It stays safe after the leaving mod is gone because it is a vanilla item. It opens back into the original when that mod is installed again.
- **Batch** — one pack operation with an id and a journal record.

## 4. Features — v1.0

### 4.1 Local plan file
```jsonc
{
  "$schema": "https://raw.githubusercontent.com/tiltproof69/moving-day/main/schema/plan.schema.json",
  "formatVersion": 1,
  "pack": { "name": "My Pack", "version": "5.3" },
  "notice": "Optional one-line message shown with the leaving-soon card.",
  "remote": { "url": "https://raw.githubusercontent.com/me/mypack/main/movingday.json", "refreshHours": 6 },
  "leaving": [
    { "match": "mod:expandedstorage", "removedIn": "6.0",
      "reason": "Replaced by Sophisticated Storage",
      "blocks": "pack", "items": "parcel",
      "message": "Expanded Storage leaves in 6.0. Pack your chests now." },
    { "match": "item:oldmetals:copper_ingot", "removedIn": "6.0",
      "replacement": "minecraft:copper_ingot", "items": "swap" },
    { "match": "tag:c:storage_blocks/tin", "removedIn": "6.0", "blocks": "warn" }
  ],
  "auto": { "packInventoriesOnJoin": false, "packBlocksOnChunkLoad": false },
  "reminders": { "onLogin": true, "cooldownMinutes": 60 }
}
```
- `match`: `mod:<namespace>`, `item:<id>`, `block:<id>`, `tag:<item-or-block tag>`.
- Block actions: `warn` | `pack` | `seal` (whole block → block parcel, no extraction). Item actions: `warn` | `parcel` | `swap` | `keep`. Entities: `warn` only.
- Defaults: blocks with a block entity → `pack`; without → `warn` (never rip decorative blocks out of builds); items → `parcel`.
- `swap` (items only in v1.0): replacement must exist at runtime; creates the replacement with the same count; components are not copied (reported). Invalid → validator error, falls back to `parcel`.
- Plain JSON (comments tolerated on read, not preserved on write). Atomic write with `.bak`.

### 4.2 Remote plan (opt-in, the permanent hook)
- If `remote.url` is set (HTTPS only), Moving Day fetches it on server start and every `refreshHours` on a background thread, with a plain GET, `User-Agent: MovingDay/<version>`, no identifiers, size limit 256 KiB, 10 s timeout. Validated against the schema; cached in `config/movingday/remote-cache.json`; on any failure the cache or local plan is used and an op-only warning is logged.
- Remote `leaving` entries are merged with local ones (local wins on conflict). This lets a pack author announce removals for ALL older pack versions that ship Moving Day, so players get the warning and can pack **before** they update, even if the removal was decided after their version shipped.
- The page states plainly: "Moving Day makes no network requests unless a pack author sets a remote plan URL."

### 4.3 "Leaving soon" card and warnings
- On login (sent ~40 ticks after join so the client language is known), while any leaving entry applies: one chat card per `cooldownMinutes`: what leaves, in which pack version, why, plus clickable `[What do I have?]` (`/movingday scan me`) and `[Pack my stuff]` (`/movingday pack me`, then offers `pack here`). Optional `notice` line.
- Right-click / place / break on a leaving block → action-bar line (rate-limited per player). Using a leaving item → action-bar line. Forge/NeoForge also warn on pickup and craft (events exist); Fabric skips those in v1.0 (no events; v1.1 mixin).
- Server-side translation: bundled `en_us` and `pl_pl`; player language from `clientInformation().language()` (1.20.2+), Forge `getLanguage()` on 1.19.2/1.20.1, small mixin on Fabric 1.20.1; fallback English.

### 4.4 Scan and the "can't be saved" pre-report
- `/movingday scan me` — inventory, armor/offhand, ender chest, nested contents (shulker/bundle data; item inventories where the loader exposes them).
- `/movingday scan here [radius]` (default 8) and `/movingday scan loaded` (op, throttled job).
- Every scan and every pack dry-run prints, per leaving entry: what CAN be packed, and separately what **cannot be saved by Moving Day**, with reasons:
  - blocks with no item interface or a shared/remote handler → will be **sealed** whole (contents kept inside the block parcel, still recoverable if the mod returns, not usable if it never does);
  - fluids, energy, chemicals → stay inside the block parcel;
  - contents in the mod's own dimension or other mods' world data (e.g. backpack/disk UUID storage) → not reachable in v1.0;
  - entities from the leaving mod → warn only;
  - items carrying components or enchantments from a leaving mod (on 1.20.5+ the game will silently strip that data after removal) → listed, kept as is.
- Output has clickable coordinates (teleport for ops).

### 4.5 Pack
Commands: `/movingday pack me`, `pack here [radius]`, `pack loaded` (op). Each shows the dry-run pre-report first and a clickable `[Confirm]`. `pack loaded` and any radius > 16 also require typing `confirm i-have-a-backup`.

**Items (`parcel` / `swap`)** — inventories are processed in place: each leaving stack is replaced in its own slot by its parcel or replacement. Nested containers (shulker/bundle data) are processed recursively (depth ≤ 8); parcels are never written into shulker boxes (they stay in the top-level slot of the container that held the shulker, or go to the player's inventory/crate).

**Blocks with a block entity (`pack`)** — per block, all on the server thread within one tick (assert `server.isSameThread()`):
0. **Pre-flight, no world change:** source chunk and every planned crate position loaded (`level.isLoaded`, never force-load); planned crate positions only in the same chunk column and build height; permission check passes for source and crate positions; close open container menus of players within 16 blocks; resolve the item interface (Forge/NeoForge-1.21.1 item-handler capability, NeoForge 26.x `Capabilities.Item.BLOCK` → `ResourceHandler<ItemResource>`, Fabric `ItemStorage.SIDED`, else vanilla `Container`, side `null`). If the same handler instance was already processed in this batch → treat as "no item interface" (shared multiblock/network handler) → `seal`.
1. **Snapshot** handler contents `S` and full BE data `B0`. Plan the crate layout from `S` (barrel + chained barrels). Doesn't fit → skip block, nothing changed.
2. **Extract** everything extractable: Fabric (all versions) and NeoForge 26.x inside one transaction, not yet committed; `IItemHandler`: simulate then execute per slot, looping (≤ max stack per call).
3. **Conservation:** re-snapshot `R`; require `S == E + R` (compare by same item + same components/tags and counts). **Locality:** if `E` is non-empty, the BE's own saved data must have changed; otherwise the storage is remote → refuse. On failure: transactions → close without commit (exact rollback); `IItemHandler` → re-insert `E`, any remainder goes to the crate (never discarded) and the block is reported "partially packed, left in place".
4. Commit; serialize BE data `B1` (now holding only `R`) and the block state.
5. **Remove without side effects:** ≤1.21.1: `level.removeBlockEntity(pos)` first, then `setBlock(pos, AIR, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE)`; 26.x: `setBlock(pos, AIR, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE | UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS)`. A **drop watch** is active from step 4 to step 7: if any ItemEntity/ExperienceOrb spawns during the operation, **roll this block back** (discard the drops, restore the block with `B1`, re-insert `E`) and report "drops on removal — kept in place". Never put drops into a crate.
6. Place the Moving Crate; apply its custom name **before** filling (1.20.5+: `applyComponents` re-applies `minecraft:container`); slot 0 packing slip; then `E` split into stacks ≤ min(maxStackSize, 64). Prefer a crate position with no adjacent hopper/pipe-like block (any block exposing an item interface); otherwise place it anyway and note it in the report (hoppers draining a crate is not a loss).
7. Add the **block parcel** (state + `B1`) — unless the block's own item is not from a leaving mod and `R` is empty (then the plain item).
8. Leaving items inside `E` → parcels/swaps per their entry.
9. Append the journal record (positions, `S/E/R` hashes, crate positions, parcel UUIDs) and flush it.
- After each batch: `server.saveEverything(...)` to shrink the crash window.
- **Blocks without a block entity:** `warn` (default); `pack` only if the author sets it (each → a block parcel in a single crate per batch area). Block swap is v1.1.
- **Throttling:** job queue each server tick within `tickBudgetMs` (default 2) and `maxBlocksPerTick` (default 16); pauses while TPS < `minTps` (18); progress on the action bar (boss bar is v1.1).
- **Permissions:** `scan me`, `pack me`, `unpack me` for everyone; `pack here` for everyone with radius ≤ `playerRadius` (default 6) and only on blocks where a **simulated break check** passes (Forge/NeoForge-1.21.1 `BlockEvent.BreakEvent`; NeoForge 26.x `BreakBlockEvent` posted directly; Fabric `PlayerBlockBreakEvents.BEFORE` plus Architectury's `BlockEvent.BREAK` when Architectury is present; plus vanilla `mayInteract`). `pack loaded`, `scan loaded`, `plan *`, `parcel recover|gc` need permission level 2.

### 4.6 Parcels
- **Base item:** config `parcelBaseItem`, default `minecraft:structure_block` (a GameMasterBlockItem on every target: non-ops cannot place it; no recipes; not fuel). Configurable because some packs ban structure blocks.
- **One payload key on every version:** `movingday:parcel` (1.20.5+: inside `minecraft:custom_data`; ≤1.20.4: NBT root key `movingday:parcel`). Readers also accept the legacy key `MovingDayParcel`. Fields: `v`, `uuid`, `id`, `mod`, `count` (int), `dataVersion`, `createdAt`, `batch`, `sha256`, `payload` (inline only).
- **Look:** name `Parcel: <original name> ×N`; lore `From: <Mod>`, `Packed by Moving Day on <date>`, `Opens when <Mod> is installed again`. 1.20.5–1.21.1: `custom_name`, `lore`, `enchantment_glint_override`, `fire_resistant`. 26.x: also `item_model: minecraft:bundle`, `damage_resistant`, `tooltip_display`. ≤1.20.4: `display.Name/Lore` JSON + glint via empty `Enchantments` + `HideFlags`.
- **Parcel ledger for every parcel:** `world/movingday/parcels/ledger.jsonl`, append-only, flushed with `FileChannel.force(true)`; states `SEALED → OPENING → OPENED`. Written before the parcel item exists.
- **Payload store:** payloads > `parcelInlineLimitBytes` (default 16 KiB) go to `world/movingday/parcels/<uuid>.nbt` (temp → fsync → atomic rename) before the parcel is created; the parcel keeps `{uuid, id, count, dataVersion, sha256}`. Inline payloads also get an insurance copy there.
- **Unpack:** right-click while holding, or `/movingday unpack me`. Two-phase: mark `OPENING` (flushed) → decode **strictly** (1.20.5+: `ItemStack.CODEC.parse` with no error allowed, never the partial helpers; ≤1.20.4: `ItemStack.of` + non-empty + same id) after running DataFixerUpper from `dataVersion` → give the original (same slot if possible) and remove the parcel in the same tick → mark `OPENED` after the next successful world save. On startup `OPENING` reverts to `SEALED`. `OPENED` parcels refuse to open (creative copies). Any decode error → the parcel stays sealed, with a clear message.
- **Guards:** cancel placement of parcels by ops/automation; parcel item entities get `setUnlimitedLifetime()` + `setInvulnerable(true)`; `/movingday parcel recover <uuid>` (op) recreates a parcel from the store if the item was destroyed; `/movingday parcel gc` lists `OPENED` entries older than N days (never deletes automatically).
- If Moving Day itself is removed, parcels survive as vanilla items; reinstall to open them.

### 4.7 Journal and report
- Journal: `world/movingday/journal/<batchId>.jsonl`. It is a **record, never replayed**. On startup, unfinished batches are reconciled against the world (block present? crate present?) and reported to ops; nothing is re-executed automatically.
- `/movingday report [batch]` → chat card: **"Moving Day packed 1,284 items from 27 chests into 14 crates. 0 items lost."** (or "… 3 blocks kept sealed, 1 left in place — nothing deleted"). Hover: top items. Click: crate coordinates. Also writes `world/movingday/reports/<date>-<batch>.md` (paste-ready for changelogs).

### 4.8 Plan commands
- `/movingday plan list | validate | reload`
- `/movingday plan add mod <modid> [removedIn]` and `/movingday plan remove <match>` — the "I'm removing a mod from my own world" flow for singleplayer and small servers: add, `scan loaded`, `pack loaded`, then remove the jar.
- `validate`: unknown ids, invalid replacements, duplicate matches, version strings, conflicting actions, remote URL reachability (op-only).

### 4.9 Auto mode (opt-in)
- `packInventoriesOnJoin`: on join (after the language delay), parcel/swap leaving items in inventory and ender chest; chat summary.
- `packBlocksOnChunkLoad`: chunk-load events only **enqueue** (no world access off-thread); the job checks `LevelChunkSection.maybeHas` / the BE list, and stores a per-chunk "done" flag (loader data attachments where available, else Moving Day's own file).

### 4.10 Config `config/movingday/settings.json`
`playerRadius`, `maxRadius`, `tickBudgetMs`, `maxBlocksPerTick`, `minTps`, `parcelBaseItem`, `parcelInlineLimitBytes`, `reminderCooldownMinutes`, `allowPlayerHere`, `simulateBreakEvent`, `requireBackupConfirm`, `debugLog`.

## 5. Later versions
- **v1.1:** dimension evacuation (scan a leaving mod's dimensions for containers, including vanilla chests built inside, and pack them out); undo while the mod is present (hash-checked, refuses partially); block swap; Curios / Accessories / Trinkets slots; Fabric pickup/craft warnings (mixins); boss-bar progress; offline playerdata sweep (op); import PackForesight rule files; KubeJS events (`beforePack`, `afterPack`); BetterCompatibilityChecker pack-version integration; permission nodes (NeoForge/Forge PermissionAPI, Fabric Permissions API); Markdown export of the plan for changelogs; link-out to Worldsure when both are installed.
- **v2:** entity "pet carriers" (entity NBT in parcels, `minecraft:marker` anchors); adapters for storage kept in other mods' world data (RS disks, Mekanism QIO, UUID backpacks); offline region sweeper CLI.
- **Never:** post-removal deserialization rescue (recommend Worldsure as the after-removal safety net), id remapping beyond item `swap`, automatic deletion, client-required GUIs, telemetry.

## 6. Version & loader matrix (release waves)

| Wave | MC | Loaders | Java | Why |
|---|---|---|---|---|
| 1 (launch) | 1.21.1 | NeoForge 21.1, Fabric | 21 | ATM10, Craftoria, FTB StoneBlock 4, BMC5; Cobblemon packs |
| 1 (launch) | 1.20.1 | Forge 47.x, Fabric | 17 | Largest CurseForge pack cluster (20 of the top-50 popular packs are 1.20.1 Forge) |
| 1 (launch) | 26.1.2 | NeoForge, Fabric | 25 | ATM11, FTB Evolution 2, BMC6 |
| 2 (≤ 2 weeks) | 26.4 (latest) | Fabric, NeoForge (beta until NeoForge drops the suffix) | 25 | Newest release (2026-12-08) |
| 3 | 1.19.2 | Forge 43.x | 17 | 4 of the top-50 CF packs (horror/RPG) |

Forge after 1.20.1 is skipped (no top pack uses it). Revisit 1.21.11 Fabric and 26.2/26.3 Fabric after launch.

## 7. Architecture

### 7.1 Repository layout
```
moving-day/
  core/            pure Java 17, no Minecraft: plan model + JSON reader/writer + schema validation, remote fetch,
                   parcel ledger & payload store (fsync/atomic rename), journal, report text, job scheduling,
                   translations, conservation multiset logic. Compiled INTO each mod jar (not nested).
  mc/1.21.1/  common/ neoforge/ fabric/     (MDG; Fabric Loom `net.fabricmc.fabric-loom-remap` + officialMojangMappings)
  mc/1.20.1/  common/ forge/ fabric/        (MDG Legacy `net.neoforged.moddev.legacyforge` + reobfJar; Loom remap)
  mc/26.1.2/  common/ neoforge/ fabric/     (MDG ≥2.0.141; Loom `net.fabricmc.fabric-loom`, no mappings)
  mc/26.4/    common/ neoforge/ fabric/     (MDG ≥2.0.150; Loom 1.19+)
  mc/1.19.2/  common/ forge/
  testmod/   per version and loader: a tiny "leaving" mod (container block, machine block with a non-extractable slot,
             block that drops contents on removal, shared-handler multiblock, item with data, tagged block)
  schema/plan.schema.json
  docs/  README, plan cookbook, FAQ, research/ (R1, R2, A, B, C reports)
  .github/workflows/ build.yml (matrix), publish.yml (on tag)
```
- Each `mc/<version>` is a separate Gradle build (MultiLoader-Template layout for that version) that includes `core` sources. Root script `./gradlew buildAll` (or a shell script) builds every version. Gradle runs on JDK 25 (Loom 1.19+ requires it); per-project toolchains 17/21/25.
- Per-version `common` implements small adapter interfaces: `Inventories` (snapshot/extract/insert with transaction or IItemHandler strategy), `Codecs` (stack ⇄ tag, strict decode, DFU), `WorldOps` (remove without side effects, drop watch, place crate), `Texts` (components, click/hover), `Commands` (Brigadier tree per era), `Persist` (paths, saved-data where used), `Players` (language, menus, permissions).
- All code in Mojang names on every version.

### 7.2 Command implementations (three eras)
≤1.21.1: `hasPermission(2)`; 26.1.2: `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)` / `source.permissions()`; 26.4: `CommandPermissionLevels.LEVEL_GAMEMASTERS`, vanilla `IntegerArgument`/`StringArgument`, `SuggestionProviders.serverOnly` (Brigadier's own argument types crash on 26.4). Clickable commands always start with `/`; on 26.x clients may show a confirmation screen for op commands.

### 7.3 Mixins allowed (only these)
Fabric 1.20.1: client-language capture; `MinecraftServer.saveEverything` "after save" hook. Fabric (v1.1): item pickup/craft warnings. Nothing touches decoding or registries.

## 8. Testing
- **GameTests** per version and loader with the testmod: pack a filled container → crate contents equal snapshot; machine with a non-extractable slot → conservation passes, remainder in block parcel; block that drops on removal → rolled back, no dupe; shared handler → sealed; nested shulker; overflow chaining within the chunk column; parcel round trip incl. strict decode failure; two-phase open; creative-copied parcel refuses; swap; permission refusal; big payload store; count splitting.
- **Crash harness (CI, outside GameTest):** dedicated server, start a `pack loaded` job, `kill -9` at random points (scripted), restart, verify: no item count increase, no item count decrease, journal reconciliation report correct.
- Manual matrix with real mods per version (Iron Chests, Expanded Storage, Sophisticated Storage/Backpacks, Storage Drawers, Create toolbox/vault, Mekanism machine, Traveler's Backpack) plus C2ME/ModernFix/Lithium/Moonrise present.
- Vanilla client joins each dedicated-server build.

## 9. Release & publishing
- `me.modmuss50.mod-publish-plugin` 2.2.x; CurseForge + Modrinth + GitHub Releases from one tag; file names `movingday-<loader>-<mc>-<version>.jar`; semantic versioning; one changelog.
- CurseForge: title "Moving Day" (optionally "Moving Day - Remove Mods Without Losing Items", precedent: "What Changed? - Modpack Update Changelog"; fall back to the plain name if moderation objects). Main category Server Utility; extras Utility & QoL, Storage, Miscellaneous. Environment **Client & Server** (singleplayer needs the jar). Keep "allow 3rd-party distribution" ON.
- Modrinth: environment client optional, server required; categories utility, management, storage. Fill in the AI-disclosure honestly. Modrinth bans AI-generated images on project pages.
