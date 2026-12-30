package com.mentality.customenchants.gametest;

import com.mentality.customenchants.CustomEnchantsMod;
import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.DoubleJumpServerHandler;
import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.net.DoubleJumpApprovedPayload;
import com.mentality.customenchants.net.DoubleJumpPayload;
import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

/** Real server-side packet/physics harness, not a local-player or visual-motion test. */
public final class DoubleJumpGameTests {
    private static final Vec3 FALLING = new Vec3(0.13D, -0.2D, -0.09D);
    private static final Vec3 RISING = new Vec3(0.13D, 0.60D, -0.09D);
    private static final double EPSILON = 1.0E-6D;

    @GameTest(maxTicks = 100)
    public void doubleJumpRealActivationAndTrackingPackets(GameTestHelper helper) {
        Fixture sprint = fixture(helper, FALLING, true, 90.0F, true);
        Fixture walk = fixture(helper, FALLING, false, 0.0F, true);
        Fixture rising = fixture(helper, RISING, false, 0.0F, true);
        Fixture sprintHintMismatch = fixture(helper, FALLING, true, 90.0F, true);
        Fixture walkHintMismatch = fixture(helper, FALLING, false, 90.0F, true);
        Fixture unrelatedMarked = fixture(helper, FALLING, true, 90.0F, true);
        try {
            // First test identical, ordinary inputs to isolate the owner-packet regression.
            checkAccepted(helper, sprint, true, 90.0F, new Vec3(-0.07D, 0.42D, -0.09D));
            checkAccepted(helper, walk, false, 0.0F, new Vec3(0.13D, 0.42D, -0.09D));
            checkAccepted(helper, rising, false, 0.0F, RISING);
            // Intentionally contradictory legacy hints. Actual server sprint/yaw is authoritative.
            checkAccepted(helper, sprintHintMismatch, false, 0.0F, new Vec3(-0.07D, 0.42D, -0.09D));
            checkAccepted(helper, walkHintMismatch, true, 0.0F, new Vec3(0.13D, 0.42D, -0.09D));
            unrelatedMarked.player.hurtMarked = true; // prior independent damage/knockback
            invokeActivation(unrelatedMarked.player, new DoubleJumpPayload(true, 90.0F));
            helper.assertTrue(unrelatedMarked.player.hurtMarked,
                    "jump must not clear an unrelated pending vanilla owner motion");
            unrelatedMarked.tracker.sendChanges();
            helper.assertTrue(unrelatedMarked.owner.ownerMotionCount() == 1,
                    "unrelated owner motion must still be sent by vanilla tracker");
            helper.succeed();
        } finally {
            cleanup(sprint, walk, rising, sprintHintMismatch, walkHintMismatch, unrelatedMarked);
        }
    }

    private static void checkAccepted(GameTestHelper helper, Fixture f, boolean sprint, float yaw, Vec3 expected) {
        long seed = 41L;
        f.player.getRandom().setSeed(seed);
        int expectedWear = f.player.getRandom().nextFloat() < 0.67F ? 1 : 0;
        f.player.getRandom().setSeed(seed);
        int damageBefore = f.player.getItemBySlot(EquipmentSlot.FEET).getDamageValue();
        Vec3 before = f.player.getDeltaMovement();
        invokeActivation(f.player, new DoubleJumpPayload(sprint, yaw));
        assertVector(helper, f.player.getDeltaMovement(), expected, "server accepted impulse");
        helper.assertTrue(f.player.fallDistance == 0.0D, "accepted jump must reset fall distance");
        helper.assertTrue(f.player.getItemBySlot(EquipmentSlot.FEET).getDamageValue() - damageBefore == expectedWear,
                "accepted jump must preserve exact seeded durability probability");
        helper.assertTrue(f.owner.approvals().size() == 1, "accepted jump must send one approval");
        DoubleJumpApprovedPayload approval = f.owner.approvals().getFirst();
        helper.assertTrue(approval.sequence() == 1L, "fresh player's first approval sequence must be one");
        helper.assertTrue(Math.abs(approval.verticalVelocity() - expected.y) <= EPSILON,
                "approval must carry the actual accepted Y component");
        helper.assertTrue(Math.abs(approval.horizontalImpulseX() - (expected.x - FALLING.x)) <= EPSILON
                        && Math.abs(approval.horizontalImpulseZ() - (expected.z - FALLING.z)) <= EPSILON,
                "approval must carry only the accepted horizontal impulse delta");
        helper.assertTrue(f.player.needsSync && !f.player.hurtMarked,
                "accepted jump must mark vanilla observer tracking, not a forced owner movement update");
        f.tracker.sendChanges(); // actual vanilla method; Synchronizer collects recipients, not fake logic
        List<ClientboundSetEntityMotionPacket> updates = f.tracking.stream()
                .filter(p -> p instanceof ClientboundSetEntityMotionPacket motion && motion.getId() == f.player.getId())
                .map(ClientboundSetEntityMotionPacket.class::cast).toList();
        if (before.distanceToSqr(expected) > 1.0E-7D) {
            helper.assertTrue(updates.size() == 1, "changed motion must reach observers exactly once");
            assertVector(helper, updates.getFirst().getMovement(), expected, "observed motion packet");
        } else {
            // Vanilla 1.21.11 sendChanges deliberately does not retransmit unchanged motion.
            // This preserves the already-rising Y floor without requiring a redundant update.
            helper.assertTrue(updates.isEmpty(), "unchanged rising motion needs no observer packet");
        }
        helper.assertTrue(f.owner.ownerMotionCount() == 0,
                "jump prediction ACK must not be followed by forced full owner movement");
        CustomEnchantsMod.LOGGER.info("DJ_PACKET_TRACE mc=1.21.11 serverYaw={} serverSprint={} hintYaw={} hintSprint={} beforeSendExpected={} approvalY={} approvalDX={} approvalDZ={} trackingMotion={} ownerMotion={}",
                f.player.getYRot(), f.player.isSprinting(), yaw, sprint, expected, approval.verticalVelocity(), approval.horizontalImpulseX(), approval.horizontalImpulseZ(),
                f.tracking.stream().filter(ClientboundSetEntityMotionPacket.class::isInstance).count(), f.owner.ownerMotionCount());
    }

    @GameTest(maxTicks = 100)
    public void doubleJumpRejectsIneligibleAndDuplicateRequests(GameTestHelper helper) {
        Fixture f = fixture(helper, FALLING, false, 0.0F, true);
        try {
            f.player.setOnGround(true);
            invokeActivation(f.player, new DoubleJumpPayload(false, 0.0F));
            helper.assertTrue(f.owner.approvals().isEmpty(), "grounded request must be refused");
            f.player.setOnGround(false);
            f.player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            invokeActivation(f.player, new DoubleJumpPayload(false, 0.0F));
            helper.assertTrue(f.owner.approvals().isEmpty(), "request without enchanted boots must be refused");
            f.player.setItemSlot(EquipmentSlot.FEET, f.boots);
            invokeActivation(f.player, new DoubleJumpPayload(false, Float.NaN));
            helper.assertTrue(f.owner.approvals().isEmpty(), "non-finite yaw must be refused");
            assertVector(helper, f.player.getDeltaMovement(), FALLING, "refused requests must not alter motion");
            invokeActivation(f.player, new DoubleJumpPayload(false, 0.0F));
            helper.assertTrue(f.owner.approvals().size() == 1, "refused requests cannot consume valid airtime");
            Vec3 accepted = f.player.getDeltaMovement();
            int acceptedWear = f.boots.getDamageValue();
            invokeActivation(f.player, new DoubleJumpPayload(false, 0.0F));
            helper.assertTrue(f.owner.approvals().size() == 1 && f.boots.getDamageValue() == acceptedWear,
                    "same airtime request must not send another approval or consume wear");
            assertVector(helper, f.player.getDeltaMovement(), accepted, "duplicate cannot change motion");
            helper.succeed();
        } finally {
            cleanup(f);
        }
    }

    @GameTest(maxTicks = 100)
    public void doubleJumpServerTrajectoryTrace(GameTestHelper helper) {
        Fixture sprint = fixture(helper, FALLING, true, 90.0F, true, 1, 1);
        Fixture walk = fixture(helper, FALLING, false, 0.0F, true, 5, 1);
        // Clear above the generated 8x8x8 template and neighboring structure barriers.
        for (Fixture f : List.of(sprint, walk)) {
            f.player.setPos(f.player.getX(), f.player.getY() + 24D, f.player.getZ());
            helper.assertTrue(helper.getLevel().noCollision(f.player, f.player.getBoundingBox().inflate(2D, 3D, 2D)),
                    "trace fixture must have a clear swept volume before measuring");
        }
        Trace sprintTrace = new Trace("sprint90", sprint);
        Trace walkTrace = new Trace("nonSprint", walk);
        sprintTrace.log(-1);
        walkTrace.log(-1);
        checkAccepted(helper, sprint, true, 90.0F, new Vec3(-0.07D, 0.42D, -0.09D));
        checkAccepted(helper, walk, false, 0.0F, new Vec3(0.13D, 0.42D, -0.09D));
        sprintTrace.log(0);
        walkTrace.log(0);
        int[] lastTick = {sprint.player.level().getServer().getTickCount()};
        int[] steps = {0};
        helper.onEachTick(() -> {
            int now = sprint.player.level().getServer().getTickCount();
            if (now == lastTick[0]) return;
            helper.assertTrue(now == lastTick[0] + 1, "trajectory samples must be consecutive server ticks");
            lastTick[0] = now;
            int tick = ++steps[0];
            if (sprint.player.isRemoved() || walk.player.isRemoved()) return;
            try {
                sprintTrace.step(helper, tick);
                walkTrace.step(helper, tick);
            } catch (Throwable e) {
                cleanup(sprint, walk);
                throw e;
            }
            if (tick == 12) {
                cleanup(sprint, walk);
                helper.succeed();
            }
        });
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
            // No movement packets from the dummy owner: advance actual native Player.tick once
            // per actual game tick, as in the 1.20.1 reference, in dry unobstructed air.
            helper.assertTrue(helper.getLevel().noCollision(player, player.getBoundingBox().expandTowards(beforeVel)),
                    "trace fixture must remain free of colliding blocks and entities");
            player.doTick();
            log(tick);
            helper.assertFalse(player.onGround() || player.isInWater() || player.isInLava(),
                    "trajectory must stay in dry unobstructed air");
            assertVector(helper, player.position().subtract(beforePos), beforeVel,
                    "real tick displacement " + scenario + " tick=" + tick);
            assertVector(helper, player.getDeltaMovement(), new Vec3(beforeVel.x * 0.91F,
                    (beforeVel.y - 0.08D) * 0.98F, beforeVel.z * 0.91F),
                    "real dry-air velocity " + scenario + " tick=" + tick);
        }
        void log(int tick) {
            ServerPlayer player = fixture.player;
            Vec3 p = player.position().subtract(origin);
            Vec3 v = player.getDeltaMovement();
            CustomEnchantsMod.LOGGER.info(String.format(Locale.ROOT,
                    "CE_DJ_TRACE mc=1.21.11 scenario=%s tick=%d serverTick=%d px=%.9f py=%.9f pz=%.9f vx=%.9f vy=%.9f vz=%.9f sprint=%s onGround=%s",
                    scenario, tick, player.level().getServer().getTickCount(), p.x, p.y, p.z,
                    v.x, v.y, v.z, player.isSprinting(), player.onGround()));
        }
    }

    private static Fixture fixture(GameTestHelper helper, Vec3 velocity, boolean sprint, float yaw, boolean enchanted) {
        return fixture(helper, velocity, sprint, yaw, enchanted, 0, 0);
    }

    private static Fixture fixture(GameTestHelper helper, Vec3 velocity, boolean sprint, float yaw, boolean enchanted, int x, int z) {
        var level = helper.getLevel();
        UUID uuid = UUID.randomUUID();
        var profile = new GameProfile(uuid, "ce-jump-" + uuid.toString().substring(0, 8));
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        CaptureConnection owner = new CaptureConnection(player.getId());
        // Same private (no socket or account) connection setup as vanilla makeMockServerPlayerInLevel.
        EmbeddedChannel channel = new EmbeddedChannel(owner);
        level.getServer().getPlayerList().placeNewPlayer(owner, player, CommonListenerCookie.createInitial(profile, false));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        BlockPos at = helper.absolutePos(new BlockPos(x, 8, z));
        player.setPos(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
        player.setOnGround(false);
        player.setYRot(yaw);
        player.setSprinting(sprint);
        player.setDeltaMovement(velocity);
        player.fallDistance = 3.5D;
        ItemStack boots = new ItemStack(Items.IRON_BOOTS);
        if (enchanted) boots.enchant(EnchantmentAccess.resolve(ModEnchantments.DOUBLE_JUMP,
                level.registryAccess()).orElseThrow(), 1);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        helper.assertTrue(ModConfig.get().doubleJumpEnabled, "fixture requires enabled Double Jump");
        helper.assertTrue(player.isAlive() && !player.isRemoved() && !player.isCreative() && !player.isSpectator(),
                "fixture requires alive survival player");
        helper.assertFalse(player.isPassenger() || player.isVehicle() || player.onGround(),
                "fixture requires airborne unmounted player");
        helper.assertFalse(player.isInWater() || player.isSwimming() || player.isUnderWater()
                || player.isInLava() || player.isFallFlying(), "fixture requires dry ordinary airborne player");
        helper.assertTrue(Float.isFinite(player.getYRot()) && Double.isFinite(player.getX())
                && Double.isFinite(player.getY()) && Double.isFinite(player.getZ()), "finite fixture state");
        helper.assertTrue(!enchanted || EnchantmentAccess.getLevel(player.getItemBySlot(EquipmentSlot.FEET),
                ModEnchantments.DOUBLE_JUMP) == 1, "fixture requires actually equipped Double Jump boots");
        player.getRandom().setSeed(95293L);
        List<Packet<?>> tracking = new ArrayList<>();
        ServerEntity tracker = new ServerEntity(level, player, 3, false, new ServerEntity.Synchronizer() {
            @Override
            public void sendToTrackingPlayers(Packet<? super ClientGamePacketListener> packet) {
                tracking.add(packet);
            }
            @Override
            public void sendToTrackingPlayersAndSelf(Packet<? super ClientGamePacketListener> packet) {
                tracking.add(packet);
                owner.send(packet);
            }
            @Override
            public void sendToTrackingPlayersFiltered(Packet<? super ClientGamePacketListener> packet,
                                                      Predicate<ServerPlayer> predicate) {
                tracking.add(packet);
            }
        });
        player.needsSync = false;
        player.hurtMarked = false;
        tracker.sendChanges();
        owner.packets.clear();
        tracking.clear();
        return new Fixture(player, boots, owner, channel, tracking, tracker);
    }

    /** Test-only entry into the exact production handler registered for the C2S payload. */
    private static void invokeActivation(ServerPlayer player, DoubleJumpPayload payload) {
        try {
            Method method = DoubleJumpServerHandler.class.getDeclaredMethod("handleDoubleJump", ServerPlayer.class, DoubleJumpPayload.class);
            method.setAccessible(true);
            method.invoke(null, player, payload);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("could not exercise the production jump handler", e);
        }
    }

    private static void assertVector(GameTestHelper helper, Vec3 actual, Vec3 expected, String message) {
        helper.assertTrue(actual.distanceToSqr(expected) <= EPSILON * EPSILON,
                message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void cleanup(Fixture... fixtures) {
        for (Fixture f : fixtures) {
            DoubleJumpServerHandler.clear(f.player.getUUID());
            f.player.level().getServer().getPlayerList().remove(f.player);
            f.channel.finishAndReleaseAll();
        }
    }

    private record Fixture(ServerPlayer player, ItemStack boots, CaptureConnection owner,
                           EmbeddedChannel channel, List<Packet<?>> tracking, ServerEntity tracker) {}

    private static final class CaptureConnection extends Connection {
        final List<Packet<?>> packets = new ArrayList<>();
        private final int ownerId;
        CaptureConnection(int id) { super(PacketFlow.SERVERBOUND); ownerId = id; }
        @Override public void send(Packet<?> packet) { packets.add(packet); }
        @Override public void send(Packet<?> packet, ChannelFutureListener listener) { packets.add(packet); }
        @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) { packets.add(packet); }
        long ownerMotionCount() { return packets.stream().filter(p ->
                p instanceof ClientboundSetEntityMotionPacket motion && motion.getId() == ownerId).count(); }
        List<DoubleJumpApprovedPayload> approvals() {
            return packets.stream().filter(ClientboundCustomPayloadPacket.class::isInstance)
                    .map(ClientboundCustomPayloadPacket.class::cast).map(ClientboundCustomPayloadPacket::payload)
                    .filter(DoubleJumpApprovedPayload.class::isInstance).map(DoubleJumpApprovedPayload.class::cast).toList();
        }
    }
}
