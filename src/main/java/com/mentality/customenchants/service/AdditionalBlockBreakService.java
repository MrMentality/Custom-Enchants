package com.mentality.customenchants.service;

import com.mentality.customenchants.util.ScopedReentrancyGuard;
import com.mentality.customenchants.magnet.MagnetBreakDropContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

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
        return destroyPlannedPositions(player, plannedPositions).size();
    }

    public static List<BlockPos> destroyPlannedPositions(ServerPlayer player, List<BlockPos> plannedPositions) {
        return destroyPlannedPositions(player, plannedPositions, null);
    }

    /** Called only by the natural-tree Lumberjack planner, not by Drill. */
    public static List<BlockPos> destroyLumberjackPositions(ServerPlayer player, List<BlockPos> plannedPositions,
                                                           Block expectedLog) {
        if (expectedLog == null) return List.of();
        return destroyPlannedPositions(player, plannedPositions, expectedLog);
    }

    private static List<BlockPos> destroyPlannedPositions(ServerPlayer player, List<BlockPos> plannedPositions,
                                                           Block expectedLog) {
        if (player == null || plannedPositions == null || plannedPositions.isEmpty()) return List.of();
        ScopedReentrancyGuard<UUID>.Scope scope = GUARD.tryEnter(player.getUUID());
        if (scope == null) return List.of();

        try (scope) {
            ServerLevel level = player.serverLevel();
            // A Lumberjack chain may not silently switch to a different tool.
            ItemStack initiatingTool = expectedLog != null ? player.getMainHandItem() : null;
            List<BlockPos> destroyed = new java.util.ArrayList<>();
            Set<BlockPos> attempted = new HashSet<>();
            for (BlockPos position : plannedPositions) {
                if (expectedLog != null && (initiatingTool.isEmpty() || player.getMainHandItem() != initiatingTool)) break;
                if (!attempted.add(position)) continue;
                // A 3x3 Drill plane and independent Lumberjack branches must not abort just
                // because one planned position is air, protected, unloaded, or otherwise unsafe.
                if (!isSafeTarget(player, level, position)) continue;
                boolean broke;
                if (expectedLog != null) {
                    BlockState live = level.getBlockState(position);
                    if (!live.is(BlockTags.LOGS) || !live.is(expectedLog)) continue;
                    try (MagnetBreakDropContext.Scope ignored = MagnetBreakDropContext.expectLumberjackBreak(level, player, position, expectedLog)) {
                        broke = player.gameMode.destroyBlock(position);
                    }
                } else {
                    broke = player.gameMode.destroyBlock(position);
                }
                if (!broke) continue;
                // Vanilla destroyBlock may return true even if its native removeBlock
                // returned false. Only a position where log support actually vanished
                // is evidence for Lumberjack leaf decay; generic service unchanged.
                if (expectedLog == null || (level.getChunkSource().hasChunk(position.getX() >> 4, position.getZ() >> 4)
                        && !level.getBlockState(position).is(BlockTags.LOGS))) {
                    destroyed.add(position.immutable());
                }
                if (!hasUsableTool(player) || (expectedLog != null
                        && (initiatingTool.isEmpty() || player.getMainHandItem() != initiatingTool))) break;
            }
            return destroyed;
        }
    }

    private static boolean isSafeTarget(ServerPlayer player, ServerLevel level, BlockPos position) {
        if (player.isRemoved() || !player.isAlive() || position == null) return false;
        if (player.serverLevel() != level || !level.mayInteract(player, position)) return false;
        if (!level.getChunkSource().hasChunk(position.getX() >> 4, position.getZ() >> 4)) return false;

        BlockState state = level.getBlockState(position);
        if (state.isAir() || state.getDestroySpeed(level, position) < 0) return false;
        if (level.getBlockEntity(position) != null) return false;
        return hasUsableTool(player) && player.hasCorrectToolForDrops(state);
    }

    private static boolean hasUsableTool(ServerPlayer player) {
        ItemStack tool = player.getMainHandItem();
        return !tool.isEmpty() && (!tool.isDamageableItem() || tool.getDamageValue() < tool.getMaxDamage());
    }
}
