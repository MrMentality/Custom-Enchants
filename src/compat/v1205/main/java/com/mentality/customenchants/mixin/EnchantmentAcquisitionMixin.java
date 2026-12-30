package com.mentality.customenchants.mixin;

import com.mentality.customenchants.enchantment.CompatibleEnchantment;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.20.5/6 already checks canEnchant and isPrimaryItem in the native generator.
 * Preserve our old class-based primary/category filter without touching vanilla
 * or third-party enchantments, or admitting anvil-only extensions to the table. */
@Mixin(Enchantment.class)
public abstract class EnchantmentAcquisitionMixin {
    @Inject(method = "isPrimaryItem", at = @At("HEAD"), cancellable = true)
    private void customEnchants$restrictGeneratedItems(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof CompatibleEnchantment own) {
            cir.setReturnValue(own.legacyPrimaryItem(stack));
        }
    }
}
