# Custom Enchants 3.3.0 — Minecraft 1.21.11

Maintenance update prepared for Minecraft 1.20.1, 1.21.1 and 1.21.11. This branch targets Fabric 1.21.11 with Java 21; install `custom-enchants-3.3.0-mc1.21.11.jar` on matching clients and servers. Existing Fabric Loader, Fabric API, Cloth Config and optional Mod Menu requirements are unchanged.

## What's improved

- **Librarians:** custom enchantments share the vanilla enchanted-book roll instead of adding a second book slot. All 44 canonical custom prices and trade parameters remain unchanged; existing offers are not rewritten.
- **Double Jump:** local input prediction, authoritative sprint/yaw validation and acknowledgement-only movement approval avoid a late duplicate impulse. Existing eligibility, durability and motion strength are preserved.
- **Combat:** corrected Second Wind's timed knockback resistance, Tether Master's accepted vanilla pull, Sky Rage's roof check and duplicate/wrong-hand melee/projectile effects. Poison Blade's support for native 1.21.11 spear attacks is retained.
- **Tools:** corrected additional block breaking, Auto Smelt drop scoping and Magnet attribution/pickup delay. Exact linked Lumberjack secondary log drops can be collected beyond the ordinary Magnet radius, while unrelated and overflow drops retain normal behavior.
- **Lumberjack:** the native first break completes before extra logs are cut, respecting tool wear and stopping on break/replacement. Unsupported natural canopy leaves connected to actual removed logs decay immediately with normal no-tool loot; placed, supported and unrelated leaves remain. Leaf drops stay in the world.
- Aligned numerical configuration UI limits with existing bounds and updated English/Russian names and guides, repository links, author metadata, and regression/evidence checks.

The 19 enchantment IDs, levels, existing balance defaults, configuration schema, dependencies and supported Minecraft versions are preserved. No new enchantments or migration of existing saves is required. This is the prepared 3.3.0 release documentation; package and publication are subject to the normal branch CI gates. See [configuration](../CONFIGURATION.md), [enchantment reference](../ENCHANTMENTS.md) and [original verification guide](https://github.com/MrMentality/Custom-Enchants/blob/v3.3.0-mc1.21.11/gradle/verification/README.md).
