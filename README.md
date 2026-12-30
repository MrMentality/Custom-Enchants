<div align="center">

<img src="src/main/resources/assets/custom-enchants/icon.png" alt="Custom Enchantments" width="96" />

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

| Minecraft | Java | Source branch | CI | Build artifact |
| --- | --- | --- | --- | --- |
| 1.21.11 | 21 | [`main`](https://github.com/MrMentality/Custom-Enchants/tree/main) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amain) | `custom-enchants-3.3.0-mc1.21.11.jar` |
| 1.21.1 | 21 | [`3.3/1.21.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.21.1) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=3.3%2F1.21.1)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3A3.3%2F1.21.1) | `custom-enchants-3.3.0-mc1.21.1.jar` |
| 1.20.1 | 17 | [`3.3/1.20.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.20.1) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=3.3%2F1.20.1)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3A3.3%2F1.20.1) | `custom-enchants-3.3.0.jar` |

### Dependencies

Minimum versions for each Minecraft version:

| Minecraft | Fabric Loader | [Fabric API](https://modrinth.com/mod/fabric-api) | [Cloth Config](https://modrinth.com/mod/cloth-config) | [Mod Menu](https://modrinth.com/mod/modmenu) (optional) |
| --- | --- | --- | --- | --- |
| 1.21.11 | 0.19.3 | 0.141.6+1.21.11 | 21.11.153 | 17.0.0 |
| 1.21.1 | 0.19.3 | 0.116.15+1.21.1 | 15.0.140 | 11.0.4 |
| 1.20.1 | 0.18.4 | 0.92.7+1.20.1 | 11.1.118 | 7.2.2 |

## Installation

1. Choose the file for your Minecraft version from [GitHub Releases](https://github.com/MrMentality/Custom-Enchants/releases) or build it from the matching source branch below.
2. Install Fabric Loader, Fabric API and Cloth Config for that version. Place the mod and its dependencies in `mods/`.
3. For multiplayer, install matching compatible builds on the server and each client. Optionally install Mod Menu on the client to open the configuration screen.

Gameplay settings are stored in `config/custom-enchants.json`. The server controls gameplay; changing a local client file does not configure a remote server.

## Build from source

Use the matching source branch, the Java version listed above, Python 3.8+ for verification tools, and the included Gradle wrapper.

```bash
./gradlew --no-daemon clean test check build verifyReleaseJar
```

The remapped JAR is in `build/libs/` under the name in the version table.

Additional verification:

```bash
./gradlew --no-daemon gameTest
./gradlew --no-daemon dedicatedServerSmoke
```

See the [verification guide](gradle/verification/README.md) for the scope of each check. Dedicated initialization smoke stops at the EULA gate; it is not a full gameplay test.

## Documentation

- [Documentation index](docs/README.md)
- [Enchantment guide](docs/ENCHANTMENTS.md)
- [Configuration reference](docs/CONFIGURATION.md)
- [Source branches](docs/BRANCHES.md)
- [Changelog](docs/CHANGELOG_EN.md) · [Release notes](docs/releases/README.md)
- [Report an issue](https://github.com/MrMentality/Custom-Enchants/issues)

## License

Maintained by **MrMentality**. [GPL-3.0-only](LICENSE).

## Minecraft 1.21 family development

The `mc/1.21` family source line provides separate build targets for Minecraft 1.21 through 1.21.11. The released 1.21.1 behavior and registry definitions are the reference; this is a source/build matrix, not a claim of publication for every target.

| Target | Java | Fabric API | Cloth Config | Mod Menu (optional) |
| --- | --- | --- | --- | --- |
| 1.21 | 21 | 0.102.0+1.21 | 15.0.140 | 11.0.4 |
| 1.21.1 | 21 | 0.116.15+1.21.1 | 15.0.140 | 11.0.4 |
| 1.21.2 | 21 | 0.106.1+1.21.2 | 16.0.143 | 12.0.1 |
| 1.21.3 | 21 | 0.114.1+1.21.3 | 16.0.143 | 12.0.1 |
| 1.21.4 | 21 | 0.119.4+1.21.4 | 17.0.144 | 13.0.4 |
| 1.21.5 | 21 | 0.128.2+1.21.5 | 18.0.145 | 14.0.2 |
| 1.21.6 | 21 | 0.128.2+1.21.6 | 19.0.167 | 15.0.2 |
| 1.21.7 | 21 | 0.129.0+1.21.7 | 19.0.167 | 15.0.2 |
| 1.21.8 | 21 | 0.136.1+1.21.8 | 19.0.167 | 15.0.2 |
| 1.21.9 | 21 | 0.134.1+1.21.9 | 20.0.168 | 16.0.1 |
| 1.21.10 | 21 | 0.138.4+1.21.10 | 20.0.168 | 16.0.1 |
| 1.21.11 | 21 | 0.141.6+1.21.11 | 21.11.153 | 17.0.0 |

All targets use Fabric Loader 0.19.3, the checked-in Gradle 9.5.1 wrapper and stable Fabric Loom 1.14.10. Select **one exact Minecraft version per invocation** (default `1.21.1`):

```bash
./gradlew -PmcTarget=1.21.11 --project-cache-dir .gradle/targets/1.21.11 clean test check build verifyReleaseJar gameTest dedicatedServerSmoke
./gradlew -PmcTarget=1.21.11 --project-cache-dir .gradle/targets/1.21.11 runClient
```

Release-shaped build outputs are separately named `build/<target>/libs/custom-enchants-3.3.0-mc<target>.jar`. For example, Minecraft 1.21 uses `custom-enchants-3.3.0-mc1.21.jar`. Development `runClient` and `runServer` use isolated `run/<target>/client` and `run/<target>/server` directories, so a `clean` of build outputs does not delete development worlds. GameTests and the dedicated initialization smoke have their own isolated build directories. See [family target profiles and verification](gradle/verification/README.md) and [compatibility adapters](src/compat/README.md).
