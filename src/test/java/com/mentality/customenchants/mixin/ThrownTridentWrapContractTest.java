package com.mentality.customenchants.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** The wrapper must preserve native success/failure on targets outside its LivingEntity effect scope. */
class ThrownTridentWrapContractTest {
    @Test
    void preservesVanillaResultWithoutEnteringLivingEffectBranch() throws Exception {
        Method wrapper = ThrownTridentMixin.class.getDeclaredMethod(
                "customEnchants$applyAfterDamage", Entity.class, DamageSource.class, float.class, Operation.class);
        wrapper.setAccessible(true);
        var mixin = new ThrownTridentMixin() {};
        // A null sentinel is not a LivingEntity. This tests the exact early-return
        // wrapper contract, not actual collision or damage behavior in the game.
        for (boolean nativeResult : new boolean[]{true, false}) {
            AtomicInteger calls = new AtomicInteger();
            Operation<Boolean> original = arguments -> { calls.incrementAndGet(); return nativeResult; };
            assertEquals(nativeResult, wrapper.invoke(mixin, null, null, 8.0f, original));
            assertEquals(1, calls.get(), "native damage operation must only run once");
        }
    }
}
