package com.mentality.customenchants.net;

import com.mentality.customenchants.CustomEnchantsMod;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Legacy wire order: long sequence, double vertical, double X, double Z (32 bytes). */
public record DoubleJumpApprovedPayload(long sequence, double verticalVelocity, double horizontalImpulseX,
                                        double horizontalImpulseZ) implements CustomPacketPayload {
    public static final Type<DoubleJumpApprovedPayload> TYPE = new Type<>(new ResourceLocation(CustomEnchantsMod.MOD_ID, "double_jump_approved"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DoubleJumpApprovedPayload> CODEC = StreamCodec.of(
            (buffer, value) -> {
                buffer.writeLong(value.sequence());
                buffer.writeDouble(value.verticalVelocity());
                buffer.writeDouble(value.horizontalImpulseX());
                buffer.writeDouble(value.horizontalImpulseZ());
            }, buffer -> {
                if (buffer.readableBytes() != 32) throw new DecoderException("Expected 32-byte Double Jump approval");
                return new DoubleJumpApprovedPayload(buffer.readLong(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
            });
    @Override public Type<DoubleJumpApprovedPayload> type() { return TYPE; }
}
