package com.mentality.customenchants.mixin;

import com.mentality.customenchants.CustomEnchantsMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 1.20.1 uses the broad EnchantmentCategory, not canEnchant(ItemStack),
 * for table/level-based candidate selection. Enforce our narrower supported-item
 * declarations without adding any candidates, touching vanilla/other mods, or changing
 * the ordinary book pool. Anvil-only extensions and existing enchanted stacks stay intact.
 */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentAcquisitionMixin {
    @Inject(method = "getAvailableEnchantmentResults", at = @At("RETURN"), cancellable = true)
    private static void customEnchants$restrictGeneratedItems(int power, ItemStack stack,
                                                               boolean allowTreasure,
                                                               CallbackInfoReturnable<List<EnchantmentInstance>> cir) {
        if (stack.is(Items.BOOK)) return;
        List<EnchantmentInstance> candidates = cir.getReturnValue();
        List<EnchantmentInstance> filtered = new ArrayList<>(candidates);
        if (filtered.removeIf(candidate -> {
            ResourceLocation key = BuiltInRegistries.ENCHANTMENT.getKey(candidate.enchantment);
            return key != null && CustomEnchantsMod.MOD_ID.equals(key.getNamespace())
                    && !candidate.enchantment.canEnchant(stack);
        })) {
            cir.setReturnValue(filtered);
        }
    }
}
