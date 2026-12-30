package com.mentality.customenchants.mixin;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.SkyRageEnchantment;
import com.mentality.customenchants.projectile.ProjectileEnchantmentContext;
import com.mentality.customenchants.projectile.ProjectileEnchantmentContextHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(AbstractArrow.class)
public abstract class SkyRageMixin {

    @Inject(method = "onHitEntity", at = @At("RETURN"))
    private void onSkyRageHitEntity(EntityHitResult result, CallbackInfo ci) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        trySpawnLightning(self, result.getLocation(), BlockPos.containing(result.getLocation()));
    }

    @Inject(method = "onHitBlock", at = @At("RETURN"))
    private void onSkyRageHitBlock(BlockHitResult result, CallbackInfo ci) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        // A block impact lies on a face; sample the adjacent cell rather than
        // inside the hit solid block, without jumping all the way to the column top.
        trySpawnLightning(self, result.getLocation(), result.getBlockPos().relative(result.getDirection()));
    }

    private static void trySpawnLightning(AbstractArrow arrow, Vec3 pos, BlockPos exposure) {
        if (!ModConfig.get().skyRageEnabled) return;
        if (!(arrow.level() instanceof ServerLevel serverLevel)) return;

        // Requires a thunderstorm, not just rain
        if (!serverLevel.isThundering()) return;

        // isRainingAt already checks the actual position's sky access and
        // biome precipitation. Checking the column-top falsely exposed caves.
        if (!serverLevel.isRainingAt(exposure)) return;

        Entity owner = arrow.getOwner();
        if (!(owner instanceof Player player)) return;

        ProjectileEnchantmentContext context = arrow instanceof ProjectileEnchantmentContextHolder holder
                ? holder.customEnchants$getProjectileContext() : ProjectileEnchantmentContext.EMPTY;
        int level = context.skyRage();
        if (level <= 0) return;

        // Check per-player cooldown
        UUID playerUUID = player.getUUID();
        long currentTime = serverLevel.getGameTime();
        Long lastTime = SkyRageEnchantment.lastLightningTime.get(playerUUID);
        if (lastTime != null && (currentTime - lastTime) < ModConfig.get().skyRageCooldownTicks) return;

        // Roll the chance
        if (serverLevel.getRandom().nextFloat() >= SkyRageEnchantment.getChance(level)) return;

        // Update cooldown and spawn lightning
        SkyRageEnchantment.lastLightningTime.put(playerUUID, currentTime);

        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(serverLevel, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (bolt == null) return;
        bolt.setPos(pos.x, pos.y, pos.z);
        serverLevel.addFreshEntity(bolt);
    }
}
