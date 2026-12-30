package com.mentality.customenchants.mixin;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.enchantment.TetherMasterEnchantment;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FishingHook.class)
public abstract class TetherMasterMixin {

    @Shadow
    public Entity hookedIn;

    // Only the real vanilla successful entity-retrieval path executes this invocation.
    // RETURN also runs after rejected (too distant/client/invalid) retrievals.
    @Inject(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;pullEntity(Lnet/minecraft/world/entity/Entity;)V",
            shift = At.Shift.AFTER))
    private void onSuccessfulPull(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        Entity caught = this.hookedIn;
        if (caught == null || caught.isRemoved()) return;
        if (!ModConfig.get().tetherMasterEnabled) return;

        FishingHook self = (FishingHook) (Object) this;
        if (!(self.level() instanceof net.minecraft.server.level.ServerLevel)) return;

        int level = EnchantmentAccess.getLevel(stack, ModEnchantments.TETHER_MASTER);
        if (level <= 0) return;

        Entity ownerEntity = self.getOwner();
        if (!(ownerEntity instanceof Player owner)) return;

        float multiplier = TetherMasterEnchantment.getPullMultiplier(level);
        double bonus = multiplier - 1.0;

        // Preserve the established bonus, including its small upward lift.
        // Vanilla has already applied its hook-to-owner impulse.
        double dx = owner.getX() - caught.getX();
        double dy = owner.getY() - caught.getY();
        double dz = owner.getZ() - caught.getZ();

        Vec3 current = caught.getDeltaMovement();
        caught.setDeltaMovement(
                current.x + dx * 0.1 * bonus,
                current.y + dy * 0.1 * bonus + 0.1 * bonus,
                current.z + dz * 0.1 * bonus
        );
        caught.hasImpulse = true;
    }
}
