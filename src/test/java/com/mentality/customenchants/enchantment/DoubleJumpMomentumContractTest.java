package com.mentality.customenchants.enchantment;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DoubleJumpMomentumContractTest {
    @Test
    void predictsOnInputAndUsesApprovalOnlyAsAcknowledgement() throws Exception {
        String server = Files.readString(Path.of("src/main/java/com/mentality/customenchants/enchantment/DoubleJumpServerHandler.java"));
        String client = Files.readString(Path.of("src/client/java/com/mentality/customenchants/enchantment/DoubleJumpHandler.java"));
        String payload = Files.readString(Path.of("src/main/java/com/mentality/customenchants/net/DoubleJumpPayload.java"));

        assertTrue(server.contains("velocity.x + sprintImpulse.x"));
        assertTrue(server.contains("Math.max(velocity.y, DOUBLE_JUMP_Y_VELOCITY)"));
        assertTrue(server.contains("-Mth.sin(yawRadians) * VANILLA_SPRINT_JUMP_IMPULSE"));
        assertTrue(server.contains("Mth.cos(yawRadians) * VANILLA_SPRINT_JUMP_IMPULSE"));
        assertFalse(server.contains("payload.sprinting()"), "server must not grant sprint from a legacy client hint");
        assertTrue(server.contains("boolean sprinting = player.isSprinting()"));
        assertTrue(client.contains("applyLocalPrediction(player, sprinting, yawDegrees)"));
        assertTrue(client.contains("new DoubleJumpPayload(sprinting, yawDegrees)"));
        assertTrue(server.contains("payload.yawDegrees()"));
        assertTrue(server.contains("applyAirborneJumpVelocity(player, sprinting, player.getYRot())"));
        assertFalse(server.contains("context.server().execute"), "already server-thread Fabric callback must preserve packet order");
        assertTrue(server.contains("player.needsSync = true"));
        assertFalse(server.contains("player.hurtMarked ="), "jump must neither force nor clear owner hurt movement");
        assertTrue(client.contains("Float.isFinite(yawDegrees)"));
        assertFalse(client.contains("current.x + payload.horizontalImpulseX()"));
        assertTrue(client.contains("payload.sequence() <= lastApprovalSequence"));
        assertTrue(payload.contains("ByteBufCodecs.BOOL"));
        assertTrue(payload.contains("ByteBufCodecs.FLOAT"));
        assertFalse(server.contains("ClientboundSetEntityMotionPacket"));
    }
}
