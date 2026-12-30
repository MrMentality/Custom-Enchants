package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;

public class DrillEnchantment extends CompatibleEnchantment {

    public DrillEnchantment() {
        super(EnchantmentProfile.Rarity.VERY_RARE, EnchantmentProfile.Category.DIGGER, 1, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

}
