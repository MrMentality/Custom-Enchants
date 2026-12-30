package com.mentality.customenchants.net;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

/** The 1.21.11 native Identifier API must not change the established 1.21.x wire shape. */
class TypedPayloadCodecTest {
    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    private static byte[] actualBytes(RegistryFriendlyByteBuf wire) {
        byte[] bytes = new byte[wire.readableBytes()];
        wire.getBytes(wire.readerIndex(), bytes);
        return bytes;
    }

    @Test
    void requestAndSecondWindKeepExactIdsAndNativeWireShapes() {
        var request = new DoubleJumpPayload(true, -90.0F);
        var visual = SecondWindPayload.INSTANCE;
        assertEquals("custom-enchants:double_jump", request.type().id().toString());
        assertEquals("custom-enchants:second_wind", visual.type().id().toString());
        assertSame(DoubleJumpPayload.TYPE, request.type());
        assertSame(SecondWindPayload.TYPE, visual.type());
        var jump = buffer();
        var wind = buffer();
        try {
            DoubleJumpPayload.CODEC.encode(jump, request);
            assertArrayEquals(ByteBuffer.allocate(5).put((byte) 1).putFloat(-90.0F).array(),
                    actualBytes(jump));
            assertEquals(request, DoubleJumpPayload.CODEC.decode(jump));
            assertFalse(jump.isReadable());
            SecondWindPayload.CODEC.encode(wind, visual);
            assertEquals(0, wind.readableBytes());
            assertSame(visual, SecondWindPayload.CODEC.decode(wind));
            assertFalse(wind.isReadable());
        } finally {
            jump.release();
            wind.release();
        }
    }

    @Test
    void approvalUsesVarLongAndExactlyThreeBigEndianDoubles() {
        var sequences = new long[]{1L, 127L, 128L, 16384L, Long.MAX_VALUE};
        // Explicit independent bytes at VarLong length boundaries.
        byte[][] prefixes = {
                {1}, {127}, {(byte) 0x80, 1}, {(byte) 0x80, (byte) 0x80, 1},
                {(byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff,
                        (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 127}
        };
        for (int i = 0; i < sequences.length; i++) {
            var approval = new DoubleJumpApprovedPayload(sequences[i], 0.428, -0.125, 0.375);
            assertEquals("custom-enchants:double_jump_approved", approval.type().id().toString());
            assertSame(DoubleJumpApprovedPayload.TYPE, approval.type());
            var wire = buffer();
            try {
                DoubleJumpApprovedPayload.CODEC.encode(wire, approval);
                assertArrayEquals(ByteBuffer.allocate(prefixes[i].length + 24).put(prefixes[i])
                        .putDouble(0.428).putDouble(-0.125).putDouble(0.375).array(), actualBytes(wire));
                assertEquals(approval, DoubleJumpApprovedPayload.CODEC.decode(wire));
                assertFalse(wire.isReadable());
            } finally {
                wire.release();
            }
        }
    }
}
