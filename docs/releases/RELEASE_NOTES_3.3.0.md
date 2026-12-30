# Custom Enchants 3.3.0 — Minecraft 1.20.1

> [Русская версия](RELEASE_NOTES_3.3.0_RU.md)

A cross-version maintenance update retaining the 19 existing enchantments and their
established configuration defaults. This build targets Minecraft **1.20.1 Fabric**
and Java 17; use `custom-enchants-3.3.0.jar` for this version only.

## Gameplay changes

- **Librarians:** custom books use the regular vanilla enchanted-book trade slot. The
  original candidate selection is preserved and the 44 custom offers retain canonical
  pricing, uses and villager XP. Existing saved trades are untouched.
- **Double Jump:** Minecraft 1.20.1 remains the reference for normal and sprint jumps.
  The server-authoritative behavior and packet lifecycle have additional regression coverage.
- **Lumberjack + Magnet:** collect exact secondary log drops from tall or branched
  trees even beyond the normal Magnet radius. The first block and Drill retain ordinary
  radius. A broken or replaced axe stops felling; uncollected stacks remain in the world.
- **Natural leaves:** safely verified unsupported leaves quickly decay after successful
  tree felling and drop normal physical vanilla loot. Persistent, supported and unverified
  leaves are kept.
- **Combat and utility:** fix duplicate/wrong-weapon melee effects, trident hit results,
  Second Wind expiry, Tether Master retrieval, Sky Rage sky access, actual Auto Smelt
  drops, normal block protection, supported-item generation and Magnet overflow delay.
- **Configuration:** client numeric bounds follow backend normalization; values remain
  normalized even when a save fails. No new enchantments or deliberate balance changes.

## Compatibility and checks

- Minecraft 1.20.1 · Fabric Loader >=0.18.4 · Java >=17
- Fabric API >=0.92.7+1.20.1 · Cloth Config >=11.1.118 · Mod Menu >=7.2.2 (optional)
- The regression suite checks exact GameTest inventory, release packaging, and dedicated
  initialization. See [verification](../../gradle/verification/README.md) for the scope of each gate.

[Full changelog](../CHANGELOG_EN.md) · [Enchantments](../ENCHANTMENTS.md) · [Configuration](../CONFIGURATION.md)
