# Crash harness (SPEC 8)

Hard-kills a dedicated server in the middle of `/movingday pack loaded` and checks that no item was created or lost.

```
java tools/crash-harness/CrashHarness.java --mc 1.21.1 --loader neoforge --kills 4 --blocks 240
java tools/crash-harness/CrashHarness.java --mc 1.21.1 --loader fabric
java tools/crash-harness/CrashHarness.java --mc 1.20.1            # Forge, then Fabric
java tools/crash-harness/CrashHarness.java            # both loaders
```

Run from the repository root with JDK 17+ (single-file source launch, no dependencies).

What it does, per loader (`--mc 1.21.1`, `26.1.2`, `26.3` and `26.4`: NeoForge + Fabric; `--mc 1.20.1`: Forge + Fabric; `--mc 1.19.2`: Forge):

1. Wipes and prepares `mc/<mc>/<loader>/build/crash-harness/` (flat world, RCON on a random local port with a
   random password, `pause-when-empty-seconds=0` (26.x servers otherwise stop ticking without players), `eula=true`: running it means you accept the Minecraft EULA for this dev server, a plan that
   marks the testmod as leaving, and settings that slow the job to one block per tick).
2. Starts the testmod server with `gradlew :<loader>:runCrashServer --no-daemon`, so the server JVM is a
   descendant of the harness.
3. `/mdtest populate <n>`: a field of filled test chests and machines (some holding data items, some over the
   inline parcel limit) in force-loaded chunks; `save-all flush`; `/mdtest count` = baseline.
4. Repeats `--kills` times: `pack loaded`, confirm with `i-have-a-backup`, wait 0.3–20.3 s, kill the whole process
   tree (TerminateProcess / SIGKILL: no shutdown hooks, no save), restart, `/mdtest count` must equal the baseline
   (total and multiset hash; parcels are resolved through the ledger's payloads), `/movingday reconcile` is logged.
5. Lets a last job finish, stops gracefully, restarts: totals equal the baseline and no leaving block is left.

`/mdtest count` counts crates (packing slips excluded), test blocks (the block itself counts as its item plus its
contents), parcels (decoded read-only, recursively through block data and containers) and item entities in the
force-loaded chunks.

Output: console and `mc/<mc>/<loader>/build/crash-harness-report.txt`; server logs in
`mc/<mc>/<loader>/build/crash-harness-server-<n>.log`. Exit code 0 when every check passed.
