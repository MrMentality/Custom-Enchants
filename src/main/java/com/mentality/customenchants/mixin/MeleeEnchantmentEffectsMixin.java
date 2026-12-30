package com.mentality.customenchants.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mentality.customenchants.enchantment.GlowStrikeEnchantment;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.enchantment.PoisonBladeEnchantment;
import com.mentality.customenchants.enchantment.XpSyphonEnchantment;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla 1.20.1's doPostDamageEffects iterates all equipped stacks, then
 * visits the player's mainhand again, and is also used after a thrown trident
 * hit. Our melee-only effects must execute once for the real mainhand from
 * Player.attack's confirmed-hit dispatch, not from individual equipment callbacks.
 * Native vanilla/mod enchantment callbacks still run unchanged.
 */
@Mixin(Player.class)
public abstract class MeleeEnchantmentEffectsMixin {
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;doPostDamageEffects(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;)V"))
    private void customEnchants$onConfirmedMeleeHit(LivingEntity attacker, Entity target, Operation<Void> original) {
        Player player = (Player) (Object) this;
        boolean eligible = attacker == player && player.level() instanceof ServerLevel && target instanceof LivingEntity;
        // Capture the weapon before invoking the ordinary post-attack callbacks:
        // other mods may change the live stack in that call.
        ItemStack weapon = eligible ? player.getMainHandItem().copy() : ItemStack.EMPTY;
        original.call(attacker, target);
        if (!eligible || weapon.isEmpty()) return;
        LivingEntity livingTarget = (LivingEntity) target;
        int glow = EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.GLOW_STRIKE, weapon);
        if (glow > 0) GlowStrikeEnchantment.applyGlowStrike(player, livingTarget, glow);
        int poison = EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.POISON_BLADE, weapon);
        if (poison > 0) PoisonBladeEnchantment.applyPoisonBlade(player, livingTarget, poison);
        int xp = EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.XP_SYPHON, weapon);
        if (xp > 0) XpSyphonEnchantment.applyXpSyphon(player, livingTarget, xp);
    }
}
