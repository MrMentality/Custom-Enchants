package com.mentality.customenchants.gametest;

import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.enchantment.MagnetHandler;
import com.mentality.customenchants.mixin.ItemEntityPickupDelayAccessor;
import com.mentality.customenchants.service.AdditionalBlockBreakService;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.world.item.enchantment.Enchantment;

/** Executes real server block breaking and loot; no personal worlds or client input required. */
public final class UtilityGameTests implements FabricGameTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void additionalBreakIncludesWorldOrigin(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos zero = BlockPos.ZERO;
        BlockPos neighbor = zero.east();
        BlockPos unbreakable = zero.west();
        level.getChunkAt(zero);
        level.getChunkAt(neighbor);
        level.getChunkAt(unbreakable);
        BlockState oldZero = level.getBlockState(zero);
        BlockState oldNeighbor = level.getBlockState(neighbor);
        BlockState oldUnbreakable = level.getBlockState(unbreakable);
        try (Fixture fixture = create(helper, zero.above(3))) {
            ServerPlayer player = fixture.player;
            ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            level.setBlockAndUpdate(zero, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(neighbor, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(unbreakable, Blocks.BEDROCK.defaultBlockState());
            helper.assertTrue(level.mayInteract(player, zero) && level.mayInteract(player, neighbor),
                    "origin fixture must be a normally interactable position");
            int broken = AdditionalBlockBreakService.destroyPlanned(player, List.of(neighbor, unbreakable, zero, zero));
            helper.assertTrue(broken == 2 && level.getBlockState(zero).isAir() && level.getBlockState(neighbor).isAir(),
                    "valid world origin and neighbor must break exactly once; observed=" + broken);
            helper.assertTrue(level.getBlockState(unbreakable).is(Blocks.BEDROCK), "unbreakable block must stay intact");
            helper.assertTrue(tool.getDamageValue() == 2, "real two-block break must use two durability");
            helper.succeed();
        } finally {
            level.setBlockAndUpdate(zero, oldZero);
            level.setBlockAndUpdate(neighbor, oldNeighbor);
            level.setBlockAndUpdate(unbreakable, oldUnbreakable);
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void autoSmeltScopesPreviewAndActualLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos orePos = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos silkPos = helper.absolutePos(new BlockPos(5, 1, 5));
        try (Fixture fixture = create(helper, orePos.offset(0, 0, 3))) {
            ServerPlayer player = fixture.player;
            ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
            enchant(helper, tool, ModEnchantments.AUTO_SMELT, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            level.setBlockAndUpdate(orePos, Blocks.IRON_ORE.defaultBlockState());
            var preview = Block.getDrops(level.getBlockState(orePos), level, orePos, null, player, tool);
            helper.assertTrue(count(preview, Items.RAW_IRON) == 1 && count(preview, Items.IRON_INGOT) == 0,
                    "pure getDrops query must retain raw loot without actual playerDestroy: " + preview);
            helper.assertTrue(player.gameMode.destroyBlock(orePos), "real ore break must succeed");
            var real = drops(helper, orePos);
            helper.assertTrue(count(real, Items.IRON_INGOT) == 1 && count(real, Items.RAW_IRON) == 0,
                    "actual vanilla loot pipeline must spawn one ingot and no raw duplicate: " + real);
            helper.assertTrue(tool.getDamageValue() == 1, "Auto Smelt must preserve actual mining wear");
            // Silk Touch takes priority even for a forced, command-created combination.
            enchantVanilla(helper, tool, Enchantments.SILK_TOUCH, 1);
            player.setPos(Vec3.atBottomCenterOf(silkPos.above(2)));
            level.setBlockAndUpdate(silkPos, Blocks.IRON_ORE.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(silkPos), "real Silk Touch ore break must succeed");
            var silk = drops(helper, silkPos);
            helper.assertTrue(count(silk, Items.IRON_ORE) == 1 && count(silk, Items.IRON_INGOT) == 0,
                    "Silk Touch must retain the block item instead of smelting it: " + silk);
            helper.assertTrue(tool.getDamageValue() == 2, "second real break adds one wear");
            helper.assertFalse(ModEnchantments.AUTO_SMELT.isCompatibleWith(Enchantments.BLOCK_FORTUNE),
                    "Auto Smelt and Fortune must remain incompatible in ordinary enchanting");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void drillPreservesUnsafeBlocksAndNormalWear(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(3, 3, 3));
        try (Fixture fixture = create(helper, center.above(2))) {
            ServerPlayer player = fixture.player;
            ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
            enchant(helper, tool, ModEnchantments.DRILL, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            player.setXRot(90F);
            player.setYRot(0F);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                level.setBlockAndUpdate(center.offset(dx, 0, dz), Blocks.STONE.defaultBlockState());
            }
            BlockPos bedrock = center.west();
            BlockPos chest = center.east();
            level.setBlockAndUpdate(bedrock, Blocks.BEDROCK.defaultBlockState());
            level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(center), "Drill center must use real vanilla breaking");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                BlockPos pos = center.offset(dx, 0, dz);
                if (!pos.equals(bedrock) && !pos.equals(chest)) {
                    helper.assertTrue(level.getBlockState(pos).isAir(), "safe Drill plane position must break: " + pos);
                }
            }
            helper.assertTrue(level.getBlockState(bedrock).is(Blocks.BEDROCK) && level.getBlockState(chest).is(Blocks.CHEST),
                    "Drill must not destroy unbreakable blocks or block entities");
            helper.assertTrue(tool.getDamageValue() == 7, "real seven-block Drill plane must spend seven durability");
            var collected = level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(2D))
                    .stream().map(ItemEntity::getItem).toList();
            helper.assertTrue(count(collected, Items.COBBLESTONE) == 7, "seven blocks must spawn exactly seven vanilla drops");
            // Shift is an intentionally documented opt-out, not a balance change.
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                level.setBlockAndUpdate(center.offset(dx, 0, dz), Blocks.STONE.defaultBlockState());
            }
            player.setShiftKeyDown(true);
            helper.assertTrue(player.gameMode.destroyBlock(center), "sneaking center break must succeed");
            helper.assertTrue(level.getBlockState(center.north()).is(Blocks.STONE)
                            && level.getBlockState(center.south()).is(Blocks.STONE) && tool.getDamageValue() == 8,
                    "sneaking must preserve adjacent blocks and use only one wear");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void lumberjackUsesNaturalCanopyAndVanillaWear(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(3, 1, 3));
        BlockPos isolated = helper.absolutePos(new BlockPos(6, 1, 6));
        try (Fixture fixture = create(helper, base.offset(2, 0, 0))) {
            ServerPlayer player = fixture.player;
            ItemStack tool = new ItemStack(Items.IRON_AXE);
            enchant(helper, tool, ModEnchantments.LUMBERJACK, 1);
            enchant(helper, tool, ModEnchantments.MAGNET, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            List<BlockPos> logs = List.of(base, base.above(), base.above(2), base.above(3), base.above(2).west());
            for (BlockPos p : logs) level.setBlockAndUpdate(p, Blocks.OAK_LOG.defaultBlockState());
            level.setBlockAndUpdate(base.above(4), Blocks.OAK_LEAVES.defaultBlockState());
            level.setBlockAndUpdate(isolated, Blocks.OAK_LOG.defaultBlockState());
            level.setBlockAndUpdate(isolated.above(), Blocks.OAK_LOG.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(base), "natural tree base must break by real vanilla path");
            helper.assertTrue(logs.stream().allMatch(pos -> level.getBlockState(pos).isAir()), "all five detected logs must break");
            var remainder = level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(5.0D))
                    .stream().map(ItemEntity::getItem).toList();
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG) + count(remainder, Items.OAK_LOG) == 5,
                    "Magnet + Lumberjack must conserve all five drops");
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG) > 0 && tool.getDamageValue() == 5,
                    "linked drops must be picked up and normal wear preserved");
            helper.assertTrue(player.gameMode.destroyBlock(isolated), "isolated log must break normally");
            helper.assertTrue(level.getBlockState(isolated.above()).is(Blocks.OAK_LOG) && tool.getDamageValue() == 6,
                    "isolated non-tree timber must not cause cascading break");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void vegetationReplantsMatureButNotImmatureCrop(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos mature = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos immature = helper.absolutePos(new BlockPos(5, 2, 5));
        Fixture fixture = create(helper, mature.offset(3, 0, 0));
        try {
            ServerPlayer player = fixture.player;
            ItemStack hoe = new ItemStack(Items.IRON_HOE);
            enchant(helper, hoe, ModEnchantments.VEGETATION, 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, hoe);
            CropBlock wheat = (CropBlock) Blocks.WHEAT;
            level.setBlockAndUpdate(mature.below(), Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(immature.below(), Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(mature, wheat.getStateForAge(wheat.getMaxAge()));
            level.setBlockAndUpdate(immature, wheat.getStateForAge(1));
            helper.assertTrue(player.gameMode.destroyBlock(mature) && player.gameMode.destroyBlock(immature),
                    "real mature and immature crop harvest must succeed");
            helper.runAfterDelay(3, () -> {
                try {
                    helper.assertTrue(level.getBlockState(mature).is(Blocks.WHEAT)
                                    && level.getBlockState(mature).equals(wheat.getStateForAge(0)),
                            "default level III must replant the mature crop at age zero");
                    helper.assertTrue(level.getBlockState(immature).isAir(), "immature crop must not be replanted");
                    helper.assertFalse(player.gameMode.destroyBlock(mature), "recent seedling protection must cancel rapid rebreaking");
                    helper.succeed();
                } finally { fixture.close(); }
            });
        } catch (Throwable ex) {
            fixture.close();
            throw ex;
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void magnetLeavesUnlinkedDelayedItemsAndPicksActualDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        Fixture fixture = create(helper, at);
        try {
            ServerPlayer player = fixture.player;
            ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
            enchant(helper, pickaxe, ModEnchantments.MAGNET, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
            BlockPos ore = at.east();
            level.setBlockAndUpdate(ore, Blocks.STONE.defaultBlockState());
            ItemEntity existing = delayedItem(helper, at, Items.CARROT);
            helper.assertTrue(player.gameMode.destroyBlock(ore), "real magnet mining fixture must break a block");
            helper.assertTrue(player.getInventory().countItem(Items.COBBLESTONE) == 1,
                    "genuine linked block drop must be picked up despite initial vanilla delay");
            // This entity is spawned after real destroyBlock completed; it has no drop context.
            ItemEntity unrelated = delayedItem(helper, at, Items.APPLE);
            helper.assertTrue(unrelated.distanceToSqr(player) > 4 && unrelated.distanceToSqr(player) < 25,
                    "unlinked item must be outside vanilla touch range, inside default magnet radius");
            helper.runAfterDelay(3, () -> {
                try {
                    int delay = ((ItemEntityPickupDelayAccessor) unrelated).customEnchants$getPickupDelay();
                    int apples = player.getInventory().countItem(Items.APPLE);
                    System.out.printf("CE_MAGNET_PROVENANCE unrelatedRemoved=%b unrelatedDelay=%d apples=%d genuineCobble=%d%n",
                            unrelated.isRemoved(), delay, apples, player.getInventory().countItem(Items.COBBLESTONE));
                    helper.assertTrue(!existing.isRemoved() && player.getInventory().countItem(Items.CARROT) == 0,
                            "pre-existing delayed item must stay uncollected");
                    helper.assertTrue(!unrelated.isRemoved() && delay > 190 && apples == 0,
                            "unrelated delayed item spawned after the break is not a linked drop; it must stay protected");
                    helper.succeed();
                } finally { fixture.close(); }
            });
        } catch (Throwable ex) {
            fixture.close();
            throw ex;
        }
    }

    private static ItemEntity delayedItem(GameTestHelper helper, BlockPos at, net.minecraft.world.item.Item item) {
        var level = helper.getLevel();
        ItemEntity entity = new ItemEntity(level, at.getX() + 0.5D, at.getY() + 1.0D, at.getZ() + 3.5D,
                new ItemStack(item));
        entity.setPickUpDelay(200);
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(entity);
        return entity;
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void magnetFullInventoryPreservesUncollectedDropAndDelay(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(3, 1, 3));
        try (Fixture fixture = create(helper, at)) {
            ServerPlayer player = fixture.player;
            for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
            enchant(helper, pickaxe, ModEnchantments.MAGNET, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
            BlockPos ore = at.east();
            level.setBlockAndUpdate(ore, Blocks.STONE.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(ore), "real magnet mining fixture must break a block");
            var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(ore).inflate(1.0D))
                    .stream().filter(entity -> entity.getItem().is(Items.COBBLESTONE)).toList();
            helper.assertTrue(items.size() == 1 && items.get(0).getItem().getCount() == 1
                            && player.getInventory().countItem(Items.COBBLESTONE) == 0,
                    "full inventory must conserve the genuine drop in the world");
            helper.assertTrue(((ItemEntityPickupDelayAccessor) items.get(0)).customEnchants$getPickupDelay() > 0,
                    "uncollected genuine drop must retain its normal pickup delay");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void autoSmeltAndMagnetTransferExactlyOneIngot(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(3, 1, 3));
        try (Fixture fixture = create(helper, at)) {
            ServerPlayer player = fixture.player;
            ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
            enchant(helper, tool, ModEnchantments.AUTO_SMELT, 1);
            enchant(helper, tool, ModEnchantments.MAGNET, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            BlockPos ore = at.east();
            level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
            var preview = Block.getDrops(level.getBlockState(ore), level, ore, null, player, tool);
            helper.assertTrue(count(preview, Items.RAW_IRON) == 1,
                    "pure loot query must stay raw even with Magnet also present");
            helper.assertTrue(player.gameMode.destroyBlock(ore), "combined real ore mining must succeed");
            helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 1
                            && player.getInventory().countItem(Items.RAW_IRON) == 0,
                    "scoped Auto Smelt plus exact Magnet pickup must insert one ingot and no raw iron");
            var remaining = drops(helper, ore);
            helper.assertTrue(count(remaining, Items.IRON_INGOT) == 0 && count(remaining, Items.RAW_IRON) == 0
                            && tool.getDamageValue() == 1,
                    "combined pickup must leave no duplicate and preserve normal tool wear");
            helper.succeed();
        }
    }

    private static List<ItemStack> drops(GameTestHelper helper, BlockPos center) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(1.0D))
                .stream().map(ItemEntity::getItem).toList();
    }

    private static int count(List<ItemStack> stacks, net.minecraft.world.item.Item item) {
        return stacks.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void enchant(GameTestHelper helper, ItemStack stack, Enchantment enchantment, int n) {
        stack.enchant(enchantment, n);
    }
    private static void enchantVanilla(GameTestHelper helper, ItemStack stack, Enchantment enchantment, int n) {
        stack.enchant(enchantment, n);
    }

    private static Fixture create(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        UUID uuid = UUID.randomUUID();
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(uuid, "ce-util-" + uuid.toString().substring(0, 8)));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        level.getServer().getPlayerList().placeNewPlayer(connection, player);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(pos));
        helper.assertTrue(player.isAlive() && !player.isCreative() && !player.isSpectator(), "real survival fixture required");
        return new Fixture(player);
    }

    private record Fixture(ServerPlayer player) implements AutoCloseable {
        @Override public void close() {
            MagnetHandler.clear(player.getUUID());
            player.getServer().getPlayerList().remove(player);
        }
    }
}
