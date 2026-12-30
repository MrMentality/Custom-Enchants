package com.mentality.customenchants.gametest;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.trade.LibrarianEnchantTrade;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

import java.util.List;

public final class LibrarianTradeGameTests implements FabricGameTest {

    // Vanilla 1.20.1: one book candidate at each of tiers 1–4, no book at tier 5.
    private static final int[] VANILLA_POOL_SIZES = {3, 3, 3, 4, 1};

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void vanillaBookFactoryKeepsSelectionAndCanonicalPrice(GameTestHelper helper) {
        List<Enchantment> pool = BuiltInRegistries.ENCHANTMENT.stream().filter(Enchantment::isTradeable).toList();
        List<LibrarianEnchantTrade> rows = LibrarianEnchantTrade.all();
        helper.assertTrue(rows.size() == 44, "All 44 canonical custom book variants must be present");

        for (int tier = 1; tier <= 4; tier++) {
            var factories = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN).get(tier);
            helper.assertTrue(factories.length == VANILLA_POOL_SIZES[tier - 1],
                    "Librarian pool changed at tier " + tier);
            var factory = factories[1]; // actual vanilla EnchantBookForEmeralds factory
            Villager librarian = villager(helper, VillagerProfession.LIBRARIAN, tier);
            Villager other = villager(helper, VillagerProfession.FARMER, tier);
            for (var row : rows) {
                helper.assertTrue(pool.contains(row.enchantment()), "Custom enchantment missing from vanilla tradeable registry");
                helper.assertTrue(row.bookLevel() >= row.enchantment().getMinLevel()
                                && row.bookLevel() <= row.enchantment().getMaxLevel(),
                        "Custom book table level must be selectable by vanilla");
                MerchantOffer actual = offer(factory, librarian, pool, row.enchantment(), row.bookLevel());
                MerchantOffer unaffected = offer(factory, other, pool, row.enchantment(), row.bookLevel());
                helper.assertTrue(actual.createTag().equals(row.createOffer().createTag()),
                        "Canonical trade not preserved: tier=" + tier + " book=" + row.enchantment() + " level=" + row.bookLevel());
                helper.assertTrue(actual.getResult().save(new CompoundTag()).equals(unaffected.getResult().save(new CompoundTag())),
                        "Hook must not re-roll the selected custom book or level");
                int vanillaCost = (2 + 3 * row.bookLevel()) * (row.enchantment().isTreasureOnly() ? 2 : 1);
                helper.assertTrue(unaffected.getBaseCostA().getCount() == Math.min(vanillaCost, 64)
                                && unaffected.getMaxUses() == 12,
                        "The same vanilla factory must not be modified for a non-librarian");
            }
            // Exact serialized result/cost/use/xp/special price/demand equality for
            // vanilla offers, also covering treasure price and multi-level RNG.
            for (var vanilla : List.of(Enchantments.MENDING, Enchantments.SHARPNESS)) {
                helper.assertTrue(pool.contains(vanilla), "Expected vanilla enchantment missing from pool");
                int level = vanilla.getMaxLevel();
                MerchantOffer actual = offer(factory, librarian, pool, vanilla, level);
                MerchantOffer untouched = offer(factory, other, pool, vanilla, level);
                helper.assertTrue(actual.createTag().equals(untouched.createTag()), "Vanilla book offer changed");
                helper.assertTrue(LibrarianEnchantTrade.repriceGeneratedBook(actual) == actual,
                        "Non-custom book must retain object identity");
            }

            // Existing toggles disable only the gameplay effect. The custom book's
            // vanilla eligibility/price must not change because of that toggle.
            var config = ModConfig.get();
            boolean oldEnabled = config.doubleJumpEnabled;
            try {
                config.doubleJumpEnabled = false;
                var row = LibrarianEnchantTrade.find(ModEnchantments.DOUBLE_JUMP, 1).orElseThrow();
                helper.assertTrue(offer(factory, librarian, pool, ModEnchantments.DOUBLE_JUMP, 1).createTag()
                                .equals(row.createOffer().createTag()),
                        "A gameplay toggle must not introduce a trade-availability change");
            } finally {
                config.doubleJumpEnabled = oldEnabled;
            }
        }

        // Fail closed on nonstandard or unmatched books, rather than inventing
        // another enchantment or changing a trade from another source.
        ItemStack unknownLevel = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ModEnchantments.DOUBLE_JUMP, 2));
        ItemStack multiple = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ModEnchantments.DOUBLE_JUMP, 1));
        EnchantedBookItem.addEnchantment(multiple, new EnchantmentInstance(Enchantments.MENDING, 1));
        ItemStack valid = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ModEnchantments.DOUBLE_JUMP, 1));
        ItemStack taggedEmerald = new ItemStack(Items.EMERALD, 5);
        taggedEmerald.getOrCreateTag().putBoolean("test_cost_predicate", true);
        ItemStack taggedBook = new ItemStack(Items.BOOK);
        taggedBook.getOrCreateTag().putBoolean("test_cost_predicate", true);
        for (var nonstandard : List.of(
                new MerchantOffer(taggedEmerald, new ItemStack(Items.BOOK, 1), valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemStack(Items.EMERALD, 5), taggedBook, valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemStack(Items.EMERALD, 65), new ItemStack(Items.BOOK, 1), valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(Items.BOOK, 1), unknownLevel, 12, 1, 0.2f),
                new MerchantOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(Items.BOOK, 1), multiple, 12, 1, 0.2f),
                new MerchantOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(Items.PAPER, 1), valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(Items.BOOK, 1), valid, 4, 1, 0.2f))) {
            CompoundTag before = nonstandard.createTag();
            helper.assertTrue(LibrarianEnchantTrade.repriceGeneratedBook(nonstandard) == nonstandard
                            && before.equals(nonstandard.createTag()),
                    "Nonstandard book offer must be preserved unchanged");
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void generatedLibrarianTiersKeepVanillaSlotCounts(GameTestHelper helper) {
        // Fresh real server-side villager objects; call the vanilla generation
        // method rather than a synthetic list. Never modify a live/saved villager.
        for (int tier = 1; tier <= 5; tier++) {
            var factories = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN).get(tier);
            helper.assertTrue(factories.length == VANILLA_POOL_SIZES[tier - 1], "Wrong vanilla factory count at tier " + tier);
            boolean sawBook = false;
            boolean sawNoBook = false;
            for (int sample = 0; sample < 64; sample++) {
                Villager librarian = villager(helper, VillagerProfession.LIBRARIAN, tier);
                librarian.getRandom().setSeed(0x9E3779B97F4A7C15L * sample + tier);
                MerchantOffers offers = librarian.getOffers();
                helper.assertTrue(offers.size() == Math.min(2, VANILLA_POOL_SIZES[tier - 1]),
                        "Freshly generated villager offer count must stay vanilla at tier " + tier);
                long books = offers.stream().filter(o -> o.getResult().is(Items.ENCHANTED_BOOK)).count();
                helper.assertTrue(books <= (tier == 5 ? 0 : 1), "Extra book generated within one villager tier");
                sawBook |= books == 1;
                sawNoBook |= books == 0;
            }
            // These are fixed seeds, not random reruns. Check both the vanilla
            // book and no-book paths remain reachable for the first four tiers.
            helper.assertTrue(sawNoBook && (tier == 5 ? !sawBook : sawBook),
                    "Expected book/no-book paths for tier " + tier);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void previouslySavedLibrarianOffersStayUnchanged(GameTestHelper helper) {
        MerchantOffers legacy = new MerchantOffers();
        MerchantOffer old = LibrarianEnchantTrade.find(ModEnchantments.DOUBLE_JUMP, 1).orElseThrow().createOffer();
        old.increaseUses();
        old.setSpecialPriceDiff(-2);
        legacy.add(old);
        legacy.add(new MerchantOffer(new ItemStack(Items.EMERALD, 17), new ItemStack(Items.BOOK, 1),
                EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.MENDING, 1)), 12, 1, 0.2f));
        Villager original = villager(helper, VillagerProfession.LIBRARIAN, 1);
        CompoundTag stored = original.saveWithoutId(new CompoundTag());
        stored.put("Offers", legacy.createTag());
        Villager restored = villager(helper, VillagerProfession.LIBRARIAN, 1);
        restored.load(stored);
        helper.assertTrue(restored.getOffers().createTag().equals(legacy.createTag()),
                "Existing saved two-book offers, uses and special price must remain unchanged");
        helper.succeed();
    }

    private static Villager villager(GameTestHelper helper, VillagerProfession profession, int tier) {
        Villager villager = EntityType.VILLAGER.create(helper.getLevel());
        if (villager == null) throw new IllegalStateException("Could not create fixture villager");
        villager.setVillagerData(villager.getVillagerData().setProfession(profession).setLevel(tier));
        return villager;
    }

    private static MerchantOffer offer(VillagerTrades.ItemListing factory, Villager trader,
                                       List<Enchantment> pool, Enchantment enchantment, int level) {
        BookRandom random = new BookRandom(pool, enchantment, level);
        MerchantOffer result = factory.getOffer(trader, random);
        random.assertConsumed();
        if (result == null) throw new IllegalStateException("Vanilla book factory returned null");
        return result;
    }

    /** The exact vanilla RNG call sequence; throws on an added or missing draw. */
    private static final class BookRandom extends LegacyRandomSource {
        private final int[] bounds;
        private final int[] values;
        private int index;

        BookRandom(List<Enchantment> pool, Enchantment selected, int level) {
            super(0L);
            int min = selected.getMinLevel(), max = selected.getMaxLevel();
            int candidate = pool.indexOf(selected);
            if (candidate < 0 || level < min || level > max) throw new IllegalArgumentException("Invalid fixture selection");
            int priceBound = 5 + level * 10;
            if (min == max) {
                bounds = new int[] {pool.size(), priceBound};
                values = new int[] {candidate, 0};
            } else {
                bounds = new int[] {pool.size(), max - min + 1, priceBound};
                values = new int[] {candidate, level - min, 0};
            }
        }

        @Override
        public int nextInt(int bound) {
            if (index >= bounds.length || bound != bounds[index]) {
                throw new IllegalStateException("Unexpected RNG draw " + index + " with bound " + bound);
            }
            return values[index++];
        }

        void assertConsumed() {
            if (index != bounds.length) throw new IllegalStateException("Missing vanilla RNG draw");
        }
    }
}
