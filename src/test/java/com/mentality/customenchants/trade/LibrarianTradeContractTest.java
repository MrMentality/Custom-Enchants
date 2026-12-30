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

        assertTrue(trade.contains("new ItemStack(Items.BOOK, 1)"));
        assertTrue(trade.contains("new ItemStack(Items.EMERALD, emeralds)"));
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
        assertTrue(trade.contains("find(selected.getKey(), selected.getValue())"));
        assertTrue(trade.contains("row.createOffer(book.copy())"));
        assertFalse(trade.contains("nextInt("));
        assertFalse(trade.contains("definition.villagerLevel()"));
    }
}
