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

        assertTrue(trade.contains("Optional.of(new ItemCost(Items.BOOK, 1))"));
        assertFalse(trade.contains("Optional.empty(), book"));
    }

    @Test
    void customBooksAreNotGatedByLegacyVillagerTier() throws Exception {
        String initializer = Files.readString(Path.of(
                "src/main/java/com/mentality/customenchants/CustomEnchantsMod.java"));

        String hook = Files.readString(Path.of(
                "src/compat/v12111/main/java/com/mentality/customenchants/mixin/LibrarianBookTradeMixin.java"));
        String trade = Files.readString(Path.of(
                "src/main/java/com/mentality/customenchants/trade/LibrarianEnchantTrade.java"));

        assertFalse(initializer.contains("TradeOfferHelper"));
        assertFalse(initializer.contains("registerVillagerTrades"));
        assertTrue(hook.contains("VillagerTrades$EnchantBookForEmeralds"));
        assertTrue(hook.contains("net.minecraft.world.entity.npc.villager.VillagerTrades$EnchantBookForEmeralds"));
        assertTrue(hook.contains("getOffer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/item/trading/MerchantOffer;"));
        assertTrue(hook.contains("at = @At(\"RETURN\")"));
        assertTrue(hook.contains("VillagerProfession.LIBRARIAN"));
        assertTrue(hook.contains("!villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)"));
        assertTrue(hook.contains("if (repriced != original) cir.setReturnValue(repriced)"));
        assertTrue(trade.contains("level == definition.bookLevel()"));
        assertFalse(trade.contains("offer.villagerLevel()"));
        assertFalse(trade.contains("definition.villagerLevel()"));
        assertFalse(hook.contains("random.next"));
        assertFalse(trade.contains("random.next"));
        // Availability toggles govern gameplay as before, not registry/trade availability.
        assertFalse(trade.contains("ModConfig"));
    }
}
