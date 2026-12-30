package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;

public class DoubleJumpEnchantment extends CompatibleEnchantment {

    public DoubleJumpEnchantment() {
        super(EnchantmentProfile.Rarity.VERY_RARE, EnchantmentProfile.Category.ARMOR_FEET, 1, new EquipmentSlot[]{EquipmentSlot.FEET});
    }

}
