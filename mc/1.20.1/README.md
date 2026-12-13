# Minecraft 1.20.1 — Forge 47.x + Fabric

Phase P4. Subprojects: `common/` (vanilla code, MDG Legacy vanilla mode), `forge/` (MDG Legacy
`net.neoforged.moddev.legacyforge`, release jar reobfuscated to SRG by `reobfJar`) and `fabric/` (Loom
`net.fabricmc.fabric-loom-remap` + `officialMojangMappings()`). Java 17.

```
./gradlew build                       # both release jars: forge/build/libs, fabric/build/libs
./gradlew :forge:runGameTestServer    # GameTests with the testmod (testmod/1.20.1)
./gradlew :fabric:runGametest
./gradlew :forge:runServer            # dev server with Moving Day only (runs/server)
./gradlew :common:runVanillaClient -PjoinServer=localhost:25565
```

Differences from 1.21.1 are listed in `docs/VERIFIED_NOTES.md` (section P4).
