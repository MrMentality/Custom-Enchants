package com.mentality.customenchants.net;

import com.mentality.customenchants.CustomEnchantsMod;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Canonical legacy empty packet. The new typed transport rejects malformed nonempty packets. */
public record DoubleJumpPayload() implements CustomPacketPayload {
    public static final DoubleJumpPayload INSTANCE = new DoubleJumpPayload();
    public static final Type<DoubleJumpPayload> TYPE = new Type<>(new ResourceLocation(CustomEnchantsMod.MOD_ID, "double_jump"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DoubleJumpPayload> CODEC = StreamCodec.of(
            (buffer, value) -> {}, buffer -> {
                if (buffer.isReadable()) throw new DecoderException("Expected empty Custom Enchants payload");
                return INSTANCE;
            });
    @Override public Type<DoubleJumpPayload> type() { return TYPE; }
}
