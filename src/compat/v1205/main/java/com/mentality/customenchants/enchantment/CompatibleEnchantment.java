package com.mentality.customenchants.enchantment;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * 1.20.5/6 removed EnchantmentCategory/Rarity. The definition reproduces their
 * weights, anvil costs, level costs and slots. Primary/table availability uses
 * the prior item-class predicate, not a broader new tag (including modded items).
 * Existing subclasses' canEnchant overrides still select anvil extensions and
 * the scoped primary-item mixin supplies this legacy category predicate only for our enchantments.
 */
public abstract class CompatibleEnchantment extends Enchantment {
    private final EnchantmentProfile.Category legacyCategory;

    protected CompatibleEnchantment(EnchantmentProfile.Rarity rarity, EnchantmentProfile.Category category,
                                    int maxLevel, EquipmentSlot[] slots) {
        this(rarity, category, maxLevel, 11, 10, 5, slots);
    }

    protected CompatibleEnchantment(EnchantmentProfile.Rarity rarity, EnchantmentProfile.Category category,
                                    int maxLevel, int minFirst, int perLevel, int spread, EquipmentSlot[] slots) {
        super(definition(supportedTag(category), rarity.weight, maxLevel,
                dynamicCost(minFirst, perLevel), dynamicCost(minFirst + spread, perLevel), rarity.anvilCost, slots));
        this.legacyCategory = category;
    }

    public boolean legacyPrimaryItem(ItemStack stack) { return legacyAllows(stack); }
    @Override public boolean canEnchant(ItemStack stack) { return legacyAllows(stack); }

    private boolean legacyAllows(ItemStack stack) {
        Item item = stack.getItem();
        return switch (legacyCategory) {
            case ARMOR -> isLegacyHumanoidArmor(item);
            case ARMOR_FEET -> item instanceof ArmorItem armor && armor.getEquipmentSlot() == EquipmentSlot.FEET;
            case ARMOR_CHEST -> item instanceof ArmorItem armor && armor.getEquipmentSlot() == EquipmentSlot.CHEST;
            case WEAPON -> item instanceof SwordItem;
            case DIGGER -> item instanceof DiggerItem;
            case FISHING_ROD -> item instanceof FishingRodItem;
            case TRIDENT -> item instanceof TridentItem;
            case BREAKABLE -> item.components().getOrDefault(DataComponents.MAX_DAMAGE, 0) > 0;
            case BOW -> item instanceof BowItem;
        };
    }

    /** New animal armor inherits ArmorItem in 1.20.5, unlike legacy horse armor.
     * BODY is not one of the four legacy wearable player equipment slots. */
    static boolean isLegacyHumanoidArmor(Item item) {
        return item instanceof ArmorItem armor && armor.getEquipmentSlot() != EquipmentSlot.BODY;
    }

    private static TagKey<Item> supportedTag(EnchantmentProfile.Category category) {
        return switch (category) {
            case ARMOR -> ItemTags.ARMOR_ENCHANTABLE;
            case ARMOR_FEET -> ItemTags.FOOT_ARMOR_ENCHANTABLE;
            case ARMOR_CHEST -> ItemTags.CHEST_ARMOR_ENCHANTABLE;
            case WEAPON -> ItemTags.SWORD_ENCHANTABLE;
            case DIGGER -> ItemTags.MINING_ENCHANTABLE;
            case FISHING_ROD -> ItemTags.FISHING_ENCHANTABLE;
            case TRIDENT -> ItemTags.TRIDENT_ENCHANTABLE;
            case BREAKABLE -> ItemTags.DURABILITY_ENCHANTABLE;
            case BOW -> ItemTags.BOW_ENCHANTABLE;
        };
    }
}
