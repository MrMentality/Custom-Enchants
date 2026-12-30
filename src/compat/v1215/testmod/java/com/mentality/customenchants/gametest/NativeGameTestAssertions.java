package com.mentality.customenchants.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;

/** Preserve each pre-1.21.5 assertion's predicate and text using native component diagnostics. */
final class NativeGameTestAssertions {
    private NativeGameTestAssertions() {}

    static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, Component.literal(message));
    }

    static void assertFalse(GameTestHelper helper, boolean condition, String message) {
        helper.assertFalse(condition, Component.literal(message));
    }
}
