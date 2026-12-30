package com.mentality.customenchants.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Function;

/** Bounded, read-only proof of a Lumberjack-felled log's unsupported natural leaves. */
public final class LumberjackLeafPlanner {
    private LumberjackLeafPlanner() { }

    public static final int MAX_READS = 8192;
    private static final int MAX_CANDIDATES = 4096;
    private static final int SUPPORT_RANGE = 6;
    private static final int MAX_REMOVED_LOGS = 257; // initiating log + configured max 256 additional

    public enum Cell {
        AIR_OR_OTHER, LOG, CARRIER, NATURAL_LEAF, UNKNOWN;

        boolean carriesDistance() { return this == CARRIER || this == NATURAL_LEAF; }
    }

    /**
     * Start only from actual removed logs, through face-connected leaf distance carriers.
     * Build a second, bounded halo around these affected leaves to discover extant support
     * or unknown (e.g. unloaded) cells. Reverse propagation from those sources conservatively
     * keeps every affected leaf potentially supported within vanilla's six-block distance.
     * No partial removal if the shared read budget cannot establish a complete proof.
     */
    public static List<BlockPos> plan(Collection<BlockPos> removedLogs, Function<BlockPos, Cell> lookup) {
        if (removedLogs == null || removedLogs.isEmpty() || removedLogs.size() > MAX_REMOVED_LOGS || lookup == null) {
            return List.of();
        }
        CachedLookup cells = new CachedLookup(lookup);
        try {
            Map<BlockPos, Integer> affected = new LinkedHashMap<>();
            Queue<BlockPos> frontier = new ArrayDeque<>();
            for (BlockPos removed : removedLogs) {
                if (removed == null) continue;
                BlockPos log = removed.immutable();
                // A failed/replaced removal is never a seed.
                Cell cell = cells.read(log);
                if (cell == Cell.LOG || cell == Cell.UNKNOWN || cell.carriesDistance()) continue;
                for (Direction side : Direction.values()) {
                    BlockPos next = log.relative(side);
                    if (cells.read(next).carriesDistance() && affected.putIfAbsent(next, 1) == null) {
                        if (affected.size() > MAX_CANDIDATES) return List.of();
                        frontier.add(next);
                    }
                }
            }
            while (!frontier.isEmpty()) {
                BlockPos current = frontier.remove();
                int distance = affected.get(current);
                if (distance >= SUPPORT_RANGE) continue;
                for (Direction side : Direction.values()) {
                    BlockPos next = current.relative(side);
                    if (cells.read(next).carriesDistance() && affected.putIfAbsent(next, distance + 1) == null) {
                        if (affected.size() > MAX_CANDIDATES) return List.of();
                        frontier.add(next);
                    }
                }
            }
            if (affected.isEmpty()) return List.of();

            Map<BlockPos, Integer> halo = new HashMap<>();
            Map<BlockPos, Integer> supported = new HashMap<>();
            Queue<BlockPos> supportQueue = new ArrayDeque<>();
            for (BlockPos candidate : affected.keySet()) {
                halo.put(candidate, 0);
                frontier.add(candidate);
            }
            while (!frontier.isEmpty()) {
                BlockPos current = frontier.remove();
                int distance = halo.get(current);
                for (Direction side : Direction.values()) {
                    BlockPos next = current.relative(side);
                    Cell cell = cells.read(next);
                    if (cell == Cell.LOG || cell == Cell.UNKNOWN) {
                        if (supported.putIfAbsent(current, 1) == null) supportQueue.add(current);
                    } else if (distance < SUPPORT_RANGE - 1 && cell.carriesDistance()
                            && halo.putIfAbsent(next, distance + 1) == null) {
                        frontier.add(next);
                    }
                }
            }
            while (!supportQueue.isEmpty()) {
                BlockPos current = supportQueue.remove();
                int distance = supported.get(current);
                if (distance >= SUPPORT_RANGE) continue;
                for (Direction side : Direction.values()) {
                    BlockPos next = current.relative(side);
                    if (halo.containsKey(next) && supported.putIfAbsent(next, distance + 1) == null) {
                        supportQueue.add(next);
                    }
                }
            }
            List<BlockPos> decay = new ArrayList<>();
            for (BlockPos candidate : affected.keySet()) {
                if (!supported.containsKey(candidate) && cells.read(candidate) == Cell.NATURAL_LEAF) decay.add(candidate);
            }
            return List.copyOf(decay);
        } catch (ReadBudgetExceeded ignored) {
            return List.of();
        }
    }

    private static final class CachedLookup {
        private final Function<BlockPos, Cell> lookup;
        private final Map<BlockPos, Cell> cache = new HashMap<>();

        CachedLookup(Function<BlockPos, Cell> lookup) { this.lookup = lookup; }

        Cell read(BlockPos p) {
            Cell cell = cache.get(p);
            if (cell != null) return cell;
            if (cache.size() >= MAX_READS) throw new ReadBudgetExceeded();
            cell = lookup.apply(p);
            if (cell == null) cell = Cell.UNKNOWN;
            cache.put(p.immutable(), cell);
            return cell;
        }
    }

    private static final class ReadBudgetExceeded extends RuntimeException { }
}
