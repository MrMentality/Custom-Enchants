package com.mentality.customenchants.compat;

import net.minecraft.world.level.LevelHeightAccessor;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class NativeApiBoundaryTest {
    @Test void worldBoundsRetainInclusiveBottomAndExclusiveTop() {
        var overworld = LevelHeightAccessor.create(-64, 384);
        assertEquals(-64, NativeApi.minBuildHeight(overworld));
        assertEquals(320, NativeApi.maxBuildHeightExclusive(overworld));
        var custom = LevelHeightAccessor.create(-128, 256);
        assertEquals(-128, NativeApi.minBuildHeight(custom));
        assertEquals(128, NativeApi.maxBuildHeightExclusive(custom));
    }
}
