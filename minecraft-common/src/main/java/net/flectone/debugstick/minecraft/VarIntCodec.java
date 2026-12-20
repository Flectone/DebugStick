package net.flectone.debugstick.minecraft;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.CorruptedFrameException;
import org.jspecify.annotations.NullMarked;

/**
 * Minecraft VarInt encoding and decoding helpers for Netty {@link ByteBuf} instances.
 */
@NullMarked
public final class VarIntCodec {

    private VarIntCodec() {
    }

    public static int readVarInt(ByteBuf buffer) {
        int result = 0;
        int bytesRead = 0;
        byte currentByte;

        do {
            currentByte = buffer.readByte();
            result |= (currentByte & 0x7F) << (7 * bytesRead);
            bytesRead++;
            if (bytesRead > 5) {
                throw new CorruptedFrameException("VarInt is wider than 5 bytes");
            }
        } while ((currentByte & 0x80) != 0);

        return result;
    }

    public static void writeVarInt(ByteBuf buffer, int value) {
        int current = value;
        while ((current & 0xFFFFFF80) != 0) {
            buffer.writeByte((current & 0x7F) | 0x80);
            current >>>= 7;
        }

        buffer.writeByte(current);
    }

    public static int encodedSize(int value) {
        int current = value;
        int size = 1;
        while ((current & 0xFFFFFF80) != 0) {
            size++;
            current >>>= 7;
        }

        return size;
    }

}
