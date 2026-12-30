package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

public class LumberjackEnchantment extends CompatibleEnchantment {

    public LumberjackEnchantment() {
        super(EnchantmentProfile.Rarity.RARE, EnchantmentProfile.Category.DIGGER, 3, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

    @Override
    public boolean canEnchant(ItemStack stack) {
        return stack.getItem() instanceof AxeItem;
    }
}
