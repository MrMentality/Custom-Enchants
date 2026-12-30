package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;

public class SecondWindEnchantment extends CompatibleEnchantment {

    public SecondWindEnchantment() {
        super(EnchantmentProfile.Rarity.VERY_RARE, EnchantmentProfile.Category.ARMOR, 1,
                new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET});
    }

    // The compatibility base preserves the four legacy player armor slots;
    // native horse/wolf armor now inherits ArmorItem and must remain excluded.
}
