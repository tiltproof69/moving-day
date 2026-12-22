# FAQ

### Do players need to install Moving Day?
No. It runs on the server and registers no items, blocks, menus or network channels, so vanilla clients (and clients
without the mod) can join. For singleplayer, install it like any other mod: the integrated server runs it.

### Does it work on Forge, NeoForge and Fabric?
Yes: 1.19.2 Forge, 1.20.1 Forge and Fabric, 1.21.1 NeoForge and Fabric, 26.1.2 NeoForge and Fabric, 26.3 NeoForge and
Fabric, 26.4 and 26.4.1 Fabric and NeoForge (beta, because NeoForge 26.4 is itself beta). Fabric builds need Fabric API.
There are no other dependencies.

### The mod is already gone from my world. Can Moving Day help?
No. Moving Day only works while the leaving mod is still installed, because it uses that mod's own inventories to
move things out. After a removal, a recovery tool such as Worldsure is the right choice.

### What is a Moving Crate?
A vanilla barrel named `Moving Crate: <block> from x y z`, placed where the leaving block stood. Slot 0 holds a packing
slip (a written book) listing everything inside. If one barrel is not enough, more are stacked above it in the same
chunk column.

### What is a parcel?
A vanilla item (by default a structure block, which only operators can place) that carries the complete data of
one leaving item stack or one leaving block. Its name and lore say what is inside and which mod it needs. Right-click
it, or run `/movingday unpack me`, while that mod is installed to get the original back.

### What if I remove Moving Day too?
Crates are barrels and parcels are vanilla items, so nothing disappears. Parcels need Moving Day (and the original
mod) to open; reinstall both to open them.

### Can a parcel be duplicated?
Every parcel has an id recorded in a ledger in the world folder. Opening is two-phase and a parcel that was already
opened refuses to open again, so creative copies of a parcel give nothing. An operator can make a lost parcel again
with `/movingday parcel recover <uuid>`.

### How does it make sure nothing is lost?
Before a block is removed, Moving Day checks that every item it held is either in the crate or still in the block
(which goes into a block parcel). If the numbers do not match, the block is rolled back and left in place. If
removing the block would drop items, it is rolled back too. Every batch is written to a journal; the journal is a
record and is never replayed. Crash tests kill the server at random points during packing and check that no item is
lost or duplicated.

### Does Moving Day respect claims and protection mods?
`pack here` only touches blocks the player could break: it asks the loader's break event first (Forge/NeoForge break
event, Fabric `PlayerBlockBreakEvents`), so claim mods that cancel breaking also stop packing. Operator commands
(`pack loaded`) skip that check.

### What can't it save?
It tells you before packing. In 1.0: fluids and energy (kept inside the block parcel), storage that lives in a mod's
own dimension or in other mods' save data (backpacks with their own storage, storage-network disks), and entities
from the leaving mod. Items whose data comes from a leaving mod (for example its enchantments) are listed and kept
as they are.

### Does it make network requests?
Only if a pack author sets `remote.url` in the plan. Then it fetches that one HTTPS file (no identifiers, 256 KiB
limit). Otherwise there is no network access. There is no telemetry.

### Will it slow my server down?
When no job runs, it does nothing per tick. Jobs (`scan loaded`, `pack loaded`, auto mode) are throttled
(`tickBudgetMs`, `maxBlocksPerTick`) and pause while the server runs below `minTps`.

### My `pack loaded` job does nothing on an empty 26.x server.
Since Minecraft 1.21.2 a dedicated server stops ticking after `pause-when-empty-seconds` (default 60) with nobody
online, and the job waits with it. Moving Day says so when you start a job on an empty server. Join the server, or
set `pause-when-empty-seconds=0` in `server.properties`.

### The login card arrived in English although my game is in another language.
Moving Day translates messages on the server (English and Polish are included) and uses the language your client
reports. On 1.19.2 and 1.20.1 the client reports it only after joining; Moving Day waits up to 10 seconds for it.
A very slow client can still miss that; `/movingday` shows the card again in your language.

### Can I add a translation?
Yes. The files are `core/src/main/resources/assets/movingday/lang/<language>.json`; pull requests are welcome.

### Can I use it in my modpack?
**Yes. You may include Moving Day in any modpack, on any platform, without asking.** It is MIT licensed.
