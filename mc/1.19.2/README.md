# Minecraft 1.19.2 — Forge 43.x

Phase P7. Forge only (`common/ forge/`), Java 17, built with MDG Legacy (`net.neoforged.moddev.legacyforge`,
Forge `1.19.2-43.5.2`, Parchment `2022.11.27`). The release jar is reobfuscated to SRG (`reobfJar`, in
`forge/build/libs`; the Mojang-named dev jar is in `forge/build/devlibs`). Copied from the 1.20.1 build and ported.

```
./gradlew build                      # release jar: forge/build/libs
./gradlew :forge:runGameTestServer   # GameTests with the testmod (testmod/1.19.2)
./gradlew :forge:runServer           # dev server with Moving Day only (runs/server)
./gradlew :common:runVanillaClient -PjoinServer=localhost:25565   # 1.19.2 connects with --server/--port
```

The GameTest server can end with BUILD SUCCESSFUL when mod loading fails, so check the log for
"All N required tests passed" (CI does). Differences from 1.20.1 are in `docs/VERIFIED_NOTES.md` (section P7).
