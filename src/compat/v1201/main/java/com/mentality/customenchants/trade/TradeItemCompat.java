package com.mentality.customenchants.trade;

import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.trading.MerchantOffer;

/** Unchanged pre-component vanilla book and merchant stack API. */
final class TradeItemCompat {
    private TradeItemCompat() {}
    record Selection(Enchantment enchantment, int level) {}

    static ItemStack createBook(Enchantment enchantment, int level) {
        return EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, level));
    }

    static MerchantOffer createOffer(int emeralds, boolean plainBook, ItemStack result, int uses, int xp, float multiplier) {
        if (plainBook) return new MerchantOffer(new ItemStack(Items.EMERALD, emeralds), new ItemStack(Items.BOOK, 1), result, uses, xp, multiplier);
        return new MerchantOffer(new ItemStack(Items.EMERALD, emeralds), result, uses, xp, multiplier);
    }

    static boolean standardCosts(MerchantOffer original) {
        return original.getBaseCostA().is(Items.EMERALD)
                && original.getBaseCostA().getCount() > 0 && original.getBaseCostA().getCount() <= 64
                && original.getBaseCostA().getTag() == null
                && original.getCostB().is(Items.BOOK) && original.getCostB().getCount() == 1
                && original.getCostB().getTag() == null;
    }

    static Selection singleStoredEnchantment(ItemStack book) {
        if (EnchantedBookItem.getEnchantments(book).size() != 1) return null;
        var enchantments = EnchantmentHelper.getEnchantments(book);
        if (enchantments.size() != 1) return null;
        var selected = enchantments.entrySet().iterator().next();
        return new Selection(selected.getKey(), selected.getValue());
    }
}
