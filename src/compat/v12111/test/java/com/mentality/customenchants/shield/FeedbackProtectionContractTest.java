package com.mentality.customenchants.shield;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeedbackProtectionContractTest {
    @Test
    void activeFeedbackShieldBlocksHarmfulEffectsWithoutDependingOnSource() {
        assertTrue(FeedbackEffectPolicy.shouldBlockState(true, true, 1, true));
        assertFalse(FeedbackEffectPolicy.shouldBlockState(false, true, 1, true));
        assertFalse(FeedbackEffectPolicy.shouldBlockState(true, false, 1, true));
        assertFalse(FeedbackEffectPolicy.shouldBlockState(true, true, 0, true));
        assertFalse(FeedbackEffectPolicy.shouldBlockState(true, true, 1, false));
    }

    @Test
    void effectApplicationBlocksOnlyNewHarmfulEffectsAndPreservesExistingEffects() throws Exception {
        String effectMixin = Files.readString(Path.of(
                "src/main/java/com/mentality/customenchants/mixin/FeedbackEffectApplicationMixin.java"));
        String policy = Files.readString(Path.of(
                "src/compat/v12111/main/java/com/mentality/customenchants/shield/FeedbackEffectPolicy.java"));
        String shieldMixin = Files.readString(Path.of(
                "src/compat/v1212/main/java/com/mentality/customenchants/mixin/ShieldFeedbackMixin.java"));

        assertTrue(effectMixin.contains("MobEffectCategory.HARMFUL"));
        assertTrue(effectMixin.contains("addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"));
        assertTrue(effectMixin.contains("addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"));
        assertTrue(effectMixin.contains("@Inject(method = \"forceAddEffect\""));
        assertTrue(effectMixin.contains("FeedbackEffectPolicy.shouldBlock((LivingEntity) (Object) this)"));
        assertFalse(effectMixin.contains("FeedbackEffectPolicy.shouldBlock((LivingEntity) (Object) this, source)"));
        assertFalse(policy.contains("source == null"));
        assertFalse(policy.contains("source.position()"));
        assertTrue(policy.contains("player.getUseItem()"));
        assertTrue(policy.contains("DataComponents.BLOCKS_ATTACKS"));
        assertTrue(policy.contains("player.isBlocking()"));
        assertTrue(policy.contains("shield.getItem() instanceof ShieldItem && blocks != null"));
        // Check the actual selected native server damage hooks, not the legacy
        // overlay's common-source predecessor.
        assertTrue(shieldMixin.contains("@Inject(method = \"hurtServer\", at = @At(\"HEAD\"), cancellable = true)"));
        assertTrue(shieldMixin.contains("@Inject(method = \"hurtServer\", at = @At(\"RETURN\"))"));
        assertTrue(shieldMixin.contains("if (!evidence.vanillaBlocked()) return;"));
        assertFalse(shieldMixin.contains("player.removeEffect("));
        assertTrue(shieldMixin.contains("if (!ShieldEnchantmentsPolicy.feedbackDamage(source)) return;"));
    }
}
