package com.mentality.customenchants.enchantment;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;

/** The original 1.20.1–1.20.4 vanilla constructor/predicates remain authoritative. */
public abstract class CompatibleEnchantment extends Enchantment {
    private final int legacyMaxLevel, minFirst, perLevel, spread;

    protected CompatibleEnchantment(EnchantmentProfile.Rarity rarity, EnchantmentProfile.Category category,
                                    int maxLevel, EquipmentSlot[] slots) {
        this(rarity, category, maxLevel, 11, 10, 5, slots);
    }

    protected CompatibleEnchantment(EnchantmentProfile.Rarity rarity, EnchantmentProfile.Category category,
                                    int maxLevel, int minFirst, int perLevel, int spread, EquipmentSlot[] slots) {
        super(Rarity.valueOf(rarity.name()), EnchantmentCategory.valueOf(category.name()), slots);
        this.legacyMaxLevel = maxLevel;
        this.minFirst = minFirst;
        this.perLevel = perLevel;
        this.spread = spread;
    }

    @Override public int getMaxLevel() { return legacyMaxLevel; }
    @Override public int getMinCost(int level) { return minFirst + (level - 1) * perLevel; }
    @Override public int getMaxCost(int level) { return getMinCost(level) + spread; }
}
