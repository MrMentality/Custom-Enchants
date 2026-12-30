package com.mentality.customenchants.trade;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import java.util.Optional;

/** 1.20.5/6 data components and native merchant cost predicates, not lossy NBT. */
final class TradeItemCompat {
    private TradeItemCompat() {}
    record Selection(Enchantment enchantment, int level) {}

    static ItemStack createBook(Enchantment enchantment, int level) {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        EnchantmentHelper.updateEnchantments(book, values -> values.set(enchantment, level));
        return book;
    }

    static MerchantOffer createOffer(int emeralds, boolean plainBook, ItemStack result, int uses, int xp, float multiplier) {
        ItemCost cost = new ItemCost(Items.EMERALD, emeralds);
        if (plainBook) return new MerchantOffer(cost, Optional.of(new ItemCost(Items.BOOK)), result, uses, xp, multiplier);
        return new MerchantOffer(cost, result, uses, xp, multiplier);
    }

    static boolean standardCosts(MerchantOffer original) {
        ItemCost a = original.getItemCostA();
        var b = original.getItemCostB();
        ItemStack emeralds = original.getBaseCostA();
        ItemStack book = original.getCostB();
        // Both actual matching predicates and the complete materialized default
        // component maps must match ordinary native costs. A custom name, lore,
        // ANY other component or custom cost predicate must not be discarded.
        return a.item().value() == Items.EMERALD && a.count() > 0 && a.count() <= 64
                && a.components().alwaysMatches() && emeralds.getCount() == a.count()
                && ItemStack.isSameItemSameComponents(emeralds, new ItemStack(Items.EMERALD))
                && b.isPresent() && b.get().item().value() == Items.BOOK && b.get().count() == 1
                && b.get().components().alwaysMatches() && book.getCount() == 1
                && ItemStack.isSameItemSameComponents(book, new ItemStack(Items.BOOK));
    }

    static Selection singleStoredEnchantment(ItemStack book) {
        var stored = book.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (stored.size() != 1) return null;
        var selected = stored.entrySet().iterator().next();
        return new Selection(selected.getKey().value(), selected.getIntValue());
    }
}
