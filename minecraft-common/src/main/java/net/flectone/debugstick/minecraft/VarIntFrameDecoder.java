package net.flectone.debugstick.minecraft;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.CorruptedFrameException;
import java.util.List;
import org.jspecify.annotations.NullMarked;

/**
 * Decodes Minecraft 21-bit VarInt-length-prefixed packet frames.
 */
@NullMarked
public final class VarIntFrameDecoder extends ByteToMessageDecoder {

    @Override
    protected void decode(ChannelHandlerContext context, ByteBuf input, List<Object> output) {
        input.markReaderIndex();

        int length = 0;
        int bytesRead = 0;
        while (true) {
            if (!input.isReadable()) {
                input.resetReaderIndex();
                return;
            }

            byte currentByte = input.readByte();
            length |= (currentByte & 0x7F) << (7 * bytesRead);
            bytesRead++;

            if (bytesRead > 3) {
                throw new CorruptedFrameException("Packet frame length exceeds 3-byte VarInt limit");
            }

            if ((currentByte & 0x80) == 0) {
                break;
            }
        }

        if (length < 0) {
            throw new CorruptedFrameException("Negative packet frame length: " + length);
        }

        if (input.readableBytes() < length) {
            input.resetReaderIndex();
            return;
        }

        output.add(input.readRetainedSlice(length));
    }

}
