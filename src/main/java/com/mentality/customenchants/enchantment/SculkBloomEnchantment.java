package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;

public class SculkBloomEnchantment extends CompatibleEnchantment {

    public SculkBloomEnchantment() {
        super(EnchantmentProfile.Rarity.RARE, EnchantmentProfile.Category.WEAPON, 2, 20, 20, 30, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

}
