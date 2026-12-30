# Enchantments

This is the current Minecraft 1.21.1 reference. Roman numerals are the supported levels;
all enchantments are registered under the `custom-enchants` namespace.

| Enchantment | Supported item(s) | Max | Current behavior |
|---|---|---:|---|
| Glow Strike | sword, trident | III | Eligible direct player hits or an enchanted thrown trident apply Glowing once; duration is configurable. Conflicts with Knockback; on tridents also Shadow Blade. |
| Double Jump | boots | I | Enables one server-validated mid-air jump per airborne interval; normal sprint-jump momentum and particles are retained, with a 10-tick minimum interval between accepted jumps. |
| Drill | pickaxe, shovel, axe, hoe | I | Breaks a safe 3×3 plane through native mining; sneaking keeps single-block mining. |
| Poison Blade | sword, axe; spear (1.21.11, anvil) | III | Eligible direct melee hits with the actual enchanted weapon apply Poison once; projectile impacts do not borrow the currently held weapon. Conflicts with Fire Aspect. Native spear stabs with this enchantment work in 1.21.11. |
| Lumberjack | axe | III | Fells a detected natural tree after native primary wear/drop processing, up to the configured additional-block cap and remaining usable tool. After actual felling, unsupported natural leaves decay promptly with ordinary vanilla world drops; placed, still-supported and uncertain leaves stay intact. |
| Shadow Blade | trident | III | Chance-based teleport behind the hit target and Slowness; chance/duration are configurable. |
| Magnet | pickaxe, shovel, axe, hoe | I | Collects actual linked block drops within the configured radius via vanilla inventory pickup. With Lumberjack, the exact successful additional log drops are collected even beyond that radius; leaf decay drops remain in the world. Unlinked or delayed third-party entities outside the block-drop scope keep normal pickup behavior. |
| Auto Smelt | pickaxe | I | Smelts eligible actual block loot without modifying standalone drop previews or bypassing normal break/wear callbacks. Conflicts with Fortune. |
| Vegetation | hoe | III | After harvesting a mature crop or nether wart, a configurable chance replants it at age zero on the next server tick if the position is still air and the chunk is loaded. |
| Rebound | shield | III | Knocks back the direct melee attacker on an eligible confirmed shield block. Incompatible with Feedback and Guardian's Grace. |
| Feedback | shield | I | While actively blocking, rejects new harmful effects without removing existing effects; cancels allowlisted magic damage (including Harming) even when vanilla would not block it, and can heal/repair on eligible damage. Incompatible with Rebound and Guardian's Grace. |
| Second Wind | helmet, chestplate, leggings, boots | I | At 2 HP (one heart) or less, grants Speed II, Resistance I and knockback resistance for the Speed II duration, with a cooldown; the Speed II duration is 40%/60%/60%/80% of the configured base duration for one/two/three/four pieces, with Resistance I for one second (one or two pieces) or two seconds (three or four). |
| Guardian's Grace | shield | III | On a confirmed shield block, the configured chance restores one food point; level III then has a separate 10% chance to heal 2 HP. Incompatible with Rebound and Feedback. |
| Vulnerability | bow, crossbow | III | Reduces effective armor and armor toughness by a configurable percentage during eligible projectile hits. |
| Tether Master | fishing rod | III | Applies the existing bonus to a successful vanilla entity pull only (I/II/III: 1.15/1.25/1.40 plus the established upward lift); rejected reels do not add motion. |
| Sky Rage | bow, crossbow | III | During a thunderstorm, arrows can summon lightning only when the actual impact cell (or exposed adjacent block face) has rain/sky access, not through a roof; cooldown is configurable. |
| XP Syphon | sword | III | An eligible direct hit on a living target can create an XP orb before death (I/II/III: 5/10/15% chance, 1/2/3 XP). |
| Kinetic Discharge | elytra | III | A fast elytra landing creates a scoped knockback wave; level III also deals configured damage, can refund one new point of gliding wear with 90% chance on eligible ten-tick checks, and has a 90% chance to skip the shockwave durability cost. |
| Sculk Bloom | sword | II | A kill can trigger catalyst-like sculk spreading around the death position. |

## Books, anvil, and limits

The enchantments use vanilla-compatible enchantment books and anvil flows. Some
effects intentionally extend an enchantment's item applicability for books or
anvils (for example Vulnerability supports crossbows). Creative inventory and
commands remain valid ways to obtain test items. Enchantment-table availability,
item applicability, and incompatibilities are enforced by the registered
enchantment definitions; this document does not promise unsupported combinations.

The current branch has focused native GameTests and unit/contract coverage;
see the [verification guide](../gradle/verification/README.md). Arbitrary third-party
protection/loot mods and exhaustive multiplayer/loot/trade/anvil combinations
are not promised compatible.

## Movement and block-drop details

- Double Jump preserves existing horizontal movement, uses the vanilla sprint
  impulse when sprinting, and raises vertical velocity to at least 0.42. Local
  input prediction is acknowledged without a second velocity impulse; server
  sprint/yaw, equipment and eligibility govern acceptance. Landing resets the
  airborne allowance. Creative/spectator, vehicles, water, lava and elytra flight
  are excluded from server acceptance. An accepted jump has a 67% chance to use
  one durability, with normal Unbreaking handling.
- Drill and Lumberjack use native block breaking, loaded chunks and vanilla
  interaction permission checks; the world origin is not a special exclusion.
- Lumberjack spends the primary block's wear before beginning any secondary
  felling. The cap counts additional blocks, not the initiating block. It stops
  if the original tool breaks or is replaced; canceled/invalid child blocks are
  not force-removed. Only actually felled natural trees trigger bounded fast leaf
  decay. Natural leaves of uncertain support (including unloaded neighbors)
  remain for ordinary vanilla decay. Native leaf loot stays physical and uses
  no additional axe durability.
- Magnet uses native inventory pickup for exact linked block drops, not delayed
  scans of unrelated nearby items. Ordinary drops obey the configured radius;
  only exact successful Lumberjack secondary log drops have the radius exception.
  Full or partial inventories preserve all uncollected items and their native
  pickup delay. Leaf decay is not a Magnet drop source.

## Librarian trades

Every built-in custom offer costs emeralds and one ordinary book. The mod uses the existing vanilla enchanted-book factory's applicable enchantment tag and level roll; it no longer adds a separate trade. When that factory chooses one of the 44 known custom enchantment/level combinations, it applies the canonical price, use limit and villager XP from the table. Vanilla keeps the number of trade slots and any tier or experimental trade restrictions. In ordinary 1.21.1 worlds the book factory is available at novice through expert, but not master; a selected book may be vanilla or custom. Existing offers already saved on villagers are not changed. The `*Enabled` switches disable gameplay effects, not enchantment acquisition or their vanilla trade availability. The legacy tier below is economy metadata, not an availability gate. Listed emeralds are base prices, before vanilla demand, discounts and restocking.

| Book | Legacy tier | Emeralds | Book | Legacy tier | Emeralds |
|---|---:|---:|---|---:|---:|
| Glow Strike I | 1 | 10 | Glow Strike II | 3 | 28 |
| Glow Strike III | 5 | 48 | Double Jump I | 4 | 38 |
| Drill I | 5 | 50 | Poison Blade I | 1 | 12 |
| Poison Blade II | 3 | 30 | Poison Blade III | 5 | 50 |
| Lumberjack I | 2 | 14 | Lumberjack II | 4 | 32 |
| Lumberjack III | 5 | 52 | Shadow Blade I | 2 | 16 |
| Shadow Blade II | 4 | 34 | Shadow Blade III | 5 | 54 |
| Magnet I | 3 | 24 | Auto Smelt I | 4 | 32 |
| Vegetation I | 2 | 14 | Vegetation II | 4 | 30 |
| Vegetation III | 5 | 48 | Rebound I | 2 | 16 |
| Rebound II | 4 | 32 | Rebound III | 5 | 50 |
| Feedback I | 3 | 22 | Guardian's Grace I | 2 | 16 |
| Guardian's Grace II | 4 | 32 | Guardian's Grace III | 5 | 50 |
| Second Wind I | 5 | 52 | Vulnerability I | 2 | 18 |
| Vulnerability II | 4 | 36 | Vulnerability III | 5 | 52 |
| Tether Master I | 1 | 10 | Tether Master II | 3 | 22 |
| Tether Master III | 4 | 36 | Sky Rage I | 3 | 22 |
| Sky Rage II | 4 | 38 | Sky Rage III | 5 | 55 |
| XP Syphon I | 2 | 14 | XP Syphon II | 3 | 26 |
| XP Syphon III | 4 | 40 | Kinetic Discharge I | 4 | 28 |
| Kinetic Discharge II | 5 | 44 | Kinetic Discharge III | 5 | 62 |
| Sculk Bloom I | 4 | 30 | Sculk Bloom II | 5 | 50 |
