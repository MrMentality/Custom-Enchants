package com.mentality.customenchants.magnet;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayDeque;
import java.util.Deque;

/** Thread-scoped context for one real Block.playerDestroy drop pipeline. */
public final class MagnetBreakDropContext {
    private static final ThreadLocal<Deque<Context>> STACK = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<LinkedLog>> LUMBERJACK_LOGS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Integer> SUPPRESSED = new ThreadLocal<>();

    private MagnetBreakDropContext() {
    }

    public static Scope open(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool) {
        return open(level, player, pos, tool, null);
    }

    public static Scope open(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool, Block actualLog) {
        Deque<LinkedLog> linkedLogs = LUMBERJACK_LOGS.get();
        LinkedLog linked = linkedLogs.peek();
        boolean lumberjackChild = actualLog != null && linked != null && linked.claim(level, player, pos, actualLog);
        if (linkedLogs.isEmpty()) LUMBERJACK_LOGS.remove();
        Context context = new Context(level, player, pos.immutable(), tool == null ? null : tool.copy(), lumberjackChild);
        STACK.get().push(context);
        return () -> {
            Deque<Context> stack = STACK.get();
            if (!stack.isEmpty() && stack.peek() == context) stack.pop();
            else stack.remove(context);
            if (stack.isEmpty()) STACK.remove();
        };
    }

    /** Only an already validated Lumberjack secondary log receives this transient marker. */
    public static Scope openLumberjackLog(ServerLevel level, ServerPlayer player, BlockPos pos, Block expectedLog) {
        if (expectedLog == null) return () -> { };
        LinkedLog log = new LinkedLog(level, player, pos.immutable(), expectedLog);
        LUMBERJACK_LOGS.get().push(log);
        return () -> {
            Deque<LinkedLog> stack = LUMBERJACK_LOGS.get();
            if (!stack.isEmpty() && stack.peek() == log) stack.pop();
            else stack.remove(log);
            if (stack.isEmpty()) LUMBERJACK_LOGS.remove();
        };
    }

    /** Preserve native physical drops from a non-player decay even in nested calls. */
    public static Scope suppressCapture() {
        Integer count = SUPPRESSED.get();
        SUPPRESSED.set(count == null ? 1 : count + 1);
        return new Scope() {
            private boolean closed;
            @Override public void close() {
                if (closed) return;
                closed = true;
                Integer depth = SUPPRESSED.get();
                if (depth == null || depth <= 1) SUPPRESSED.remove();
                else SUPPRESSED.set(depth - 1);
            }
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

    private static final class LinkedLog {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final BlockPos pos;
        private final Block expectedLog;
        private boolean claimed;

        private LinkedLog(ServerLevel level, ServerPlayer player, BlockPos pos, Block expectedLog) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.expectedLog = expectedLog;
        }

        boolean claim(ServerLevel level, ServerPlayer player, BlockPos pos, Block actualLog) {
            if (claimed || this.level != level || this.player != player || !this.pos.equals(pos)
                    || expectedLog != actualLog) return false;
            claimed = true;
            return true;
        }
    }

    public record Context(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool,
                          boolean lumberjackChild) {
    }
}
