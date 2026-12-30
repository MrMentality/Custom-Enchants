package com.mentality.customenchants.util;

import com.mentality.customenchants.magnet.MagnetBreakDropContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Accelerate only the natural leaves proven dependent on this actual felled tree. */
public final class LumberjackLeafDecay {
    private LumberjackLeafDecay() { }

    public static void decay(ServerLevel level, ServerPlayer player, Collection<BlockPos> removedLogs) {
        Map<BlockPos, BlockState> observedNatural = new HashMap<>();
        var positions = LumberjackLeafPlanner.plan(removedLogs, pos -> classify(level, pos, observedNatural));
        if (positions.isEmpty()) return;
        // Natural decay has no mining tool and must remain a physical world drop even
        // if a third-party callback nested the felling inside a different break scope.
        try (MagnetBreakDropContext.Scope ignored = MagnetBreakDropContext.suppressCapture()) {
            for (BlockPos pos : positions) {
                if (player.isRemoved() || player.level() != level || !player.isAlive()) break;
                if (!loaded(level, pos) || !level.mayInteract(player, pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (!naturalLeaf(state) || state != observedNatural.get(pos)) continue;
                // This is the native vanilla decay transition: normal no-tool loot,
                // fluid replacement/removal, updates and gamerule handling; no axe wear.
                state.setValue(LeavesBlock.DISTANCE, LeavesBlock.DECAY_DISTANCE)
                        .randomTick(level, pos, level.getRandom());
            }
        }
    }

    private static LumberjackLeafPlanner.Cell classify(ServerLevel level, BlockPos pos, Map<BlockPos, BlockState> observedNatural) {
        if (level.isOutsideBuildHeight(pos)) return LumberjackLeafPlanner.Cell.AIR_OR_OTHER;
        if (!loaded(level, pos)) return LumberjackLeafPlanner.Cell.UNKNOWN;
        BlockState state = level.getBlockState(pos);
        if (state.is(BlockTags.LOGS)) return LumberjackLeafPlanner.Cell.LOG;
        // Vanilla LeavesBlock.getOptionalDistanceAt treats every DISTANCE carrier,
        // including a persistent leaf, as part of the leaf-support path.
        if (!state.hasProperty(LeavesBlock.DISTANCE)) return LumberjackLeafPlanner.Cell.AIR_OR_OTHER;
        if (!naturalLeaf(state)) return LumberjackLeafPlanner.Cell.CARRIER;
        observedNatural.put(pos.immutable(), state);
        return LumberjackLeafPlanner.Cell.NATURAL_LEAF;
    }

    private static boolean naturalLeaf(BlockState state) {
        return state.getBlock() instanceof LeavesBlock && state.hasProperty(LeavesBlock.DISTANCE)
                && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT);
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }
}
