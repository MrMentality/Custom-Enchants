package com.mentality.customenchants.gametest;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.magnet.MagnetBreakDropContext;
import com.mentality.customenchants.mixin.ItemEntityPickupDelayAccessor;
import com.mentality.customenchants.service.AdditionalBlockBreakService;
import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LumberjackMagnetGameTests {
    private static final int TALL_LOGS = 12;
    private static final BlockState NATURAL = Blocks.OAK_LEAVES.defaultBlockState()
            .setValue(LeavesBlock.PERSISTENT, false).setValue(LeavesBlock.DISTANCE, 1);
    private static final BlockState PERSISTENT = NATURAL.setValue(LeavesBlock.PERSISTENT, true);

    @GameTest(maxTicks = 100)
    public void tallTreeCollectsEveryLinkedLogOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(4, 1, 4));
        try (Fixture fixture = create(helper, base.offset(2, 0, 0))) {
            ServerPlayer player = fixture.player();
            ItemStack axe = axe(helper);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            var logs = trunk(level, base, TALL_LOGS);
            BlockPos peak = logs.get(logs.size() - 1);
            level.setBlockAndUpdate(peak.above(), PERSISTENT);
            helper.assertTrue(Vec3.atCenterOf(peak).distanceToSqr(player.position()) > 25.0,
                    "tall log must be beyond the default Magnet radius");
            ItemEntity unrelated = new ItemEntity(level, peak.getX() + 0.5D, peak.getY() + 0.5D, peak.getZ() + 0.5D,
                    new ItemStack(Items.APPLE));
            unrelated.setPickUpDelay(200);
            unrelated.setNoGravity(true);
            level.addFreshEntity(unrelated);
            helper.assertTrue(player.gameMode.destroyBlock(base), "real tree-root harvest must succeed");
            helper.assertTrue(logs.stream().allMatch(pos -> level.getBlockState(pos).isAir()), "entire tall trunk must break");
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG) == TALL_LOGS,
                    "only linked Lumberjack drops must extend beyond radius, actual="+player.getInventory().countItem(Items.OAK_LOG));
            helper.assertTrue(count(worldItems(level, logs), Items.OAK_LOG) == 0 && axe.getDamageValue() == TALL_LOGS,
                    "all logs accounted for, one native durability per log");
            helper.assertTrue(!unrelated.isRemoved() && player.getInventory().countItem(Items.APPLE) == 0
                            && ((ItemEntityPickupDelayAccessor) unrelated).customEnchants$getPickupDelay() == 200,
                    "unrelated preexisting item in a felled log's exact cell must not be captured");
            // Ordinary and the generic additional-break service (used by Drill) still obey radius.
            ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
            enchant(helper, pickaxe, ModEnchantments.MAGNET, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
            BlockPos far = base.offset(9, 0, 0), extra = far.above();
            level.setBlockAndUpdate(far, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(extra, Blocks.STONE.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(far), "ordinary far fixture must use native break path");
            helper.assertTrue(AdditionalBlockBreakService.destroyPlanned(player, List.of(extra)) == 1,
                    "generic extra-break path must still succeed");
            helper.assertTrue(player.getInventory().countItem(Items.COBBLESTONE)==0
                            && count(worldItems(level,List.of(far,extra)),Items.COBBLESTONE)==2,
                    "non-Lumberjack drop paths must retain the ordinary Magnet radius");
            helper.succeed();
        }
    }

    @GameTest(maxTicks = 100)
    public void tallTreeOverflowKeepsEveryRemainderAndOriginalDelay(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(4, 1, 4));
        try (Fixture fixture = create(helper, base.offset(2, 0, 0))) {
            ServerPlayer player = fixture.player();
            for (int i=0;i<36;i++) player.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
            player.getInventory().setItem(1,new ItemStack(Items.OAK_LOG,63));
            ItemStack axe = axe(helper);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            var logs=trunk(level,base,TALL_LOGS);
            level.setBlockAndUpdate(logs.get(logs.size()-1).above(),PERSISTENT);
            helper.assertTrue(player.gameMode.destroyBlock(base),"real overflow tree break must succeed");
            helper.assertTrue(logs.stream().allMatch(pos->level.getBlockState(pos).isAir()) && axe.getDamageValue()==TALL_LOGS,
                    "full inventory must not truncate legitimate Lumberjack breaking/wear");
            List<ItemEntity> remainder=worldItems(level,logs).stream().filter(e->e.getItem().is(Items.OAK_LOG)).toList();
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG)==64
                            && count(remainder,Items.OAK_LOG)==TALL_LOGS-1,
                    "near/far overflow must conserve all logs, physical remainder="+count(remainder,Items.OAK_LOG));
            helper.assertTrue(remainder.stream().allMatch(e->((ItemEntityPickupDelayAccessor)e).customEnchants$getPickupDelay()>0),
                    "not-collected remainder must retain vanilla pickup delay");
            helper.succeed();
        }
    }

    @GameTest(maxTicks = 100)
    public void detachedLeavesDecayWithNativeLootAndKeepSupportedPlacedLeaves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(8, 1, 8));
        try (Fixture fixture = create(helper, base.offset(0, 0, -2))) {
            ServerPlayer player=fixture.player();
            ItemStack axe=axe(helper);
            // Silk Touch on the axe must NOT be used by native natural leaf decay.
            axe.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH),1);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            var logs=trunk(level,base,5);
            BlockPos peak=logs.get(logs.size()-1);
            List<BlockPos> detached=List.of(peak.west(),peak.west(2),peak.west(3),peak.west(4),peak.above(),peak.above(2));
            for(BlockPos p:detached) level.setBlockAndUpdate(p,NATURAL);
            BlockPos placed=peak.north();
            level.setBlockAndUpdate(placed,PERSISTENT);
            List<BlockPos> supported=new ArrayList<>();
            for(int i=1;i<=6;i++) {
                BlockPos leaf=peak.east(i); supported.add(leaf);
                // The stored state is deliberately stale. Actual surviving log connectivity wins.
                level.setBlockAndUpdate(leaf,NATURAL.setValue(LeavesBlock.DISTANCE,7));
            }
            BlockPos surviving=peak.east(7);
            level.setBlockAndUpdate(surviving,Blocks.OAK_LOG.defaultBlockState());
            BlockPos unrelated=peak.south(7);
            level.setBlockAndUpdate(unrelated,NATURAL.setValue(LeavesBlock.DISTANCE,7));

            // Capture an exact, positive vanilla no-tool loot oracle for this count of leaves.
            // Deterministic seed search only reads the native loot table; it never retries a product test.
            var sequence=level.getRandomSequence(Identifier.withDefaultNamespace("blocks/oak_leaves"));
            long seed=0; Map<Item,Integer> expected=Map.of();
            BlockState decay=NATURAL.setValue(LeavesBlock.DISTANCE,7);
            for (int i=0;i<128;i++) {
                seed=i*0x9E3779B97F4A7C15L;
                sequence.setSeed(seed);
                Map<Item,Integer> preview=new HashMap<>();
                for (BlockPos p:detached) for (ItemStack stack:Block.getDrops(decay,level,p,null)) {
                    preview.merge(stack.getItem(),stack.getCount(),Integer::sum);
                }
                if (!preview.isEmpty()) { expected=preview; break; }
            }
            helper.assertTrue(!expected.isEmpty(),"native loot fixture must have a positive deterministic roll");
            sequence.setSeed(seed);
            // Simulate an outer break scope. Leaf decay must still leave physical drops.
            try (MagnetBreakDropContext.Scope outer=MagnetBreakDropContext.open(level,player,base,axe,Blocks.STONE.defaultBlockState())) {
                helper.assertTrue(player.gameMode.destroyBlock(base), "actual Lumberjack with native leaf decay must succeed");
            }
            helper.assertTrue(detached.stream().allMatch(p->level.getBlockState(p).isAir()),
                    "all and only unsupported linked natural leaves should decay immediately");
            helper.assertTrue(supported.stream().allMatch(p->level.getBlockState(p).is(Blocks.OAK_LEAVES))
                            && level.getBlockState(surviving).is(Blocks.OAK_LOG),
                    "surviving neighbor log and leaves with live support <=6 must remain");
            helper.assertTrue(level.getBlockState(placed).is(Blocks.OAK_LEAVES)
                            && level.getBlockState(placed).getValue(LeavesBlock.PERSISTENT)
                            && level.getBlockState(unrelated).is(Blocks.OAK_LEAVES),
                    "persistent and unrelated leaves must remain");
            Map<Item,Integer> actual=new HashMap<>();
            for(ItemEntity item:worldItems(level,detached)) actual.merge(item.getItem().getItem(),item.getItem().getCount(),Integer::sum);
            helper.assertTrue(actual.equals(expected),"physical decay loot must match exact native no-tool loot oracle: expected="+expected+" actual="+actual);
            helper.assertTrue(expected.keySet().stream().allMatch(i->player.getInventory().countItem(i)==0)
                            && player.getInventory().countItem(Items.OAK_LEAVES)==0
                            && player.getInventory().countItem(Items.OAK_LOG)==5 && axe.getDamageValue()==5,
                    "leaf decay must not use axe Silk Touch, Magnet, or extra tool wear");
            System.out.printf("CE_LUMBERJACK_DECAY removedLeaves=%d preservedSupported=%d physicalLoot=%s%n",detached.size(),supported.size(),actual);
            helper.succeed();
        }
    }

    @GameTest(maxTicks = 100)
    public void cappedTreeKeepsLeavesSupportedByUnremovedLogs(GameTestHelper helper) {
        var level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(4,1,4));
        try(Fixture fixture=create(helper,base.offset(2,0,0))) {
            ServerPlayer player=fixture.player();
            ItemStack axe=axe(helper); player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            var logs=trunk(level,base,20);
            BlockPos preserved=base.above(19).above();
            BlockPos detached=base.above(5).west();
            level.setBlockAndUpdate(preserved,NATURAL); level.setBlockAndUpdate(detached,NATURAL);
            int cap=ModConfig.get().lumberjackMaxBlocksL1;
            helper.assertTrue(cap==16,"default level-I cap fixture must be 16 additional logs");
            helper.assertTrue(player.gameMode.destroyBlock(base),"real capped tree break must succeed");
            helper.assertTrue(logs.subList(0,cap+1).stream().allMatch(p->level.getBlockState(p).isAir())
                            && logs.subList(cap+1,logs.size()).stream().allMatch(p->level.getBlockState(p).is(Blocks.OAK_LOG)),
                    "Lumberjack cap must be unchanged and leave later trunk segments in place");
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG)==cap+1 && axe.getDamageValue()==cap+1,
                    "capped linked drops and wear must match real removed logs");
            helper.assertTrue(level.getBlockState(preserved).is(Blocks.OAK_LEAVES)
                            && level.getBlockState(detached).isAir(),
                    "supported canopy remains while detached lower natural leaf decays");
            helper.succeed();
        }
    }

    @GameTest(maxTicks = 100)
    public void eventDecayWorksWithoutRandomTicksAndRespectsBlockDrops(GameTestHelper helper) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        int originalRandomTicks=rules.get(GameRules.RANDOM_TICK_SPEED);
        boolean originalBlockDrops=rules.get(GameRules.BLOCK_DROPS);
        BlockPos base=helper.absolutePos(new BlockPos(4,1,4));
        try (Fixture fixture=create(helper,base.offset(2,0,0))) {
            ServerPlayer player=fixture.player();
            ItemStack axe=axe(helper); player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            var logs=trunk(level,base,3);
            BlockPos leaf=base.above(3);
            level.setBlockAndUpdate(leaf,NATURAL);
            // Prove the loot table would produce at least one item under normal decay.
            var sequence=level.getRandomSequence(Identifier.withDefaultNamespace("blocks/oak_leaves"));
            long seed=0; boolean found=false;
            for(int i=0;i<128;i++) {
                seed=i*0x9E3779B97F4A7C15L; sequence.setSeed(seed);
                if (!Block.getDrops(NATURAL.setValue(LeavesBlock.DISTANCE,7),level,leaf,null).isEmpty()) {found=true;break;}
            }
            helper.assertTrue(found,"positive native leaf-loot oracle required");
            sequence.setSeed(seed);
            rules.set(GameRules.RANDOM_TICK_SPEED,0,level.getServer());
            rules.set(GameRules.BLOCK_DROPS,false,level.getServer());
            helper.assertTrue(player.gameMode.destroyBlock(base),"event-triggered felling must work with random tick speed zero");
            helper.assertTrue(logs.stream().allMatch(pos->level.getBlockState(pos).isAir()) && level.getBlockState(leaf).isAir(),
                    "linked natural leaf decay must not depend on global random tick rate");
            helper.assertTrue(worldItems(level,List.of(leaf)).isEmpty()
                            && worldItems(level,logs).isEmpty() && player.getInventory().countItem(Items.OAK_LOG)==0,
                    "native block_drops gamerule must prevent both ordinary and decay drops");
            helper.succeed();
        } finally {
            rules.set(GameRules.RANDOM_TICK_SPEED,originalRandomTicks,level.getServer());
            rules.set(GameRules.BLOCK_DROPS,originalBlockDrops,level.getServer());
        }
    }

    @GameTest(maxTicks = 100)
    public void replacedPlannedLogsNeverReceiveLumberjackProvenance(GameTestHelper helper) {
        var level=helper.getLevel();
        BlockPos at=helper.absolutePos(new BlockPos(4,1,4));
        try (Fixture fixture=create(helper,at)) {
            ServerPlayer player=fixture.player();
            ItemStack axe=axe(helper); player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            BlockPos genuine=at.east(8), changedLog=at.east(10), changedOther=at.east(12);
            level.setBlockAndUpdate(genuine,Blocks.OAK_LOG.defaultBlockState());
            level.setBlockAndUpdate(changedLog,Blocks.BIRCH_LOG.defaultBlockState());
            level.setBlockAndUpdate(changedOther,Blocks.STONE.defaultBlockState());
            // Marker must confirm the actual block state supplied by playerDestroy, not merely
            // a position or any LOGS-tagged block. The matching proof is consumed once only.
            try (MagnetBreakDropContext.Scope claimed=MagnetBreakDropContext.openLumberjackLog(level,player,genuine,Blocks.OAK_LOG)) {
                try (MagnetBreakDropContext.Scope changed=MagnetBreakDropContext.open(level,player,genuine,axe,Blocks.BIRCH_LOG.defaultBlockState())) {
                    helper.assertTrue(!MagnetBreakDropContext.current(level).lumberjackChild(),"different native log type must not satisfy the exact marker");
                }
                try (MagnetBreakDropContext.Scope actual=MagnetBreakDropContext.open(level,player,genuine,axe,Blocks.OAK_LOG.defaultBlockState())) {
                    helper.assertTrue(MagnetBreakDropContext.current(level).lumberjackChild(),"exact native expected log should consume its marker");
                }
                try (MagnetBreakDropContext.Scope repeated=MagnetBreakDropContext.open(level,player,genuine,axe,Blocks.OAK_LOG.defaultBlockState())) {
                    helper.assertTrue(!MagnetBreakDropContext.current(level).lumberjackChild(),"a second matching context must not reuse the radius exception");
                }
            }
            // Earlier callbacks may replace positions between planning and execution.
            // Invoke the real native secondary log service, with the original expected block type.
            var removed=AdditionalBlockBreakService.destroyLumberjackLogs(player,List.of(genuine,changedLog,changedOther),Blocks.OAK_LOG);
            helper.assertTrue(removed.equals(List.of(genuine)) && level.getBlockState(genuine).isAir()
                            && level.getBlockState(changedLog).is(Blocks.BIRCH_LOG) && level.getBlockState(changedOther).is(Blocks.STONE),
                    "only live matching log can break and become a leaf-decay seed");
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG)==1 && axe.getDamageValue()==1
                            && player.getInventory().countItem(Items.BIRCH_LOG)==0,
                    "only the real matching far log can be collected beyond radius without extra wear");
            helper.succeed();
        }
    }

    @GameTest(maxTicks = 100)
    public void brokenAxeNeverFellsMoreLogsThanRemainingDurability(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(4,1,4));
        try (Fixture fixture=create(helper,base.offset(2,0,0))) {
            ServerPlayer player=fixture.player();
            ItemStack axe=axe(helper); axe.setDamageValue(axe.getMaxDamage()-3);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            var logs=trunk(level,base,6);
            level.setBlockAndUpdate(base.above(6),NATURAL);
            helper.assertTrue(player.gameMode.destroyBlock(base),"real primary felling must succeed");
            long removed=logs.stream().filter(p->level.getBlockState(p).isAir()).count();
            int picked=player.getInventory().countItem(Items.OAK_LOG);
            int physical=count(worldItems(level,logs),Items.OAK_LOG);
            System.out.printf("CE_AXE_EXHAUSTION remaining=3 removed=%d picked=%d physical=%d empty=%b%n",removed,picked,physical,player.getMainHandItem().isEmpty());
            helper.assertTrue(removed==3 && player.getMainHandItem().isEmpty(),
                    "three remaining durability must remove exactly three logs including native primary; removed="+removed);
            helper.assertTrue(picked==3 && physical==0,"only real removed logs are collected, no loss/duplication");
            helper.assertTrue(logs.subList(3,logs.size()).stream().allMatch(p->level.getBlockState(p).is(Blocks.OAK_LOG))
                            && level.getBlockState(base.above(6)).is(Blocks.OAK_LEAVES),
                    "surviving trunk and supported natural canopy remain after axe exhaustion");
            helper.succeed();
        }
    }

    @GameTest(maxTicks = 100)
    public void canceledPrimaryCannotFellTreeAndDoesNotLeaveStaleWitness(GameTestHelper helper) {
        var level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(4,1,4));
        try (Fixture fixture=create(helper,base.offset(2,0,0))) {
            ServerPlayer player=fixture.player();
            ItemStack axe=axe(helper); player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            var logs=trunk(level,base,6);
            level.setBlockAndUpdate(base.above(6),NATURAL);
            var cancel=new java.util.concurrent.atomic.AtomicBoolean(true);
            PlayerBlockBreakEvents.BEFORE.register((world,actor,pos,state,blockEntity)->
                    !(cancel.get() && world==level && actor==player && pos.equals(base)));
            try {
                helper.assertFalse(player.gameMode.destroyBlock(base),"actual Fabric BEFORE cancellation must reject the primary");
                helper.assertTrue(logs.stream().allMatch(p->level.getBlockState(p).is(Blocks.OAK_LOG))
                                && level.getBlockState(base.above(6)).is(Blocks.OAK_LEAVES)
                                && player.getInventory().countItem(Items.OAK_LOG)==0 && axe.getDamageValue()==0,
                        "canceled primary cannot fell secondary logs, decay support or spend durability");
            } finally { cancel.set(false); }
            // Same root on an allowed invocation verifies no rejected or stale pending context.
            helper.assertTrue(player.gameMode.destroyBlock(base),"subsequent allowed primary must succeed");
            helper.assertTrue(logs.stream().allMatch(p->level.getBlockState(p).isAir())
                            && player.getInventory().countItem(Items.OAK_LOG)==6 && axe.getDamageValue()==6,
                    "canceled attempt must not poison the subsequent native felling context");
            helper.succeed();
        }
    }

    private static ItemStack axe(GameTestHelper helper) {
        ItemStack axe=new ItemStack(Items.IRON_AXE);
        enchant(helper,axe,ModEnchantments.LUMBERJACK,1);
        enchant(helper,axe,ModEnchantments.MAGNET,1);
        return axe;
    }
    private static void enchant(GameTestHelper helper, ItemStack stack, ResourceKey<Enchantment> id, int n) {
        stack.enchant(EnchantmentAccess.resolve(id,helper.getLevel().registryAccess()).orElseThrow(),n);
    }
    private static List<BlockPos> trunk(ServerLevel level, BlockPos base,int count) {
        List<BlockPos> logs=new ArrayList<>();
        for(int i=0;i<count;i++) {BlockPos p=base.above(i);logs.add(p);level.setBlockAndUpdate(p,Blocks.OAK_LOG.defaultBlockState());}
        return logs;
    }
    private static List<ItemEntity> worldItems(ServerLevel level, List<BlockPos> cells) {
        Map<UUID,ItemEntity> drops=new HashMap<>();
        for(BlockPos p:cells) for(ItemEntity e:level.getEntitiesOfClass(ItemEntity.class,new AABB(p))) drops.put(e.getUUID(),e);
        return List.copyOf(drops.values());
    }
    private static int count(List<ItemEntity> items,Item type) {
        return items.stream().filter(e->e.getItem().is(type)).mapToInt(e->e.getItem().getCount()).sum();
    }
    private static Fixture create(GameTestHelper helper, BlockPos p) {
        var level=helper.getLevel();
        UUID uuid=UUID.randomUUID();
        var profile=new GameProfile(uuid,"ce-tree-"+uuid.toString().substring(0,8));
        ServerPlayer player=new ServerPlayer(level.getServer(),level,profile, ClientInformation.createDefault());
        CaptureConnection connection=new CaptureConnection();
        EmbeddedChannel channel=new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection,player, CommonListenerCookie.createInitial(profile,false));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setPos(Vec3.atBottomCenterOf(p));
        helper.assertTrue(player.isAlive()&&!player.isCreative()&&!player.isSpectator(),"real survival player fixture required");
        return new Fixture(player,channel);
    }
    private static final class CaptureConnection extends Connection {
        CaptureConnection(){super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet,ChannelFutureListener listener,boolean flush) { }
    }
    private record Fixture(ServerPlayer player,EmbeddedChannel channel) implements AutoCloseable {
        @Override public void close(){player.level().getServer().getPlayerList().remove(player);channel.finishAndReleaseAll();}
    }
}
