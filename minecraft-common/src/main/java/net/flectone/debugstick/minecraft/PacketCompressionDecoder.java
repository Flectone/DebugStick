package net.flectone.debugstick.minecraft;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.MessageToMessageDecoder;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import org.jspecify.annotations.NullMarked;

/**
 * Decompresses Minecraft Zlib-compressed frames after {@code SetCompression}.
 */
@NullMarked
public final class PacketCompressionDecoder extends MessageToMessageDecoder<ByteBuf> {

    private static final int MAX_UNCOMPRESSED_SIZE = 8 * 1024 * 1024;
    private final Inflater inflater = new Inflater();

    @Override
    protected void decode(ChannelHandlerContext context, ByteBuf input, List<Object> output) throws DataFormatException {
        if (!input.isReadable()) {
            return;
        }

        int uncompressedLength = VarIntCodec.readVarInt(input);
        if (uncompressedLength == 0) {
            output.add(input.readRetainedSlice(input.readableBytes()));
            return;
        }

        if (uncompressedLength < 0 || uncompressedLength > MAX_UNCOMPRESSED_SIZE) {
            throw new CorruptedFrameException("Invalid uncompressed packet length: " + uncompressedLength);
        }

        byte[] compressed = new byte[input.readableBytes()];
        input.readBytes(compressed);

        inflater.setInput(compressed);
        byte[] decompressed = new byte[uncompressedLength];
        int inflated = inflater.inflate(decompressed);
        inflater.reset();

        if (inflated != uncompressedLength) {
            throw new CorruptedFrameException("Decompressed length mismatch: expected " + uncompressedLength + ", got " + inflated);
        }

        ByteBuf outputBuffer = context.alloc().buffer(uncompressedLength);
        outputBuffer.writeBytes(decompressed);
        output.add(outputBuffer);
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext context) {
        inflater.end();
    }

}
