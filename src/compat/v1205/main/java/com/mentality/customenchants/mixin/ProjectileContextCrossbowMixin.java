package com.mentality.customenchants.mixin;

import com.mentality.customenchants.projectile.ProjectileEnchantmentContext;
import com.mentality.customenchants.projectile.ProjectileEnchantmentContextHolder;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.20.5/6 moved crossbow shot creation after native per-projectile durability damage.
 * Capture each actual weapon stack immediately before wear, then attach to exactly
 * the following native projectile. Do not extend the snapshot to later multishot
 * arrows after a weapon has broken; do not attach to fireworks. */
@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileContextCrossbowMixin {
    @WrapOperation(method = "shoot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"))
    private void customEnchants$captureCrossbow(ItemStack weapon, int damage, LivingEntity shooter, EquipmentSlot slot,
                                                Operation<Void> original, @Share("customEnchants$crossbowShot") LocalRef<ProjectileEnchantmentContext> shot) {
        shot.set((Object) this instanceof CrossbowItem && shooter instanceof Player
                ? ProjectileEnchantmentContext.fromWeapon(weapon, shooter) : null);
        original.call(weapon, damage, shooter, slot);
    }

    @WrapOperation(method = "shoot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ProjectileWeaponItem;createProjectile(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/projectile/Projectile;"))
    private Projectile customEnchants$attachCrossbow(ProjectileWeaponItem item, Level level, LivingEntity shooter,
                                                      ItemStack weapon, ItemStack ammo, boolean critical,
                                                      Operation<Projectile> original, @Share("customEnchants$crossbowShot") LocalRef<ProjectileEnchantmentContext> shot) {
        ProjectileEnchantmentContext context = shot.get();
        shot.set(null);
        Projectile projectile = original.call(item, level, shooter, weapon, ammo, critical);
        if (context != null && projectile instanceof ProjectileEnchantmentContextHolder holder) {
            holder.customEnchants$setProjectileContext(context);
        }
        return projectile;
    }
}
