# Minecraft 26.1.2 — NeoForge + Fabric

Phase P5. Minecraft 26.x ships unobfuscated, so there are no mappings, no Parchment and no remapping.
Subprojects: `common/` (vanilla code, MDG vanilla mode via NeoForm `26.1.2-1`), `neoforge/` (MDG
`net.neoforged.moddev`, NeoForge 26.1.2.130) and `fabric/` (Loom `net.fabricmc.fabric-loom`, the non-remapping
plugin; dependencies are `implementation`, not `modImplementation`). Java 25.

```
./gradlew build                        # both release jars: neoforge/build/libs, fabric/build/libs
./gradlew :neoforge:runGameTestServer  # GameTests with the testmod (testmod/26.1.2), JUnit XML in neoforge/build/gametest
./gradlew :fabric:runGametest          # JUnit XML in fabric/build/gametest
./gradlew :neoforge:runServer          # dev server with Moving Day only (runs/server)
./gradlew :common:runVanillaClient -PjoinServer=localhost:25565
```

Differences from 1.21.1 are listed in `docs/VERIFIED_NOTES.md` (section P5).
