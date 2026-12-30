package com.mentality.customenchants.net;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

class TypedPayloadCodecTest {
    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    @Test
    void emptyTypedPayloadsKeepCanonicalIdsAndExactWireShape() {
        assertEquals("custom-enchants:double_jump", DoubleJumpPayload.TYPE.id().toString());
        assertEquals("custom-enchants:second_wind", SecondWindPayload.TYPE.id().toString());
        assertSame(DoubleJumpPayload.TYPE, DoubleJumpPayload.INSTANCE.type());
        assertSame(SecondWindPayload.TYPE, SecondWindPayload.INSTANCE.type());
        var jump = buffer();
        var wind = buffer();
        try {
            DoubleJumpPayload.CODEC.encode(jump, DoubleJumpPayload.INSTANCE);
            SecondWindPayload.CODEC.encode(wind, SecondWindPayload.INSTANCE);
            assertEquals(0, jump.readableBytes());
            assertEquals(0, wind.readableBytes());
            assertSame(DoubleJumpPayload.INSTANCE, DoubleJumpPayload.CODEC.decode(jump));
            assertSame(SecondWindPayload.INSTANCE, SecondWindPayload.CODEC.decode(wind));
            jump.writeByte(0xff);
            wind.writeByte(0);
            assertThrows(DecoderException.class, () -> DoubleJumpPayload.CODEC.decode(jump));
            assertThrows(DecoderException.class, () -> SecondWindPayload.CODEC.decode(wind));
        } finally {
            jump.release();
            wind.release();
        }
    }

    @Test
    void approvalUsesExactly32BytesInLegacyBigEndianFieldOrder() {
        var approval = new DoubleJumpApprovedPayload(0x0123456789ABCDEFL, 0.428, -0.125, 0.375);
        assertEquals("custom-enchants:double_jump_approved", DoubleJumpApprovedPayload.TYPE.id().toString());
        assertSame(DoubleJumpApprovedPayload.TYPE, approval.type());
        var wire = buffer();
        try {
            DoubleJumpApprovedPayload.CODEC.encode(wire, approval);
            assertEquals(32, wire.readableBytes());
            byte[] expected = ByteBuffer.allocate(32).putLong(0x0123456789ABCDEFL)
                    .putDouble(0.428).putDouble(-0.125).putDouble(0.375).array();
            byte[] actual = new byte[wire.readableBytes()];
            wire.getBytes(wire.readerIndex(), actual);
            assertArrayEquals(expected, actual);
            assertEquals(approval, DoubleJumpApprovedPayload.CODEC.decode(wire));
            assertFalse(wire.isReadable());
        } finally {
            wire.release();
        }
    }

    @Test
    void malformedApprovalLengthCannotProduceAValidPayload() {
        for (int length : new int[]{0, 7, 8, 24, 31, 33, 64}) {
            var wire = buffer();
            try {
                wire.writeZero(length);
                assertThrows(DecoderException.class, () -> DoubleJumpApprovedPayload.CODEC.decode(wire),
                        "Malformed approval length " + length);
            } finally {
                wire.release();
            }
        }
    }
}
