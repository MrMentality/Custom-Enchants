package com.mentality.customenchants.net;

import com.mentality.customenchants.CustomEnchantsMod;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Canonical legacy empty packet. The new typed transport rejects malformed nonempty packets. */
public record SecondWindPayload() implements CustomPacketPayload {
    public static final SecondWindPayload INSTANCE = new SecondWindPayload();
    public static final Type<SecondWindPayload> TYPE = new Type<>(new ResourceLocation(CustomEnchantsMod.MOD_ID, "second_wind"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SecondWindPayload> CODEC = StreamCodec.of(
            (buffer, value) -> {}, buffer -> {
                if (buffer.isReadable()) throw new DecoderException("Expected empty Custom Enchants payload");
                return INSTANCE;
            });
    @Override public Type<SecondWindPayload> type() { return TYPE; }
}
