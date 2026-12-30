package com.mentality.customenchants.enchantment;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guards the server-authoritative movement path when a live ServerPlayer is unavailable to unit tests. */
class DoubleJumpServerHandlerContractTest {
    @Test
    void airborneJumpUsesExplicitVelocityAndSynchronizesItBeforeParticles() throws IOException {
        String source = Files.readString(Path.of("src/compat/v12111/main/java/com/mentality/customenchants/enchantment/DoubleJumpServerHandler.java"));

        assertFalse(source.contains("player.jumpFromGround()"),
                "jumpFromGround is grounded-only and cannot implement an airborne second jump");
        assertTrue(source.contains("player.setDeltaMovement("));
        assertTrue(source.contains("player.needsSync = true"));
        assertFalse(source.contains("player.hurtMarked = true"),
                "jump tracking must not force a full owner velocity packet");
        assertFalse(source.contains("player.hurtMarked = false"),
                "unrelated pending damage velocity synchronization must not be suppressed");
        assertFalse(source.contains("context.server().execute("),
                "typed Fabric play receiver already runs on the server thread");
        assertFalse(source.contains("ClientboundSetEntityMotionPacket"),
                "a stale full-vector owner packet can overwrite sprint X/Z prediction");
        assertTrue(source.contains("new DoubleJumpApprovedPayload(sequence, after.y"));
        assertTrue(source.indexOf("new DoubleJumpApprovedPayload(sequence, after.y")
                        < source.indexOf("sendParticles(ParticleTypes.CLOUD"),
                "particles are emitted only after the authoritative velocity is synchronized");
    }

    @Test
    void stateIsNotConsumedUntilTheBootEnchantmentIsConfirmed() throws IOException {
        String source = Files.readString(Path.of("src/compat/v12111/main/java/com/mentality/customenchants/enchantment/DoubleJumpServerHandler.java"));
        assertTrue(source.indexOf("ItemStack boots") < source.indexOf("DoubleJumpServerValidator.accept("));
    }
}
