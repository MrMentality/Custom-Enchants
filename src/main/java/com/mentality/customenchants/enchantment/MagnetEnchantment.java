package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;

public class MagnetEnchantment extends CompatibleEnchantment {

    public MagnetEnchantment() {
        super(EnchantmentProfile.Rarity.RARE, EnchantmentProfile.Category.DIGGER, 1, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

}
