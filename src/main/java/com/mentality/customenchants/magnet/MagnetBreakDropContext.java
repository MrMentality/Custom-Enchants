package com.mentality.customenchants.magnet;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Deque;

/** Thread-scoped context for one real Block.playerDestroy drop pipeline. */
public final class MagnetBreakDropContext {
    private static final ThreadLocal<Deque<Context>> STACK = ThreadLocal.withInitial(ArrayDeque::new);
    // Exact one-shot expectation for one already-planned Lumberjack secondary
    // destroyBlock call. A generic active chain cannot grant distant pickup.
    private static final ThreadLocal<Deque<ExpectedBreak>> EXPECTED = new ThreadLocal<>();
    private static final ThreadLocal<Integer> SUPPRESSED = new ThreadLocal<>();

    private MagnetBreakDropContext() {
    }

    public static Scope open(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool) {
        return open(level, player, pos, tool, null);
    }

    public static Scope open(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool, BlockState brokenState) {
        Deque<ExpectedBreak> expectations = EXPECTED.get();
        ExpectedBreak expected = expectations == null ? null : expectations.peek();
        boolean lumberjackDrop = expected != null && !expected.claimed
                && expected.level == level && expected.player == player && expected.pos.equals(pos)
                && brokenState != null && brokenState.is(BlockTags.LOGS) && brokenState.is(expected.block);
        if (lumberjackDrop) expected.claimed = true;
        Context context = new Context(level, player, pos.immutable(), tool.copy(), lumberjackDrop);
        STACK.get().push(context);
        return () -> {
            Deque<Context> stack = STACK.get();
            if (!stack.isEmpty() && stack.peek() == context) stack.pop();
            else stack.remove(context);
            if (stack.isEmpty()) STACK.remove();
        };
    }

    public static Scope expectLumberjackBreak(ServerLevel level, ServerPlayer player, BlockPos pos, Block expectedLog) {
        ExpectedBreak expected = new ExpectedBreak(level, player, pos.immutable(), expectedLog);
        Deque<ExpectedBreak> expectations = EXPECTED.get();
        if (expectations == null) {
            expectations = new ArrayDeque<>();
            EXPECTED.set(expectations);
        }
        expectations.push(expected);
        return () -> {
            Deque<ExpectedBreak> stack = EXPECTED.get();
            if (!stack.isEmpty() && stack.peek() == expected) stack.pop();
            else stack.remove(expected);
            if (stack.isEmpty()) EXPECTED.remove();
        };
    }

    private static final class ExpectedBreak {
        final ServerLevel level;
        final ServerPlayer player;
        final BlockPos pos;
        final Block block;
        boolean claimed;

        ExpectedBreak(ServerLevel level, ServerPlayer player, BlockPos pos, Block block) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.block = block;
        }
    }

    /** Natural leaf decay is tool-free native loot, even under a nested outer drop scope. */
    public static Scope suppressCapture() {
        Integer previous = SUPPRESSED.get();
        SUPPRESSED.set(previous == null ? 1 : previous + 1);
        return () -> {
            if (previous == null) SUPPRESSED.remove();
            else SUPPRESSED.set(previous);
        };
    }

    public static Context current(ServerLevel level) {
        if (SUPPRESSED.get() != null) return null;
        Context context = STACK.get().peek();
        return context != null && context.level() == level ? context : null;
    }

    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    public record Context(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool,
                          boolean lumberjackDrop) {
        public Context(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool) {
            this(level, player, pos, tool, false);
        }
    }
}
