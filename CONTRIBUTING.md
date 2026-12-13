# Contributing

Thanks for wanting to help!

- **Bugs and ideas:** open an [issue](https://github.com/tiltproof69/moving-day/issues/new/choose). If an item went
  missing, attach the output of `/movingday report` and your `latest.log`.
- **Questions:** ask on [Discord](https://discord.gg/tP9PZvUNjW).
- **Translations:** language files are in `core/src/main/resources/assets/movingday/lang/`. Copy `en_us.json`,
  translate the values (not the keys) and open a pull request.
- **Code:** each Minecraft version is its own Gradle build in `mc/<version>`; shared logic is in `core/`.
  Run `./gradlew :core:test` from the root, and the GameTests for the version you touched
  (see [Building from source](README.md#building-from-source)). Keep pull requests small, one change each.

Data safety comes first: a change must never let an item disappear or duplicate.
