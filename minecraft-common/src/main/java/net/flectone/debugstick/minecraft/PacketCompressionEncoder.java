package net.flectone.debugstick.minecraft;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import java.util.zip.Deflater;
import org.jspecify.annotations.NullMarked;

/**
 * Compresses outbound Minecraft packet frames once the server activates compression.
 */
@NullMarked
public final class PacketCompressionEncoder extends MessageToByteEncoder<ByteBuf> {

    private final int threshold;
    private final Deflater deflater = new Deflater();
    private final byte[] encodeBuffer = new byte[8192];

    public PacketCompressionEncoder(int threshold) {
        this.threshold = threshold;
    }

    @Override
    protected void encode(ChannelHandlerContext context, ByteBuf message, ByteBuf output) {
        int readable = message.readableBytes();
        if (readable < threshold) {
            VarIntCodec.writeVarInt(output, 0);
            output.writeBytes(message);
            return;
        }

        byte[] input = new byte[readable];
        message.readBytes(input);

        VarIntCodec.writeVarInt(output, readable);
        deflater.setInput(input);
        deflater.finish();
        while (!deflater.finished()) {
            int count = deflater.deflate(encodeBuffer);
            output.writeBytes(encodeBuffer, 0, count);
        }

        deflater.reset();
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext context) {
        deflater.end();
    }

}
