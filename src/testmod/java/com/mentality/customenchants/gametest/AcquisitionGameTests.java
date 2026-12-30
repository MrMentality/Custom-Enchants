package com.mentality.customenchants.gametest;

import com.mentality.customenchants.CustomEnchantsMod;
import com.mentality.customenchants.enchantment.ModEnchantments;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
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
                Items.BOW, Items.CROSSBOW, Items.FISHING_ROD, Items.SHEARS)) {
            ItemStack stack = new ItemStack(item);
            for (int power = 1; power <= 80; power++) {
                for (boolean treasure : List.of(false, true)) {
                    // Independent oracle uses the vanilla category/treasure/discoverability and
                    // exact min/max power windows, with one additional custom-only restriction.
                    List<String> expected = new ArrayList<>();
                    for (Enchantment enchantment : BuiltInRegistries.ENCHANTMENT) {
                        if (enchantment.isTreasureOnly() && !treasure || !enchantment.isDiscoverable()) continue;
                        if (!stack.is(Items.BOOK) && !enchantment.category.canEnchant(item)) continue;
                        boolean custom = BuiltInRegistries.ENCHANTMENT.getKey(enchantment).getNamespace()
                                .equals(CustomEnchantsMod.MOD_ID);
                        if (custom && !stack.is(Items.BOOK) && !enchantment.canEnchant(stack)) continue;
                        for (int level = enchantment.getMaxLevel(); level >= enchantment.getMinLevel(); level--) {
                            if (power >= enchantment.getMinCost(level) && power <= enchantment.getMaxCost(level)) {
                                expected.add(key(enchantment, level));
                                break;
                            }
                        }
                    }
                    List<String> actual = EnchantmentHelper.getAvailableEnchantmentResults(power, stack, treasure)
                            .stream().map(candidate -> key(candidate.enchantment, candidate.level)).toList();
                    helper.assertTrue(actual.equals(expected),
                            "Item=" + item + " power=" + power + " treasure=" + treasure + " expected=" + expected + " actual=" + actual);
                }
            }
        }
        // Pin concrete regression pairs and positive controls. No need to wait for random table rolls.
        helper.assertTrue(!at(11, Items.IRON_AXE, ModEnchantments.AUTO_SMELT), "Auto Smelt must not be generated on an axe");
        helper.assertTrue(at(11, Items.IRON_PICKAXE, ModEnchantments.AUTO_SMELT), "Auto Smelt must still be generated on a pickaxe");
        helper.assertTrue(!at(11, Items.IRON_PICKAXE, ModEnchantments.LUMBERJACK), "Lumberjack must not be generated on a pickaxe");
        helper.assertTrue(at(11, Items.IRON_AXE, ModEnchantments.LUMBERJACK), "Lumberjack must still be generated on an axe");
        helper.assertTrue(!at(11, Items.IRON_SHOVEL, ModEnchantments.VEGETATION), "Vegetation must not be generated on a shovel");
        helper.assertTrue(at(11, Items.IRON_HOE, ModEnchantments.VEGETATION), "Vegetation must still be generated on a hoe");
        for (Enchantment shieldEnchant : List.of(ModEnchantments.FEEDBACK, ModEnchantments.REBOUND, ModEnchantments.GUARDIANS_GRACE)) {
            helper.assertTrue(!at(11, Items.IRON_SWORD, shieldEnchant), "Shield enchantment must not be generated on a sword");
            helper.assertTrue(at(11, Items.BOOK, shieldEnchant), "Shield enchantment must remain in the book pool");
            helper.assertTrue(shieldEnchant.canEnchant(new ItemStack(Items.SHIELD)), "Shield anvil applicability must remain");
        }
        helper.assertTrue(!at(40, Items.IRON_CHESTPLATE, ModEnchantments.KINETIC_DISCHARGE),
                "Kinetic Discharge must not be generated on body armor");
        helper.assertTrue(ModEnchantments.KINETIC_DISCHARGE.canEnchant(new ItemStack(Items.ELYTRA)),
                "Kinetic Discharge elytra anvil applicability must remain");
        helper.assertTrue(!at(11, Items.TRIDENT, ModEnchantments.GLOW_STRIKE)
                        && ModEnchantments.GLOW_STRIKE.canEnchant(new ItemStack(Items.TRIDENT)),
                "Glow Strike's trident anvil-only extension must remain");
        helper.assertTrue(!at(11, Items.IRON_AXE, ModEnchantments.POISON_BLADE)
                        && ModEnchantments.POISON_BLADE.canEnchant(new ItemStack(Items.IRON_AXE)),
                "Poison Blade's axe anvil-only extension must remain");
        helper.succeed();
    }

    private static boolean at(int power, Item item, Enchantment enchantment) {
        return EnchantmentHelper.getAvailableEnchantmentResults(power, new ItemStack(item), false)
                .stream().anyMatch(candidate -> candidate.enchantment == enchantment);
    }

    private static String key(Enchantment enchantment, int level) {
        return BuiltInRegistries.ENCHANTMENT.getKey(enchantment) + "@" + level;
    }
}
