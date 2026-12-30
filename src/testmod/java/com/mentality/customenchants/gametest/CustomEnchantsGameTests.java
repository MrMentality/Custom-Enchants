package com.mentality.customenchants.gametest;

import com.mentality.customenchants.trade.LibrarianEnchantTrade;
import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.AutoSmeltHandler;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.shadowblade.SafeTeleportService;
import com.mentality.customenchants.mixin.ItemEntityPickupDelayAccessor;
import com.mojang.authlib.GameProfile;
import com.mentality.customenchants.projectile.ProjectileEnchantmentContextHolder;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerTrades;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.UUID;
import java.util.Optional;

public final class CustomEnchantsGameTests {

    @GameTest(maxTicks = 100)
    public void registryAndRealWorldAreAvailable(GameTestHelper helper) {
        helper.assertTrue(
                EnchantmentAccess.resolve(ModEnchantments.AUTO_SMELT, helper.getLevel().registryAccess()).isPresent(),
                "Auto Smelt must be present in the data-driven enchantment registry");
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, Blocks.IRON_ORE);
        helper.assertBlockPresent(Blocks.IRON_ORE, pos);
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void realEnchantedBookUsesRegisteredEnchantments(GameTestHelper helper) {
        Holder<Enchantment> holder = EnchantmentAccess
                .resolve(ModEnchantments.AUTO_SMELT, helper.getLevel().registryAccess())
                .orElseThrow();
        ItemStack book = EnchantmentHelper.createBook(new EnchantmentInstance(holder, 1));
        ItemEnchantments stored = book.get(DataComponents.STORED_ENCHANTMENTS);
        helper.assertTrue(stored != null
                        && stored.getLevel(holder) == 1
                        && stored.keySet().stream().anyMatch(h -> h.is(ModEnchantments.AUTO_SMELT)),
                "Real enchanted book must retain the registered Auto Smelt level");
        helper.succeed();
    }

    /** Runtime proof that all 19 custom enchantment keys resolve in the real server registry. */
    @GameTest(maxTicks = 100)
    public void allNineteenEnchantmentsResolveInRuntimeRegistry(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        helper.assertTrue(ModEnchantments.ALL.size() == 19, "expected exactly 19 declared keys");
        for (var key : ModEnchantments.ALL) {
            helper.assertTrue(EnchantmentAccess.resolve(key, access).isPresent(),
                    "missing runtime registry entry for " + key.identifier());
        }
        helper.succeed();
    }

    /**
     * Runtime evidence for the melee combat hook: directly invokes the real, mixin-transformed
     * {@code EnchantmentHelper.doPostAttackEffectsWithItemSource} — the exact call vanilla makes
     * from {@code Player.attack} — and asserts Poison Blade's deterministic on-hit effect lands.
     */
    @GameTest(maxTicks = 100)
    public void meleeHookAppliesPoisonBladeOnConfirmedHit(GameTestHelper helper) {
        var level = helper.getLevel();
        Holder<Enchantment> poisonBlade = EnchantmentAccess
                .resolve(ModEnchantments.POISON_BLADE, level.registryAccess())
                .orElseThrow();

        Player attacker = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(poisonBlade, 1);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, sword);

        LivingEntity target = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
        helper.assertFalse(target.hasEffect(MobEffects.POISON), "target must start without Poison");

        EnchantmentHelper.doPostAttackEffectsWithItemSource(
                level, target, level.damageSources().playerAttack(attacker), sword);

        helper.assertTrue(target.hasEffect(MobEffects.POISON),
                "melee hook must apply Poison Blade's effect on a confirmed hit");
        helper.succeed();
    }

    /**
     * Runtime evidence that projectile enchantment context is a shot-time snapshot: the arrow
     * entity must keep the weapon context it was created with even after the shooter's held item
     * changes before impact (no re-reading the current held item on hit).
     */
    @GameTest(maxTicks = 100)
    public void projectileContextSurvivesWeaponSwitchBeforeImpact(GameTestHelper helper) {
        var level = helper.getLevel();
        Holder<Enchantment> vulnerability = EnchantmentAccess
                .resolve(ModEnchantments.VULNERABILITY, level.registryAccess())
                .orElseThrow();

        Player shooter = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack bow = new ItemStack(Items.BOW);
        bow.enchant(vulnerability, 2);

        ArrowItem arrowItem = (ArrowItem) Items.ARROW;
        var arrow = arrowItem.createArrow(level, new ItemStack(Items.ARROW), shooter, bow);
        helper.assertTrue(arrow instanceof ProjectileEnchantmentContextHolder,
                "arrow entity must implement ProjectileEnchantmentContextHolder");
        int shotTimeLevel = ((ProjectileEnchantmentContextHolder) arrow).customEnchants$getProjectileContext().vulnerability();
        helper.assertTrue(shotTimeLevel == 2, "shot-time context must capture the enchanted bow's level, got " + shotTimeLevel);

        // Switch the held item after the shot — the arrow's captured context must not change.
        shooter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        int afterSwitchLevel = ((ProjectileEnchantmentContextHolder) arrow).customEnchants$getProjectileContext().vulnerability();
        helper.assertTrue(afterSwitchLevel == 2,
                "projectile context must survive a weapon switch before impact, got " + afterSwitchLevel);

        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void autoSmeltResolvesOreRecipeWithoutDuplicateDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        Holder<Enchantment> autoSmelt = EnchantmentAccess
                .resolve(ModEnchantments.AUTO_SMELT, level.registryAccess()).orElseThrow();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.enchant(autoSmelt, 1);

        List<ItemStack> drops = AutoSmeltHandler.transformDrops(
                level, Blocks.IRON_ORE.defaultBlockState(), new BlockPos(1, 1, 1), null,
                player, pickaxe, List.of(new ItemStack(Items.RAW_IRON)));
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(Items.IRON_INGOT)
                        && drops.get(0).getCount() == 1,
                "Auto Smelt must replace raw iron with exactly one iron ingot");
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void autoSmeltPlayerDestroySpawnsSmeltedOreDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        Holder<Enchantment> autoSmelt = EnchantmentAccess.resolve(ModEnchantments.AUTO_SMELT,
                level.registryAccess()).orElseThrow();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(pos, Blocks.IRON_ORE.defaultBlockState(), 3);
        ServerPlayer player = realServerPlayer(helper, new BlockPos(1, 2, 1));
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.enchant(autoSmelt, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        Blocks.IRON_ORE.playerDestroy(level, player, pos, Blocks.IRON_ORE.defaultBlockState(), null, pickaxe);
        helper.onEachTick(() -> {
            boolean ingot = !level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.0D)).stream()
                    .filter(entity -> entity.getItem().is(Items.IRON_INGOT))
                    .toList().isEmpty();
            boolean raw = !level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.0D)).stream()
                    .filter(entity -> entity.getItem().is(Items.RAW_IRON))
                    .toList().isEmpty();
            if (ingot || raw) {
                helper.assertTrue(ingot && !raw, "playerDestroy must spawn one smelted ingot and no raw iron");
                helper.succeed();
            }
        });
    }

    @GameTest(maxTicks = 100)
    public void autoSmeltAndMagnetCaptureFinalIngot(GameTestHelper helper) {
        var level = helper.getLevel();
        Holder<Enchantment> autoSmelt = EnchantmentAccess.resolve(ModEnchantments.AUTO_SMELT,
                level.registryAccess()).orElseThrow();
        Holder<Enchantment> magnet = EnchantmentAccess.resolve(ModEnchantments.MAGNET,
                level.registryAccess()).orElseThrow();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(pos, Blocks.IRON_ORE.defaultBlockState(), 3);
        ServerPlayer player = realServerPlayer(helper, new BlockPos(1, 2, 1));
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.enchant(autoSmelt, 1);
        pickaxe.enchant(magnet, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        Blocks.IRON_ORE.playerDestroy(level, player, pos, Blocks.IRON_ORE.defaultBlockState(), null, pickaxe);
        helper.onEachTick(() -> {
            helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 1,
                    "Auto Smelt + Magnet must capture the final ingot stack");
            helper.assertTrue(player.getInventory().countItem(Items.RAW_IRON) == 0,
                    "Auto Smelt + Magnet must never capture raw iron");
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void magnetCollectsCurrentDropDespiteVanillaPickupDelay(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos control = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos actual = helper.absolutePos(new BlockPos(5, 1, 5));
        ServerPlayer player = realServerPlayer(helper, new BlockPos(5, 1, 5));
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        level.setBlock(control, Blocks.STONE.defaultBlockState(), 3);
        Blocks.STONE.playerDestroy(level, player, control, Blocks.STONE.defaultBlockState(), null, pickaxe);
        var vanillaDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(control).inflate(1.0D))
                .stream().filter(item -> item.getItem().is(Items.COBBLESTONE)).toList();
        helper.assertTrue(vanillaDrops.size() == 1 && ((ItemEntityPickupDelayAccessor) vanillaDrops.getFirst())
                        .customEnchants$getPickupDelay() > 0, "real vanilla control must emit initial pickup delay");
        var magnet = EnchantmentAccess.resolve(ModEnchantments.MAGNET, level.registryAccess()).orElseThrow();
        pickaxe.enchant(magnet, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        level.setBlock(actual, Blocks.STONE.defaultBlockState(), 3);
        Blocks.STONE.playerDestroy(level, player, actual, Blocks.STONE.defaultBlockState(), null, pickaxe);
        helper.assertTrue(player.getInventory().countItem(Items.COBBLESTONE) == 1,
                "real linked block drop must enter the inventory immediately despite the vanilla delay");
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(actual).inflate(1.0D)).stream()
                        .noneMatch(item -> item.getItem().is(Items.COBBLESTONE)),
                "real linked pickup must not leave a duplicate in the world");
        helper.assertTrue(!vanillaDrops.getFirst().isRemoved(), "unrelated vanilla control must retain its own drop");
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void skyRageRuntimeDefinitionRejectsStandardTridentAndSword(GameTestHelper helper) {
        Holder<Enchantment> skyRage = EnchantmentAccess.resolve(ModEnchantments.SKY_RAGE,
                helper.getLevel().registryAccess()).orElseThrow();
        helper.assertTrue(skyRage.value().canEnchant(new ItemStack(Items.BOW)),
                "Sky Rage must remain applicable to bows");
        helper.assertTrue(skyRage.value().canEnchant(new ItemStack(Items.CROSSBOW)),
                "Sky Rage must remain applicable to crossbows");
        helper.assertFalse(skyRage.value().canEnchant(new ItemStack(Items.TRIDENT)),
                "Sky Rage must be rejected on tridents by the standard enchantment path");
        helper.assertFalse(skyRage.value().canEnchant(new ItemStack(Items.IRON_SWORD)),
                "Sky Rage must be rejected on swords by the standard enchantment path");
        helper.succeed();
    }
    @GameTest(maxTicks = 100)
    public void shadowBladeUsesOpenFloorCandidateWithRealServerPlayerHarness(GameTestHelper helper) {
        var level = helper.getLevel();
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        }
        ServerPlayer attacker = realServerPlayer(helper, new BlockPos(3, 2, 0));
        LivingEntity target = helper.spawn(EntityType.PIG, new BlockPos(0, 2, 0));
        target.setYRot(0.0F);
        double beforeX = attacker.getX();
        double beforeZ = attacker.getZ();

        SafeTeleportService.TeleportResult result = SafeTeleportService.diagnoseTeleportBehind(attacker, target);

        helper.assertTrue(result.candidates().stream().anyMatch(d -> d.reason() == SafeTeleportService.FailureReason.TELEPORT_API_REJECTED),
                "diagnostic result must retain the candidate rejected by teleport API");
        helper.assertTrue(attacker.distanceToSqr(beforeX, attacker.getY(), beforeZ) < 1.0E-4D,
                "disconnected harness must not claim that teleport succeeded");
        helper.succeed();
    }

    private static ServerPlayer realServerPlayer(GameTestHelper helper, BlockPos pos) {
        BlockPos absolutePos = helper.absolutePos(pos);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "game-test-player"), ClientInformation.createDefault());
        player.setPos(absolutePos.getX() + 0.5D, absolutePos.getY(), absolutePos.getZ() + 0.5D);
        return player;
    }

    /** Vanilla 1.21.11 has exactly 3/3/3/4/1 default factories, one book slot in tiers I-IV,
     * none in V. Existing extra trade registrations must not change this inventory. */
    @GameTest(maxTicks = 100)
    public void librarianUsesVanillaSlotsAndFreshOffers(GameTestHelper helper) {
        var level = helper.getLevel();
        var standard = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN);
        var experimental = VillagerTrades.EXPERIMENTAL_TRADES.get(VillagerProfession.LIBRARIAN);
        int[] standardCounts = {3, 3, 3, 4, 1};
        int[] experimentalCounts = {3, 3, 3, 3, 2};
        int[] standardBooks = {1, 1, 1, 1, 0};
        int[] experimentalBooks = {1, 1, 1, 0, 1};
        // GameTestServer can enable TRADE_REBALANCE. Villager.updateTrades uses that exact flag.
        // Assert both unmodified tables, then generate fresh trades using the real active table.
        boolean useExperimental = level.enabledFeatures().contains(FeatureFlags.TRADE_REBALANCE);
        int[] activeCounts = useExperimental ? experimentalCounts : standardCounts;
        int[] activeBooks = useExperimental ? experimentalBooks : standardBooks;
        for (int tier = 1; tier <= 5; tier++) {
            helper.assertTrue(standard.get(tier).length == standardCounts[tier - 1]
                            && experimental.get(tier).length == experimentalCounts[tier - 1],
                    "vanilla factory inventory changed for librarian tier " + tier);
            Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
            villager.setVillagerData(villager.getVillagerData()
                    .withType(level.registryAccess(), VillagerType.PLAINS)
                    .withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN).withLevel(tier));
            villager.getRandom().setSeed(3797L * tier);
            var offers = villager.getOffers();
            long bookCount = offers.stream().filter(o -> o.getResult().is(Items.ENCHANTED_BOOK)).count();
            helper.assertTrue(offers.size() == Math.min(2, activeCounts[tier - 1]),
                    "vanilla total offer count changed for librarian tier " + tier
                            + " (TRADE_REBALANCE=" + useExperimental + "), got " + offers.size());
            helper.assertTrue(bookCount <= activeBooks[tier - 1],
                    "extra enchanted-book slot at librarian tier " + tier
                            + " (TRADE_REBALANCE=" + useExperimental + ")");
            if (tier == 5 && useExperimental) {
                helper.assertTrue(bookCount == 1, "experimental master Plains librarian must offer its special book");
            }
            // Reading an already-generated offer again must not rebuild its list or reset uses.
            var existing = offers.getFirst();
            existing.increaseUses();
            helper.assertTrue(villager.getOffers() == offers && villager.getOffers().getFirst() == existing
                            && existing.getUses() == 1,
                    "existing trade state must survive reading offers");
            villager.discard();
        }
        helper.succeed();
    }

    /** Paired calls through the actual vanilla book factory, with identical seed and tag.
     * Pig is only an unmodified control for the factory: the verified vanilla method does not
     * read trader. The production hook must affect only the librarian invocation. */
    @GameTest(maxTicks = 100)
    public void librarianFactoryPreservesSelectedBooksAndRandomState(GameTestHelper helper) {
        var level = helper.getLevel();
        Villager librarian = helper.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        librarian.setVillagerData(librarian.getVillagerData()
                .withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN).withLevel(1));
        LivingEntity control = helper.spawn(EntityType.PIG, new BlockPos(2, 1, 1));
        // Pinned vanilla 1.21.11 novice slot #1 (zero-based) is EnchantBookForEmeralds.
        var novice = VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN).get(1);
        helper.assertTrue(novice.length == 3, "unexpected novice factory table");
        var factory = novice[1];
        int customCount = 0;
        int vanillaCount = 0;
        for (int i = 0; i < 256; i++) {
            long seed = (i + 1L) * 0x9E3779B97F4A7C15L;
            RandomSource baselineRandom = RandomSource.create(seed);
            RandomSource modRandom = RandomSource.create(seed);
            var baseline = factory.getOffer(level, control, baselineRandom);
            var actual = factory.getOffer(level, librarian, modRandom);
            helper.assertTrue(baseline != null && actual != null, "book factory must return an offer");
            helper.assertTrue(baselineRandom.nextLong() == modRandom.nextLong(), "pricing advanced RNG for seed " + seed);
            helper.assertTrue(ItemStack.isSameItemSameComponents(baseline.getResult(), actual.getResult())
                            && baseline.getResult().getCount() == actual.getResult().getCount(),
                    "selected enchantment or level changed for seed " + seed);
            helper.assertTrue(actual.getBaseCostA().is(Items.EMERALD) && actual.getCostB().is(Items.BOOK)
                            && actual.getCostB().getCount() == 1,
                    "custom price must still require emeralds and a plain book");
            ItemEnchantments stored = baseline.getResult().get(DataComponents.STORED_ENCHANTMENTS);
            helper.assertTrue(stored != null && stored.size() == 1,
                    "test must exercise a populated vanilla book factory");
            var selected = stored.entrySet().iterator().next();
            var definition = selected.getKey().unwrapKey()
                    .flatMap(key -> LibrarianEnchantTrade.find(key, selected.getIntValue()));
            if (definition.isPresent()) {
                customCount++;
                assertCanonicalPrice(helper, actual, definition.get());
            } else {
                vanillaCount++;
                helper.assertTrue(ItemStack.isSameItemSameComponents(baseline.getBaseCostA(), actual.getBaseCostA())
                                && baseline.getBaseCostA().getCount() == actual.getBaseCostA().getCount()
                                && baseline.getMaxUses() == actual.getMaxUses()
                                && baseline.getXp() == actual.getXp()
                                && baseline.getPriceMultiplier() == actual.getPriceMultiplier()
                                && baseline.getDemand() == actual.getDemand()
                                && baseline.getSpecialPriceDiff() == actual.getSpecialPriceDiff()
                                && baseline.getUses() == actual.getUses()
                                && baseline.shouldRewardExp() == actual.shouldRewardExp(),
                        "vanilla book economy changed for seed " + seed);
                helper.assertTrue(LibrarianEnchantTrade.repriceVanillaBook(baseline) == baseline,
                        "vanilla result must be returned by identity");
            }
        }
        helper.assertTrue(customCount > 0 && vanillaCount > 0,
                "fixed seed matrix must cover both custom and vanilla outcomes");
        librarian.discard(); control.discard();
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void librarianRepricesAllFortyFourCanonicalBooksAndPreservesFallbacks(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        for (var definition : LibrarianEnchantTrade.all()) {
            MerchantOffer exact = definition.createOffer(access);
            helper.assertTrue(exact != null, "missing runtime canonical book " + definition.enchantment());
            MerchantOffer original = fakeBookOffer(exact.getResult());
            MerchantOffer repriced = LibrarianEnchantTrade.repriceVanillaBook(original);
            helper.assertTrue(repriced != original && repriced.getResult() == original.getResult(),
                    "pricing must keep the actual selected book");
            assertCanonicalPrice(helper, repriced, definition);
        }
        var vanillaHolder = access.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.UNBREAKING);
        var vanilla = fakeBookOffer(EnchantmentHelper.createBook(new EnchantmentInstance(vanillaHolder, 1)));
        var ordinaryBook = fakeBookOffer(new ItemStack(Items.BOOK));
        var custom = LibrarianEnchantTrade.find(ModEnchantments.DOUBLE_JUMP, 1).orElseThrow().createOffer(access);
        var used = fakeBookOffer(custom.getResult());
        used.increaseUses();
        var discounted = fakeBookOffer(custom.getResult());
        discounted.setSpecialPriceDiff(-1);
        var malformedCost = new MerchantOffer(new ItemCost(Items.EMERALD, 65),
                Optional.of(new ItemCost(Items.BOOK, 1)), custom.getResult(), 12, 1, 0.2f);
        var componentCost = new MerchantOffer(new ItemCost(Items.EMERALD, 3), Optional.of(
                new ItemCost(Items.BOOK, 1).withComponents(builder -> builder.expect(
                        DataComponents.CUSTOM_NAME, Component.literal("nonstandard input")))),
                custom.getResult(), 12, 1, 0.2f);
        helper.assertTrue(LibrarianEnchantTrade.repriceVanillaBook(vanilla) == vanilla
                        && LibrarianEnchantTrade.repriceVanillaBook(ordinaryBook) == ordinaryBook
                        && LibrarianEnchantTrade.repriceVanillaBook(used) == used
                        && LibrarianEnchantTrade.repriceVanillaBook(discounted) == discounted
                        && LibrarianEnchantTrade.repriceVanillaBook(custom) == custom
                        && LibrarianEnchantTrade.repriceVanillaBook(malformedCost) == malformedCost
                        && LibrarianEnchantTrade.repriceVanillaBook(componentCost) == componentCost
                        && LibrarianEnchantTrade.repriceVanillaBook(null) == null,
                "unrecognized, non-enchanted, modified/used and null factory results must remain unchanged");
        helper.succeed();
    }

    private static MerchantOffer fakeBookOffer(ItemStack book) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, 3), Optional.of(new ItemCost(Items.BOOK, 1)),
                book, 12, 1, 0.2f);
    }

    private static void assertCanonicalPrice(GameTestHelper helper, MerchantOffer offer, LibrarianEnchantTrade definition) {
        helper.assertTrue(offer.getBaseCostA().is(Items.EMERALD)
                        && offer.getBaseCostA().getCount() == definition.emeralds()
                        && offer.getCostB().is(Items.BOOK) && offer.getCostB().getCount() == 1
                        && offer.getMaxUses() == definition.maxUses()
                        && offer.getXp() == definition.villagerXp()
                        && offer.getPriceMultiplier() == definition.priceMultiplier(),
                "canonical book economy mismatch for " + definition);
    }

}
