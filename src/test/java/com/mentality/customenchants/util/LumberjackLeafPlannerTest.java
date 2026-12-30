package com.mentality.customenchants.util;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.mentality.customenchants.util.LumberjackLeafPlanner.Cell.*;
import static org.junit.jupiter.api.Assertions.*;

class LumberjackLeafPlannerTest {
    private static final BlockPos ROOT = new BlockPos(100, 64, 100);

    @Test void supportedDistanceSixAndPersistentPathsArePreservedWithoutTrustingStaleDistance() {
        Map<BlockPos,LumberjackLeafPlanner.Cell> cells = new HashMap<>();
        for (int i=1;i<=6;i++) cells.put(ROOT.east(i),NATURAL_LEAF);
        cells.put(ROOT.east(3),CARRIER); // a persistent leaf supports propagation
        cells.put(ROOT.east(7),LOG);
        for (int i=1;i<=6;i++) cells.put(ROOT.west(i),NATURAL_LEAF);
        cells.put(ROOT.west(3),CARRIER);
        cells.put(ROOT.west(7),NATURAL_LEAF); // outside affected radius
        var result=LumberjackLeafPlanner.plan(List.of(ROOT),p->cells.getOrDefault(p,AIR_OR_OTHER));
        assertEquals(5,result.size());
        for(int i:List.of(1,2,4,5,6)) assertTrue(result.contains(ROOT.west(i)));
        assertFalse(result.contains(ROOT.west(3)));
        assertFalse(result.contains(ROOT.west(7)));
        assertTrue(result.stream().noneMatch(p->p.getX()>ROOT.getX()));
    }

    @Test void unknownBoundaryWithinSupportRangePreservesAllPotentiallySupportedLeaves() {
        Map<BlockPos,LumberjackLeafPlanner.Cell> cells=new HashMap<>();
        for(int i=1;i<=5;i++) cells.put(ROOT.east(i),NATURAL_LEAF);
        cells.put(ROOT.east(6),UNKNOWN);
        cells.put(ROOT.west(),NATURAL_LEAF);
        var result=LumberjackLeafPlanner.plan(List.of(ROOT),p->cells.getOrDefault(p,AIR_OR_OTHER));
        assertEquals(List.of(ROOT.west()),result);
    }

    @Test void sharedReadBudgetFailsClosedForPathologicalCanopy() {
        AtomicInteger reads=new AtomicInteger();
        List<BlockPos> roots=java.util.stream.IntStream.range(0,8).mapToObj(i->ROOT.east(i*32)).toList();
        var result=LumberjackLeafPlanner.plan(roots,p->{reads.incrementAndGet();return roots.contains(p)?AIR_OR_OTHER:NATURAL_LEAF;});
        assertTrue(result.isEmpty());
        assertEquals(LumberjackLeafPlanner.MAX_READS,reads.get());
    }

    @Test void survivingLogCannotBeASeedAndNoUnrelatedLeavesAreSelected() {
        var result=LumberjackLeafPlanner.plan(List.of(ROOT),p->p.equals(ROOT)?LOG:NATURAL_LEAF);
        assertTrue(result.isEmpty());
    }
}
