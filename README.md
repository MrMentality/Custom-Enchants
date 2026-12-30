# Mentalitys | Custom Enchantments

> [Русская версия](docs/README_RU.md)

[![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=3.3%2F1.20.1)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml)

Source version `3.3.0` · Minecraft `1.20.1` · Fabric · Java `17` · [Releases](https://github.com/MrMentality/Custom-Enchants/releases) · [Documentation](docs/ENCHANTMENTS.md) · [Issues](https://github.com/MrMentality/Custom-Enchants/issues)

Minecraft 1.20.1 Fabric mod with 19 configurable gameplay enchantments.
Gameplay is server-authoritative; Cloth Config is required, and optional Mod
Menu opens the client configuration screen. Double Jump uses client/server
communication, so install the same compatible mod build on both sides when playing
on a dedicated server. See the [current enchantment reference](docs/ENCHANTMENTS.md)
and [release notes](docs/releases/RELEASE_NOTES_3.3.0.md) for the 3.3.0 changes.

## Contents

- [Documentation index](docs/README.md)
- [Source branches](docs/BRANCHES.md)
- [Enchantment reference](docs/ENCHANTMENTS.md)
- [Configuration reference](docs/CONFIGURATION.md)
- [3.3.0 release notes](docs/releases/RELEASE_NOTES_3.3.0.md)
- [Changelog](docs/CHANGELOG_EN.md)
- [Source repository](https://github.com/MrMentality/Custom-Enchants)
- [Issues](https://github.com/MrMentality/Custom-Enchants/issues)

## Compatibility

- Minecraft `~1.20.1`
- Java `>=17`
- Fabric Loader `>=0.18.4`
- Fabric API `>=0.92.7+1.20.1`
- Cloth Config `>=11.1.118`
- Mod Menu `>=7.2.2` (optional)

All 19 enchantments, their supported items, levels, conflicts, librarian
trades, configuration fields, and known limitations are documented in the
reference files above. License: [GPL-3.0-only](LICENSE).

## Installation

Use `custom-enchants-3.3.0.jar` for **Minecraft 1.20.1** from the
[releases page](https://github.com/MrMentality/Custom-Enchants/releases) when
available, or build it from source using the instructions below. Place the JAR
in the Fabric `mods/` directory, replacing the older Custom Enchants JAR.
Do not use the Minecraft 1.21.x builds on this version. The previously
published [3.2.4 release](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.4)
remains available separately.

## Current source highlights

- **Librarians:** vanilla selects the book and its level in the original trade
  slot; custom offers retain the documented prices, uses and XP. Existing saved
  trades are unchanged.
- **Double Jump:** the Minecraft 1.20.1 server-authoritative jump remains the
  reference for movement, including sprint impulse and one jump per airtime.
- **Lumberjack + Magnet:** exact successful secondary log drops can be collected
  beyond the ordinary Magnet radius. The original block retains the normal
  radius. A broken axe stops felling; uncollected items remain in the world.
  Detached natural leaves decay quickly and drop normal physical loot;
  persistent, supported and unverified leaves remain.
- **Correctness:** confirmed attack effects, projectile snapshots, Second Wind's
  timing, successful rod retrieval, real sky access, block-break protection,
  actual Auto Smelt loot, and acquisition rules have focused regressions.

## Build and verification

Use the pinned Gradle wrapper with Java 17 and Python 3.8+:

```bash
./gradlew --no-daemon clean test check build verifyReleaseJar gameTest dedicatedServerSmoke
```

The intended normal build artifact is `build/libs/custom-enchants-3.3.0.jar`.
See [verification gates](gradle/verification/README.md) for what each check proves
and its limits. A passing dedicated initialization smoke stops at an unaccepted
EULA; it does not replace a real gameplay or multiplayer test.
