package com.mentality.customenchants.trade;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LibrarianTradeContractTest {
    @Test
    void enchantedBookTradeRequiresAPlainBook() throws Exception {
        String trade = Files.readString(Path.of(
                "src/main/java/com/mentality/customenchants/trade/LibrarianEnchantTrade.java"));

        assertTrue(trade.contains("TradeItemCompat.createOffer(emeralds, true, enchantedBook"));
        for (String profile : new String[]{"v1201", "v1202"}) {
            String adapter = adapter(profile);
            assertTrue(adapter.contains("new ItemStack(Items.BOOK, 1)"));
            assertTrue(adapter.contains("new ItemStack(Items.EMERALD, emeralds)"));
            assertTrue(adapter.contains("original.getBaseCostA().getTag() == null"));
            assertTrue(adapter.contains("original.getCostB().getTag() == null"));
        }
        String components = adapter("v1205");
        assertTrue(components.contains("new ItemCost(Items.EMERALD, emeralds)"));
        assertTrue(components.contains("Optional.of(new ItemCost(Items.BOOK))"));
        assertTrue(components.contains("a.components().alwaysMatches()"));
        assertTrue(components.contains("b.get().components().alwaysMatches()"));
        assertTrue(components.contains("ItemStack.isSameItemSameComponents(emeralds, new ItemStack(Items.EMERALD))"));
        assertTrue(components.contains("ItemStack.isSameItemSameComponents(book, new ItemStack(Items.BOOK))"));
    }

    @Test
    void customBooksUseTheVanillaSelectionWithoutExtraFactoryOrTierGate() throws Exception {
        String initializer = Files.readString(Path.of(
                "src/main/java/com/mentality/customenchants/CustomEnchantsMod.java"));
        String mixin = Files.readString(Path.of(
                "src/main/java/com/mentality/customenchants/mixin/LibrarianBookTradeMixin.java"));
        String trade = Files.readString(Path.of(
                "src/main/java/com/mentality/customenchants/trade/LibrarianEnchantTrade.java"));

        assertFalse(initializer.contains("TradeOfferHelper"));
        assertFalse(initializer.contains("registerVillagerTrades"));
        assertTrue(mixin.contains("VillagerTrades$EnchantBookForEmeralds"));
        assertTrue(mixin.contains("@At(\"RETURN\")"));
        assertTrue(mixin.contains("VillagerProfession.LIBRARIAN"));
        assertTrue(mixin.contains("LibrarianEnchantTrade.repriceGeneratedBook(original)"));
        assertTrue(trade.contains("TradeItemCompat.singleStoredEnchantment(book)"));
        assertTrue(trade.contains("find(selected.enchantment(), selected.level())"));
        assertTrue(trade.contains("row.createOffer(book.copy())"));
        assertFalse(trade.contains("nextInt("));
        assertFalse(trade.contains("definition.villagerLevel()"));
        for (String profile : new String[]{"v1201", "v1202", "v1205"}) {
            String adapter = adapter(profile);
            assertFalse(adapter.contains("nextInt("));
            assertFalse(adapter.contains("villagerLevel()"));
        }
    }
    private static String adapter(String profile) throws Exception {
        return Files.readString(Path.of("src/compat/" + profile + "/main/java/com/mentality/customenchants/trade/TradeItemCompat.java"));
    }
}
