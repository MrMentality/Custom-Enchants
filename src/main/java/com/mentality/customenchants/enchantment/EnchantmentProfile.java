package com.mentality.customenchants.enchantment;

/** Legacy enchantment weights/categories shared across exact Minecraft API profiles. */
public final class EnchantmentProfile {
    private EnchantmentProfile() {}

    public enum Rarity {
        UNCOMMON(5, 2), RARE(2, 4), VERY_RARE(1, 8);
        public final int weight;
        public final int anvilCost;
        Rarity(int weight, int anvilCost) { this.weight = weight; this.anvilCost = anvilCost; }
    }

    public enum Category {
        ARMOR, ARMOR_FEET, ARMOR_CHEST, WEAPON, DIGGER, FISHING_ROD, TRIDENT, BREAKABLE, BOW
    }
}
