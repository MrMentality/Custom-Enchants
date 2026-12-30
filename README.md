<div align="center">

<img src="docs/assets/custom-enchants.png" alt="Custom Enchantments" width="96" />

# Custom Enchantments

**Mine a 3×3 tunnel, jump again in mid-air, or call down lightning with a bow.**

![Version](https://img.shields.io/badge/Version-3.3.0-blue?style=flat-square)
![Loader](https://img.shields.io/badge/Loader-Fabric-DBB68B?style=flat-square)
[![GitHub](https://img.shields.io/badge/GitHub-Releases-24292F?style=flat-square&logo=github)](https://github.com/MrMentality/Custom-Enchants/releases)
[![Modrinth](https://img.shields.io/badge/Modrinth-Project-1BD96A?style=flat-square&logo=modrinth)](https://modrinth.com/mod/mentalitys-custom-enchants)
[![License](https://img.shields.io/badge/License-GPL--3.0--only-blue?style=flat-square)](LICENSE)

[Русская версия](docs/README_RU.md) · [Enchantments](docs/ENCHANTMENTS.md) · [Configuration](docs/CONFIGURATION.md)

</div>

Nineteen configurable enchantments for weapons, tools and armor.
Apply enchanted books at an anvil or obtain them from librarians, whose normal enchanted-book trade slots include the mod's books.

## Features

- **Drill** mines a 3×3 plane. Sneak to mine a single block again.
- **Double Jump** on boots gives you one extra jump before landing.
- **Lumberjack + Magnet** fells natural trees and collects linked log drops even from tall trees. Unsupported natural leaves decay quickly with normal drops; felling stops if the axe breaks or is replaced.
- **Sky Rage** can summon lightning with an arrow during a thunderstorm when the target has open sky above it.
- **Kinetic Discharge** on an elytra knocks nearby mobs back when you land at speed.

See the [complete enchantment guide](docs/ENCHANTMENTS.md) for all 19 enchantments, compatible items, levels, conflicts and acquisition rules.

## Supported versions

The stable Fabric release is **3.3.0**, available for 18 exact Minecraft versions. The `main` branch contains the project documentation and central release tooling; all Minecraft source and builds live in the two family branches.

| Minecraft | Java | Source branch | CI |
| --- | --- | --- | --- |
| 1.20.1–1.20.4 | 17 | [`mc/1.20`](https://github.com/MrMentality/Custom-Enchants/tree/mc/1.20) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=mc%2F1.20)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amc%2F1.20) |
| 1.20.5–1.20.6 | 21 | [`mc/1.20`](https://github.com/MrMentality/Custom-Enchants/tree/mc/1.20) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=mc%2F1.20)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amc%2F1.20) |
| 1.21–1.21.11 | 21 | [`mc/1.21`](https://github.com/MrMentality/Custom-Enchants/tree/mc/1.21) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=mc%2F1.21)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amc%2F1.21) |

For the new compatibility targets, download the exact JAR from the [Minecraft 1.20 family release](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-family-1.20) or [Minecraft 1.21 family release](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-family-1.21). All 18 exact versions are listed on [Modrinth](https://modrinth.com/mod/mentalitys-custom-enchants). The original 3.3.0 releases for [1.20.1](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0), [1.21.1](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-mc1.21.1), and [1.21.11](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-mc1.21.11) remain unchanged.

### Dependencies

- Fabric Loader 0.18.4 for Minecraft 1.20.1–1.20.6; 0.19.3 for Minecraft 1.21–1.21.11.
- [Fabric API](https://modrinth.com/mod/fabric-api) and [Cloth Config](https://modrinth.com/mod/cloth-config) are required; [Mod Menu](https://modrinth.com/mod/modmenu) is optional.
- Exact minimum dependency versions are listed in the [1.20 family](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.20/README.md) and [1.21 family](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.21/README.md) tables.

## Installation

1. Choose the file for your Minecraft version from [GitHub Releases](https://github.com/MrMentality/Custom-Enchants/releases) or build it from the matching source branch below.
2. Install Fabric Loader, Fabric API and Cloth Config for that version. Place the mod and its dependencies in `mods/`.
3. For multiplayer, install matching compatible builds on the server and each client. Optionally install Mod Menu on the client to open the configuration screen.

Gameplay settings are stored in `config/custom-enchants.json`. The server controls gameplay; changing a local client file does not configure a remote server.

## Build from source

There is no Gradle build on `main`. Choose the family branch and exact Minecraft version. Use the matching Java version, Python 3.8+ for verification tools, and the Gradle wrapper included in the selected branch. For example, Minecraft 1.20.4 (Java 17):

```bash
git switch mc/1.20
./gradlew -PmcTarget=1.20.4 --project-cache-dir .gradle/targets/1.20.4 --no-daemon clean test check build verifyReleaseJar
```

For Minecraft 1.21.11 (Java 21):

```bash
git switch mc/1.21
./gradlew -PmcTarget=1.21.11 --project-cache-dir .gradle/targets/1.21.11 --no-daemon clean test check build verifyReleaseJar
```

The remapped JAR is in `build/<target>/libs/`: `custom-enchants-3.3.0-mc<target>.jar`, except Minecraft 1.20.1 (`custom-enchants-3.3.0.jar`). Use the same `-PmcTarget` and separate `--project-cache-dir` for `gameTest`, `dedicatedServerSmoke`, `runClient`, or `runServer`.

[1.20 verification guide](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.20/gradle/verification/README.md) · [1.21 verification guide](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.21/gradle/verification/README.md). Dedicated initialization smoke stops at the EULA gate; it is not a full gameplay test.

## Documentation

- [Documentation index](docs/README.md)
- [Enchantment guide](docs/ENCHANTMENTS.md)
- [Configuration reference](docs/CONFIGURATION.md)
- [Source branches](docs/BRANCHES.md)
- [Changelog](docs/CHANGELOG_EN.md) · [Release notes](docs/releases/README.md)
- [Maintainer release workflow](docs/RELEASE_WORKFLOW.md)
- [Report an issue](https://github.com/MrMentality/Custom-Enchants/issues)

## License

Maintained by **MrMentality**. [GPL-3.0-only](LICENSE).
