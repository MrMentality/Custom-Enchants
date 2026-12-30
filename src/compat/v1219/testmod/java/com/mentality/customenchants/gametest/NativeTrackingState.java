package com.mentality.customenchants.gametest;

import net.minecraft.server.level.ServerPlayer;

/** Native observer-sync flag renamed in 1.21.11. */
final class NativeTrackingState {
    private NativeTrackingState() {}

    static boolean isMarked(ServerPlayer player) { return player.hasImpulse; }
    static void clear(ServerPlayer player) { player.hasImpulse = false; }
}
