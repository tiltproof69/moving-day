# Moving Day

**No item left behind when mods leave your pack.**

Moving Day warns players before a mod leaves a modpack, server or world and, while that mod is still loaded,
packs its blocks and items into vanilla crates (barrels) and parcels so nothing is lost.

> Work in progress. The full README (features, commands, plan reference, known limitations) is written in phase P9.

## Repository layout

| Path | What |
|---|---|
| `core/` | Pure Java 17, no Minecraft: plan model, ledger, journal, report text, conservation logic. Compiled into every mod jar. |
| `mc/<version>/` | One Gradle build per Minecraft version (MultiLoader-Template layout: `common/` + one folder per loader). |
| `testmod/` | Tiny "leaving" mod used by dev runs and GameTests. Never shipped. |
| `schema/` | JSON Schema for `plan.json`. |
| `docs/` | Specification, research, verified API notes. |
| `tools/` | Crash harness and dev helpers. |

## Building

Requires JDK 17+ to launch Gradle; the Gradle daemon (JDK 25) and toolchains (17/21/25) are downloaded automatically.

```
./gradlew buildAll        # every version and loader; jars land in build/dist/
./gradlew build_1.21.1    # one version
```

## License

MIT. You may include Moving Day in any modpack.
