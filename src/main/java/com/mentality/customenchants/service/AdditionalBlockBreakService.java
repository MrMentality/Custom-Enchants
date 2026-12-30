package com.mentality.customenchants.service;

import com.mentality.customenchants.util.ScopedReentrancyGuard;
import com.mentality.customenchants.magnet.MagnetBreakDropContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class AdditionalBlockBreakService {
    private static final ScopedReentrancyGuard<UUID> GUARD = new ScopedReentrancyGuard<>();

    private AdditionalBlockBreakService() {
    }

    public static boolean isChainActive(ServerPlayer player) {
        return player != null && GUARD.isActive(player.getUUID());
    }

    public static int destroyPlanned(ServerPlayer player, List<BlockPos> plannedPositions) {
        return destroyPlannedPositions(player, plannedPositions, null).size();
    }

    /** Only actual secondary tree logs receive the narrowly scoped Magnet exception. */
    public static List<BlockPos> destroyLumberjackPlanned(ServerPlayer player, List<BlockPos> plannedPositions, Block expectedLog) {
        return expectedLog == null ? List.of() : destroyPlannedPositions(player, plannedPositions, expectedLog);
    }

    private static List<BlockPos> destroyPlannedPositions(ServerPlayer player, List<BlockPos> plannedPositions,
                                                          Block expectedLog) {
        boolean lumberjack = expectedLog != null;
        if (player == null || plannedPositions == null || plannedPositions.isEmpty()) return List.of();
        ScopedReentrancyGuard<UUID>.Scope scope = GUARD.tryEnter(player.getUUID());
        if (scope == null) return List.of();

        try (scope) {
            ServerLevel level = player.serverLevel();
            ItemStack initiatingTool = lumberjack ? player.getMainHandItem() : null;
            List<BlockPos> destroyed = new ArrayList<>();
            Set<BlockPos> attempted = new HashSet<>();
            for (BlockPos position : plannedPositions) {
                if (lumberjack && (initiatingTool.isEmpty() || player.getMainHandItem() != initiatingTool)) break;
                if (!attempted.add(position)) continue;
                // Planning is a snapshot. A single branch may disappear or become invalid
                // during this batch; continue with the remaining independent positions.
                if (!isSafeTarget(player, level, position)) continue;
                BlockState before = level.getBlockState(position);
                if (lumberjack && (!before.is(BlockTags.LOGS) || before.getBlock() != expectedLog)) continue;
                boolean broken;
                if (lumberjack) {
                    try (MagnetBreakDropContext.Scope ignored = MagnetBreakDropContext.openLumberjackLog(level, player, position, expectedLog)) {
                        broken = player.gameMode.destroyBlock(position);
                    }
                } else {
                    broken = player.gameMode.destroyBlock(position);
                }
                if (!broken) continue;
                // A failed/no-op secondary break is not proof of a removed support log.
                if (!lumberjack || (level.getChunkSource().hasChunk(position.getX() >> 4, position.getZ() >> 4)
                        && !level.getBlockState(position).is(BlockTags.LOGS)
                        && !level.getBlockState(position).equals(before))) destroyed.add(position.immutable());
                if (!hasUsableTool(player) || (lumberjack
                        && (initiatingTool.isEmpty() || player.getMainHandItem() != initiatingTool))) break;
            }
            return List.copyOf(destroyed);
        }
    }

    private static boolean isSafeTarget(ServerPlayer player, ServerLevel level, BlockPos position) {
        if (player.isRemoved() || !player.isAlive() || position == null) return false;
        if (player.serverLevel() != level || !level.mayInteract(player, position)) return false;
        if (!level.getChunkSource().hasChunk(position.getX() >> 4, position.getZ() >> 4)) return false;

        BlockState state = level.getBlockState(position);
        if (state.isAir() || state.getDestroySpeed(level, position) < 0) return false;
        if (level.getBlockEntity(position) != null) return false;
        ItemStack tool = player.getMainHandItem();
        if (!hasUsableTool(player) || !player.hasCorrectToolForDrops(state)) return false;
        return tool.getItem().canAttackBlock(state, level, position, player);
    }

    private static boolean hasUsableTool(ServerPlayer player) {
        ItemStack tool = player.getMainHandItem();
        return !tool.isEmpty() && (!tool.isDamageableItem() || tool.getDamageValue() < tool.getMaxDamage());
    }
}
