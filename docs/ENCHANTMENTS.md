# Enchantments

This is the Minecraft 1.20.1 reference for [version 3.3.0](releases/RELEASE_NOTES_3.3.0.md). Roman numerals are the supported levels;
all enchantments are registered under the `custom-enchants` namespace.

| Enchantment | Supported item(s) | Max | Current behavior |
|---|---|---:|---|
| Glow Strike | sword, trident | III | Confirmed melee hits from the actual enchanted weapon and eligible thrown-trident impacts apply Glowing once; duration is configurable. Conflicts with Knockback; on tridents also Shadow Blade. |
| Double Jump | boots | I | Enables one server-approved mid-air jump; preserves rising velocity above 0.42 blocks/tick and adds the vanilla sprint-jump horizontal impulse when sprinting. Landing resets airtime use; an accepted jump has a 10-tick replay interval and a 67% chance of one durability point before Unbreaking. |
| Drill | pickaxe, shovel, axe, hoe | I | Breaks a safe 3×3 plane; sneaking keeps single-block mining. |
| Poison Blade | sword, axe | III | Confirmed melee hits from the actual enchanted weapon apply Poison once; duration is configurable. Conflicts with Fire Aspect. |
| Lumberjack | axe | III | After a successful initial break and its normal tool wear, fells a detected natural tree within the configured additional-block cap. Stops when the initiating axe breaks or changes. Unsupported, nonpersistent nearby leaves decay quickly using native physical loot; supported and persistent leaves remain. |
| Shadow Blade | trident | III | A successful thrown-trident impact can teleport behind the target and apply Slowness II after a safe server teleport. Base chance and duration are configurable; distance adds up to 10 percentage points at 30 blocks. Disable the mechanic to remove the distance bonus as well. |
| Magnet | pickaxe, shovel, axe, hoe | I | Collects eligible block drops within the configured radius using vanilla pickup. Only exact successful secondary Lumberjack log drops may be collected beyond that radius. The initial block and Drill keep the normal radius, and remaining stacks retain pickup delay when inventory space is insufficient. Natural leaf decay produces physical world loot. |
| Auto Smelt | pickaxe | I | Smelts eligible drops only in the actual player block-break loot pipeline, not unrelated loot previews, without bypassing normal callbacks. Conflicts with Fortune. |
| Vegetation | hoe | III | After harvesting a mature crop or nether wart, a configurable chance replants it at age zero on the next server tick if the position is still air and the chunk is loaded. |
| Rebound | shield | III | Knocks back the direct melee attacker on an eligible confirmed shield block. Incompatible with Feedback and Guardian's Grace. |
| Feedback | shield | I | While actively blocking, rejects new harmful effects without removing existing effects; cancels allowlisted magic damage (including Harming) even when vanilla would not block it, and can heal/repair on eligible damage. Incompatible with Rebound and Guardian's Grace. |
| Second Wind | helmet, chestplate, leggings, boots | I | At 2 HP (one heart) or less, grants Speed II, Resistance I and knockback resistance with a cooldown; the Speed II duration is 40%/60%/60%/80% of the configured base duration for one/two/three/four pieces, with Resistance I for one second (one or two pieces) or two seconds (three or four). |
| Guardian's Grace | shield | III | On a confirmed shield block, the configured chance restores one food point; level III then has a separate 10% chance to heal 2 HP. Incompatible with Rebound and Feedback. |
| Vulnerability | bow, crossbow | III | Reduces effective armor and armor toughness by a configurable percentage during eligible projectile hits. |
| Tether Master | fishing rod | III | Increases pull strength only after a successful vanilla entity retrieval; levels I/II/III use the fixed multipliers 1.15/1.25/1.40, with the established small vertical bonus. |
| Sky Rage | bow, crossbow | III | During a thunderstorm, arrows have a 10/20/30% chance of lightning only where the actual impact has sky access and rain; cooldown is configurable. |
| XP Syphon | sword | III | One confirmed melee-hit roll at 5/10/15% chance can create one orb worth 1/2/3 XP before the target dies. Equipment not used for the hit cannot trigger it. |
| Kinetic Discharge | elytra | III | A fast elytra landing creates a scoped knockback wave; level III also deals configured damage, can refund one new point of gliding wear with 90% chance on eligible ten-tick checks, and has a 90% chance to skip the shockwave durability cost. |
| Sculk Bloom | sword | II | A direct qualifying kill with the enchanted weapon can trigger native catalyst-like sculk spreading around the death position. |

## Books, anvil, and limits

The enchantments use vanilla-compatible enchantment books and anvil flows. Some
effects intentionally extend an enchantment's item applicability for books or
anvils (for example Vulnerability supports crossbows). Creative inventory and
commands remain valid ways to obtain test items. Enchantment-table availability,
item applicability, and incompatibilities are enforced by the registered
enchantment definitions; this document does not promise unsupported combinations.

The 1.20.1 candidate-selection filter removes unsupported custom enchantments
from non-book vanilla generation without adding new candidates or changing
other mods' enchantments. Books, explicit anvil-only extensions and existing
enchanted stacks keep their rules. Additional Drill/Lumberjack breaks respect
vanilla interaction protection and require loaded chunks. The Lumberjack leaf
scan is bounded and conservative: if support cannot be determined near an
unloaded chunk or within its scan budget, accelerated decay is skipped.
Standalone Magnet retains the short, radius-limited pickup-ready fallback of
1.20.1; the fallback respects pickup delay and the existing foreign-thrower
ownership window (6,000 ticks). It is not a strict source-identity guarantee
for already pickup-ready nearby items.
This is not a guarantee of compatibility with arbitrary drop or protection mods.
See [verification gates](../gradle/verification/README.md) for coverage and limits.

## Librarian trades

Every built-in custom offer costs emeralds and one ordinary book. On Minecraft 1.20.1, the mod does not add another trade factory. Vanilla keeps the same chance to roll a book, and selects the enchantment and level from its tradeable registry. If that chosen book is a recognized custom enchantment, only its emerald price, uses and villager XP are set to the canonical table below. Vanilla's candidate exists at tiers 1–4 (not master), so each freshly generated tier has at most one book in an otherwise vanilla trade pool. Previously stored trades are untouched; librarians can still accumulate books across different tiers. Other mods may modify the trade pool independently. The legacy tier below is economy metadata, not an availability gate. Listed emeralds are base prices, before vanilla demand, discounts and restocking.

The purchase count is the offer limit before restocking; XP refers to villager progression.

| Book | Legacy tier | Emeralds | Purchases per restock | Villager XP |
|---|---:|---:|---:|---:|
| Glow Strike I | 1 | 10 | 12 | 5 |
| Glow Strike II | 3 | 28 | 6 | 15 |
| Glow Strike III | 5 | 48 | 3 | 30 |
| Double Jump I | 4 | 38 | 3 | 25 |
| Drill I | 5 | 50 | 2 | 30 |
| Poison Blade I | 1 | 12 | 12 | 5 |
| Poison Blade II | 3 | 30 | 6 | 15 |
| Poison Blade III | 5 | 50 | 3 | 30 |
| Lumberjack I | 2 | 14 | 12 | 5 |
| Lumberjack II | 4 | 32 | 6 | 15 |
| Lumberjack III | 5 | 52 | 3 | 30 |
| Shadow Blade I | 2 | 16 | 12 | 5 |
| Shadow Blade II | 4 | 34 | 6 | 15 |
| Shadow Blade III | 5 | 54 | 3 | 30 |
| Magnet I | 3 | 24 | 6 | 15 |
| Auto Smelt I | 4 | 32 | 6 | 15 |
| Vegetation I | 2 | 14 | 12 | 5 |
| Vegetation II | 4 | 30 | 6 | 15 |
| Vegetation III | 5 | 48 | 3 | 30 |
| Rebound I | 2 | 16 | 12 | 5 |
| Rebound II | 4 | 32 | 6 | 15 |
| Rebound III | 5 | 50 | 3 | 30 |
| Feedback I | 3 | 22 | 6 | 15 |
| Guardian's Grace I | 2 | 16 | 12 | 5 |
| Guardian's Grace II | 4 | 32 | 6 | 15 |
| Guardian's Grace III | 5 | 50 | 3 | 30 |
| Second Wind I | 5 | 52 | 2 | 30 |
| Vulnerability I | 2 | 18 | 12 | 5 |
| Vulnerability II | 4 | 36 | 6 | 15 |
| Vulnerability III | 5 | 52 | 3 | 30 |
| Tether Master I | 1 | 10 | 12 | 5 |
| Tether Master II | 3 | 22 | 6 | 15 |
| Tether Master III | 4 | 36 | 6 | 15 |
| Sky Rage I | 3 | 22 | 8 | 15 |
| Sky Rage II | 4 | 38 | 5 | 20 |
| Sky Rage III | 5 | 55 | 3 | 30 |
| XP Syphon I | 2 | 14 | 12 | 5 |
| XP Syphon II | 3 | 26 | 6 | 15 |
| XP Syphon III | 4 | 40 | 6 | 20 |
| Kinetic Discharge I | 4 | 28 | 5 | 20 |
| Kinetic Discharge II | 5 | 44 | 3 | 30 |
| Kinetic Discharge III | 5 | 62 | 2 | 30 |
| Sculk Bloom I | 4 | 30 | 5 | 20 |
| Sculk Bloom II | 5 | 50 | 3 | 30 |
