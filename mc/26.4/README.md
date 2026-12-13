# Minecraft 26.4 — Fabric + NeoForge (beta)

Phase P6. Same layout and tools as `mc/26.1.2` (unobfuscated, no mappings, Java 25): `common/` (MDG vanilla mode via
NeoForm `26.4-1`), `neoforge/` (MDG `net.neoforged.moddev`, NeoForge `26.4.0.25-beta`) and `fabric/` (Loom
`net.fabricmc.fabric-loom`, Fabric API `0.169.3+26.4`).

NeoForge for 26.4 is itself still beta, so the NeoForge build is marked beta: `neoforge_release_type=beta` in
`gradle.properties` adds a note to the mod description and caps the release channel the publishing setup uses at
beta (the jar keeps the common name `movingday-neoforge-26.4-<version>.jar`). Remove the property once NeoForge drops the `-beta` suffix.

```
./gradlew build                        # release jars: neoforge/build/libs, fabric/build/libs
./gradlew :neoforge:runGameTestServer  # GameTests with the testmod (testmod/26.4), JUnit XML in neoforge/build/gametest
./gradlew :fabric:runGametest          # JUnit XML in fabric/build/gametest
./gradlew :neoforge:runServer          # dev server with Moving Day only (runs/server)
./gradlew :common:runVanillaClient -PjoinServer=localhost:25565
```

Differences from 26.1.2 (commands must use vanilla argument types and `PermissionProviderCheck` requirements) are
listed in `docs/VERIFIED_NOTES.md` (section P6).
