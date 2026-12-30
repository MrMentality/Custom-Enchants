package com.mentality.customenchants.gametest;

import com.mentality.customenchants.CustomEnchantsMod;
import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.DoubleJumpServerHandler;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Executable 1.20.1 server-side reference. Invoke the same server-thread method
 * that handles C2S, and capture real outgoing packets with a local dummy
 * connection. No claim of testing actual client input or transport latency.
 */
public final class DoubleJumpGameTests implements FabricGameTest {
    private static final double EPS = 1.0E-6;
    private static final Vec3 INITIAL = new Vec3(0.13, -0.20, -0.09);
    private static final Method HANDLE = handlerMethod();

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void actualServerImpulseAndOwnerPacketOrder(GameTestHelper helper) {
        try (Fixture fixture = fixture(helper, 1, 1)) {
            ServerPlayer player = fixture.player;
            float[] yaw = {0, 90, 180, -90};
            Vec3[] expected = {
                    new Vec3(0, 0, 0.2), new Vec3(-0.2, 0, 0),
                    new Vec3(0, 0, -0.2), new Vec3(0.2, 0, 0)
            };
            for (int i = 0; i < yaw.length; i++) {
                DoubleJumpServerHandler.clear(player.getUUID());
                setAirborne(fixture, INITIAL, yaw[i], true);
                List<Motion> tracking = new ArrayList<>();
                ServerEntity tracker = new ServerEntity(helper.getLevel(), player, 1, true,
                        packet -> {
                            if (packet instanceof ClientboundSetEntityMotionPacket motion) tracking.add(Motion.from(motion));
                        });
                accepted(helper, fixture, new Vec3(INITIAL.x + expected[i].x, 0.42, INITIAL.z + expected[i].z), 1, i + 1);
                helper.assertTrue(fixture.connection.events.size() == 1
                                && fixture.connection.events.get(0) instanceof Approval,
                        "Accepted C2S handling must first emit the actual custom approval");
                Approval approval = (Approval) fixture.connection.events.get(0);
                assertVec(helper, new Vec3(approval.dx, 0, approval.dz), expected[i], "approval impulse");
                helper.assertTrue(Math.abs(approval.y - 0.42) <= EPS && approval.sequence == 1, "wrong approval Y or sequence");
                // Actual vanilla tracker sends forced motion to the owner as well
                // as observers when hurtMarked is set. This freezes the 1.20.1
                // producer order without claiming client receipt/interpolation.
                tracker.sendChanges();
                helper.assertTrue(fixture.connection.events.size() == 2
                                && fixture.connection.events.get(1) instanceof Motion,
                        "1.20.1 reference emits a full owner motion packet after approval");
                Motion owner = (Motion) fixture.connection.events.get(1);
                helper.assertTrue(owner.id == player.getId(), "owner motion packet must target the jumper");
                assertVec(helper, owner.velocity, quantized(player.getDeltaMovement()), "full owner motion");
                helper.assertTrue(tracking.stream().anyMatch(m -> m.id == player.getId()), "observers must also receive motion");
                CustomEnchantsMod.LOGGER.info("CE_DJ_PACKET mc={} yaw={} approvalSeq={} approvalY={} approvalDx={} approvalDz={} ownerVx={} ownerVy={} ownerVz={}",
                        SharedConstants.getCurrentVersion().getName(), yaw[i], approval.sequence, approval.y, approval.dx, approval.dz,
                        owner.velocity.x, owner.velocity.y, owner.velocity.z);
            }
            DoubleJumpServerHandler.clear(player.getUUID());
            setAirborne(fixture, new Vec3(INITIAL.x, 0.60, INITIAL.z), 37, false);
            accepted(helper, fixture, new Vec3(INITIAL.x, 0.60, INITIAL.z), 1, 29);
            Approval rise = (Approval) fixture.connection.events.get(0);
            helper.assertTrue(Math.abs(rise.y - 0.60) <= EPS && rise.dx == 0 && rise.dz == 0,
                    "Reference must preserve a larger upward velocity and non-sprint horizontal motion");
            helper.succeed();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void dryAirRealTickTrajectory(GameTestHelper helper) {
        Fixture sprint = fixture(helper, 1, 1);
        Fixture walk = fixture(helper, 5, 1);
        // Native parallel GameTest structure borders can contain barrier blocks at
        // relative Y8 (observed X clipping in 1.20.5). Test exactly the same dry-air
        // physics above neighboring fixtures instead; do not mutate their blocks.
        sprint.player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 48, 1))));
        walk.player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 48, 1))));
        setAirborne(sprint, INITIAL, 90, true);
        setAirborne(walk, INITIAL, 0, false);
        Trace sprintTrace = new Trace("sprint90", sprint);
        Trace walkTrace = new Trace("nonSprint", walk);
        sprintTrace.log(-1);
        walkTrace.log(-1);
        accepted(helper, sprint, new Vec3(-0.07, 0.42, -0.09), 1, 41);
        accepted(helper, walk, new Vec3(0.13, 0.42, -0.09), 1, 43);
        sprintTrace.log(0);
        walkTrace.log(0);
        int[] lastTick = {sprint.player.getServer().getTickCount()};
        int[] steps = {0};
        helper.onEachTick(() -> {
            int now = sprint.player.getServer().getTickCount();
            if (now == lastTick[0]) return;
            helper.assertTrue(now == lastTick[0] + 1, "Reference physics samples must be consecutive server ticks");
            lastTick[0] = now;
            int tick = ++steps[0];
            sprintTrace.step(helper, tick);
            walkTrace.step(helper, tick);
            if (tick == 12) {
                sprint.close();
                walk.close();
                helper.succeed();
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void actualReplayLandingCooldownAndAirTime(GameTestHelper helper) {
        Fixture fixture = fixture(helper, 1, 1);
        ServerPlayer player = fixture.player;
        setAirborne(fixture, INITIAL, 90, true);
        accepted(helper, fixture, new Vec3(-0.07, 0.42, -0.09), 1, 53);
        int firstTick = player.getServer().getTickCount();
        rejected(helper, fixture, "immediate duplicate");
        player.setOnGround(true); // actual END_SERVER_TICK lifecycle observes this landing.
        helper.onEachTick(() -> {
            int age = player.getServer().getTickCount() - firstTick;
            if (age == 1) {
                player.setOnGround(false);
                rejected(helper, fixture, "landed, still cooling down (1 tick)");
            } else if (age == 9) {
                rejected(helper, fixture, "landed, still cooling down (9 ticks)");
            } else if (age == 10) {
                player.setDeltaMovement(INITIAL);
                player.setYRot(90);
                player.setSprinting(true);
                accepted(helper, fixture, new Vec3(-0.07, 0.42, -0.09), 2, 59);
                rejected(helper, fixture, "second immediate duplicate");
            } else if (age == 20) {
                // Cooldown elapsed, but the second airtime was never reset.
                rejected(helper, fixture, "airtime consumed even after cooldown");
                player.setOnGround(true);
            } else if (age == 21) {
                // Actual landing reset after long enough cooldown now allows it.
                player.setOnGround(false);
                player.setDeltaMovement(INITIAL);
                player.setYRot(90);
                player.setSprinting(true);
                accepted(helper, fixture, new Vec3(-0.07, 0.42, -0.09), 3, 61);
                fixture.close();
                helper.succeed();
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void realIneligibleStatesDoNotConsumeAirJump(GameTestHelper helper) {
        try (Fixture fixture = fixture(helper, 1, 1)) {
            ServerPlayer player = fixture.player;
            setAirborne(fixture, INITIAL, 90, true);
            boolean old = ModConfig.get().doubleJumpEnabled;
            try {
                ModConfig.get().doubleJumpEnabled = false;
                rejected(helper, fixture, "config disabled");
            } finally {
                ModConfig.get().doubleJumpEnabled = old;
            }

            player.setOnGround(true);
            rejected(helper, fixture, "on ground");
            player.setOnGround(false);
            ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            rejected(helper, fixture, "no boots");
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            rejected(helper, fixture, "unenhanted boots");
            player.setItemSlot(EquipmentSlot.FEET, boots);

            player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            helper.assertTrue(player.isCreative(), "real creative fixture required");
            rejected(helper, fixture, "creative");
            player.gameMode.changeGameModeForPlayer(GameType.SPECTATOR);
            helper.assertTrue(player.isSpectator(), "real spectator fixture required");
            rejected(helper, fixture, "spectator");
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            player.setOnGround(false);

            Vec3 dry = player.position();
            BlockPos fluid = helper.absolutePos(new BlockPos(4, 8, 4));
            var level = helper.getLevel();
            var bottom = level.getBlockState(fluid);
            var top = level.getBlockState(fluid.above());
            try {
                level.setBlockAndUpdate(fluid, Blocks.WATER.defaultBlockState());
                level.setBlockAndUpdate(fluid.above(), Blocks.WATER.defaultBlockState());
                player.setPos(Vec3.atBottomCenterOf(fluid));
                player.doTick();
                helper.assertTrue(player.isInWater(), "fixture must be physically in real water");
                rejected(helper, fixture, "water");
                level.setBlockAndUpdate(fluid, Blocks.LAVA.defaultBlockState());
                level.setBlockAndUpdate(fluid.above(), Blocks.LAVA.defaultBlockState());
                player.setPos(Vec3.atBottomCenterOf(fluid));
                player.doTick();
                helper.assertTrue(player.isInLava(), "fixture must be physically in real lava");
                rejected(helper, fixture, "lava");
            } finally {
                level.setBlockAndUpdate(fluid, bottom);
                level.setBlockAndUpdate(fluid.above(), top);
                player.setPos(dry);
                player.doTick();
            }
            helper.assertTrue(!player.isInWater() && !player.isInLava(), "fixture must return to dry air");

            Boat boat = EntityType.BOAT.create(level);
            helper.assertTrue(boat != null, "boat fixture required");
            if (boat == null) throw new IllegalStateException("Could not create boat");
            boat.setPos(dry);
            level.addFreshEntity(boat);
            try {
                helper.assertTrue(player.startRiding(boat, true) && player.isPassenger(), "genuine riding fixture required");
                rejected(helper, fixture, "vehicle passenger");
            } finally {
                player.stopRiding();
                boat.discard();
            }

            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            player.startFallFlying();
            helper.assertTrue(player.isFallFlying(), "real Elytra flag required");
            rejected(helper, fixture, "fall flying");
            player.stopFallFlying();

            // Every rejected attempt must leave the one-per-airtime state fresh.
            player.setPos(dry);
            player.setOnGround(false);
            player.setDeltaMovement(INITIAL);
            player.setYRot(90);
            player.setSprinting(true);
            accepted(helper, fixture, new Vec3(-0.07, 0.42, -0.09), 1, 67);

            // Independent dead-state check rather than letting an already used
            // airtime mask the eligibility gate.
            DoubleJumpServerHandler.clear(player.getUUID());
            player.setHealth(0);
            helper.assertFalse(player.isAlive(), "dead fixture required");
            rejected(helper, fixture, "dead");
            helper.succeed();
        }
    }

    private static void setAirborne(Fixture f, Vec3 motion, float yaw, boolean sprint) {
        f.player.setOnGround(false);
        f.player.setYRot(yaw);
        f.player.setSprinting(sprint);
        f.player.setItemSlot(EquipmentSlot.FEET, enchantedBoots());
        f.player.setDeltaMovement(motion);
        f.player.fallDistance = 3.5F;
        f.player.hasImpulse = false;
        f.player.hurtMarked = false;
        f.connection.events.clear();
    }

    private static ItemStack enchantedBoots() {
        ItemStack boots = new ItemStack(Items.IRON_BOOTS);
        boots.enchant(ModEnchantments.DOUBLE_JUMP, 1);
        return boots;
    }

    private static void accepted(GameTestHelper helper, Fixture f, Vec3 expected, long sequence, long seed) {
        ServerPlayer p = f.player;
        p.getRandom().setSeed(seed);
        int expectedCost = p.getRandom().nextFloat() < 0.67f ? 1 : 0;
        p.getRandom().setSeed(seed);
        int damage = p.getItemBySlot(EquipmentSlot.FEET).getDamageValue();
        long approvals = f.connection.approvalCount();
        invoke(p);
        assertVec(helper, p.getDeltaMovement(), expected, "authoritative movement");
        helper.assertTrue(p.hasImpulse && p.hurtMarked, "reference must mark jump motion and owner motion dirty");
        helper.assertTrue(p.fallDistance == 0.0F, "accepted jump must reset fall distance");
        helper.assertTrue(f.connection.approvalCount() == approvals + 1,
                "accepted jump must emit exactly one approval");
        Approval approval = f.connection.lastApproval();
        helper.assertTrue(approval.sequence == sequence && Math.abs(approval.y - expected.y) <= EPS,
                "wrong accepted sequence or approval Y");
        helper.assertTrue(p.getItemBySlot(EquipmentSlot.FEET).getDamageValue() - damage == expectedCost,
                "accepted jump must keep exact seeded durability probability");
    }

    private static void rejected(GameTestHelper helper, Fixture f, String reason) {
        ServerPlayer p = f.player;
        p.setDeltaMovement(INITIAL);
        p.fallDistance = 3.5F;
        p.hasImpulse = false;
        p.hurtMarked = false;
        int damage = p.getItemBySlot(EquipmentSlot.FEET).getDamageValue();
        long approvals = f.connection.approvalCount();
        invoke(p);
        assertVec(helper, p.getDeltaMovement(), INITIAL, "rejected state changed motion: " + reason);
        helper.assertTrue(p.fallDistance == 3.5F && !p.hasImpulse && !p.hurtMarked,
                "rejected state changed motion/fall flags: " + reason);
        helper.assertTrue(f.connection.approvalCount() == approvals
                        && p.getItemBySlot(EquipmentSlot.FEET).getDamageValue() == damage,
                "rejected state sent approval or consumed durability: " + reason);
    }

    private static Fixture fixture(GameTestHelper helper, int x, int z) {
        var level = helper.getLevel();
        var server = level.getServer();
        // Vanilla's 1.20.1 makeMockServerPlayerInLevel overrides isCreative
        // to true. Use the same dummy connection registration with an ordinary
        // ServerPlayer so creative/spectator/normal eligibility is real.
        UUID id = UUID.randomUUID();
        ServerPlayer p = GameTestCompat.createPlayer(server, level, new GameProfile(id, "ce-jump-" + id.toString().substring(0, 8)));
        CaptureConnection connection = new CaptureConnection(p.getId());
        GameTestCompat.placePlayer(server, connection, p);
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 8, z))));
        helper.assertTrue(!p.isCreative() && !p.isSpectator(), "fixture must be actual survival ServerPlayer");
        return new Fixture(p, connection);
    }

    private record Fixture(ServerPlayer player, CaptureConnection connection) implements AutoCloseable {
        @Override
        public void close() {
            DoubleJumpServerHandler.clear(player.getUUID());
            GameTestCompat.removePlayer(player);
        }
    }

    private static Method handlerMethod() {
        try {
            Method method = DoubleJumpServerHandler.class.getDeclaredMethod("handleDoubleJump", ServerPlayer.class);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Test no longer matches the actual C2S handler", e);
        }
    }

    private static void invoke(ServerPlayer player) {
        try {
            HANDLE.invoke(null, player);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Real server Double Jump handler failed", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Approval(long sequence, double y, double dx, double dz) { }
    private record Motion(int id, Vec3 velocity) {
        static Motion from(ClientboundSetEntityMotionPacket packet) {
            return new Motion(packet.getId(), new Vec3(packet.getXa() / 8000.0D,
                    packet.getYa() / 8000.0D, packet.getZa() / 8000.0D));
        }
    }

    private static final class CaptureConnection extends GameTestCompat.CapturingConnection {
        private final int ownerId;
        private final List<Object> events = new ArrayList<>();

        CaptureConnection(int id) {
            super();
            ownerId = id;
        }

        @Override
        protected void capture(Packet<?> packet) {
            byte[] bytes = GameTestCompat.payloadBytes(packet, DoubleJumpServerHandler.DOUBLE_JUMP_APPROVED_PACKET);
            if (bytes != null) {
                if (bytes.length != 32) throw new IllegalStateException("Wrong Double Jump approval packet length");
                var data = java.nio.ByteBuffer.wrap(bytes);
                events.add(new Approval(data.getLong(), data.getDouble(), data.getDouble(), data.getDouble()));
            } else if (packet instanceof ClientboundSetEntityMotionPacket motion && motion.getId() == ownerId) {
                events.add(Motion.from(motion));
            }
        }

        long approvalCount() {
            return events.stream().filter(e -> e instanceof Approval).count();
        }

        Approval lastApproval() {
            return events.stream().filter(e -> e instanceof Approval).map(e -> (Approval) e)
                    .reduce((first, second) -> second).orElseThrow();
        }
    }

    private static Vec3 quantized(Vec3 velocity) {
        return new Vec3((int)(velocity.x * 8000) / 8000.0, (int)(velocity.y * 8000) / 8000.0,
                (int)(velocity.z * 8000) / 8000.0);
    }

    private static void assertVec(GameTestHelper helper, Vec3 actual, Vec3 expected, String message) {
        helper.assertTrue(Math.abs(actual.x - expected.x) <= EPS
                        && Math.abs(actual.y - expected.y) <= EPS
                        && Math.abs(actual.z - expected.z) <= EPS,
                message + " actual=" + actual + " expected=" + expected);
    }

    private static final class Trace {
        private final String scenario;
        private final Fixture fixture;
        private final Vec3 origin;

        Trace(String name, Fixture fixture) {
            scenario = name;
            this.fixture = fixture;
            origin = fixture.player.position();
        }

        void step(GameTestHelper helper, int tick) {
            ServerPlayer player = fixture.player;
            Vec3 beforePos = player.position();
            Vec3 beforeVel = player.getDeltaMovement();
            // Fail on fixture interference before the real physics tick, rather than
            // weakening the unchanged exact displacement/velocity assertions below.
            helper.assertTrue(player.level().noCollision(player, player.getBoundingBox().expandTowards(beforeVel)),
                    "dry-air trajectory fixture must have a collision-free native swept box: "
                            + scenario + " tick=" + tick);
            // The test connection has no real movement packets, so explicitly
            // advance Player.tick via ServerPlayer.doTick once per actual server
            // tick. This is native dry air physics, not a pure-motion mock.
            player.doTick();
            log(tick);
            helper.assertFalse(player.onGround() || player.isInWater() || player.isInLava(),
                    "reference trajectory must stay in dry unobstructed air");
            Vec3 movement = player.position().subtract(beforePos);
            assertVec(helper, movement, beforeVel, "real tick displacement " + scenario + " tick=" + tick);
            Vec3 expected = new Vec3(beforeVel.x * 0.91F, (beforeVel.y - 0.08) * 0.98F, beforeVel.z * 0.91F);
            assertVec(helper, player.getDeltaMovement(), expected, "real dry-air velocity " + scenario + " tick=" + tick);
        }

        void log(int tick) {
            ServerPlayer p = fixture.player;
            Vec3 pos = p.position().subtract(origin);
            Vec3 vel = p.getDeltaMovement();
            CustomEnchantsMod.LOGGER.info(String.format(Locale.ROOT,
                    "CE_DJ_TRACE mc=%s scenario=%s tick=%d serverTick=%d px=%.9f py=%.9f pz=%.9f vx=%.9f vy=%.9f vz=%.9f sprint=%s onGround=%s",
                    SharedConstants.getCurrentVersion().getName(), scenario, tick, p.getServer().getTickCount(), pos.x, pos.y, pos.z,
                    vel.x, vel.y, vel.z, p.isSprinting(), p.onGround()));
        }
    }
}
