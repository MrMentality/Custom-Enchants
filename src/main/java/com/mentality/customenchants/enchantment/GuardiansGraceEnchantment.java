package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.enchantment.Enchantment;

public class GuardiansGraceEnchantment extends CompatibleEnchantment {

    public GuardiansGraceEnchantment() {
        super(EnchantmentProfile.Rarity.RARE, EnchantmentProfile.Category.BREAKABLE, 3,
                new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND});
    }

    @Override
    public boolean canEnchant(ItemStack stack) {
        return stack.getItem() instanceof ShieldItem;
    }

    @Override
    protected boolean checkCompatibility(Enchantment other) {
        return !(other instanceof ReboundEnchantment) &&
               !(other instanceof FeedbackEnchantment) &&
               super.checkCompatibility(other);
    }
}
