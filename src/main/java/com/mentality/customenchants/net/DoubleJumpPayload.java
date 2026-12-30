package com.mentality.customenchants.net;

import com.mentality.customenchants.CustomEnchantsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client-to-server Double Jump activation request.
 * The sprint and yaw fields remain for wire compatibility with previous clients.
 * The server validates every activation and uses its own vanilla sprint/rotation state.
 */
public record DoubleJumpPayload(boolean sprinting, float yawDegrees) implements CustomPacketPayload {

    public static final Type<DoubleJumpPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(CustomEnchantsMod.MOD_ID, "double_jump"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DoubleJumpPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, DoubleJumpPayload::sprinting,
                    ByteBufCodecs.FLOAT, DoubleJumpPayload::yawDegrees,
                    DoubleJumpPayload::new);

    @Override
    public Type<DoubleJumpPayload> type() {
        return TYPE;
    }
}
