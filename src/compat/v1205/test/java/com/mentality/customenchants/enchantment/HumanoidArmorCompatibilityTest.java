package com.mentality.customenchants.enchantment;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Actual .5/.6 native armor classes: animal armor inheritance must not broaden Second Wind. */
class HumanoidArmorCompatibilityTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void legacyArmorCategoryExcludesNewBodyEquipment() {
        for (var item : List.of(Items.LEATHER_HELMET, Items.IRON_CHESTPLATE,
                Items.GOLDEN_LEGGINGS, Items.DIAMOND_BOOTS)) {
            assertTrue(CompatibleEnchantment.isLegacyHumanoidArmor(item), "Legacy player armor: " + item);
        }
        for (var item : List.of(Items.LEATHER_HORSE_ARMOR, Items.IRON_HORSE_ARMOR,
                Items.GOLDEN_HORSE_ARMOR, Items.DIAMOND_HORSE_ARMOR, Items.WOLF_ARMOR, Items.ELYTRA)) {
            assertFalse(CompatibleEnchantment.isLegacyHumanoidArmor(item), "Non-player armor: " + item);
        }
    }
}
