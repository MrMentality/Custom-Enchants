# Enchantments

This is the current Minecraft 1.21.11 reference. Roman numerals are the supported levels;
all enchantments are registered under the `custom-enchants` namespace.

| Enchantment | Supported item(s) | Max | Current behavior |
|---|---|---:|---|
| Glow Strike | sword, trident | III | Successful player hits apply Glowing; thrown tridents use the enchantment snapshot at launch. Duration is configurable. Conflicts with Knockback; on tridents also Shadow Blade. |
| Double Jump | boots | I | Enables one additional jump per airtime, with particles and durability handling. Server validation uses actual player eligibility, sprint and yaw; client prediction applies the impulse once and the response only acknowledges it. |
| Drill | pickaxe, shovel, axe, hoe | I | Breaks a safe 3×3 plane; sneaking keeps single-block mining. |
| Poison Blade | sword, axe, spear (registry support) | III | Player hits apply Poison; duration is configurable. Conflicts with Fire Aspect. A native spear stab is covered by the dedicated GameTest; an unenchanted spear does not apply the effect. |
| Lumberjack | axe | III | Safely fells a detected natural tree within the configured cap of additional logs (the manually mined log is separate). The native initiating break completes before secondary felling, and a broken or replaced axe stops the chain. Unsupported natural canopy leaves connected to the actually removed logs decay immediately with normal no-tool loot; placed leaves, surviving support and unrelated trees are preserved. |
| Shadow Blade | trident | III | Chance-based teleport behind the hit target and Slowness; chance/duration are configurable. |
| Magnet | pickaxe, shovel, axe, hoe | I | Collects actual linked block drops within the configured radius via vanilla inventory pickup. Unlinked or delayed third-party entities outside the block-drop scope keep normal pickup behavior. Exact linked secondary Lumberjack log drops are also collected beyond that radius; ordinary mining, Drill and leaf decay do not gain this exception. Overflow retains its normal pickup delay. |
| Auto Smelt | pickaxe | I | Uses the block loot pipeline and smelts eligible drops without bypassing normal block-break callbacks. Conflicts with Fortune. |
| Vegetation | hoe | III | After harvesting a mature crop or nether wart, a configurable chance replants it at age zero on the next server tick if the position is still air and the chunk is loaded. |
| Rebound | shield | III | Knocks back the direct melee attacker on an eligible confirmed shield block. Incompatible with Feedback and Guardian's Grace. |
| Feedback | shield | I | While actively blocking, rejects new harmful effects without removing existing effects; cancels allowlisted magic damage (including Harming) even when vanilla would not block it, and can heal/repair on eligible damage. Incompatible with Rebound and Guardian's Grace. |
| Second Wind | helmet, chestplate, leggings, boots | I | At 2 HP (one heart) or less, grants Speed II, Resistance I and knockback resistance with a cooldown. Its knockback resistance lasts for the Speed II duration, which is 40%/60%/60%/80% of the configured base duration for one/two/three/four pieces, with Resistance I for one second (one or two pieces) or two seconds (three or four). |
| Guardian's Grace | shield | III | On a confirmed shield block, the configured chance restores one food point; level III then has a separate 10% chance to heal 2 HP. Incompatible with Rebound and Feedback. |
| Vulnerability | bow, crossbow | III | Reduces effective armor and armor toughness by a configurable percentage during eligible projectile hits. |
| Tether Master | fishing rod | III | Increases pull strength only after a successful vanilla entity pull. Rejected retrievals receive no bonus. |
| Sky Rage | bow, crossbow | III | During a thunderstorm, arrows may summon lightning at a sky-exposed target or an exposed top block face in rain. A roof blocks this effect; cooldown is configurable. |
| XP Syphon | sword | III | Successful hits on a living target can create 1/2/3 XP with a 5%/10%/15% chance at levels I/II/III, even before death. |
| Kinetic Discharge | elytra | III | A fast elytra landing creates a scoped knockback wave; level III also deals configured damage, can refund one new point of gliding wear with 90% chance on eligible ten-tick checks, and has a 90% chance to skip the shockwave durability cost. |
| Sculk Bloom | sword | II | A kill can trigger catalyst-like sculk spreading around the death position. |

Lumberjack's immediate leaf decay is an explicit event-triggered action, even when the random-tick speed is zero. It does not change global random ticking or enable block drops against the current gamerule. Decay uses normal no-tool loot; leaf drops remain in the world (not Magnet-captured). A partial tree retains leaves supported by surviving logs. The original break pays its ordinary wear before any additional logs are broken.
If loaded-chunk/support proof or its bounded scan is incomplete, leaves stay on the normal vanilla decay path.

## Books, anvil, and limits

The enchantments use vanilla-compatible enchantment books and anvil flows. Some
effects intentionally extend an enchantment's item applicability for books or
anvils (for example Vulnerability supports crossbows). Creative inventory and
commands remain valid ways to obtain test items. Enchantment-table availability,
item applicability, and incompatibilities are enforced by the registered
enchantment definitions; this document does not promise unsupported combinations.

Focused regression tests cover native mining, loot, librarian books, combat, and server-side jump acceptance. Full multiplayer lifecycle coverage, protection-mod interaction, and exhaustive loot/trade/anvil combinations are still not guaranteed.

## Librarian trades

Every built-in custom offer costs emeralds and one ordinary book. Custom enchantments participate in vanilla’s existing enchanted-book roll. The mod does not add a separate book factory: normally each of tiers I–IV can generate at most one new book, and tier V has no book slot in 1.21.11. Vanilla selects the enchantment and level from its applicable tag; an exact custom match uses the same canonical price, stock, XP and multiplier as the table below. Non-custom rolls remain unchanged. The legacy tier is economy metadata, not an availability gate. Experimental trade rebalance and other datapacks can restrict the applicable vanilla pool. Gameplay enable toggles do not change book availability, as before. Existing saved trades are not regenerated. Listed emeralds are base prices before vanilla demand, discounts and restocking.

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
