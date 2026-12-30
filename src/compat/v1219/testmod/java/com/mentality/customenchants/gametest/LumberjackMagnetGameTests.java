package com.mentality.customenchants.gametest;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.mixin.ItemEntityPickupDelayAccessor;
import com.mentality.customenchants.magnet.MagnetBreakDropContext;
import com.mentality.customenchants.service.AdditionalBlockBreakService;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Real native mining/drop path; the elevated fixture is far from neighboring test structures. */
public final class LumberjackMagnetGameTests {
    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void tallBranchedTreeAllLogsCollectedAndSingleBlockRadiusPreserved(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(3, 40, 3));
        List<BlockPos> logs = tree(level, base, 10);
        AABB treeBox = new AABB(base).inflate(4, 0, 4).expandTowards(0, 13, 0);
        int oldRadius = ModConfig.get().magnetRadius;
        ModConfig.get().magnetRadius = 5;
        try (Fixture fixture = create(helper, base.west(2))) {
            ServerPlayer player = fixture.player;
            ItemStack axe = axe(helper, 3, true);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            ItemEntity unrelated = new ItemEntity(level, base.getX()+0.5, base.getY()+9.0,
                    base.getZ()+0.5, new ItemStack(Items.APPLE));
            unrelated.setPickUpDelay(200);
            unrelated.setNoGravity(true);
            level.addFreshEntity(unrelated);
            NativeGameTestAssertions.assertTrue(helper, logs.size()==42 && logs.stream().anyMatch(pos ->
                    Vec3.atCenterOf(pos).distanceToSqr(player.position()) > 25.0D),
                    "fixture includes 2x2 trunk and branch logs beyond ordinary Magnet radius");
            NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(base), "real primary tree break");
            NativeGameTestAssertions.assertTrue(helper, logs.stream().allMatch(pos -> level.getBlockState(pos).isAir()),
                    "Lumberjack must break all 42 planned tree logs");
            int collected = player.getInventory().countItem(Items.OAK_LOG);
            int remainder = total(level, treeBox, Items.OAK_LOG);
            System.out.printf("CE_TALL_TREE mc=1.21.1 broken=%d collected=%d world=%d wear=%d radius=%d%n",
                    logs.size(),collected,remainder,axe.getDamageValue(),ModConfig.get().magnetRadius);
            NativeGameTestAssertions.assertTrue(helper, collected + remainder == logs.size() && axe.getDamageValue() == logs.size(),
                    "real native tree drops and durability must be conserved");
            NativeGameTestAssertions.assertTrue(helper, collected == logs.size() && remainder == 0,
                    "all actual Lumberjack chain drops must be collected despite distant canopy; collected="+collected+", world="+remainder);
            NativeGameTestAssertions.assertTrue(helper, !unrelated.isRemoved() && player.getInventory().countItem(Items.APPLE)==0
                            && ((ItemEntityPickupDelayAccessor)unrelated).customEnchants$getPickupDelay()==200,
                    "existing unrelated canopy item must retain its pickup protection");
            BlockPos far = base.east(8);
            level.getChunkAt(far);
            level.setBlockAndUpdate(far, Blocks.BIRCH_LOG.defaultBlockState());
            NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(far), "real distant non-tree break");
            NativeGameTestAssertions.assertTrue(helper, player.getInventory().countItem(Items.BIRCH_LOG)==0
                            && total(level,new AABB(far).inflate(1.0),Items.BIRCH_LOG)==1,
                    "ordinary single-block Magnet still obeys player radius and no chain marker leaks");
            NativeGameTestAssertions.assertTrue(helper, axe.getDamageValue()==logs.size()+1,"ordinary block costs exactly one wear");
            helper.succeed();
        } finally { ModConfig.get().magnetRadius = oldRadius; }
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void largeTreePartialInventoryPreservesAllRemainderAndDelay(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(3,40,3));
        List<BlockPos> logs=tree(level,base,10);
        AABB box=new AABB(base).inflate(4,0,4).expandTowards(0,13,0);
        int old=ModConfig.get().magnetRadius;
        ModConfig.get().magnetRadius=5;
        try(Fixture fixture=create(helper,base.west(2))){
            ServerPlayer player=fixture.player;
            for(int i=0;i<36;i++)player.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
            ItemStack axe=axe(helper,3,true);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            player.getInventory().setItem(1,new ItemStack(Items.OAK_LOG,63));
            NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(base),"partial-capacity tree break");
            var remainders=level.getEntitiesOfClass(ItemEntity.class,box).stream().filter(e->e.getItem().is(Items.OAK_LOG)).toList();
            int world=remainders.stream().mapToInt(e->e.getItem().getCount()).sum();
            NativeGameTestAssertions.assertTrue(helper, logs.stream().allMatch(pos->level.getBlockState(pos).isAir()),"all native tree logs still break");
            NativeGameTestAssertions.assertTrue(helper, player.getInventory().countItem(Items.OAK_LOG)==64 && world==logs.size()-1,
                    "exactly one available inventory space, all other logs physically remain");
            NativeGameTestAssertions.assertTrue(helper, remainders.stream().allMatch(e->((ItemEntityPickupDelayAccessor)e).customEnchants$getPickupDelay()>0),
                    "all uncollected remainders retain native pickup delay");
            NativeGameTestAssertions.assertTrue(helper, axe.getDamageValue()==logs.size(),"inventory capacity cannot change native wear");
            System.out.printf("CE_TREE_PARTIAL mc=1.21.1 broken=%d picked=1 world=%d wear=%d delayPreserved=true%n",
                    logs.size(),world,axe.getDamageValue());
            helper.succeed();
        }finally{ModConfig.get().magnetRadius=old;}
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void capAndToolWearAreUnchanged(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(3,40,3));
        List<BlockPos> logs=tree(level,base,10);
        AABB box=new AABB(base).inflate(4,0,4).expandTowards(0,13,0);
        int previousCap=ModConfig.get().lumberjackMaxBlocksL1;
        ModConfig.get().lumberjackMaxBlocksL1=16;
        try(Fixture fixture=create(helper,base.west(2))){
            ServerPlayer player=fixture.player;
            ItemStack axe=axe(helper,1,true);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(base),"capped tree break");
            long broken=logs.stream().filter(pos->level.getBlockState(pos).isAir()).count();
            NativeGameTestAssertions.assertTrue(helper, broken==17 && axe.getDamageValue()==17,
                    "existing cap means one initiating break plus at most 16 additional, actual="+broken);
            NativeGameTestAssertions.assertTrue(helper, player.getInventory().countItem(Items.OAK_LOG)+total(level,box,Items.OAK_LOG)==17,
                    "native drops exactly match successful capped breaks");
            NativeGameTestAssertions.assertTrue(helper, level.getBlockState(base.above(10)).is(Blocks.OAK_LEAVES),
                    "unbroken upper tree support must preserve its leaf");
        }finally{ModConfig.get().lumberjackMaxBlocksL1=previousCap;}
        helper.succeed();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void exactLumberjackMarkerDoesNotLeakToGenericBreak(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(3,40,3));
        try(Fixture fixture=create(helper,base)){
            ServerPlayer player=fixture.player;
            ItemStack axe=axe(helper,3,true);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            BlockPos far=base.east(8);
            level.getChunkAt(far);
            var oak=Blocks.OAK_LOG.defaultBlockState();
            var birch=Blocks.BIRCH_LOG.defaultBlockState();
            try(MagnetBreakDropContext.Scope mark=MagnetBreakDropContext.expectLumberjackBreak(level,player,far,Blocks.OAK_LOG)){
                try(MagnetBreakDropContext.Scope wrong=MagnetBreakDropContext.open(level,player,far.east(),axe,oak)){
                    NativeGameTestAssertions.assertTrue(helper, !MagnetBreakDropContext.current(level).lumberjackDrop(),"wrong position cannot claim scope");
                }
                try(MagnetBreakDropContext.Scope wrongBlock=MagnetBreakDropContext.open(level,player,far,axe,birch)){
                    NativeGameTestAssertions.assertTrue(helper, !MagnetBreakDropContext.current(level).lumberjackDrop(),"wrong actual drop block cannot claim scope");
                }
                try(MagnetBreakDropContext.Scope correct=MagnetBreakDropContext.open(level,player,far,axe,oak)){
                    NativeGameTestAssertions.assertTrue(helper, MagnetBreakDropContext.current(level).lumberjackDrop(),"exact scope claims once");
                    try(MagnetBreakDropContext.Scope nested=MagnetBreakDropContext.open(level,player,far,axe,oak)){
                        NativeGameTestAssertions.assertTrue(helper, !MagnetBreakDropContext.current(level).lumberjackDrop(),"nested same-position cannot reuse claim");
                    }
                    NativeGameTestAssertions.assertTrue(helper, MagnetBreakDropContext.current(level).lumberjackDrop(),"outer context restored after nested call");
                }
                try(MagnetBreakDropContext.Scope repeated=MagnetBreakDropContext.open(level,player,far,axe,oak)){
                    NativeGameTestAssertions.assertTrue(helper, !MagnetBreakDropContext.current(level).lumberjackDrop(),"same marker cannot be claimed again");
                }
            }
            level.setBlockAndUpdate(far,Blocks.BIRCH_LOG.defaultBlockState());
            NativeGameTestAssertions.assertTrue(helper, AdditionalBlockBreakService.destroyPlanned(player,List.of(far))==1,"native generic additional break");
            NativeGameTestAssertions.assertTrue(helper, player.getInventory().countItem(Items.BIRCH_LOG)==0
                            && total(level,new AABB(far).inflate(1.0),Items.BIRCH_LOG)==1,
                    "ordinary Drill/shared-service breaks must not receive distant Lumberjack pickup");
            NativeGameTestAssertions.assertTrue(helper, MagnetBreakDropContext.current(level)==null,"no active drop context leaks");
            BlockPos wrongLog=far.east();
            BlockPos replacedStone=far.south();
            level.getChunkAt(wrongLog);
            level.getChunkAt(replacedStone);
            level.setBlockAndUpdate(far,oak);
            level.setBlockAndUpdate(wrongLog,birch);
            level.setBlockAndUpdate(replacedStone,Blocks.STONE.defaultBlockState());
            var actual=AdditionalBlockBreakService.destroyLumberjackPositions(player,
                    List.of(wrongLog,replacedStone,far),Blocks.OAK_LOG);
            NativeGameTestAssertions.assertTrue(helper, actual.equals(List.of(far)) && level.getBlockState(far).isAir(),
                    "only real current matching log may be returned as removed seed");
            NativeGameTestAssertions.assertTrue(helper, level.getBlockState(wrongLog).is(Blocks.BIRCH_LOG)
                            && level.getBlockState(replacedStone).is(Blocks.STONE),
                    "planned positions replaced by another log or non-log must remain untouched");
            NativeGameTestAssertions.assertTrue(helper, player.getInventory().countItem(Items.OAK_LOG)==1 && axe.getDamageValue()==2,
                    "exact matching secondary receives distant native pickup and one wear only");
            helper.succeed();
        }
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void onlyUnsupportedNaturalLeavesDecayWithNativePhysicalLoot(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(3,40,3));
        for(int x=-4;x<=8;x+=4)for(int z=-4;z<=4;z+=4)level.getChunkAt(base.offset(x,0,z));
        for(int y=0;y<8;y++)level.setBlockAndUpdate(base.above(y),Blocks.OAK_LOG.defaultBlockState());
        var natural=Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE,1).setValue(LeavesBlock.PERSISTENT,false);
        var persistent=natural.setValue(LeavesBlock.PERSISTENT,true);
        BlockPos orphan=base.above(8);
        BlockPos placed=orphan.north();
        level.setBlockAndUpdate(orphan,natural);
        level.setBlockAndUpdate(placed,persistent);
        // Supported candidate starts next to a removed trunk but still has
        // a six-edge path through leaves (including a persistent conduit)
        // to independent Birch log. Stale DISTANCE=7 must not trick fast decay.
        BlockPos supported=base.offset(1,6,0);
        List<BlockPos> supportedChain=new ArrayList<>();
        for(int x=1;x<=6;x++){
            BlockPos leaf=base.offset(x,6,0);
            supportedChain.add(leaf);
            level.setBlockAndUpdate(leaf,(x==3?persistent:natural).setValue(LeavesBlock.DISTANCE,7));
        }
        BlockPos supportRoot=base.offset(7,6,0);
        level.setBlockAndUpdate(supportRoot,Blocks.BIRCH_LOG.defaultBlockState());

        // The exact vanilla oak-leaves table has its own named random sequence.
        // Find a deterministic qualifying loot outcome by previewing the same
        // state/tool-free path, then reset that sequence before actual felling.
        var sequence=NativeTreeTestApi.oakLeavesRandom(level);
        long seed=0;
        List<ItemStack> expected=List.of();
        for(int i=0;i<256;i++){
            seed=i*0x9E3779B97F4A7C15L;
            sequence.setSeed(seed);
            expected=Block.getDrops(natural.setValue(LeavesBlock.DISTANCE,7),level,orphan,null);
            if(!expected.isEmpty())break;
        }
        NativeGameTestAssertions.assertTrue(helper, !expected.isEmpty(),"fixture needs a qualifying deterministic vanilla leaf loot result");
        sequence.setSeed(seed);
        try(Fixture fixture=create(helper,base.west(2))){
            ServerPlayer player=fixture.player;
            ItemStack axe=axe(helper,3,true);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(base),"real tree felling and fast decay");
            NativeGameTestAssertions.assertTrue(helper, level.getBlockState(orphan).isAir(),"unsupported natural leaf disappears without waiting for random tick");
            NativeGameTestAssertions.assertTrue(helper, level.getBlockState(placed).is(Blocks.OAK_LEAVES)
                            && level.getBlockState(placed).getValue(LeavesBlock.PERSISTENT),
                    "placed persistent leaf must remain");
            NativeGameTestAssertions.assertTrue(helper, level.getBlockState(supportRoot).is(Blocks.BIRCH_LOG)
                            && supportedChain.stream().allMatch(pos->level.getBlockState(pos).is(Blocks.OAK_LEAVES)),
                    "nearby leaves supported by a surviving log, via persistent carrier, must remain");
            var worldItems=level.getEntitiesOfClass(ItemEntity.class,new AABB(orphan).inflate(1.0));
            int expectedCount=expected.stream().mapToInt(ItemStack::getCount).sum();
            int physical=worldItems.stream().mapToInt(e->e.getItem().getCount()).sum();
            for(ItemStack loot:expected){
                NativeGameTestAssertions.assertTrue(helper, worldItems.stream().filter(e->e.getItem().is(loot.getItem())).mapToInt(e->e.getItem().getCount()).sum()
                                ==expected.stream().filter(e->e.is(loot.getItem())).mapToInt(ItemStack::getCount).sum(),
                        "native tool-free leaf loot must be physically spawned: "+loot);
                NativeGameTestAssertions.assertTrue(helper, player.getInventory().countItem(loot.getItem())==0,"leaf loot must not enter Magnet inventory");
            }
            NativeGameTestAssertions.assertTrue(helper, physical==expectedCount && physical>0 && worldItems.stream().allMatch(e->
                            ((ItemEntityPickupDelayAccessor)e).customEnchants$getPickupDelay()>0),
                    "exact native leaf loot count and pickup delay preserved");
            NativeGameTestAssertions.assertTrue(helper, player.getInventory().countItem(Items.OAK_LOG)==8 && axe.getDamageValue()==8,
                    "leaf decay must not use additional axe wear or alter log conservation");
            System.out.printf("CE_TREE_LEAVES mc=1.21.1 orphan=removed placed=retained supported=%d nativeLoot=%d physical=%d noMagnet=true wear=8%n",
                    supportedChain.size(),expectedCount,physical);
            helper.succeed();
        }
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void eventDecayWorksWithoutRandomTicksAndRespectsBlockDrops(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var originalRules = NativeTreeTestApi.getRules(level);
        BlockPos base = helper.absolutePos(new BlockPos(3, 160, 3));
        List<BlockPos> logs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            BlockPos pos = base.above(i);
            logs.add(pos);
            level.setBlockAndUpdate(pos, Blocks.OAK_LOG.defaultBlockState());
        }
        BlockPos leaf = base.above(3);
        AABB box = new AABB(base).inflate(2, 0, 2).expandTowards(0, 5, 0);
        var natural = Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(LeavesBlock.DISTANCE, 1).setValue(LeavesBlock.PERSISTENT, false);
        level.setBlockAndUpdate(leaf, natural);
        NativeGameTestAssertions.assertTrue(helper, level.getEntitiesOfClass(ItemEntity.class, box).isEmpty(),
                "isolated event-decay fixture must start without physical drops");
        try (Fixture fixture = create(helper, base.offset(2, 0, 0))) {
            ServerPlayer player = fixture.player;
            ItemStack axe = axe(helper, 3, true);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            // Positive native leaf-loot oracle: the gamerule must suppress an otherwise
            // productive vanilla decay, not merely a random no-loot outcome.
            var sequence = NativeTreeTestApi.oakLeavesRandom(level);
            long seed = 0;
            boolean found = false;
            for (int i = 0; i < 128; i++) {
                seed = i * 0x9E3779B97F4A7C15L;
                sequence.setSeed(seed);
                if (!Block.getDrops(natural.setValue(LeavesBlock.DISTANCE, 7), level, leaf, null).isEmpty()) {
                    found = true;
                    break;
                }
            }
            NativeGameTestAssertions.assertTrue(helper, found, "positive native leaf-loot oracle required");
            sequence.setSeed(seed);
            NativeTreeTestApi.setRules(level, new NativeTreeTestApi.Rules(0, false));
            NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(base),
                    "event-triggered felling must work with random tick speed zero");
            NativeGameTestAssertions.assertTrue(helper, logs.stream().allMatch(pos -> level.getBlockState(pos).isAir())
                            && level.getBlockState(leaf).isAir(),
                    "linked natural leaf decay must not depend on global random tick rate");
            NativeGameTestAssertions.assertTrue(helper, level.getEntitiesOfClass(ItemEntity.class, box).isEmpty()
                            && player.getInventory().countItem(Items.OAK_LOG) == 0,
                    "native block_drops gamerule must prevent both ordinary and decay drops");
            helper.succeed();
        } finally {
            NativeTreeTestApi.setRules(level, originalRules);
        }
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void exhaustedAxeStopsSecondaryFellingAndPreservesSupports(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        // GameTest structures occupy adjacent horizontal plots; tall-tree overflow
        // from another fixture can cross a plot boundary. Use separate high bands
        // for the two durability cases, above every ordinary tree fixture.
        for(int remaining : new int[]{3,1}){
            BlockPos base=helper.absolutePos(new BlockPos(3,remaining==3?80:104,3));
            List<BlockPos> logs=tree(level,base,6);
            AABB box=new AABB(base).inflate(4,0,4).expandTowards(0,9,0);
            NativeGameTestAssertions.assertTrue(helper, total(level,box,Items.OAK_LOG)==0,
                    "exhaustion fixture must not contain preexisting oak drops");
            try(Fixture fixture=create(helper,base.west(2))){
                ServerPlayer player=fixture.player;
                ItemStack axe=axe(helper,3,true);
                axe.setDamageValue(axe.getMaxDamage()-remaining);
                player.setItemInHand(InteractionHand.MAIN_HAND,axe);
                NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(base),"real primary felling with limited axe durability");
                long broken=logs.stream().filter(pos->level.getBlockState(pos).isAir()).count();
                int picked=player.getInventory().countItem(Items.OAK_LOG);
                int physical=total(level,box,Items.OAK_LOG);
                System.out.printf("CE_TREE_EXHAUST mc=1.21.1 remaining=%d broken=%d picked=%d world=%d axeExhausted=%s selected=%s%n",remaining,broken,picked,physical,axe.isEmpty(),player.getMainHandItem());
                // Vanilla pickup may insert the last primary log into the emptied selected slot.
                NativeGameTestAssertions.assertTrue(helper, broken==remaining && axe.isEmpty() && !player.getMainHandItem().is(Items.DIAMOND_AXE),
                        "native primary must spend wear first; only remaining durability may be used, remaining="+remaining+", broken="+broken);
                NativeGameTestAssertions.assertTrue(helper, picked==remaining && physical==0,
                        "native drops and Magnet capture must match actual wears even when final axe breaks");
                NativeGameTestAssertions.assertTrue(helper, level.getBlockState(base.above(6)).is(Blocks.OAK_LEAVES),
                        "tool exhaustion must not remove supported canopy");
                NativeGameTestAssertions.assertTrue(helper, MagnetBreakDropContext.current(level)==null,"broken tool leaves no stale Magnet scope");
            }
        }
        helper.succeed();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void canceledPrimaryAndSecondaryRespectVanillaBreakAuthority(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        BlockPos base=helper.absolutePos(new BlockPos(3,40,3));
        for(int x=-4;x<=4;x+=4)for(int z=-4;z<=4;z+=4)level.getChunkAt(base.offset(x,0,z));
        for(int y=0;y<5;y++)level.setBlockAndUpdate(base.above(y),Blocks.OAK_LOG.defaultBlockState());
        BlockPos upper=base.above(4), canopy=base.above(5);
        level.setBlockAndUpdate(canopy,Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE,1).setValue(LeavesBlock.PERSISTENT,false));
        try(Fixture fixture=create(helper,base.west(2))){
            ServerPlayer player=fixture.player;
            ItemStack axe=axe(helper,3,true);
            player.setItemInHand(InteractionHand.MAIN_HAND,axe);
            var canceled=new java.util.concurrent.atomic.AtomicReference<BlockPos>(base);
            UUID actor=player.getUUID();
            PlayerBlockBreakEvents.BEFORE.register((world,who,pos,state,blockEntity)->
                    !who.getUUID().equals(actor) || !pos.equals(canceled.get()));
            try {
                NativeGameTestAssertions.assertTrue(helper, !player.gameMode.destroyBlock(base),"native callback denies primary break");
                NativeGameTestAssertions.assertTrue(helper, axe.getDamageValue()==0 && player.getInventory().countItem(Items.OAK_LOG)==0
                                && java.util.stream.IntStream.range(0,5).allMatch(y->level.getBlockState(base.above(y)).is(Blocks.OAK_LOG)),
                        "canceled primary cannot fell logs, consume wear or collect drops");
                canceled.set(upper);
                NativeGameTestAssertions.assertTrue(helper, player.gameMode.destroyBlock(base),"primary break allowed after scope change");
                NativeGameTestAssertions.assertTrue(helper, java.util.stream.IntStream.range(0,4).allMatch(y->level.getBlockState(base.above(y)).isAir())
                                && level.getBlockState(upper).is(Blocks.OAK_LOG) && level.getBlockState(canopy).is(Blocks.OAK_LEAVES),
                        "canceled secondary remains and preserves supported canopy");
                NativeGameTestAssertions.assertTrue(helper, axe.getDamageValue()==4 && player.getInventory().countItem(Items.OAK_LOG)==4
                                && total(level,new AABB(base).inflate(2,0,2).expandTowards(0,6,0),Items.OAK_LOG)==0,
                        "four allowed native breaks and only their drops/wear");
                NativeGameTestAssertions.assertTrue(helper, MagnetBreakDropContext.current(level)==null,"canceled secondary leaves no stale Magnet scope");
                System.out.println("CE_TREE_CANCEL mc=1.21.1 canceledPrimary=untouched canceledSecondary=retained wear=4 picked=4 canopy=retained");
            } finally { canceled.set(null); }
        }
        helper.succeed();
    }

    private static List<BlockPos> tree(ServerLevel level, BlockPos base, int height) {
        // Fixture setup may load its bounded chunks. Production code must not.
        for(int x=-4;x<=4;x+=4) for(int z=-4;z<=4;z+=4) level.getChunkAt(base.offset(x,0,z));
        List<BlockPos> logs = new ArrayList<>();
        for(int y=0;y<height;y++) for(int x=0;x<2;x++) for(int z=0;z<2;z++){
            BlockPos p=base.offset(x,y,z);
            logs.add(p); level.setBlockAndUpdate(p,Blocks.OAK_LOG.defaultBlockState());
        }
        for(int x=2;x<=3;x++){
            BlockPos p=base.offset(x,height-2,1);
            logs.add(p); level.setBlockAndUpdate(p,Blocks.OAK_LOG.defaultBlockState());
        }
        BlockPos top=base.above(height);
        level.setBlockAndUpdate(top,Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(LeavesBlock.DISTANCE,1).setValue(LeavesBlock.PERSISTENT,false));
        return logs;
    }

    private static int total(ServerLevel level,AABB box,Item item){
        return level.getEntitiesOfClass(ItemEntity.class,box).stream().filter(e->e.getItem().is(item))
                .mapToInt(e->e.getItem().getCount()).sum();
    }

    private static ItemStack axe(GameTestHelper helper,int lumberjack,boolean magnet){
        ItemStack axe=new ItemStack(Items.DIAMOND_AXE);
        enchant(helper,axe,ModEnchantments.LUMBERJACK,lumberjack);
        if(magnet)enchant(helper,axe,ModEnchantments.MAGNET,1);
        return axe;
    }

    private static void enchant(GameTestHelper helper, ItemStack stack, ResourceKey<Enchantment> key,int level){
        stack.enchant(EnchantmentAccess.resolve(key,helper.getLevel().registryAccess()).orElseThrow(),level);
    }

    private static Fixture create(GameTestHelper helper, BlockPos pos){
        var level=helper.getLevel();
        UUID uuid=UUID.randomUUID();
        var profile=new GameProfile(uuid,"ce-tree-"+uuid.toString().substring(0,8));
        ServerPlayer player=new ServerPlayer(level.getServer(),level,profile,ClientInformation.createDefault());
        CaptureConnection connection=new CaptureConnection();
        EmbeddedChannel channel=new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection,player,CommonListenerCookie.createInitial(profile,false));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(pos));
        NativeGameTestAssertions.assertTrue(helper, player.isAlive()&&!player.isCreative()&&!player.isSpectator(),"real survival fixture required");
        return new Fixture(player,channel);
    }
    private static final class CaptureConnection extends Connection {
        CaptureConnection(){super(PacketFlow.SERVERBOUND);}
        @Override public void send(Packet<?> packet,ChannelFutureListener listener,boolean flush){}
    }
    private record Fixture(ServerPlayer player,EmbeddedChannel channel) implements AutoCloseable {
        @Override public void close(){player.level().getServer().getPlayerList().remove(player);channel.finishAndReleaseAll();}
    }
}
