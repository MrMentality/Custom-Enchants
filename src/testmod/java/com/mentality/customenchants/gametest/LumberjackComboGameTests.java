package com.mentality.customenchants.gametest;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.MagnetHandler;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.mixin.ItemEntityPickupDelayAccessor;
import com.mentality.customenchants.magnet.MagnetBreakDropContext;
import com.mentality.customenchants.service.AdditionalBlockBreakService;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Real native block-breaking regressions on a tall two-by-two branched tree. */
public final class LumberjackComboGameTests implements FabricGameTest {
    private static final int HEIGHT = 9;
    private static final BlockState NATURAL = Blocks.OAK_LEAVES.defaultBlockState()
            .setValue(LeavesBlock.DISTANCE, 1).setValue(LeavesBlock.PERSISTENT, false);
    private static final BlockState PERSISTENT = NATURAL.setValue(LeavesBlock.PERSISTENT, true);

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void tallTreeCollectsEveryProvenSecondaryLog(GameTestHelper helper) {
        Tree tree = tree(helper);
        Fixture fixture = create(helper, tree.base.west(2));
        try {
            ServerPlayer player = fixture.player;
            ItemStack axe = axe(2, true);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            helper.assertTrue(tree.logs.size() - 1 <= ModConfig.get().lumberjackMaxBlocksL2,
                    "tall tree fixture must fit configured successful secondary cap");
            helper.assertTrue(tree.logs.stream().anyMatch(pos -> Vec3.atCenterOf(pos).distanceToSqr(player.position()) > 25D),
                    "fixture must contain native log positions beyond default Magnet radius");
            BlockPos farLog = tree.base.above(HEIGHT - 1);
            ItemEntity unrelated = new ItemEntity(helper.getLevel(), farLog.getX() + 0.5D, farLog.getY() + 0.5D,
                    farLog.getZ() + 0.5D, new ItemStack(Items.DIAMOND));
            // Ready for normal pickup, but outside normal radius and never linked to this break.
            unrelated.setPickUpDelay(0);
            unrelated.setNoGravity(true);
            helper.getLevel().addFreshEntity(unrelated);
            helper.assertTrue(player.gameMode.destroyBlock(tree.base), "native primary log break must succeed");
            int removed = removed(helper, tree);
            int inventory = player.getInventory().countItem(Items.OAK_LOG);
            List<ItemEntity> drops = logDrops(helper, tree);
            int world = dropCount(drops);
            int far = drops.stream().filter(item -> item.distanceToSqr(player) > 25D)
                    .mapToInt(item -> item.getItem().getCount()).sum();
            System.out.printf("CE_LUMBERJACK_MAGNET mc=1.20.1 scenario=tall removed=%d inventory=%d world=%d far=%d wear=%d%n",
                    removed, inventory, world, far, axe.getDamageValue());
            helper.assertTrue(removed == tree.logs.size() && inventory + world == removed
                            && axe.getDamageValue() == removed,
                    "all logs must break once, preserve all drops and ordinary wear");
            helper.assertTrue(inventory == removed && world == 0,
                    "all proven successful secondary log drops must be collected despite canopy distance");
            helper.assertTrue(!unrelated.isRemoved() && player.getInventory().countItem(Items.DIAMOND) == 0,
                    "unrelated ready item in exact felled canopy cell must not be captured");
            helper.runAfterDelay(3, () -> {
                try {
                    helper.assertTrue(!unrelated.isRemoved() && player.getInventory().countItem(Items.DIAMOND)==0
                                    && player.getInventory().countItem(Items.OAK_LOG)==removed,
                            "normal delayed fallback must not expand the exceptional radius to unrelated ready items");
                    helper.succeed();
                } finally { fixture.close(); }
            });
        } catch(Throwable ex) { fixture.close(); throw ex; }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void tallTreePartialInventoryConservesRemainders(GameTestHelper helper) {
        overflow(helper, 60, 4);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void tallTreeFullInventoryConservesRemainders(GameTestHelper helper) {
        overflow(helper, 0, 0);
    }

    private static void overflow(GameTestHelper helper, int existing, int available) {
        Tree tree = tree(helper);
        try (Fixture fixture = create(helper, tree.base.west(2))) {
            ServerPlayer player = fixture.player;
            for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            if (existing > 0) player.getInventory().setItem(1, new ItemStack(Items.OAK_LOG, existing));
            ItemStack axe = axe(2, true);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            helper.assertTrue(player.gameMode.destroyBlock(tree.base), "real overflow tree break must succeed");
            List<ItemEntity> remainder = logDrops(helper, tree);
            int removed = removed(helper, tree), world = dropCount(remainder);
            int picked = player.getInventory().countItem(Items.OAK_LOG) - existing;
            helper.assertTrue(removed == tree.logs.size() && axe.getDamageValue() == removed,
                    "inventory capacity must not change actual felling or wear");
            helper.assertTrue(picked == available && picked + world == removed,
                    "partial/full capacity must conserve all native drops without duplicates");
            helper.assertTrue(remainder.stream().allMatch(item -> ((ItemEntityPickupDelayAccessor) item)
                            .customEnchants$getPickupDelay() > 0), "overflow must preserve native pickup delay");
            System.out.printf("CE_LUMBERJACK_MAGNET mc=1.20.1 scenario=overflow available=%d removed=%d picked=%d world=%d wear=%d%n",
                    available, removed, picked, world, axe.getDamageValue());
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void ordinaryAndGenericBreaksRetainRadius(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        try (Fixture fixture = create(helper, at)) {
            ServerPlayer player = fixture.player;
            ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
            pickaxe.enchant(ModEnchantments.MAGNET, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
            BlockPos far = at.offset(5, 0, 5), extra = far.above();
            level.setBlockAndUpdate(far, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(extra, Blocks.STONE.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(far), "native ordinary far fixture must break");
            helper.assertTrue(AdditionalBlockBreakService.destroyPlanned(player, List.of(extra)) == 1,
                    "generic extra break used by Drill must also succeed");
            int remaining = count(worldItems(helper,List.of(far,extra)),Items.COBBLESTONE);
            helper.assertTrue(player.getInventory().countItem(Items.COBBLESTONE) == 0 && remaining == 2,
                    "ordinary and non-Lumberjack additional drops must retain Magnet radius");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void primaryRadiusAndConfiguredCapStayUnchanged(GameTestHelper helper) {
        Tree tree = tree(helper);
        int originalRadius = ModConfig.get().magnetRadius;
        try (Fixture fixture = create(helper, tree.base.west(2))) {
            ServerPlayer player = fixture.player;
            ModConfig.get().magnetRadius = 1;
            ItemStack axe = axe(1, true);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            int cap = ModConfig.get().lumberjackMaxBlocksL1;
            helper.assertTrue(cap == 16, "level-I fixture requires unchanged default additional cap");
            helper.assertTrue(player.gameMode.destroyBlock(tree.base), "native capped tree must break");
            int removed = removed(helper, tree), world = dropCount(logDrops(helper, tree));
            int picked = player.getInventory().countItem(Items.OAK_LOG);
            helper.assertTrue(removed == cap + 1 && picked == cap && world == 1 && axe.getDamageValue() == removed,
                    "only successful secondary drops bypass radius; primary remains ordinary and cap counts additional logs");
            helper.assertTrue(helper.getLevel().getBlockState(tree.base.above(HEIGHT-1)).is(Blocks.OAK_LOG)
                            && helper.getLevel().getBlockState(tree.base.above(HEIGHT)).is(Blocks.OAK_LEAVES),
                    "unremoved upper logs and their supported natural crown must survive capped harvest");
            System.out.printf("CE_LUMBERJACK_MAGNET mc=1.20.1 scenario=cap radius=1 removed=%d picked=%d world=%d wear=%d%n",
                    removed,picked,world,axe.getDamageValue());
            helper.succeed();
        } finally { ModConfig.get().magnetRadius = originalRadius; }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void exhaustedAxeStopsSecondaryFellingAndPreservesSupports(GameTestHelper helper) {
        Tree tree = tree(helper);
        try (Fixture fixture = create(helper, tree.base.west(2))) {
            ServerPlayer player = fixture.player;
            ItemStack axe = axe(2, true);
            axe.setDamageValue(axe.getMaxDamage() - 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            helper.assertTrue(player.gameMode.destroyBlock(tree.base), "primary near-broken axe break must succeed");
            int removed=removed(helper,tree), inv=player.getInventory().countItem(Items.OAK_LOG), world=dropCount(logDrops(helper,tree));
            System.out.printf("CE_LUMBERJACK_MAGNET mc=1.20.1 scenario=exhaustion removed=%d picked=%d world=%d axeBroken=%b hand=%s%n",
                    removed,inv,world,axe.isEmpty(),player.getMainHandItem());
            helper.assertTrue(removed == 3 && inv + world == 3 && axe.isEmpty()
                            && !player.getMainHandItem().is(Items.IRON_AXE),
                    "three remaining durability must permit exactly three actual blocks and preserve all drops");
            helper.assertTrue(helper.getLevel().getBlockState(tree.base.above(HEIGHT-1)).is(Blocks.OAK_LOG)
                            && helper.getLevel().getBlockState(tree.base.above(HEIGHT)).is(Blocks.OAK_LEAVES),
                    "tool exhaustion must not remove supported canopy");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void singleDurabilityPrimaryCannotFellOrAccelerateLeaf(GameTestHelper helper) {
        Tree tree=tree(helper);
        try (Fixture fixture=create(helper,tree.base.west(2))) {
            ServerPlayer player=fixture.player;
            ItemStack axe=axe(2,true);
            axe.setDamageValue(axe.getMaxDamage()-1);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            BlockPos detachedAfterPrimary=tree.base.west();
            helper.getLevel().setBlockAndUpdate(detachedAfterPrimary,NATURAL);
            helper.assertTrue(player.gameMode.destroyBlock(tree.base),"last-durability primary log must use vanilla break");
            int removed=removed(helper,tree), inv=player.getInventory().countItem(Items.OAK_LOG), world=dropCount(logDrops(helper,tree));
            helper.assertTrue(removed==1 && inv+world==1 && axe.isEmpty()
                            && !player.getMainHandItem().is(Items.IRON_AXE),
                    "primary's final durability must be spent before considering any secondary felling");
            helper.assertTrue(helper.getLevel().getBlockState(detachedAfterPrimary).is(Blocks.OAK_LEAVES),
                    "ordinary single-log harvest with broken axe must not accelerate leaf decay");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void detachedLeavesDecayWithNativePhysicalLootAndKeepSupports(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(3, 1, 3));
        Fixture fixture = create(helper, base.offset(0,0,-2));
        try {
            ServerPlayer player = fixture.player;
            ItemStack axe = axe(1,true);
            axe.enchant(Enchantments.SILK_TOUCH, 1); // Must not affect no-tool native leaf decay.
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            for(int y=0;y<5;y++) level.setBlockAndUpdate(base.above(y),Blocks.OAK_LOG.defaultBlockState());
            BlockPos peak=base.above(4);
            List<BlockPos> detached=List.of(peak.west(),peak.west(2),peak.west().above(),peak.west(2).above(),
                    peak.west().above(2),peak.west(2).above(2));
            for(BlockPos pos:detached) level.setBlockAndUpdate(pos,NATURAL);
            BlockPos placed=peak.north();
            level.setBlockAndUpdate(placed,PERSISTENT);
            List<BlockPos> supported=new ArrayList<>();
            for(int y=0;y<6;y++) {
                BlockPos leaf=peak.east().above(y); supported.add(leaf);
                level.setBlockAndUpdate(leaf,NATURAL.setValue(LeavesBlock.DISTANCE,7)); // stale on purpose
            }
            BlockPos surviving=peak.east().above(6);
            level.setBlockAndUpdate(surviving,Blocks.OAK_LOG.defaultBlockState());
            BlockPos unrelated=peak.south(3).east(3);
            level.setBlockAndUpdate(unrelated,NATURAL.setValue(LeavesBlock.DISTANCE,7));

            // Determine a positive native no-tool loot oracle from the dedicated vanilla
            // loot-table random sequence only. Never rerun a product test for a random PASS.
            var sequence=level.getRandomSequence(new ResourceLocation("minecraft","blocks/oak_leaves"));
            long seed=0; Map<Item,Integer> expected=Map.of();
            BlockState decay=NATURAL.setValue(LeavesBlock.DISTANCE,7);
            for(int i=0;i<128;i++) {
                seed=i*0x9E3779B97F4A7C15L;
                sequence.setSeed(seed);
                Map<Item,Integer> preview=new HashMap<>();
                for(BlockPos pos:detached) for(ItemStack stack:Block.getDrops(decay,level,pos,null)) {
                    preview.merge(stack.getItem(),stack.getCount(),Integer::sum);
                }
                if(!preview.isEmpty()) { expected=preview; break; }
            }
            helper.assertTrue(!expected.isEmpty(),"native loot fixture must have a positive deterministic roll");
            sequence.setSeed(seed);
            try(var outer=MagnetBreakDropContext.open(level,player,base,axe)) {
                helper.assertTrue(player.gameMode.destroyBlock(base),"actual Lumberjack with native leaf decay must succeed");
            }
            helper.assertTrue(detached.stream().allMatch(pos->level.getBlockState(pos).isAir()),
                    "all unsupported natural leaves should decay immediately");
            helper.assertTrue(supported.stream().allMatch(pos->level.getBlockState(pos).is(Blocks.OAK_LEAVES))
                            && level.getBlockState(surviving).is(Blocks.OAK_LOG),
                    "surviving support path of six leaves must remain even with stale stored distances");
            helper.assertTrue(level.getBlockState(placed).is(Blocks.OAK_LEAVES)
                            && level.getBlockState(placed).getValue(LeavesBlock.PERSISTENT)
                            && level.getBlockState(unrelated).is(Blocks.OAK_LEAVES),
                    "persistent and unrelated leaves must remain");
            Map<Item,Integer> actual=new HashMap<>();
            List<ItemEntity> loot=worldItems(helper,detached);
            for(ItemEntity item:loot) actual.merge(item.getItem().getItem(),item.getItem().getCount(),Integer::sum);
            helper.assertTrue(actual.equals(expected),"physical decay loot must match exact native oracle: expected="+expected+" actual="+actual);
            helper.assertTrue(expected.keySet().stream().allMatch(item->player.getInventory().countItem(item)==0)
                            && player.getInventory().countItem(Items.OAK_LEAVES)==0
                            && player.getInventory().countItem(Items.OAK_LOG)==5 && axe.getDamageValue()==5,
                    "natural leaf decay must not use axe Silk Touch, Magnet or extra wear");
            helper.assertTrue(loot.stream().allMatch(item->((ItemEntityPickupDelayAccessor)item).customEnchants$getPickupDelay()>0),
                    "native falling leaf loot must retain pickup delay");
            Map<Item,Integer> expectedLoot=Map.copyOf(expected);
            helper.runAfterDelay(3,()->{
                try {
                    helper.assertTrue(expectedLoot.keySet().stream().allMatch(item->player.getInventory().countItem(item)==0),
                            "old radius-respecting one-tick fallback must not vacuum delayed leaf loot");
                    Map<Item,Integer> after=new HashMap<>();
                    AABB aroundLeaves = new AABB(Vec3.atLowerCornerOf(peak.west(3).below(2)), Vec3.atLowerCornerOf(peak.above(5).east(2).south(2))).inflate(2D);
                    for (ItemEntity item:level.getEntitiesOfClass(ItemEntity.class, aroundLeaves)) {
                        if (expectedLoot.containsKey(item.getItem().getItem())) {
                            after.merge(item.getItem().getItem(), item.getItem().getCount(), Integer::sum);
                        }
                    }
                    helper.assertTrue(after.equals(expectedLoot),
                            "physical native leaf loot must be conserved after the old fallback window");
                    System.out.printf("CE_LUMBERJACK_DECAY mc=1.20.1 removedLeaves=%d preservedSupported=%d physicalLoot=%s%n",detached.size(),supported.size(),actual);
                    helper.succeed();
                } finally { fixture.close(); }
            });
        } catch(Throwable ex) { fixture.close(); throw ex; }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void plannedSecondaryReplacementsCannotReceiveClaim(GameTestHelper helper) {
        var level=helper.getLevel();
        BlockPos at=helper.absolutePos(new BlockPos(1,1,1));
        try(Fixture fixture=create(helper,at)) {
            ServerPlayer player=fixture.player;
            ItemStack axe=axe(1,true);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            BlockPos real=at.offset(5,0,5), changedLog=real.above(), changedBlock=changedLog.above();
            // All three positions were planned as oak; simulate an earlier callback replacing
            // two before this actual batch invocation. Only the current matching log qualifies.
            level.setBlockAndUpdate(real,Blocks.OAK_LOG.defaultBlockState());
            level.setBlockAndUpdate(changedLog,Blocks.BIRCH_LOG.defaultBlockState());
            level.setBlockAndUpdate(changedBlock,Blocks.STONE.defaultBlockState());
            var removed=AdditionalBlockBreakService.destroyLumberjackPlanned(player,
                    List.of(changedLog,changedBlock,real),Blocks.OAK_LOG);
            helper.assertTrue(removed.equals(List.of(real)) && level.getBlockState(real).isAir()
                            && level.getBlockState(changedLog).is(Blocks.BIRCH_LOG)
                            && level.getBlockState(changedBlock).is(Blocks.STONE),
                    "planned replacements cannot be destroyed or become removed-log decay seeds");
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG)==1
                            && player.getInventory().countItem(Items.BIRCH_LOG)==0 && axe.getDamageValue()==1,
                    "only exact real oak log can grant linked distant pickup and wear");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void canceledPrimaryAndSecondaryLeaveNoStaleClaimOrDecay(GameTestHelper helper) {
        Tree tree=tree(helper);
        try (Fixture fixture=create(helper,tree.base.west(2))) {
            ServerPlayer player=fixture.player;
            UUID playerId=player.getUUID();
            BlockPos deniedTop=tree.base.above(HEIGHT-1);
            BlockPos supportedCrown=tree.base.above(HEIGHT);
            AtomicBoolean active=new AtomicBoolean(true), denyRoot=new AtomicBoolean(true);
            // Test-only listener becomes permanently inert after this fixture; no other
            // player's events or positions are touched. This is the actual Fabric cancel path.
            PlayerBlockBreakEvents.BEFORE.register((world, actor, pos, state, entity) ->
                    !active.get() || !actor.getUUID().equals(playerId)
                            || !(pos.equals(deniedTop) || (denyRoot.get() && pos.equals(tree.base))));
            try {
                ItemStack axe=axe(2,true);
                player.setItemInHand(InteractionHand.MAIN_HAND,axe);
                helper.assertFalse(player.gameMode.destroyBlock(tree.base),"real Fabric BEFORE must cancel primary");
                helper.assertTrue(removed(helper,tree)==0 && axe.getDamageValue()==0
                                && player.getInventory().countItem(Items.OAK_LOG)==0 && dropCount(logDrops(helper,tree))==0
                                && helper.getLevel().getBlockState(supportedCrown).is(Blocks.OAK_LEAVES),
                        "canceled primary must neither fell nor accelerate leaf decay");
                denyRoot.set(false);
                helper.assertTrue(player.gameMode.destroyBlock(tree.base),"same primary must succeed when cancellation is lifted");
                int removed=removed(helper,tree), inv=player.getInventory().countItem(Items.OAK_LOG), world=dropCount(logDrops(helper,tree));
                helper.assertTrue(removed==tree.logs.size()-1 && inv==removed && world==0 && axe.getDamageValue()==removed,
                        "canceled secondary must have no drop/wear and legitimate others still fell");
                helper.assertTrue(helper.getLevel().getBlockState(deniedTop).is(Blocks.OAK_LOG)
                                && helper.getLevel().getBlockState(supportedCrown).is(Blocks.OAK_LEAVES),
                        "canceled top log must remain physical live support for its crown");
                System.out.printf("CE_LUMBERJACK_MAGNET mc=1.20.1 scenario=canceled roots=0 removed=%d picked=%d world=%d wear=%d%n",removed,inv,world,axe.getDamageValue());
                helper.succeed();
            } finally { active.set(false); }
        }
    }

    private static List<ItemEntity> worldItems(GameTestHelper helper,List<BlockPos> cells) {
        Map<UUID,ItemEntity> drops=new HashMap<>();
        for(BlockPos pos:cells) for(ItemEntity item:helper.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos))) {
            drops.put(item.getUUID(),item);
        }
        return List.copyOf(drops.values());
    }

    private static int count(List<ItemEntity> items,Item type) {
        return items.stream().filter(item->item.getItem().is(type)).mapToInt(item->item.getItem().getCount()).sum();
    }

    private static Tree tree(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(3, 1, 3));
        // Load the small fixture halo explicitly; production must not load chunks itself.
        for (int dx : new int[]{-8, 8}) for (int dz : new int[]{-8, 8}) {
            level.getChunkAt(base.offset(dx, 0, dz));
        }
        List<BlockPos> logs = new ArrayList<>();
        for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            logs.add(base.offset(x, y, z));
        }
        logs.add(base.offset(-1, HEIGHT - 2, 0));
        logs.add(base.offset(-1, HEIGHT - 1, 0));
        logs.add(base.offset(2, HEIGHT - 1, 1));
        for (BlockPos pos : logs) level.setBlockAndUpdate(pos, Blocks.OAK_LOG.defaultBlockState());
        level.setBlockAndUpdate(base.above(HEIGHT), Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(LeavesBlock.DISTANCE, 1).setValue(LeavesBlock.PERSISTENT, false));
        return new Tree(base, List.copyOf(logs), new AABB(Vec3.atLowerCornerOf(base.offset(-2, -1, -2)), Vec3.atLowerCornerOf(base.offset(4, HEIGHT + 2, 4))));
    }

    private static int removed(GameTestHelper helper, Tree tree) {
        return (int) tree.logs.stream().filter(pos -> helper.getLevel().getBlockState(pos).isAir()).count();
    }

    private static List<ItemEntity> logDrops(GameTestHelper helper, Tree tree) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, tree.area).stream()
                .filter(item -> item.getItem().is(Items.OAK_LOG)).toList();
    }

    private static int dropCount(List<ItemEntity> drops) {
        return drops.stream().mapToInt(item -> item.getItem().getCount()).sum();
    }

    private static ItemStack axe(int level, boolean magnet) {
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        axe.enchant(ModEnchantments.LUMBERJACK, level);
        if (magnet) axe.enchant(ModEnchantments.MAGNET, 1);
        return axe;
    }

    private static Fixture create(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        UUID uuid = UUID.randomUUID();
        ServerPlayer player = GameTestCompat.createPlayer(level.getServer(), level,
                new GameProfile(uuid, "ce-tree-" + uuid.toString().substring(0, 8)));
        GameTestCompat.placePlayer(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(pos));
        helper.assertTrue(player.isAlive() && !player.isCreative() && !player.isSpectator(), "real survival fixture required");
        return new Fixture(player);
    }

    private record Fixture(ServerPlayer player) implements AutoCloseable {
        @Override public void close() {
            MagnetHandler.clear(player.getUUID());
            GameTestCompat.removePlayer(player);
        }
    }
    private record Tree(BlockPos base, List<BlockPos> logs, AABB area) { }
}
