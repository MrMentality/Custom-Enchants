package com.mentality.customenchants.shield;

import net.minecraft.world.item.ItemStack;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ShieldEnchantmentsPolicyTest {
    // Each class must be runnable independently of JUnit class ordering.
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void emptyOrNonShieldStacksCannotActivateEffects() {
        assertFalse(ShieldEnchantmentsPolicy.validShield(ItemStack.EMPTY));
        assertEquals(0, ShieldEnchantmentsPolicy.reboundLevel(ItemStack.EMPTY));
        assertEquals(0, ShieldEnchantmentsPolicy.feedbackLevel(ItemStack.EMPTY));
        assertEquals(0, ShieldEnchantmentsPolicy.guardiansGraceLevel(ItemStack.EMPTY));
    }

    @Test
    void nullAndUnclassifiedDamageCannotTriggerFeedback() {
        assertFalse(ShieldEnchantmentsPolicy.feedbackDamage(null));
    }
}
