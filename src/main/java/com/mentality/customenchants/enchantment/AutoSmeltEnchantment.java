package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.enchantment.Enchantment;

public class AutoSmeltEnchantment extends CompatibleEnchantment {

    public AutoSmeltEnchantment() {
        super(EnchantmentProfile.Rarity.RARE, EnchantmentProfile.Category.DIGGER, 1, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

    @Override
    public boolean canEnchant(ItemStack stack) {
        return stack.getItem() instanceof PickaxeItem;
    }

    @Override
    protected boolean checkCompatibility(Enchantment other) {
        return other != VanillaEnchantments.FORTUNE && super.checkCompatibility(other);
    }
}
