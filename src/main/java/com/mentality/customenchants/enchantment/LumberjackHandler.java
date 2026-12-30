package com.mentality.customenchants.enchantment;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.service.AdditionalBlockBreakService;
import com.mentality.customenchants.util.LumberjackLeafDecay;
import com.mentality.customenchants.util.LumberjackBlockPlanner;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.function.BooleanSupplier;

public class LumberjackHandler {

    // Fabric 0.92.7 AFTER is fired at Block.destroy, before vanilla mineBlock and playerDestroy.
    // It is useful only as proof of the actual successful removal, NOT as the start of felling.
    private static final ThreadLocal<PrimaryBreak> PRIMARY = new ThreadLocal<>();
    private static final PrimaryBreak NESTED = new PrimaryBreak(null, null, null, null, null);

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            PrimaryBreak pending = PRIMARY.get();
            if (pending != null && pending != NESTED && pending.level == world && pending.player == player
                    && pending.pos.equals(pos) && pending.state.getBlock() == state.getBlock()
                    && pending.player.getMainHandItem() == pending.tool && !pending.tool.isEmpty()
                    && isNaturalLog(state)) pending.removed = true;
        });
    }

    /** Called around the exact vanilla destroyBlock invocation; dispatch only on its completed return. */
    public static boolean aroundNativeBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BooleanSupplier nativeBreak) {
        PrimaryBreak previous = PRIMARY.get();
        if (previous != null) {
            // A nested break must never consume the outer removal proof or start another tree.
            PRIMARY.set(NESTED);
            try { return nativeBreak.getAsBoolean(); }
            finally { PRIMARY.set(previous); }
        }
        if (player == null || level == null || !player.isAlive() || player.isRemoved()
                || player.serverLevel() != level || AdditionalBlockBreakService.isChainActive(player)
                || !ModConfig.get().lumberjackEnabled || !loaded(level, pos)) return nativeBreak.getAsBoolean();
        ItemStack tool = player.getMainHandItem();
        if (tool.isEmpty() || EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.LUMBERJACK, tool) <= 0) {
            return nativeBreak.getAsBoolean();
        }
        BlockState state = level.getBlockState(pos);
        if (!isNaturalLog(state)) return nativeBreak.getAsBoolean();

        PrimaryBreak pending = new PrimaryBreak(level, player, pos.immutable(), state, tool);
        PRIMARY.set(pending);
        boolean result;
        try { result = nativeBreak.getAsBoolean(); }
        finally { PRIMARY.remove(); }
        if (result && pending.removed && player.isAlive() && !player.isRemoved() && player.serverLevel() == level
                && loaded(level, pos) && !level.getBlockState(pos).is(BlockTags.LOGS)
                && !pending.tool.isEmpty() && player.getMainHandItem() == pending.tool && ModConfig.get().lumberjackEnabled) {
            completeTree(player, level, pos, state, pending.tool);
        }
        return result;
    }

    private static void completeTree(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        int enchantLevel = EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.LUMBERJACK, tool);
        if (enchantLevel <= 0 || !isPartOfTree(level, pos, state)) return;
        int maxBlocks = switch (enchantLevel) {
            case 1 -> ModConfig.get().lumberjackMaxBlocksL1;
            case 2 -> ModConfig.get().lumberjackMaxBlocksL2;
            case 3 -> ModConfig.get().lumberjackMaxBlocksL3;
            default -> ModConfig.get().lumberjackMaxBlocksL1;
        };
        Block logBlock = state.getBlock();
        var planned = LumberjackBlockPlanner.plan(pos, maxBlocks,
                target -> isNaturalLog(level.getBlockState(target))
                        && level.getBlockState(target).getBlock() == logBlock,
                target -> loaded(level, target));
        var secondary = AdditionalBlockBreakService.destroyLumberjackPlanned(player, planned, logBlock);
        // Do not accelerate ordinary single-block breaks or claim a still-present log.
        if (!secondary.isEmpty() && loaded(level, pos) && !level.getBlockState(pos).is(BlockTags.LOGS)) {
            var removed = new java.util.ArrayList<BlockPos>(secondary.size() + 1);
            removed.add(pos.immutable());
            removed.addAll(secondary);
            LumberjackLeafDecay.decay(level, player, removed);
        }
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return pos != null && level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static final class PrimaryBreak {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final BlockPos pos;
        private final BlockState state;
        private final ItemStack tool;
        private boolean removed;
        private PrimaryBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, ItemStack tool) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.state = state;
            this.tool = tool;
        }
    }

    private static boolean isPartOfTree(ServerLevel level, BlockPos origin, BlockState brokenState) {
        Block logBlock = brokenState.getBlock();
        BlockPos topLog = origin;
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        queue.add(origin);
        visited.add(origin);

        while (!queue.isEmpty() && visited.size() <= 200) {
            BlockPos current = queue.remove();
            if (current.getY() > topLog.getY()) topLog = current;
            for (BlockPos neighbor : LumberjackBlockPlanner.neighbors(current)) {
                if (visited.contains(neighbor)) continue;
                if (!level.getChunkSource().hasChunk(neighbor.getX() >> 4, neighbor.getZ() >> 4)) return false;
                BlockState neighborState = level.getBlockState(neighbor);
                if (isNaturalLog(neighborState) && neighborState.getBlock() == logBlock) {
                    visited.add(neighbor);
                    queue.add(neighbor);
                }
            }
        }

        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos leafCheck = topLog.offset(dx, dy, dz);
                    if (!level.getChunkSource().hasChunk(leafCheck.getX() >> 4, leafCheck.getZ() >> 4)) return false;
                    BlockState checkState = level.getBlockState(leafCheck);
                    if (checkState.is(BlockTags.LEAVES) || checkState.is(BlockTags.WART_BLOCKS)) return true;
                }
            }
        }
        return false;
    }

    static boolean isNaturalLog(BlockState state) {
        if (state == null || !state.is(BlockTags.LOGS)) return false;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String path = id.getPath();
        return path.endsWith("_log") || path.endsWith("_stem");
    }
}
