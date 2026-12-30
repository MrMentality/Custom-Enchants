package com.mentality.customenchants.gametest;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

/** A real vanilla game-mode transition for intentionally detached test-only players. */
final class NativeSurvivalFixture {
    private NativeSurvivalFixture() {}

    // The 1.21.9+ ServerPlayer constructor uses the world's Creative test mode.
    // As in the accepted standalone 1.21.11 fixture, attach a purely local
    // packet sink; do not register the mock in the real player list or tick it.
    static ServerPlayer transitionDetached(GameTestHelper helper, ServerPlayer player) {
        if (player.gameMode() != GameType.SURVIVAL) {
            var cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
            var connection = new Connection(PacketFlow.SERVERBOUND) {
                @Override public void send(Packet<?> packet) {}
                @Override public void send(Packet<?> packet, ChannelFutureListener listener) {}
                @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}
            };
            var channel = new EmbeddedChannel(connection);
            try {
                player.connection = new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player, cookie);
                player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            } finally {
                channel.finishAndReleaseAll();
            }
        }
        return player;
    }
}
