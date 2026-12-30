package com.mentality.customenchants.gametest;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.trade.LibrarianEnchantTrade;
import com.mentality.customenchants.trade.ShieldTradeDefinition;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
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
import net.minecraft.server.level.ServerLevel;

import java.util.List;
import java.util.Optional;

public final class LibrarianTradeGameTests implements FabricGameTest {

    // Vanilla 1.20.1: one book candidate at each of tiers 1–4, no book at tier 5.
    private static final int[] VANILLA_POOL_SIZES = {3, 3, 3, 4, 1};

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void vanillaBookFactoryKeepsSelectionAndCanonicalPrice(GameTestHelper helper) {
        List<Enchantment> pool = BuiltInRegistries.ENCHANTMENT.stream().filter(Enchantment::isTradeable)
                .filter(e -> e.isEnabled(helper.getLevel().enabledFeatures())).toList();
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
                helper.assertTrue(encoded(helper, actual).equals(encoded(helper, row.createOffer())),
                        "Canonical trade not preserved: tier=" + tier + " book=" + row.enchantment() + " level=" + row.bookLevel());
                helper.assertTrue(actual.getResult().save(helper.getLevel().registryAccess()).equals(unaffected.getResult().save(helper.getLevel().registryAccess())),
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
                helper.assertTrue(encoded(helper, actual).equals(encoded(helper, untouched)), "Vanilla book offer changed");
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
                helper.assertTrue(encoded(helper, offer(factory, librarian, pool, ModEnchantments.DOUBLE_JUMP, 1))
                                .equals(encoded(helper, row.createOffer())),
                        "A gameplay toggle must not introduce a trade-availability change");
            } finally {
                config.doubleJumpEnabled = oldEnabled;
            }
        }

        // Fail closed on nonstandard or unmatched books, rather than inventing
        // another enchantment or changing a trade from another source.
        ItemStack unknownLevel = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ModEnchantments.DOUBLE_JUMP, 2));
        ItemStack multiple = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ModEnchantments.DOUBLE_JUMP, 1));
        EnchantmentHelper.updateEnchantments(multiple, enchantments -> enchantments.set(Enchantments.MENDING, 1));
        ItemStack valid = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ModEnchantments.DOUBLE_JUMP, 1));
        CompoundTag costTag = new CompoundTag();
        costTag.putBoolean("test_cost_predicate", true);
        ItemCost taggedEmerald = new ItemCost(Items.EMERALD, 5)
                .withComponents(builder -> builder.expect(DataComponents.CUSTOM_DATA, CustomData.of(costTag)));
        ItemCost taggedBook = new ItemCost(Items.BOOK, 1)
                .withComponents(builder -> builder.expect(DataComponents.CUSTOM_DATA, CustomData.of(costTag)));
        ItemCost namedEmerald = new ItemCost(Items.EMERALD, 5)
                .withComponents(builder -> builder.expect(DataComponents.CUSTOM_NAME, Component.literal("exact cost")));
        ItemStack mismatchedStack = new ItemStack(Items.EMERALD, 5);
        mismatchedStack.set(DataComponents.CUSTOM_NAME, Component.literal("non-default display"));
        ItemCost mismatchedCost = new ItemCost(Items.EMERALD.builtInRegistryHolder(), 5,
                DataComponentPredicate.EMPTY, mismatchedStack);
        for (var nonstandard : List.of(
                new MerchantOffer(taggedEmerald, Optional.of(new ItemCost(Items.BOOK, 1)), valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 5), Optional.of(taggedBook), valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 65), Optional.of(new ItemCost(Items.BOOK, 1)), valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 5), Optional.of(new ItemCost(Items.BOOK, 1)), unknownLevel, 12, 1, 0.2f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 5), Optional.of(new ItemCost(Items.BOOK, 1)), multiple, 12, 1, 0.2f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 5), Optional.of(new ItemCost(Items.PAPER, 1)), valid, 12, 1, 0.2f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 5), Optional.of(new ItemCost(Items.BOOK, 1)), valid, 4, 1, 0.2f),
                new MerchantOffer(namedEmerald, Optional.of(new ItemCost(Items.BOOK, 1)), valid, 12, 1, 0.2f),
                new MerchantOffer(mismatchedCost, Optional.of(new ItemCost(Items.BOOK, 1)), valid, 12, 1, 0.2f))) {
            Tag before = encoded(helper, nonstandard);
            ItemStack base = nonstandard.getBaseCostA().copy();
            ItemStack second = nonstandard.getCostB().copy();
            helper.assertTrue(LibrarianEnchantTrade.repriceGeneratedBook(nonstandard) == nonstandard
                            && before.equals(encoded(helper, nonstandard))
                            && ItemStack.matches(base, nonstandard.getBaseCostA())
                            && ItemStack.matches(second, nonstandard.getCostB()),
                    "Nonstandard book offer must be preserved unchanged, including exact cost components");
        }

        // A plain qualifying trade retains all output components rather than rebuilding the
        // book from its enchantment. Check both native matching and registry-aware encoding.
        ItemStack decorated = valid.copy();
        decorated.set(DataComponents.CUSTOM_NAME, Component.literal("fixture named book"));
        decorated.set(DataComponents.CUSTOM_DATA, CustomData.of(costTag));
        decorated.set(DataComponents.STORED_ENCHANTMENTS,
                decorated.get(DataComponents.STORED_ENCHANTMENTS).withTooltip(false));
        MerchantOffer canonical = LibrarianEnchantTrade.find(ModEnchantments.DOUBLE_JUMP, 1).orElseThrow().createOffer();
        MerchantOffer generated = new MerchantOffer(new ItemCost(Items.EMERALD, 5), Optional.of(new ItemCost(Items.BOOK, 1)),
                decorated, 12, 1, 0.2f);
        Tag generatedBefore = encoded(helper, generated);
        MerchantOffer repriced = LibrarianEnchantTrade.repriceGeneratedBook(generated);
        helper.assertTrue(repriced != generated && repriced.getBaseCostA().getCount() == canonical.getBaseCostA().getCount()
                        && repriced.getMaxUses() == canonical.getMaxUses() && repriced.getXp() == canonical.getXp()
                        && repriced.getPriceMultiplier() == canonical.getPriceMultiplier(),
                "Qualifying component-bearing output must receive the canonical trade data");
        helper.assertTrue(ItemStack.matches(decorated, repriced.getResult())
                        && decorated.save(helper.getLevel().registryAccess()).equals(repriced.getResult().save(helper.getLevel().registryAccess()))
                        && generatedBefore.equals(encoded(helper, generated)),
                "Repricing must copy every output component and leave the original intact");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void generatedLibrarianTiersKeepVanillaSlotCounts(GameTestHelper helper) {
        // Newer native GameTest servers enable all feature flags, including
        // trade_rebalance. Validate both the normal table and actual world table.
        // Both invoke the real native selection method, not synthetic offers.
        boolean experimental = GameTestCompat.experimentalLibrarianTrades(helper.getLevel());
        int[] worldPoolSizes = experimental ? new int[]{3, 3, 3, 3, 2} : VANILLA_POOL_SIZES;
        for (int tier = 1; tier <= 5; tier++) {
            var normalFactories = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN).get(tier);
            var activeFactories = GameTestCompat.worldLibrarianFactories(helper.getLevel(), tier);
            helper.assertTrue(normalFactories.length == VANILLA_POOL_SIZES[tier - 1], "Wrong vanilla factory count at tier " + tier);
            helper.assertTrue(activeFactories.length == worldPoolSizes[tier - 1], "Wrong active vanilla factory count at tier " + tier);
            boolean sawNormalBook = false;
            boolean sawNormalNoBook = false;
            boolean sawWorldBook = false;
            boolean sawWorldNoBook = false;
            for (int sample = 0; sample < 64; sample++) {
                long seed = 0x9E3779B97F4A7C15L * sample + tier;
                MerchantOffers normal = nativeOffers(helper.getLevel(), tier, seed, normalFactories);
                helper.assertTrue(normal.size() == Math.min(2, VANILLA_POOL_SIZES[tier - 1]),
                        "Normal table offer count must stay vanilla at tier " + tier);
                long normalBooks = normal.stream().filter(o -> o.getResult().is(Items.ENCHANTED_BOOK)).count();
                helper.assertTrue(normalBooks <= (tier == 5 ? 0 : 1), "Extra book generated within normal villager tier");
                sawNormalBook |= normalBooks == 1;
                sawNormalNoBook |= normalBooks == 0;

                Villager librarian = villager(helper, VillagerProfession.LIBRARIAN, tier);
                librarian.getRandom().setSeed(seed);
                MerchantOffers offers = librarian.getOffers();
                MerchantOffers expected = experimental ? nativeOffers(helper.getLevel(), tier, seed, activeFactories) : normal;
                helper.assertTrue(encoded(helper, offers).equals(encoded(helper, expected)),
                        "Generated offers must match native selection of the active vanilla table at tier " + tier);
                helper.assertTrue(offers.size() == Math.min(2, worldPoolSizes[tier - 1]),
                        "Freshly generated villager offer count must stay vanilla at tier " + tier);
                long books = offers.stream().filter(o -> o.getResult().is(Items.ENCHANTED_BOOK)).count();
                boolean noBookTier = experimental ? tier == 4 : tier == 5;
                helper.assertTrue(books <= (noBookTier ? 0 : 1), "Extra book generated within one villager tier");
                sawWorldBook |= books == 1;
                sawWorldNoBook |= books == 0;
            }
            // Fixed seeds, no random retries. Normal tiers 1–4 have optional
            // books; the rebalance table has optional books at 1–3, none at 4,
            // and a mandatory biome-specific book at 5.
            helper.assertTrue(sawNormalNoBook && (tier == 5 ? !sawNormalBook : sawNormalBook),
                    "Expected normal book/no-book paths for tier " + tier);
            boolean requiredBook = experimental && tier == 5;
            boolean absentBook = experimental ? tier == 4 : tier == 5;
            helper.assertTrue(sawWorldNoBook == !requiredBook && sawWorldBook == !absentBook,
                    "Expected active book/no-book paths for tier " + tier);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void allShieldBookTradesHaveSafePositiveData(GameTestHelper helper) {
        // Since 1.20.2 Enchantment construction creates an intrusive registry holder.
        // Check the original data after normal mod registration, never reopen a frozen registry.
        var definitions = ShieldTradeDefinition.all();
        helper.assertTrue(definitions.size() == 7, "All seven shield book definitions must exist");
        for (var definition : definitions) {
            helper.assertTrue(definition.bookLevel() >= 1 && definition.bookLevel() <= 3, "Invalid shield book level");
            helper.assertTrue(definition.villagerLevel() >= 1 && definition.villagerLevel() <= 5, "Invalid villager level");
            helper.assertTrue(definition.emeralds() > 0, "Non-positive emerald price");
            helper.assertTrue(definition.maxUses() > 0, "Non-positive uses");
            helper.assertTrue(definition.villagerXp() > 0, "Non-positive villager XP");
            helper.assertTrue(definition.priceMultiplier() >= 0.0f, "Negative price multiplier");
            var canonical = LibrarianEnchantTrade.find(definition.enchantment(), definition.bookLevel()).orElseThrow();
            helper.assertTrue(definition.villagerLevel() == canonical.villagerLevel()
                            && definition.emeralds() == canonical.emeralds()
                            && definition.maxUses() == canonical.maxUses()
                            && definition.villagerXp() == canonical.villagerXp()
                            && definition.priceMultiplier() == canonical.priceMultiplier(),
                    "Shield trade no longer matches canonical data");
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
        legacy.add(new MerchantOffer(new ItemCost(Items.EMERALD, 17), Optional.of(new ItemCost(Items.BOOK, 1)),
                EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.MENDING, 1)), 12, 1, 0.2f));
        Villager original = villager(helper, VillagerProfession.LIBRARIAN, 1);
        CompoundTag stored = original.saveWithoutId(new CompoundTag());
        stored.put("Offers", encoded(helper, legacy));
        Villager restored = villager(helper, VillagerProfession.LIBRARIAN, 1);
        restored.load(stored);
        helper.assertTrue(encoded(helper, restored.getOffers()).equals(encoded(helper, legacy)),
                "Existing saved two-book offers, uses and special price must remain unchanged");
        helper.succeed();
    }

    private static Tag encoded(GameTestHelper helper, MerchantOffer offer) {
        return MerchantOffer.CODEC.encodeStart(helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), offer).getOrThrow();
    }

    private static Tag encoded(GameTestHelper helper, MerchantOffers offers) {
        return MerchantOffers.CODEC.encodeStart(helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), offers).getOrThrow();
    }

    /** Exposes the mapped protected vanilla method without reflective mapped-name strings. */
    private static final class NativeSelectionVillager extends Villager {
        NativeSelectionVillager(ServerLevel level) { super(EntityType.VILLAGER, level); }
        MerchantOffers select(VillagerTrades.ItemListing[] factories) {
            MerchantOffers offers = new MerchantOffers();
            addOffersFromItemListings(offers, factories, 2);
            return offers;
        }
    }

    private static MerchantOffers nativeOffers(ServerLevel level, int tier, long seed, VillagerTrades.ItemListing[] factories) {
        var librarian = new NativeSelectionVillager(level);
        librarian.setVillagerData(librarian.getVillagerData().setProfession(VillagerProfession.LIBRARIAN).setLevel(tier));
        librarian.getRandom().setSeed(seed);
        return librarian.select(factories);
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
