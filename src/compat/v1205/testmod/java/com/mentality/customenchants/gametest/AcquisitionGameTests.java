package com.mentality.customenchants.gametest;

import com.mentality.customenchants.CustomEnchantsMod;
import com.mentality.customenchants.enchantment.ModEnchantments;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import java.util.ArrayList;
import java.util.List;

public final class AcquisitionGameTests implements FabricGameTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void generatedCandidatesRespectSupportedItems(GameTestHelper helper) {
        // These are actual Minecraft level-based selection calls, not emulated enchantment rolls.
        for (Item item : List.of(Items.BOOK, Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_HOE,
                Items.IRON_SHOVEL, Items.IRON_SWORD, Items.IRON_HELMET, Items.IRON_CHESTPLATE,
                Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.ELYTRA, Items.SHIELD, Items.TRIDENT,
                Items.BOW, Items.CROSSBOW, Items.FISHING_ROD, Items.SHEARS,
                Items.LEATHER_HORSE_ARMOR, Items.IRON_HORSE_ARMOR, Items.GOLDEN_HORSE_ARMOR,
                Items.DIAMOND_HORSE_ARMOR, Items.WOLF_ARMOR)) {
            ItemStack stack = new ItemStack(item);
            for (int power = 1; power <= 80; power++) {
                for (boolean treasure : List.of(false, true)) {
                    // Independent oracle uses native primary eligibility for vanilla, legacy category
                    // eligibility for custom, plus feature/treasure/discoverability and
                    // exact min/max power windows, with one additional custom-only restriction.
                    List<String> expected = new ArrayList<>();
                    for (Enchantment enchantment : BuiltInRegistries.ENCHANTMENT) {
                        if (enchantment.isTreasureOnly() && !treasure || !enchantment.isDiscoverable()
                                || !enchantment.isEnabled(helper.getLevel().enabledFeatures())) continue;
                        boolean custom = BuiltInRegistries.ENCHANTMENT.getKey(enchantment).getNamespace()
                                .equals(CustomEnchantsMod.MOD_ID);
                        if (!stack.is(Items.BOOK) && !(custom ? legacyCategoryCanEnchant(enchantment, item)
                                : enchantment.isPrimaryItem(stack))) continue;
                        if (!stack.is(Items.BOOK) && !enchantment.canEnchant(stack)) continue;
                        for (int level = enchantment.getMaxLevel(); level >= enchantment.getMinLevel(); level--) {
                            if (power >= enchantment.getMinCost(level) && power <= enchantment.getMaxCost(level)) {
                                expected.add(key(enchantment, level));
                                break;
                            }
                        }
                    }
                    List<String> actual = EnchantmentHelper.getAvailableEnchantmentResults(helper.getLevel().enabledFeatures(), power, stack, treasure)
                            .stream().map(candidate -> key(candidate.enchantment, candidate.level)).toList();
                    helper.assertTrue(actual.equals(expected),
                            "Item=" + item + " power=" + power + " treasure=" + treasure + " expected=" + expected + " actual=" + actual);
                }
            }
        }
        // Pin concrete regression pairs and positive controls. No need to wait for random table rolls.
        helper.assertTrue(!at(helper.getLevel().enabledFeatures(), 11, Items.IRON_AXE, ModEnchantments.AUTO_SMELT), "Auto Smelt must not be generated on an axe");
        helper.assertTrue(at(helper.getLevel().enabledFeatures(), 11, Items.IRON_PICKAXE, ModEnchantments.AUTO_SMELT), "Auto Smelt must still be generated on a pickaxe");
        helper.assertTrue(!at(helper.getLevel().enabledFeatures(), 11, Items.IRON_PICKAXE, ModEnchantments.LUMBERJACK), "Lumberjack must not be generated on a pickaxe");
        helper.assertTrue(at(helper.getLevel().enabledFeatures(), 11, Items.IRON_AXE, ModEnchantments.LUMBERJACK), "Lumberjack must still be generated on an axe");
        helper.assertTrue(!at(helper.getLevel().enabledFeatures(), 11, Items.IRON_SHOVEL, ModEnchantments.VEGETATION), "Vegetation must not be generated on a shovel");
        helper.assertTrue(at(helper.getLevel().enabledFeatures(), 11, Items.IRON_HOE, ModEnchantments.VEGETATION), "Vegetation must still be generated on a hoe");
        for (Enchantment shieldEnchant : List.of(ModEnchantments.FEEDBACK, ModEnchantments.REBOUND, ModEnchantments.GUARDIANS_GRACE)) {
            helper.assertTrue(!at(helper.getLevel().enabledFeatures(), 11, Items.IRON_SWORD, shieldEnchant), "Shield enchantment must not be generated on a sword");
            helper.assertTrue(at(helper.getLevel().enabledFeatures(), 11, Items.BOOK, shieldEnchant), "Shield enchantment must remain in the book pool");
            helper.assertTrue(shieldEnchant.canEnchant(new ItemStack(Items.SHIELD)), "Shield anvil applicability must remain");
        }
        helper.assertTrue(!at(helper.getLevel().enabledFeatures(), 40, Items.IRON_CHESTPLATE, ModEnchantments.KINETIC_DISCHARGE),
                "Kinetic Discharge must not be generated on body armor");
        helper.assertTrue(ModEnchantments.KINETIC_DISCHARGE.canEnchant(new ItemStack(Items.ELYTRA)),
                "Kinetic Discharge elytra anvil applicability must remain");
        helper.assertTrue(!at(helper.getLevel().enabledFeatures(), 11, Items.TRIDENT, ModEnchantments.GLOW_STRIKE)
                        && ModEnchantments.GLOW_STRIKE.canEnchant(new ItemStack(Items.TRIDENT)),
                "Glow Strike's trident anvil-only extension must remain");
        helper.assertTrue(!at(helper.getLevel().enabledFeatures(), 11, Items.IRON_AXE, ModEnchantments.POISON_BLADE)
                        && ModEnchantments.POISON_BLADE.canEnchant(new ItemStack(Items.IRON_AXE)),
                "Poison Blade's axe anvil-only extension must remain");
        // 1.20.5/6 animal armor now extends ArmorItem, unlike the old
        // standalone horse armor. Preserve the legacy humanoid-only behavior.
        for (Item animalArmor : List.of(Items.LEATHER_HORSE_ARMOR, Items.IRON_HORSE_ARMOR,
                Items.GOLDEN_HORSE_ARMOR, Items.DIAMOND_HORSE_ARMOR, Items.WOLF_ARMOR)) {
            ItemStack stack = new ItemStack(animalArmor);
            for (Enchantment armorEnchant : List.of(ModEnchantments.SECOND_WIND,
                    ModEnchantments.DOUBLE_JUMP, ModEnchantments.KINETIC_DISCHARGE)) {
                helper.assertTrue(!armorEnchant.canEnchant(stack) && !armorEnchant.isPrimaryItem(stack),
                        "Legacy armor enchantment must not become animal-armor applicable: "
                                + BuiltInRegistries.ENCHANTMENT.getKey(armorEnchant) + " / " + animalArmor);
                helper.assertTrue(!at(helper.getLevel().enabledFeatures(), armorEnchant.getMinCost(1),
                                animalArmor, armorEnchant),
                        "Legacy armor enchantment must not be generated for animal armor: "
                                + BuiltInRegistries.ENCHANTMENT.getKey(armorEnchant) + " / " + animalArmor);
            }
        }
        for (Item humanArmor : List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE,
                Items.IRON_LEGGINGS, Items.IRON_BOOTS)) {
            ItemStack stack = new ItemStack(humanArmor);
            helper.assertTrue(ModEnchantments.SECOND_WIND.canEnchant(stack)
                            && ModEnchantments.SECOND_WIND.isPrimaryItem(stack)
                            && at(helper.getLevel().enabledFeatures(), ModEnchantments.SECOND_WIND.getMinCost(1),
                                humanArmor, ModEnchantments.SECOND_WIND),
                    "Second Wind must remain applicable and discoverable for all four player armor slots");
        }
        helper.assertTrue(ModEnchantments.DOUBLE_JUMP.canEnchant(new ItemStack(Items.IRON_BOOTS))
                        && at(helper.getLevel().enabledFeatures(), ModEnchantments.DOUBLE_JUMP.getMinCost(1),
                            Items.IRON_BOOTS, ModEnchantments.DOUBLE_JUMP),
                "Double Jump must remain applicable and discoverable for player boots");
        helper.succeed();
    }

    private static boolean at(FeatureFlagSet features, int power, Item item, Enchantment enchantment) {
        return EnchantmentHelper.getAvailableEnchantmentResults(features, power, new ItemStack(item), false)
                .stream().anyMatch(candidate -> candidate.enchantment == enchantment);
    }

    // Independent legacy category oracle: pin the pre-component category of every custom
    // enchantment rather than calling our new primary-item mixin/implementation.
    private static boolean legacyCategoryCanEnchant(Enchantment enchantment, Item item) {
        switch (BuiltInRegistries.ENCHANTMENT.getKey(enchantment).getPath()) {
            case "glow_strike", "poison_blade", "xp_syphon", "sculk_bloom": return item instanceof SwordItem;
            case "drill", "lumberjack", "magnet", "auto_smelt", "vegetation": return item instanceof DiggerItem;
            case "double_jump": return item instanceof ArmorItem armor && armor.getEquipmentSlot() == EquipmentSlot.FEET;
            case "kinetic_discharge": return item instanceof ArmorItem armor && armor.getEquipmentSlot() == EquipmentSlot.CHEST;
            case "second_wind":
                return item instanceof ArmorItem armor && switch (armor.getEquipmentSlot()) {
                    case HEAD, CHEST, LEGS, FEET -> true;
                    default -> false;
                };
            case "shadow_blade": return item instanceof TridentItem;
            case "rebound", "feedback", "guardians_grace": return item.getDefaultInstance().isDamageableItem();
            case "tether_master": return item instanceof FishingRodItem;
            case "sky_rage", "vulnerability": return item instanceof BowItem;
            default: throw new AssertionError("Missing legacy category for " + enchantment);
        }
    }

    private static String key(Enchantment enchantment, int level) {
        return BuiltInRegistries.ENCHANTMENT.getKey(enchantment) + "@" + level;
    }
}
