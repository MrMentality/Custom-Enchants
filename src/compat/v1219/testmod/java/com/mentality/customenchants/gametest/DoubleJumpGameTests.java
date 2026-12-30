package com.mentality.customenchants.gametest;

import com.mentality.customenchants.enchantment.DoubleJumpServerHandler;
import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.net.DoubleJumpApprovedPayload;
import com.mentality.customenchants.net.DoubleJumpPayload;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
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

public final class DoubleJumpGameTests {
    private static final double EPS = 1.0E-5;
    private static final Vec3 FALLING = new Vec3(0.13, -0.2, -0.09);
    private static final Vec3 SPRINT_90 = new Vec3(-0.2, 0.0, 0.0);

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void doubleJumpRealActivationAndTrackingPackets(GameTestHelper helper) throws Exception {
        try (Fixture fixture = create(helper, true, false)) {
            ServerPlayer player = fixture.player;
            List<Packet<?>> observers = new ArrayList<>();
            ServerEntity tracker = trackingEntity(helper, player, observers, fixture.connection);
            tracker.sendChanges(); // establish a tracker tick and discard its initial bookkeeping
            observers.clear();
            fixture.connection.sent.clear();

            // The approved 1.21.11 native fixture also checks the exact seeded wear roll.
            long seed = 41L;
            player.getRandom().setSeed(seed);
            int expectedWear = player.getRandom().nextFloat() < 0.67F ? 1 : 0;
            player.getRandom().setSeed(seed);
            ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
            int damageBefore = boots.getDamageValue();
            // Contrary wire hints cannot alter the server sprint or direction.
            activate(player, new DoubleJumpPayload(false, 0.0F));
            NativeGameTestAssertions.assertTrue(helper, boots.getDamageValue() - damageBefore == expectedWear,
                    "accepted jump must preserve exact seeded durability probability");
            assertVector(helper, player.getDeltaMovement(), new Vec3(-0.07, 0.42, -0.09),
                    "actual sprinting server activation");
            NativeGameTestAssertions.assertTrue(helper, player.fallDistance == 0.0F && NativeTrackingState.isMarked(player) && !player.hurtMarked,
                    "jump must reset falling and mark observer tracking, without requesting full owner velocity");
            assertApproval(helper, fixture, 1, 0.42, SPRINT_90);

            tracker.sendChanges();
            NativeGameTestAssertions.assertTrue(helper, motions(observers, player) > 0, "observer must receive actual velocity");
            NativeGameTestAssertions.assertTrue(helper, motions(fixture.connection.sent, player) == 0,
                    "jump alone must not emit a full owner velocity packet");
            System.out.printf(Locale.ROOT, "CE_DJ_PACKETS mc=%s scenario=sprint90 approvals=%d ownerMotion=%d observerMotion=%d%n",
                    SharedConstants.getCurrentVersion().name(), approvals(fixture).size(), motions(fixture.connection.sent, player), motions(observers, player));
        }

        try (Fixture fixture = create(helper, false, false)) {
            activate(fixture.player, new DoubleJumpPayload(true, 0.0F)); // forge sprint and direction
            assertVector(helper, fixture.player.getDeltaMovement(), new Vec3(0.13, 0.42, -0.09),
                    "non-sprinting server activation cannot be converted into sprint by a hint");
            assertApproval(helper, fixture, 1, 0.42, Vec3.ZERO);
        }

        try (Fixture fixture = create(helper, true, true)) {
            ServerPlayer player = fixture.player;
            List<Packet<?>> observers = new ArrayList<>();
            ServerEntity tracker = trackingEntity(helper, player, observers, fixture.connection);
            tracker.sendChanges();
            observers.clear();
            fixture.connection.sent.clear();
            // An unrelated incoming damage/knockback correction is not suppressed or cleared.
            player.hurtMarked = true;
            activate(player, new DoubleJumpPayload(true, 90.0F));
            assertVector(helper, player.getDeltaMovement(), new Vec3(-0.07, 0.6, -0.09),
                    "already higher rising Y must remain unchanged");
            assertApproval(helper, fixture, 1, 0.6, SPRINT_90);
            NativeGameTestAssertions.assertTrue(helper, player.hurtMarked, "jump must preserve preexisting damage sync marker");
            tracker.sendChanges();
            NativeGameTestAssertions.assertTrue(helper, motions(fixture.connection.sent, player) == 1,
                    "existing unrelated motion correction must still reach owner");
            System.out.printf(Locale.ROOT,"CE_DJ_PACKETS mc=%s scenario=existing_damage approvals=%d ownerMotion=%d observerMotion=%d%n",
                    SharedConstants.getCurrentVersion().name(), approvals(fixture).size(), motions(fixture.connection.sent, player), motions(observers, player));
        }
        helper.succeed();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void doubleJumpRejectsIneligibleAndDuplicateRequests(GameTestHelper helper) throws Exception {
        // Real private handler is invoked directly; transport/connected-client input is out of this fixture's scope.
        Fixture fixture = create(helper, false, false);
        try {
            ServerPlayer player = fixture.player;
            ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
            DoubleJumpPayload request = new DoubleJumpPayload(false, 90.0F);
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            activate(player, request);
            assertRejected(helper, fixture, FALLING, 0, "missing enchanted boots");
            player.setItemSlot(EquipmentSlot.FEET, boots);
            player.setOnGround(true);
            activate(player, request);
            assertRejected(helper, fixture, FALLING, 0, "grounded");
            player.setOnGround(false);
            activate(player, new DoubleJumpPayload(true, Float.NaN));
            assertRejected(helper, fixture, FALLING, 0, "malformed yaw");
            player.setSwimming(true);
            activate(player, request);
            assertRejected(helper, fixture, FALLING, 0, "swimming");
            player.setSwimming(false);
            activate(player, request);
            Vec3 accepted = new Vec3(0.13, 0.42, -0.09);
            assertVector(helper, player.getDeltaMovement(), accepted, "valid activation after refusals");
            assertApproval(helper, fixture, 1, 0.42, Vec3.ZERO);
            int acceptedWear = boots.getDamageValue();
            activate(player, request);
            assertRejected(helper, fixture, accepted, 1, "duplicate airtime request");
            NativeGameTestAssertions.assertTrue(helper, boots.getDamageValue() == acceptedWear,
                    "duplicate airtime request must not consume further wear");

            // Invoke the same observation method registered for END_SERVER_TICK.
            player.setOnGround(true);
            observe(player);
            player.setOnGround(false);
            player.setDeltaMovement(FALLING);
            activate(player, request);
            assertRejected(helper, fixture, FALLING, 1, "landing does not bypass ten-tick cooldown");

            helper.runAfterDelay(10, () -> {
                try (fixture) {
                    activate(player, request);
                    assertVector(helper, player.getDeltaMovement(), accepted, "new airborne grant after landing/cooldown");
                    assertApproval(helper, fixture, 2, 0.42, Vec3.ZERO);
                    activate(player, request);
                    assertRejected(helper, fixture, accepted, 2, "repeat on next airtime");
                    helper.succeed();
                } catch (Exception ex) {
                    throw new AssertionError(ex);
                }
            });
        } catch (Throwable ex) {
            fixture.close();
            throw ex;
        }
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void doubleJumpServerTrajectoryTrace(GameTestHelper helper) throws Exception {
        Fixture sprint = create(helper, true, false, 1);
        Fixture nonSprint = create(helper, false, false, 5);
        try {
            TraceCase[] traces = {new TraceCase(sprint, "sprint90"), new TraceCase(nonSprint, "nonSprint")};
            // The first test stand hit a block below the original start height at t12.
            // Verify a much higher, explicitly unobstructed scene before measuring.
            for (TraceCase sample : traces) {
                ServerPlayer player = sample.fixture.player;
                NativeGameTestAssertions.assertTrue(helper, helper.getLevel().noCollision(player, player.getBoundingBox().inflate(2.0, 3.0, 2.0))
                                && !player.isInWater() && !player.isInLava(),
                        "trace fixture must have a clear, dry swept volume");
                sample.trace(-1);
                activate(player, new DoubleJumpPayload(player.isSprinting(), 90.0F));
                assertVector(helper, player.getDeltaMovement(),
                        new Vec3(player.isSprinting() ? -0.07 : 0.13, 0.42, -0.09), "take-off impulse");
                sample.trace(0);
            }
            for (int tick = 1; tick <= 12; tick++) {
                final int currentTick = tick;
                helper.runAfterDelay(tick, () -> {
                    try {
                        for (TraceCase sample : traces) {
                            ServerPlayer player = sample.fixture.player;
                            Vec3 beforePos = player.position();
                            Vec3 beforeVelocity = player.getDeltaMovement();
                            // Recheck the native swept volume on every real tick. A nearby
                            // test structure changed during a previous launch; any collision
                            // is a fixture failure, not a reason to weaken the physics oracle.
                            NativeGameTestAssertions.assertTrue(helper, player.level().noCollision(player,
                                            player.getBoundingBox().expandTowards(beforeVelocity)),
                                    "trace fixture must remain collision-free before tick " + currentTick);
                            player.doTick();
                            sample.trace(currentTick);
                            Vec3 afterVelocity = player.getDeltaMovement();
                            assertVector(helper, player.position().subtract(beforePos), beforeVelocity,
                                    "unobstructed dry-air position integration at tick " + currentTick);
                            assertVector(helper, afterVelocity,
                                    new Vec3(beforeVelocity.x * 0.91F, (beforeVelocity.y - 0.08) * 0.98F, beforeVelocity.z * 0.91F),
                                    "unobstructed dry-air gravity and drag at tick " + currentTick);
                            NativeGameTestAssertions.assertFalse(helper, player.onGround(), "trace must remain airborne");
                        }
                        if (currentTick == 12) {
                            sprint.close();
                            nonSprint.close();
                            helper.succeed();
                        }
                    } catch (Throwable ex) {
                        sprint.close();
                        nonSprint.close();
                        throw ex;
                    }
                });
            }
        } catch (Throwable ex) {
            sprint.close();
            nonSprint.close();
            throw ex;
        }
    }

    private record TraceCase(Fixture fixture, String scenario, Vec3 origin) {
        TraceCase(Fixture fixture, String scenario) { this(fixture, scenario, fixture.player.position()); }

        void trace(int tick) {
            ServerPlayer player = fixture.player;
            Vec3 p = player.position().subtract(origin);
            Vec3 v = player.getDeltaMovement();
            System.out.printf(Locale.ROOT,
                    "CE_DJ_TRACE mc=%s scenario=%s tick=%d serverTick=%d px=%.9f py=%.9f pz=%.9f vx=%.9f vy=%.9f vz=%.9f sprint=%s onGround=%s%n",
                    SharedConstants.getCurrentVersion().name(), scenario, tick, player.level().getServer().getTickCount(), p.x, p.y, p.z, v.x, v.y, v.z,
                    player.isSprinting(), player.onGround());
        }
    }

    /** Native 1.21.9+ recipient routing, with separate owner and observer recorders. */
    private static ServerEntity trackingEntity(GameTestHelper helper, ServerPlayer player,
                                                List<Packet<?>> observers, RecordingConnection owner) {
        return new ServerEntity(helper.getLevel(), player, 1, true, new ServerEntity.Synchronizer() {
            @Override
            public void sendToTrackingPlayers(Packet<? super ClientGamePacketListener> packet) {
                observers.add(packet);
            }

            @Override
            public void sendToTrackingPlayersAndSelf(Packet<? super ClientGamePacketListener> packet) {
                observers.add(packet);
                owner.send(packet);
            }

            @Override
            public void sendToTrackingPlayersFiltered(Packet<? super ClientGamePacketListener> packet,
                                                       Predicate<ServerPlayer> predicate) {
                observers.add(packet);
            }
        });
    }

    private static int motions(List<Packet<?>> packets, ServerPlayer player) {
        return (int) packets.stream().filter(p -> p instanceof ClientboundSetEntityMotionPacket motion
                && motion.getId() == player.getId()).count();
    }

    private static List<DoubleJumpApprovedPayload> approvals(Fixture fixture) {
        return fixture.connection.sent.stream().filter(p -> p instanceof ClientboundCustomPayloadPacket)
                .map(p -> ((ClientboundCustomPayloadPacket) p).payload())
                .filter(p -> p instanceof DoubleJumpApprovedPayload)
                .map(p -> (DoubleJumpApprovedPayload) p).toList();
    }

    private static void assertApproval(GameTestHelper helper, Fixture fixture, int sequence, double y, Vec3 impulse) {
        List<DoubleJumpApprovedPayload> sent = approvals(fixture);
        NativeGameTestAssertions.assertTrue(helper, sent.size() == sequence, "exactly one approval per accepted jump");
        DoubleJumpApprovedPayload ack = sent.get(sequence - 1);
        NativeGameTestAssertions.assertTrue(helper, ack.sequence() == sequence && Math.abs(ack.verticalVelocity() - y) < EPS,
                "approval must contain accepted sequence and authoritative Y");
        assertVector(helper, new Vec3(ack.horizontalImpulseX(), 0, ack.horizontalImpulseZ()), impulse,
                "approval must carry authoritative sprint delta");
    }

    private static void assertRejected(GameTestHelper helper, Fixture fixture, Vec3 velocity, int approvals, String state) {
        assertVector(helper, fixture.player.getDeltaMovement(), velocity, "rejected request preserves velocity: " + state);
        NativeGameTestAssertions.assertTrue(helper, approvals(fixture).size() == approvals, "rejected request must not emit approval: " + state);
    }

    private static void assertVector(GameTestHelper helper, Vec3 actual, Vec3 expected, String message) {
        NativeGameTestAssertions.assertTrue(helper, actual.distanceToSqr(expected) < EPS * EPS,
                message + " expected=" + expected + " actual=" + actual);
    }

    private static void activate(ServerPlayer player, DoubleJumpPayload request) throws Exception {
        Method method = DoubleJumpServerHandler.class.getDeclaredMethod("handleDoubleJump",
                ServerPlayer.class, DoubleJumpPayload.class);
        method.setAccessible(true);
        method.invoke(null, player, request);
    }

    private static void observe(ServerPlayer player) throws Exception {
        Method method = DoubleJumpServerHandler.class.getDeclaredMethod("observePlayer", ServerPlayer.class);
        method.setAccessible(true);
        method.invoke(null, player);
    }

    private static Fixture create(GameTestHelper helper, boolean sprint, boolean rising) {
        return create(helper, sprint, rising, 1);
    }

    private static Fixture create(GameTestHelper helper, boolean sprint, boolean rising, int x) {
        // Vanilla's makeMockServerPlayerInLevel is creative in 1.21.1, so construct a
        // normal survival player and a packet-recording local stub instead.
        GameProfile profile = new GameProfile(UUID.randomUUID(), "ce-jump-fixture");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), profile,
                cookie.clientInformation());
        RecordingConnection connection = new RecordingConnection();
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        player.connection = new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player, cookie);
        // From 1.21.9 the constructor inherits the GameTest world's Creative mode.
        // Transition through the native game-mode API before setting airborne state.
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        connection.sent.clear();
        BlockPos at = helper.absolutePos(new BlockPos(x, 32, 1));
        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setYRot(90.0F);
        player.setXRot(0.0F);
        player.setOnGround(false);
        player.setSprinting(sprint);
        ItemStack boots = new ItemStack(Items.DIAMOND_BOOTS);
        boots.enchant(EnchantmentAccess.resolve(ModEnchantments.DOUBLE_JUMP, helper.getLevel().registryAccess())
                .orElseThrow(), 1);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        player.setDeltaMovement(rising ? new Vec3(0.13, 0.6, -0.09) : FALLING);
        player.fallDistance = 3.5F;
        NativeTrackingState.clear(player);
        player.hurtMarked = false;
        NativeGameTestAssertions.assertTrue(helper, player.gameMode() == GameType.SURVIVAL && !player.getAbilities().flying,
                "fixture requires actual native survival mode without flight: mode=" + player.gameMode()
                        + ", hp=" + player.getHealth() + ", grounded=" + player.onGround()
                        + ", flying=" + player.getAbilities().flying);
        NativeGameTestAssertions.assertTrue(helper, player.isAlive() && !player.isCreative() && !player.isSpectator() && !player.onGround(),
                "fixture must be a live airborne survival player");
        return new Fixture(player, connection, channel);
    }

    private static final class RecordingConnection extends Connection {
        final List<Packet<?>> sent = new ArrayList<>();
        RecordingConnection() { super(PacketFlow.SERVERBOUND); }
        @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
            sent.add(packet);
        }
    }

    private record Fixture(ServerPlayer player, RecordingConnection connection, EmbeddedChannel channel) implements AutoCloseable {
        @Override public void close() {
            DoubleJumpServerHandler.clear(player.getUUID());
            channel.finishAndReleaseAll();
            player.discard();
        }
    }
}
