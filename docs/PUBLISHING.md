# Publishing

Moving Day ships one jar per Minecraft version and loader, named `movingday-<loader>-<mc>-<version>.jar`, to
CurseForge, Modrinth and one GitHub release. The setup uses `me.modmuss50.mod-publish-plugin` 2.2.1 in every
`mc/<version>` build (shared script: `gradle/publishing.gradle`).

**Nothing is uploaded by default.** Every publish task is a dry run unless Gradle gets `-Pmovingday.publish=true`,
and the workflow only passes that flag on a tag push when the repository variable `PUBLISH_ENABLED` is `true`.

## What each jar is published as

| Setting | Value |
|---|---|
| Version | `mod_version` from `mod.properties` (all jars of a release share it) |
| Display name | `Moving Day <version> (<Loader> <mc>)` |
| Release channel | the less stable of the mod version (`-alpha`, `-beta`, or stable) and the loader's `<loader>_release_type` (NeoForge 26.4: `beta`) |
| Changelog | the `## [<version>]` section of `CHANGELOG.md` (the build fails if it is missing) |
| Loaders / game versions | the jar's loader and its single Minecraft version; CurseForge also gets the Java version (17, 21 or 25) |
| CurseForge environment | Client and Server |
| Modrinth environment | server required, client optional (`server_only_client_optional`) |
| Relations | none (no dependencies besides the loader) |
| GitHub | one release for the tag, with every loader jar attached (made by the 26.4 Fabric build from the collected jars) |

Check a build's settings without publishing:

```
cd mc/26.4
./gradlew :neoforge:publishInfo
./gradlew :neoforge:publishMods            # dry run: build/publishMods/ holds the copied jar and the result files
```

Dry-run the combined GitHub release (collect the loader jars into one folder first):

```
./gradlew :fabric:publishGithub -Pmovingday.githubRelease=/path/to/dist
```

## Before the first real release

1. Create the CurseForge and Modrinth projects (use `assets/` for the icon; no AI-generated images).
2. Add repository secrets: `CURSEFORGE_TOKEN`, `CURSEFORGE_PROJECT_ID`, `MODRINTH_TOKEN`, `MODRINTH_PROJECT_ID`.
3. Add the `## [<version>]` section to `CHANGELOG.md` and set `mod_version`.
4. Run the `publish` workflow by hand (workflow_dispatch) and read the dry-run output.
5. Set the repository variable `PUBLISH_ENABLED=true`, then push the tag `v<version>`.

CurseForge checks game version names against its own list, so a brand-new Minecraft version can be rejected until
CurseForge adds it; the dry run cannot detect that.
