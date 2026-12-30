package com.mentality.customenchants.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.core.RegistryAccess;
import com.mentality.customenchants.net.DoubleJumpApprovedPayload;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.server.network.CommonListenerCookie;

import java.util.IdentityHashMap;
import java.util.Map;

/** Native player registration and typed packet capture from 1.20.5 through 1.20.6. */
final class GameTestCompat {
    private static final Map<ServerPlayer, EmbeddedChannel> CHANNELS = new IdentityHashMap<>();
    private GameTestCompat() {}

    static ServerPlayer createPlayer(MinecraftServer server, ServerLevel level, GameProfile profile) {
        return new ServerPlayer(server, level, profile, ClientInformation.createDefault());
    }

    static void placePlayer(MinecraftServer server, Connection connection, ServerPlayer player) {
        // Mirrors 1.20.5/6 GameTestHelper's in-process play connection. Native
        // PlayerList.placeNewPlayer now initializes the common/play protocol itself.
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        try {
            server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
            CHANNELS.put(player, channel);
        } catch (RuntimeException | Error failure) {
            channel.finishAndReleaseAll();
            throw failure;
        }
    }

    static void removePlayer(ServerPlayer player) {
        EmbeddedChannel channel = CHANNELS.remove(player);
        try {
            player.getServer().getPlayerList().remove(player);
        } finally {
            if (channel != null) channel.finishAndReleaseAll();
        }
    }

    static boolean experimentalLibrarianTrades(ServerLevel level) {
        return level.enabledFeatures().contains(FeatureFlags.TRADE_REBALANCE);
    }

    static VillagerTrades.ItemListing[] worldLibrarianFactories(ServerLevel level, int tier) {
        var trades = experimentalLibrarianTrades(level) ? VillagerTrades.EXPERIMENTAL_TRADES : VillagerTrades.TRADES;
        return trades.get(VillagerProfession.LIBRARIAN).get(tier);
    }

    static byte[] payloadBytes(Packet<?> packet, ResourceLocation id) {
        if (!(packet instanceof ClientboundCustomPayloadPacket payload) || !payload.payload().type().id().equals(id)) return null;
        if (!(payload.payload() instanceof DoubleJumpApprovedPayload approval)) {
            throw new AssertionError("Approval packet had incorrect typed payload for " + id);
        }
        // Actual outgoing packet payload serialization; never synthesize or consume the source payload.
        // Exercise the actual registered typed codec, with no synthetic byte array.
        var data = new RegistryFriendlyByteBuf(PacketByteBufs.create(), RegistryAccess.EMPTY);
        try {
            DoubleJumpApprovedPayload.CODEC.encode(data, approval);
            byte[] bytes = new byte[data.readableBytes()];
            data.getBytes(data.readerIndex(), bytes);
            return bytes;
        } finally {
            data.release();
        }
    }

    abstract static class CapturingConnection extends Connection {
        CapturingConnection() { super(PacketFlow.SERVERBOUND); }
        protected abstract void capture(Packet<?> packet);
        // ServerCommonPacketListenerImpl now uses this real flush-aware native send overload.
        @Override public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {
            capture(packet);
            super.send(packet, listener, flush);
        }
    }
}
