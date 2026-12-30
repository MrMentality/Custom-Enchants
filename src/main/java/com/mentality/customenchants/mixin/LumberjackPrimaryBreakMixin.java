package com.mentality.customenchants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mentality.customenchants.enchantment.LumberjackHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Preserve native primary drop/durability ordering before dispatching secondary felling. */
@Mixin(ServerPlayerGameMode.class)
public abstract class LumberjackPrimaryBreakMixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean customEnchants$afterActualNativePrimary(BlockPos pos, Operation<Boolean> original) {
        return LumberjackHandler.aroundNativeBreak(level, player, pos, () -> original.call(pos));
    }
}
