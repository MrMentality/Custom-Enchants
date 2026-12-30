# Custom Enchants 3.3.0 — Minecraft 1.21.1

> [Русская версия](RELEASE_NOTES_3.3.0_RU.md)

**Prepared for publication by the owner.** Minecraft 1.21.1 · Fabric · Java 21.
Expected artifact: `custom-enchants-3.3.0-mc1.21.1.jar`. Planned tag:
`v3.3.0-mc1.21.1` (not created by this preparation).

## Highlights

- **Lumberjack + Magnet:** collect precisely linked secondary log drops even
  beyond the normal radius; preserve ordinary radius, pickup delay and inventory
  remainders for unrelated drops. The initiating block consumes native wear
  first, so felling stops when the original axe breaks. Unsupported natural
  leaves decay promptly with vanilla loot physically on the ground; placed,
  still-supported and uncertain leaves stay intact.
- **Double Jump:** more consistent server-validated movement across versions.
  Client prediction is not followed by a duplicate owner impulse; sprint and
  direction are validated against the server state. Existing jump cost and
  restrictions remain in effect.
- **Librarians:** no extra enchanted-book trade slot. Vanilla selects the book
  and level; the canonical prices, uses and XP for all 44 known custom book
  combinations are retained; existing villagers' saved offers are unchanged.
- **Combat:** correct Second Wind knockback timer, Tether Master only on real
  successful pulls, Sky Rage checks actual sky exposure, no duplicate melee /
  projectile effects, and native trident hit results preserved.
- **Utility:** Drill/Lumberjack obey native interaction checks and accept the
  world origin; Magnet no longer collects unrelated delayed drops heuristically.
  Config values remain normalized, including failed saves.

## Compatibility and validation

All 19 enchantments, stable IDs, existing settings and balance values remain.
This branch retains its pinned Fabric Loader 0.19.3, Fabric API
0.116.15+1.21.1, Cloth Config 15.0.140 and optional Mod Menu 11.0.4.
Use matching builds on the server and clients. See the [enchantment reference](../ENCHANTMENTS.md)
and [configuration guide](../CONFIGURATION.md).

The identical gameplay source was accepted in-game and verified with
107/107 JUnit, 25/25 evidence-checker fixtures, 31/31 real Fabric GameTests
(clean process shutdown in the controlled final test), a real graphical
client/server Double Jump trace, and initialization-only EULA smoke. The
first complete GameTest report had a shutdown timeout, retained separately;
the controlled identical-JAR repetition finished normally. The 3.3.0 version
preparation changes only release metadata/docs; the official Gradle/Loom build
and owner CI remain publication gates, distinct from private mapped test artifacts.

Author: **MrMentality** · License: [GPL-3.0-only](../../LICENSE).
