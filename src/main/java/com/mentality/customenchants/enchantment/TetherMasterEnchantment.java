package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

public class TetherMasterEnchantment extends CompatibleEnchantment {

    public TetherMasterEnchantment() {
        super(EnchantmentProfile.Rarity.UNCOMMON, EnchantmentProfile.Category.FISHING_ROD, 3, 1, 8, 20, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

    @Override
    public boolean canEnchant(ItemStack stack) {
        return stack.getItem() instanceof FishingRodItem;
    }

    /**
     * Returns the pull strength multiplier for the given enchantment level.
     * Level I: 1.15, Level II: 1.25, Level III: 1.40
     */
    public static float getPullMultiplier(int level) {
        return switch (level) {
            case 1 -> 1.15f;
            case 2 -> 1.25f;
            case 3 -> 1.40f;
            default -> 1.0f;
        };
    }
}
