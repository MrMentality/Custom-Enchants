package com.mentality.customenchants.trade;

import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.List;
import java.util.Optional;

/**
 * Canonical, single-source librarian enchanted-book offers.
 *
 * <p>The legacy villager-level field is economy metadata only, not a gate. Vanilla
 * selects a book and its level from the applicable tradeable tag and controls all trade slots.
 * This table only supplies the economy for a chosen, known custom enchantment.
 */
public record LibrarianEnchantTrade(ResourceKey<Enchantment> enchantment, int bookLevel, int villagerLevel,
                                    int emeralds, int maxUses, int villagerXp, float priceMultiplier) {

    /** Builds the offer, or {@code null} if the enchantment registry entry is missing (fail-closed). */
    public MerchantOffer createOffer(RegistryAccess access) {
        Optional<Holder.Reference<Enchantment>> holder = EnchantmentAccess.resolve(enchantment, access);
        if (holder.isEmpty()) {
            return null;
        }
        ItemStack book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder.get(), bookLevel));
        return createOffer(book);
    }

    private MerchantOffer createOffer(ItemStack book) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds),
                Optional.of(new ItemCost(Items.BOOK, 1)), book,
                maxUses, villagerXp, priceMultiplier);
    }

    /**
     * Reprice only a freshly generated enchanted book selected by the standard librarian
     * factory. Keep the exact book, including its registry holder and components.
     * Unknown enchantments/levels, non-book and non-single-enchantment results remain the
     * original offer. Never draw random numbers, reroll, remove a slot or mutate saved offers.
     */
    public static MerchantOffer repriceSelectedBook(MerchantOffer original) {
        if (original == null) return null;
        // Only the fresh result shape of the vanilla book factory. In particular do not
        // discard component predicates or state installed by another mod's factory injection.
        ItemCost costB = original.getItemCostB().orElse(null);
        ItemStack emeralds = original.getBaseCostA();
        if (!emeralds.is(Items.EMERALD) || emeralds.getCount() < 1 || emeralds.getCount() > 64
                || !ItemStack.matches(emeralds, new ItemStack(Items.EMERALD, emeralds.getCount()))
                || !original.getItemCostA().components().alwaysMatches()
                || costB == null || !costB.components().alwaysMatches()
                || !ItemStack.matches(original.getCostB(), new ItemStack(Items.BOOK))
                || original.getUses() != 0 || original.getDemand() != 0
                || original.getSpecialPriceDiff() != 0 || original.getMaxUses() != 12
                || original.getPriceMultiplier() != 0.2f || !original.shouldRewardExp()) return original;
        ItemStack book = original.getResult();
        if (!book.is(Items.ENCHANTED_BOOK) || book.getCount() != 1) return original;
        ItemEnchantments stored = book.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored == null || stored.size() != 1) return original;
        Holder<Enchantment> holder = stored.keySet().iterator().next();
        int level = stored.getLevel(holder);
        for (LibrarianEnchantTrade definition : all()) {
            if (holder.is(definition.enchantment()) && level == definition.bookLevel()) {
                return definition.createOffer(book);
            }
        }
        return original;
    }

    private static LibrarianEnchantTrade t(ResourceKey<Enchantment> e, int bookLevel, int villagerLevel,
                                           int emeralds, int maxUses, int villagerXp) {
        return new LibrarianEnchantTrade(e, bookLevel, villagerLevel, emeralds, maxUses, villagerXp, 0.2f);
    }

    /** The complete librarian offer table (44 offers), preserving the existing 3.2.x economy. */
    public static List<LibrarianEnchantTrade> all() {
        return List.of(
                t(ModEnchantments.GLOW_STRIKE, 1, 1, 10, 12, 5),
                t(ModEnchantments.GLOW_STRIKE, 2, 3, 28, 6, 15),
                t(ModEnchantments.GLOW_STRIKE, 3, 5, 48, 3, 30),
                t(ModEnchantments.DOUBLE_JUMP, 1, 4, 38, 3, 25),
                t(ModEnchantments.DRILL, 1, 5, 50, 2, 30),
                t(ModEnchantments.POISON_BLADE, 1, 1, 12, 12, 5),
                t(ModEnchantments.POISON_BLADE, 2, 3, 30, 6, 15),
                t(ModEnchantments.POISON_BLADE, 3, 5, 50, 3, 30),
                t(ModEnchantments.LUMBERJACK, 1, 2, 14, 12, 5),
                t(ModEnchantments.LUMBERJACK, 2, 4, 32, 6, 15),
                t(ModEnchantments.LUMBERJACK, 3, 5, 52, 3, 30),
                t(ModEnchantments.SHADOW_BLADE, 1, 2, 16, 12, 5),
                t(ModEnchantments.SHADOW_BLADE, 2, 4, 34, 6, 15),
                t(ModEnchantments.SHADOW_BLADE, 3, 5, 54, 3, 30),
                t(ModEnchantments.MAGNET, 1, 3, 24, 6, 15),
                t(ModEnchantments.AUTO_SMELT, 1, 4, 32, 6, 15),
                t(ModEnchantments.VEGETATION, 1, 2, 14, 12, 5),
                t(ModEnchantments.VEGETATION, 2, 4, 30, 6, 15),
                t(ModEnchantments.VEGETATION, 3, 5, 48, 3, 30),
                t(ModEnchantments.REBOUND, 1, 2, 16, 12, 5),
                t(ModEnchantments.REBOUND, 2, 4, 32, 6, 15),
                t(ModEnchantments.REBOUND, 3, 5, 50, 3, 30),
                t(ModEnchantments.FEEDBACK, 1, 3, 22, 6, 15),
                t(ModEnchantments.GUARDIANS_GRACE, 1, 2, 16, 12, 5),
                t(ModEnchantments.GUARDIANS_GRACE, 2, 4, 32, 6, 15),
                t(ModEnchantments.GUARDIANS_GRACE, 3, 5, 50, 3, 30),
                t(ModEnchantments.SECOND_WIND, 1, 5, 52, 2, 30),
                t(ModEnchantments.VULNERABILITY, 1, 2, 18, 12, 5),
                t(ModEnchantments.VULNERABILITY, 2, 4, 36, 6, 15),
                t(ModEnchantments.VULNERABILITY, 3, 5, 52, 3, 30),
                t(ModEnchantments.TETHER_MASTER, 1, 1, 10, 12, 5),
                t(ModEnchantments.TETHER_MASTER, 2, 3, 22, 6, 15),
                t(ModEnchantments.TETHER_MASTER, 3, 4, 36, 6, 15),
                t(ModEnchantments.SKY_RAGE, 1, 3, 22, 8, 15),
                t(ModEnchantments.SKY_RAGE, 2, 4, 38, 5, 20),
                t(ModEnchantments.SKY_RAGE, 3, 5, 55, 3, 30),
                t(ModEnchantments.XP_SYPHON, 1, 2, 14, 12, 5),
                t(ModEnchantments.XP_SYPHON, 2, 3, 26, 6, 15),
                t(ModEnchantments.XP_SYPHON, 3, 4, 40, 6, 20),
                t(ModEnchantments.KINETIC_DISCHARGE, 1, 4, 28, 5, 20),
                t(ModEnchantments.KINETIC_DISCHARGE, 2, 5, 44, 3, 30),
                t(ModEnchantments.KINETIC_DISCHARGE, 3, 5, 62, 2, 30),
                t(ModEnchantments.SCULK_BLOOM, 1, 4, 30, 5, 20),
                t(ModEnchantments.SCULK_BLOOM, 2, 5, 50, 3, 30));
    }

    public static List<LibrarianEnchantTrade> shieldOffers() {
        return all().stream()
                .filter(o -> o.enchantment().equals(ModEnchantments.REBOUND)
                        || o.enchantment().equals(ModEnchantments.FEEDBACK)
                        || o.enchantment().equals(ModEnchantments.GUARDIANS_GRACE))
                .toList();
    }
}
