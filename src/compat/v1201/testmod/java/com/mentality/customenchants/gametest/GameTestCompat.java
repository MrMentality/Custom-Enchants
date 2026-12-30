package com.mentality.customenchants.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;

/** Native player construction and actual packet capture on the original 1.20.1 test stand. */
final class GameTestCompat {
    private GameTestCompat() {}

    static ServerPlayer createPlayer(MinecraftServer server, ServerLevel level, GameProfile profile) {
        return new ServerPlayer(server, level, profile);
    }

    static void placePlayer(MinecraftServer server, Connection connection, ServerPlayer player) {
        server.getPlayerList().placeNewPlayer(connection, player);
    }

    static void removePlayer(ServerPlayer player) {
        player.getServer().getPlayerList().remove(player);
    }

    static boolean experimentalLibrarianTrades(ServerLevel level) {
        return false;
    }

    static VillagerTrades.ItemListing[] worldLibrarianFactories(ServerLevel level, int tier) {
        return VillagerTrades.TRADES.get(VillagerProfession.LIBRARIAN).get(tier);
    }

    static byte[] payloadBytes(Packet<?> packet, ResourceLocation id) {
        if (!(packet instanceof ClientboundCustomPayloadPacket payload) || !payload.getIdentifier().equals(id)) return null;
        var data = payload.getData();
        byte[] bytes = new byte[data.readableBytes()];
        data.getBytes(data.readerIndex(), bytes);
        return bytes;
    }

    abstract static class CapturingConnection extends Connection {
        CapturingConnection() { super(PacketFlow.SERVERBOUND); }
        protected abstract void capture(Packet<?> packet);
        @Override public void send(Packet<?> packet, PacketSendListener listener) {
            capture(packet);
            super.send(packet, listener);
        }
    }
}
