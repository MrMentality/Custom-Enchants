package com.mentality.customenchants.trade;

import com.mentality.customenchants.enchantment.ModEnchantments;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LibrarianTradeContractTest {
    private static String source(String path) throws Exception {
        return Files.readString(Path.of("src/main/java/com/mentality/customenchants/" + path));
    }

    @Test
    void enchantedBookTradeRequiresAPlainBook() throws Exception {
        String trade = source("trade/LibrarianEnchantTrade.java");
        assertTrue(trade.contains("Optional.of(new ItemCost(Items.BOOK, 1))"));
        assertFalse(trade.contains("Optional.empty(), book"));
    }

    @Test
    void oneVanillaFactoryAndNoLegacyTierGate() throws Exception {
        String initializer = source("CustomEnchantsMod.java");
        String mixin = source("mixin/LibrarianEnchantBookOfferMixin.java");
        String trade = source("trade/LibrarianEnchantTrade.java");
        assertFalse(initializer.contains("registerVillagerOffers"));
        assertFalse(initializer.contains("TradeOfferHelper"));
        assertTrue(mixin.contains("VillagerTrades$EnchantBookForEmeralds"));
        assertTrue(mixin.contains("@At(\"RETURN\")"));
        assertTrue(mixin.contains("villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)"));
        assertTrue(mixin.contains("LibrarianEnchantTrade.repriceVanillaBook(original)"));
        assertFalse(trade.contains("offer.villagerLevel()"));
        assertFalse(trade.contains("RandomSource"));
        assertTrue(Files.readString(Path.of("src/main/resources/custom-enchants.mixins.json"))
                .contains("\"LibrarianEnchantBookOfferMixin\""));
    }

    @Test
    void everyExactCanonicalEntryResolvesAndUnknownLevelsAreNotSubstituted() {
        for (var definition : LibrarianEnchantTrade.all()) {
            assertSame(definition, LibrarianEnchantTrade.find(definition.enchantment(), definition.bookLevel())
                    .orElseThrow(), () -> "missing exact lookup " + definition);
        }
        assertEquals(44, LibrarianEnchantTrade.all().size());
        var doubleJump = LibrarianEnchantTrade.find(ModEnchantments.DOUBLE_JUMP, 1).orElseThrow();
        assertEquals(38, doubleJump.emeralds());
        assertEquals(3, doubleJump.maxUses());
        assertEquals(25, doubleJump.villagerXp());
        assertEquals(0.2f, doubleJump.priceMultiplier());
        assertTrue(LibrarianEnchantTrade.find(ModEnchantments.DOUBLE_JUMP, 2).isEmpty());
        assertTrue(LibrarianEnchantTrade.find(ModEnchantments.key("unknown_trade"), 1).isEmpty());
        assertTrue(LibrarianEnchantTrade.find(ModEnchantments.GLOW_STRIKE, 0).isEmpty());
    }
}
