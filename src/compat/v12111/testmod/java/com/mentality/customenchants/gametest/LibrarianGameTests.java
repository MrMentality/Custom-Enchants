package com.mentality.customenchants.gametest;

import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.trade.LibrarianEnchantTrade;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerTrades;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

import java.util.Objects;
import java.util.Optional;

public final class LibrarianGameTests {
    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void librarianUsesVanillaTradeSlots(GameTestHelper helper) {
        // Exact vanilla 1.21.1 ordinary-world factory array sizes. A fifth/additional
        // book factory must not sneak into any tier. Newly generated novice offers
        // select two factories without replacement, so at most one book is possible.
        var tiers = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN);
        int[] counts = {3, 3, 3, 4, 1};
        for (int tier = 1; tier <= counts.length; tier++) {
            NativeGameTestAssertions.assertTrue(helper, tiers.get(tier).length == counts[tier - 1],
                    "Unexpected ordinary librarian factory count at tier " + tier);
        }
        // Pinned ordinary and experimental native tables; modern GameTest worlds can
        // enable TRADE_REBALANCE and must not silently lose that separate contract.
        var experimental = VillagerTrades.EXPERIMENTAL_TRADES.get(VillagerProfession.LIBRARIAN);
        int[] experimentalCounts = {3, 3, 3, 3, 2};
        int[] ordinaryBooks = {1, 1, 1, 1, 0};
        int[] experimentalBooks = {1, 1, 1, 0, 1};
        var level = helper.getLevel();
        boolean useExperimental = level.enabledFeatures().contains(FeatureFlags.TRADE_REBALANCE);
        for (int tier = 1; tier <= counts.length; tier++) {
            NativeGameTestAssertions.assertTrue(helper, experimental.get(tier).length == experimentalCounts[tier - 1],
                    "Unexpected experimental librarian factory count at tier " + tier);
            Villager villager = villager(helper, VillagerProfession.LIBRARIAN, tier);
            villager.setVillagerData(villager.getVillagerData().withType(level.registryAccess(), VillagerType.PLAINS));
            villager.getRandom().setSeed(3797L * tier);
            var offers = villager.getOffers();
            long bookCount = offers.stream().filter(o -> o.getResult().is(Items.ENCHANTED_BOOK)).count();
            NativeGameTestAssertions.assertTrue(helper, offers.size() == Math.min(2,
                            (useExperimental ? experimentalCounts : counts)[tier - 1]),
                    "vanilla total offer count changed at tier " + tier);
            NativeGameTestAssertions.assertTrue(helper, bookCount <= (useExperimental ? experimentalBooks : ordinaryBooks)[tier - 1],
                    "extra enchanted-book slot at tier " + tier);
            if (tier == 5 && useExperimental) {
                NativeGameTestAssertions.assertTrue(helper, bookCount == 1,
                        "experimental master Plains librarian must offer its special book");
            }
            var existing = offers.getFirst();
            existing.increaseUses();
            NativeGameTestAssertions.assertTrue(helper, villager.getOffers() == offers && offers.getFirst() == existing
                            && existing.getUses() == 1,
                    "existing trade state must survive reading offers");
            villager.discard();
        }
        for (int seed = 0; seed < 32; seed++) {
            Villager villager = villager(helper, VillagerProfession.LIBRARIAN, 1);
            villager.getRandom().setSeed(seed);
            var offers = villager.getOffers();
            NativeGameTestAssertions.assertTrue(helper, offers.size() == 2, "Novice must select exactly two standard slots");
            NativeGameTestAssertions.assertTrue(helper, offers.stream().filter(o -> o.getResult().is(Items.ENCHANTED_BOOK)).count() <= 1,
                    "Novice has duplicate enchanted-book slots");
            villager.discard();
        }
        helper.succeed();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void librarianRepricesAllChosenCustomBooksWithoutReroll(GameTestHelper helper) {
        // Enumerate each selectable holder and each legal level in the real standard factory
        // at every tier which offers it. Script every random draw, including vanilla's price
        // draw, so this is deterministic and any extra/changed draw fails rather than rerolls.
        var registry = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var tag = registry.getOrThrow(EnchantmentTags.TRADEABLE);
        var tiers = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN);
        int[] vanillaXpByTier = {1, 5, 10, 15};
        Villager librarian = villager(helper, VillagerProfession.LIBRARIAN, 1);
        for (int tier = 1; tier <= 4; tier++) {
            librarian.setVillagerData(librarian.getVillagerData().withLevel(tier));
            var factory = tiers.get(tier)[1];
            int customCount = 0;
            int otherCount = 0;
            for (int index = 0; index < tag.size(); index++) {
                Holder<Enchantment> holder = tag.get(index);
                int min = holder.value().getMinLevel();
                int max = holder.value().getMaxLevel();
                for (int level = min; level <= max; level++) {
                    var random = new BookRoll(tag.size(), index, min, max, level);
                    MerchantOffer offer = factory.getOffer(helper.getLevel(), librarian, random);
                    random.verifyConsumed();
                    assertBook(helper, offer, holder, level);
                    LibrarianEnchantTrade definition = null;
                    for (LibrarianEnchantTrade candidate : LibrarianEnchantTrade.all()) {
                        if (holder.is(candidate.enchantment()) && level == candidate.bookLevel()) {
                            definition = candidate;
                            break;
                        }
                    }
                    if (definition != null) {
                        customCount++;
                        assertEconomy(helper, offer, definition.emeralds(), definition.maxUses(),
                                definition.villagerXp(), definition.priceMultiplier());
                    } else {
                        otherCount++;
                        assertEconomy(helper, offer, vanillaPrice(holder, level), 12,
                                vanillaXpByTier[tier - 1], 0.2f);
                        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(offer) == offer,
                                "An ordinary or unknown book must keep exactly the original offer instance");
                    }
                }
            }
            NativeGameTestAssertions.assertTrue(helper, customCount == 44, "Not all 44 canonical custom books available at tier " + tier);
            NativeGameTestAssertions.assertTrue(helper, otherCount > 0, "The original non-custom pool must remain available");
        }
        librarian.discard();
        helper.succeed();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void librarianBookRepriceIsScopedAndUnknownBookIsUntouched(GameTestHelper helper) {
        var registry = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var tag = registry.getOrThrow(EnchantmentTags.TRADEABLE);
        int index = -1;
        for (int i = 0; i < tag.size(); i++) {
            if (tag.get(i).is(ModEnchantments.AUTO_SMELT)) {
                index = i;
                break;
            }
        }
        NativeGameTestAssertions.assertTrue(helper, index >= 0, "Auto Smelt must be in the tradeable tag");
        Holder<Enchantment> holder = tag.get(index);
        var factory = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN).get(1)[1];
        Villager farmer = villager(helper, VillagerProfession.FARMER, 1);
        var random = new BookRoll(tag.size(), index, 1, 1, 1);
        MerchantOffer untouched = factory.getOffer(helper.getLevel(), farmer, random);
        random.verifyConsumed();
        assertBook(helper, untouched, holder, 1);
        assertEconomy(helper, untouched, vanillaPrice(holder, 1), 12, 1, 0.2f);
        farmer.discard();

        // Missing canonical levels in datapack-modified results fail open to the
        // original vanilla offer; unrelated item factories are not touched.
        MerchantOffer unknownLevel = new MerchantOffer(new ItemCost(Items.EMERALD, 9),
                Optional.of(new ItemCost(Items.BOOK, 1)),
                EnchantmentHelper.createBook(new EnchantmentInstance(holder, 2)), 12, 1, 0.2f);
        MerchantOffer ordinaryBook = new MerchantOffer(new ItemCost(Items.EMERALD, 4),
                Optional.empty(), new ItemStack(Items.BOOK), 12, 1, 0.2f);
        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(unknownLevel) == unknownLevel,
                "Missing price definition must preserve original offer");
        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(ordinaryBook) == ordinaryBook,
                "Non-enchanted book must preserve original offer");
        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(null) == null,
                "Missing offer must stay absent");
        ItemStack customBook = EnchantmentHelper.createBook(new EnchantmentInstance(holder, 1));
        MerchantOffer nonstandardCost = new MerchantOffer(new ItemCost(Items.DIAMOND, 1),
                Optional.of(new ItemCost(Items.BOOK)), customBook, 12, 1, 0.2f);
        MerchantOffer alreadyUsed = new MerchantOffer(new ItemCost(Items.EMERALD, 9),
                Optional.of(new ItemCost(Items.BOOK)), customBook, 12, 1, 0.2f);
        alreadyUsed.increaseUses();
        MerchantOffer noBookInput = new MerchantOffer(new ItemCost(Items.EMERALD, 9),
                Optional.empty(), customBook, 12, 1, 0.2f);
        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(nonstandardCost) == nonstandardCost,
                "Other mods' different cost shapes must be preserved");
        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(alreadyUsed) == alreadyUsed,
                "Already-used offer state must not be reset");
        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(noBookInput) == noBookInput,
                "Other mods' different second inputs must be preserved");
        MerchantOffer discounted = new MerchantOffer(new ItemCost(Items.EMERALD, 9),
                Optional.of(new ItemCost(Items.BOOK)), customBook, 12, 1, 0.2f);
        discounted.setSpecialPriceDiff(-1);
        MerchantOffer malformedCost = new MerchantOffer(new ItemCost(Items.EMERALD, 65),
                Optional.of(new ItemCost(Items.BOOK)), customBook, 12, 1, 0.2f);
        MerchantOffer componentCost = new MerchantOffer(new ItemCost(Items.EMERALD, 3), Optional.of(
                new ItemCost(Items.BOOK, 1).withComponents(builder -> builder.expect(
                        DataComponents.CUSTOM_NAME, Component.literal("nonstandard input")))),
                customBook, 12, 1, 0.2f);
        NativeGameTestAssertions.assertTrue(helper, LibrarianEnchantTrade.repriceSelectedBook(discounted) == discounted
                        && LibrarianEnchantTrade.repriceSelectedBook(malformedCost) == malformedCost
                        && LibrarianEnchantTrade.repriceSelectedBook(componentCost) == componentCost,
                "discounted, oversized and component-constrained costs must preserve exact offer identity");
        helper.succeed();
    }

    private static Villager villager(GameTestHelper helper, ResourceKey<VillagerProfession> profession, int tier) {
        // Real server-level villager without adding a permanent entity to the world.
        Villager villager = Objects.requireNonNull(EntityType.VILLAGER.create(helper.getLevel(), EntitySpawnReason.TRIGGERED));
        villager.setVillagerData(villager.getVillagerData().withProfession(helper.getLevel().registryAccess(), profession).withLevel(tier));
        return villager;
    }

    private static int vanillaPrice(Holder<Enchantment> holder, int level) {
        int base = 2 + 3 * level; // forced zero in vanilla's bounded random price roll
        return Math.min(64, holder.is(EnchantmentTags.DOUBLE_TRADE_PRICE) ? base * 2 : base);
    }

    private static void assertBook(GameTestHelper helper, MerchantOffer offer, Holder<Enchantment> holder, int level) {
        NativeGameTestAssertions.assertTrue(helper, offer != null && offer.getResult().is(Items.ENCHANTED_BOOK),
                "Factory must return one enchanted book");
        ItemEnchantments stored = offer.getResult().get(DataComponents.STORED_ENCHANTMENTS);
        NativeGameTestAssertions.assertTrue(helper, offer.getResult().getCount() == 1 && stored != null && stored.size() == 1
                        && stored.getLevel(holder) == level,
                "Vanilla's chosen enchantment and level must be preserved");
        NativeGameTestAssertions.assertTrue(helper, offer.getCostB().is(Items.BOOK) && offer.getCostB().getCount() == 1,
                "Enchanted book must require one ordinary book");
    }

    private static void assertEconomy(GameTestHelper helper, MerchantOffer offer, int price, int maxUses,
                                      int xp, float priceMultiplier) {
        NativeGameTestAssertions.assertTrue(helper, offer.getBaseCostA().is(Items.EMERALD) && offer.getBaseCostA().getCount() == price
                        && offer.getMaxUses() == maxUses && offer.getXp() == xp
                        && offer.getPriceMultiplier() == priceMultiplier && offer.getUses() == 0
                        && offer.getDemand() == 0,
                "Mismatch in freshly generated trade economy");
    }

    private static final class BookRoll extends LegacyRandomSource {
        private final int[] bounds;
        private final int[] values;
        private int consumed;

        BookRoll(int tagSize, int index, int min, int max, int level) {
            super(0);
            if (max == min) {
                bounds = new int[] {tagSize, 5 + level * 10};
                values = new int[] {index, 0};
            } else {
                bounds = new int[] {tagSize, max - min + 1, 5 + level * 10};
                values = new int[] {index, level - min, 0};
            }
        }

        @Override
        public int nextInt(int bound) {
            if (consumed >= bounds.length || bound != bounds[consumed]) {
                throw new AssertionError("Unexpected vanilla book factory random draw: " + bound
                        + " at index " + consumed);
            }
            return values[consumed++];
        }

        void verifyConsumed() {
            if (consumed != bounds.length) {
                throw new AssertionError("Missing vanilla book factory random draw");
            }
        }
    }
}
