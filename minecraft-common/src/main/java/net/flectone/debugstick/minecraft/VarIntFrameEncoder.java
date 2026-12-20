package net.flectone.debugstick.minecraft;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import org.jspecify.annotations.NullMarked;

/**
 * Prepends the Minecraft VarInt frame length header to outbound packet buffers.
 */
@NullMarked
public final class VarIntFrameEncoder extends MessageToByteEncoder<ByteBuf> {

    @Override
    protected void encode(ChannelHandlerContext context, ByteBuf message, ByteBuf output) {
        int bodyLength = message.readableBytes();
        int headerLength = VarIntCodec.encodedSize(bodyLength);

        if (headerLength > 3) {
            throw new IllegalArgumentException("Unable to fit packet of size " + bodyLength + " into 3-byte VarInt");
        }

        output.ensureWritable(headerLength + bodyLength);
        VarIntCodec.writeVarInt(output, bodyLength);
        output.writeBytes(message, message.readerIndex(), bodyLength);
    }

}
