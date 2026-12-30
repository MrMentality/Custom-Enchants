package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

public class KineticDischargeEnchantment extends CompatibleEnchantment {

    public KineticDischargeEnchantment() {
        super(EnchantmentProfile.Rarity.RARE, EnchantmentProfile.Category.ARMOR_CHEST, 3, 10, 15, 25, new EquipmentSlot[]{EquipmentSlot.CHEST});
    }

    @Override
    public boolean canEnchant(ItemStack stack) {
        return stack.getItem() instanceof ElytraItem;
    }

}
