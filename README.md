# Mentalitys | Custom Enchantments

> [Русская версия](docs/README_RU.md)

[![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=3.3%2F1.21.1)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml)

Source version `3.3.0` · Minecraft `1.21.1` · Fabric · Java `21` · [Releases](https://github.com/MrMentality/Custom-Enchants/releases) · [Documentation](docs/ENCHANTMENTS.md) · [Issues](https://github.com/MrMentality/Custom-Enchants/issues)

Minecraft 1.21.1 Fabric mod with 19 configurable gameplay enchantments. The
server owns gameplay state; Cloth Config is required, and optional Mod Menu opens
the local configuration screen.

Maintainer: **MrMentality**. This source is prepared for the 3.3.0 release;
the current public 3.2.5 artifact does not include these changes.

## Contents

- [Documentation index](docs/README.md)
- [Branch map](docs/BRANCHES.md)
- [Release archive](docs/releases/README.md)
- [Enchantment reference](docs/ENCHANTMENTS.md)
- [Configuration reference](docs/CONFIGURATION.md)
- [3.3.0 release notes (prepared)](docs/releases/RELEASE_NOTES_3.3.0.md)
- [Historical 3.2.5 release notes](docs/releases/RELEASE_NOTES_3.2.5.md)
- [Changelog](docs/CHANGELOG_EN.md)
- [Source repository](https://github.com/MrMentality/Custom-Enchants)
- [Issues](https://github.com/MrMentality/Custom-Enchants/issues)

## Compatibility

- Minecraft `~1.21.1`
- Java `>=21`
- Fabric Loader `>=0.19.3`
- Fabric API `>=0.116.15+1.21.1`
- Cloth Config `>=15.0.140`
- Mod Menu `>=11.0.4` (optional)

All 19 enchantments, their supported items, levels, conflicts, librarian
trades, configuration fields, and known limitations are documented in the
reference files above. License: [GPL-3.0-only](LICENSE).

## Installation

To test the prepared 3.3.0 source, build the matching JAR below; use the same compatible build on the server and each client for multiplayer.

For the existing published version, download `custom-enchants-3.2.5-mc1.21.1.jar` from the [Minecraft 1.21.1 release](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.5-mc1.21.1) and place it in the Fabric `mods/` directory. Required dependencies are Fabric Loader `>=0.19.3`, Fabric API `>=0.116.15+1.21.1`, Cloth Config `>=15.0.140`, and Java `>=21`; Mod Menu `>=11.0.4` is optional.

For Minecraft 1.20.1, use its own build from the [`3.3/1.20.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.20.1) maintenance branch. The previous published [v3.2.4 release](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.4) remains available.

## Build and verification

Use Java 21, the checked-in Gradle wrapper, and Python 3 (standard library
only). All dependencies remain pinned. From this checkout:

```bash
./gradlew --no-daemon clean test check build verifyReleaseJar
./gradlew --no-daemon gameTest
./gradlew --no-daemon dedicatedServerSmoke
```

The remapped build output is `build/libs/custom-enchants-3.3.0-mc1.21.1.jar`.
The [evidence gates](gradle/verification/README.md) require the exact GameTest
inventory and fresh report, and validate the actual artifact metadata. The
dedicated smoke stops at the unaccepted EULA gate; it is not a playable-server
test. Use a separate, owner-approved disposable instance for real server/client
checks. No task above uploads or publishes anything.
