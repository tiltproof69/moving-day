# Moving Day

**No item left behind when mods leave your pack.**

Moving Day warns players before a mod leaves a modpack, server or world. While that mod is still installed, it packs
the mod's chests, machines and items into **vanilla crates and parcels**, so nothing is lost when the mod is removed.

Server-side · Forge · NeoForge · Fabric · Minecraft 1.19.2 → 26.4 · No other dependencies (Fabric: Fabric API) · MIT

<p align="center"><img src="assets/moving-day-icon-400.png" width="160" alt="Moving Day icon: a cardboard moving box"></p>

<p align="center"><a href="https://discord.gg/tP9PZvUNjW"><img src="https://img.shields.io/badge/Discord-join-5865F2?logo=discord&logoColor=white" alt="Discord"></a> <a href="https://ko-fi.com/marvvinekk"><img src="https://img.shields.io/badge/Ko--fi-support-FF5E5B?logo=kofi&logoColor=white" alt="Ko-fi"></a> <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-green" alt="MIT license"></a></p>

<p align="center"><img src="showcase/shots/01-pack-room.gif" width="640" alt="A room full of Iron Chests packed into labelled barrels in one go"></p>

## What it does

- **Warns before it's too late.** On login, players see what is leaving, in which pack version and why, with
  clickable **[What do I have?]** and **[Pack my stuff]** buttons. Touching a leaving block or using a leaving item
  shows a short action-bar reminder.
- **Packs blocks into Moving Crates.** A chest or machine from a leaving mod becomes a named vanilla barrel in the
  same spot, with a **packing slip** (a written book) listing every item. Overflow goes into barrels stacked above it.
- **Wraps items into parcels.** A parcel is a vanilla item that keeps the complete original item or block. It
  survives the removal and opens back into the original if the mod is installed again.
- **Checks every move.** A block is only removed after every item it held is accounted for (`before = taken + left`).
  If that check fails, or the block drops items when removed, it is rolled back and left in place. Nothing is deleted.
- **Says what it cannot save, up front.** Fluids, energy, storage in a mod's own dimension or in other mods' save
  data, and entities are listed in the pre-report before anything changes.
- **Reports the result.** "Moving Day packed 1,284 items from 27 chests into 14 crates. 0 items lost." The same
  report is saved as Markdown, ready for a changelog.

Players never need the mod: vanilla clients can join. In singleplayer, install it like any other mod (the
integrated server runs it).

## Versions

| Minecraft | Loaders | Java |
|---|---|---|
| 26.4, 26.4.1 | Fabric, NeoForge (beta, because NeoForge 26.4 itself is beta) | 25 |
| 26.3 | NeoForge, Fabric | 25 |
| 26.1.2 | NeoForge, Fabric | 25 |
| 1.21.1 | NeoForge, Fabric | 21 |
| 1.20.1 | Forge, Fabric | 17 |
| 1.19.2 | Forge | 17 |

Files are named `movingday-<loader>-<minecraft>-<version>.jar`. The Fabric builds need Fabric API.

**Tested with real mods** on every version, including Iron Chests, Sophisticated Storage, Storage Drawers, Mekanism and
Create: every item accounted for, also after the mod was removed. Details: [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).

## Quick start

**Pack author or server owner:** add `config/movingday/plan.json` to the pack.

```json
{
  "$schema": "https://raw.githubusercontent.com/tiltproof69/moving-day/main/schema/plan.schema.json",
  "formatVersion": 1,
  "pack": { "name": "My Pack", "version": "5.3" },
  "leaving": [
    { "match": "mod:ironchest", "removedIn": "6.0",
      "reason": "Replaced by Sophisticated Storage",
      "blocks": "pack", "items": "parcel" }
  ]
}
```

Ship that version first, give players time to pack, then remove the mod in 6.0. More examples:
[docs/plan-cookbook.md](docs/plan-cookbook.md).

**Removing a mod from your own world** (operator, or cheats on in singleplayer):

```
/movingday plan add mod ironchest
/movingday scan loaded
/movingday pack loaded
/movingday pack me
```

Then stop the game or server, make sure the world saved, and remove the jar.

## Commands

| Command | Who | What it does |
|---|---|---|
| `/movingday` | everyone | What is leaving, plus the buttons |
| `/movingday scan me` | everyone | Your items from leaving mods (inventory, armor, ender chest, items inside shulkers and bundles) |
| `/movingday scan here [radius]` | everyone | Leaving blocks around you (default 8) |
| `/movingday pack me` | everyone | Turns your leaving items into parcels or swaps them |
| `/movingday pack here [radius]` | everyone, own blocks only | Packs nearby leaving blocks (default and limit: `playerRadius`, 6) |
| `/movingday unpack me` | everyone | Opens parcels whose mod is installed (right-clicking a parcel works too) |
| `/movingday report [batch]` | everyone | The result card of the last (or a given) batch |
| `/movingday scan loaded` | operators | Every loaded chunk, as a throttled job |
| `/movingday pack loaded` | operators | Packs every loaded chunk, throttled |
| `/movingday plan list \| validate \| reload` | operators | Shows, checks and reloads the plan |
| `/movingday plan add mod <modid> [removedIn]` | operators | Marks a mod as leaving, no JSON needed |
| `/movingday plan remove <match>` | operators | Removes an entry from the local plan |
| `/movingday parcel recover <uuid> [player]` | operators | Recreates a destroyed parcel from the parcel store |
| `/movingday parcel reseal <uuid>` | operators | Makes an opened parcel openable once more |
| `/movingday parcel adopt` | operators | Adds the held parcel from another world to this world's records |
| `/movingday parcel gc [days]` | operators | Lists opened parcels older than N days (default 30); never deletes |
| `/movingday jobs cancel [id]` | operators | Stops a running scan or pack job |
| `/movingday reconcile` | operators | Checks unfinished batches against the world |
| `/movingday reload` | operators | Reloads `settings.json` and the plan |

Every pack command shows a dry run first and asks you to click **[Confirm]**. `pack loaded` and `pack here` with a
radius over 16 also ask you to type `confirm i-have-a-backup`. `pack here` only touches blocks you could break
yourself (claim and protection mods are respected through the break event).

## The plan file

`config/movingday/plan.json`. Schema: [schema/plan.schema.json](schema/plan.schema.json).

| Field | Meaning |
|---|---|
| `pack.name`, `pack.version` | Your pack, shown in messages; entries whose `removedIn` is not newer than `pack.version` get a validator warning |
| `notice` | One extra line on the login card |
| `leaving[].match` | `mod:<namespace>`, `item:<id>`, `block:<id>` or `tag:<item-or-block tag>` |
| `leaving[].removedIn` | The pack version that removes it |
| `leaving[].reason`, `message` | Why, and an optional extra line |
| `leaving[].blocks` | `warn`, `pack` (empty into a crate, block into a parcel) or `seal` (whole block into a parcel). Default: `pack` for blocks with a block entity, `warn` for others |
| `leaving[].items` | `warn`, `parcel` (default), `swap` (needs `replacement`) or `keep` |
| `leaving[].replacement` | For `swap`: an item that exists and is not leaving; same count, item data is not copied |
| `remote.url`, `remote.refreshHours` | Optional HTTPS plan merged with the local one (see below) |
| `auto.packInventoriesOnJoin` | Parcel/swap leaving items when players join (default `false`) |
| `auto.packBlocksOnChunkLoad` | Pack leaving blocks as chunks load (default `false`) |
| `reminders.onLogin`, `reminders.cooldownMinutes` | The login card, and how often it repeats (default 60 minutes) |

A specific entry (`item:`, `block:`, `tag:`) overrides a `mod:` entry for the same thing. Comments are tolerated when
reading; Moving Day writes plain JSON with a `.bak` backup.

**Remote plan.** If `remote.url` is set, Moving Day fetches it at start and every `refreshHours` (HTTPS only, plain
GET with `User-Agent: MovingDay/<version>`, no identifiers, 256 KiB limit, 10 s timeout) and merges its `leaving`
entries with the local plan (local wins). This lets you announce a removal to players on **older** pack versions.
**Moving Day makes no network requests unless a pack author sets a remote plan URL.**

## Settings

`config/movingday/settings.json` (created with defaults):

| Key | Default | Meaning |
|---|---|---|
| `playerRadius` | 6 | Largest `pack here` radius for non-operators |
| `maxRadius` | 32 | Largest radius for operators |
| `tickBudgetMs` | 2 | Milliseconds per tick a job may use |
| `maxBlocksPerTick` | 16 | Blocks per tick a job may pack |
| `minTps` | 18.0 | Jobs pause while the server runs slower than this |
| `parcelBaseItem` | `minecraft:structure_block` | The vanilla item parcels are made of (operators-only placement) |
| `parcelInlineLimitBytes` | 16384 | Larger payloads live only in the parcel store |
| `reminderCooldownMinutes` | 60 | Not used yet (the login card follows the plan's `reminders.cooldownMinutes`) |
| `allowPlayerHere` | true | Lets non-operators use `pack here` |
| `simulateBreakEvent` | true | Checks protection by posting a break event first |
| `requireBackupConfirm` | true | Asks for `confirm i-have-a-backup` on big jobs |
| `debugLog` | false | More detail in the log |

## Where things are stored

| Path | What |
|---|---|
| `world/movingday/parcels/ledger.jsonl` | Every parcel and its state (sealed, opening, opened); flushed to disk before the parcel exists |
| `world/movingday/parcels/<uuid>.nbt` | Parcel payloads (and an insurance copy of small ones) |
| `world/movingday/journal/<batch>.jsonl` | What each batch did, block by block. A record only: it is never replayed |
| `world/movingday/reports/<date>-<batch>.md` | The Markdown report |
| `config/movingday/remote-cache.json` | Last good remote plan |

If Moving Day itself is removed, crates are still barrels and parcels are still vanilla items; reinstall it to open
the parcels.

## Limits (v1.0)

- Works **before** a removal only. After a mod is gone, use a recovery tool such as Worldsure.
- Storage kept in a mod's own dimension or in other mods' world data (UUID backpacks, storage disks) is listed, not
  moved. Fluids and energy stay inside the block parcel.
- Fabric has no pickup or crafting warnings yet.
- On 26.x a dedicated server with no players stops ticking after `pause-when-empty-seconds` (default 60), so jobs
  wait until someone joins. Moving Day tells operators when that applies; set the value to 0 to work on an empty
  server.
- On 1.19.2 and 1.20.1 the client reports its language after login, so the login card can take up to 10 seconds
  for English clients.

More answers: [docs/FAQ.md](docs/FAQ.md).

## Building from source

Gradle runs on JDK 25 (downloaded by the toolchain resolver); each version compiles with Java 17, 21 or 25.

```
./gradlew :core:test        # unit tests
./gradlew buildAll          # every version and loader
cd mc/1.21.1 && ./gradlew build :neoforge:runGameTestServer :fabric:runGametest
```

| Path | What |
|---|---|
| `core/` | Pure Java 17, no Minecraft: plan model, JSON, ledger, journal, reports, translations. Compiled into every jar |
| `mc/<version>/` | One Gradle build per Minecraft version (`common/` plus one folder per loader) |
| `testmod/<version>/` | A tiny "leaving" mod for GameTests and dev runs; never shipped |
| `tools/crash-harness/` | Kills a packing server at random points and checks that no item was lost or duplicated |
| `docs/` | [Specification](docs/SPEC.md), [verified API notes](docs/VERIFIED_NOTES.md), [publishing](docs/PUBLISHING.md) |

## License

MIT. **You may include Moving Day in any modpack, on any platform, without asking.**

## Help and contributing

Bugs and ideas: [open an issue](https://github.com/tiltproof69/moving-day/issues/new/choose). Questions: [Discord](https://discord.gg/tP9PZvUNjW). Translations and code: see [CONTRIBUTING.md](CONTRIBUTING.md).
