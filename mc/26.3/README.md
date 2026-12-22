# Minecraft 26.3: Fabric + NeoForge

Same layout and tools as `mc/26.1.2` (unobfuscated, no mappings, Java 25): `common/` (MDG vanilla mode via NeoForm
`26.3-2`), `neoforge/` (MDG `net.neoforged.moddev`, NeoForge `26.3.0.119`) and `fabric/` (Loom
`net.fabricmc.fabric-loom`, Fabric API `0.170.0+26.3`).

```
./gradlew build                        # release jars: neoforge/build/libs, fabric/build/libs
./gradlew :neoforge:runGameTestServer  # GameTests with the testmod (testmod/26.3), JUnit XML in neoforge/build/gametest
./gradlew :fabric:runGametest          # JUnit XML in fabric/build/gametest
./gradlew :neoforge:runServer          # dev server with Moving Day only (runs/server)
```

The game code sits between 26.1.2 and 26.4: commands still use Brigadier argument types (as on 26.1.2), while item
copies, `setPermanentlyInvulnerable` and `drop(…, Prediction)` are as on 26.4.
