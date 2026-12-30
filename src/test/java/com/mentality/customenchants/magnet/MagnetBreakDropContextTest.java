package com.mentality.customenchants.magnet;

import net.minecraft.core.BlockPos;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MagnetBreakDropContextTest {
    @BeforeAll static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void nestedBreaksRestoreTheExactOuterContext() {
        try (MagnetBreakDropContext.Scope outer = MagnetBreakDropContext.open(null, null, new BlockPos(1, 64, 1), null)) {
            MagnetBreakDropContext.Context outerContext = MagnetBreakDropContext.current(null);
            try (MagnetBreakDropContext.Scope inner = MagnetBreakDropContext.open(null, null, new BlockPos(1, 65, 1), null)) {
                MagnetBreakDropContext.Context innerContext = MagnetBreakDropContext.current(null);
                assertEquals(new BlockPos(1, 65, 1), innerContext.pos());
            }
            assertSame(outerContext, MagnetBreakDropContext.current(null));
        }
        assertNull(MagnetBreakDropContext.current(null));
    }

    @Test
    void linkedSecondaryRequiresExactPositionActualLogAndOneClaim() {
        BlockPos target = new BlockPos(10, 64, 10);
        try (var authorization = MagnetBreakDropContext.openLumberjackLog(null, null, target, Blocks.OAK_LOG)) {
            try (var notLog = MagnetBreakDropContext.open(null, null, target, null, null)) {
                assertFalse(MagnetBreakDropContext.current(null).lumberjackChild());
            }
            try (var wrongPos = MagnetBreakDropContext.open(null, null, target.above(), null, Blocks.OAK_LOG)) {
                assertFalse(MagnetBreakDropContext.current(null).lumberjackChild());
            }
            try (var wrongType = MagnetBreakDropContext.open(null, null, target, null, Blocks.BIRCH_LOG)) {
                assertFalse(MagnetBreakDropContext.current(null).lumberjackChild());
            }
            try (var exactLog = MagnetBreakDropContext.open(null, null, target, null, Blocks.OAK_LOG)) {
                assertTrue(MagnetBreakDropContext.current(null).lumberjackChild());
                try (var repeated = MagnetBreakDropContext.open(null, null, target, null, Blocks.OAK_LOG)) {
                    assertFalse(MagnetBreakDropContext.current(null).lumberjackChild());
                }
                assertTrue(MagnetBreakDropContext.current(null).lumberjackChild());
            }
        }
        try (var ordinary = MagnetBreakDropContext.open(null, null, target, null, Blocks.OAK_LOG)) {
            assertFalse(MagnetBreakDropContext.current(null).lumberjackChild());
        }
        assertNull(MagnetBreakDropContext.current(null));
    }

    @Test
    void naturalDecaySuppressionRestoresNestedOuterContext() {
        try (var outer = MagnetBreakDropContext.open(null, null, new BlockPos(3,64,3), null)) {
            var context = MagnetBreakDropContext.current(null);
            try (var leafDecay = MagnetBreakDropContext.suppressCapture()) {
                assertNull(MagnetBreakDropContext.current(null));
                try (var nested = MagnetBreakDropContext.suppressCapture()) {
                    assertNull(MagnetBreakDropContext.current(null));
                }
                assertNull(MagnetBreakDropContext.current(null));
            }
            assertSame(context, MagnetBreakDropContext.current(null));
        }
        assertNull(MagnetBreakDropContext.current(null));
    }
}
