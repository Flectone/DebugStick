package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import org.jspecify.annotations.NullMarked;

/**
 * Serializes any PacketEventsModern {@link PacketWrapper} for a target {@link ClientVersion}.
 */
@NullMarked
public final class PacketEncoder {

    private PacketEncoder() {
    }

    public static EncodedPacket encode(
            ByteBufAllocator allocator,
            ClientVersion clientVersion,
            PacketWrapper<?> wrapper
    ) {
        PacketTypeCommon packetType = wrapper.getPacketTypeData().getPacketType();
        int packetId = packetType != null ? packetType.getId(clientVersion) : wrapper.getNativePacketId();

        if (packetId < 0) {
            throw new IllegalArgumentException("Packet " + packetType + " is not supported on client version " + clientVersion);
        }

        ByteBuf buffer = allocator.buffer();
        try {
            wrapper.setClientVersion(clientVersion);
            wrapper.setServerVersion(clientVersion.toServerVersion());
            wrapper.setBuffer(buffer);
            wrapper.writeVarInt(packetId);
            wrapper.write();

            String packetName = packetType != null ? packetType.getName() : wrapper.getClass().getSimpleName();
            return new EncodedPacket(packetId, packetName, buffer);
        } catch (Throwable throwable) {
            buffer.release();
            throw throwable;
        }
    }

    public record EncodedPacket(int packetId, String packetName, ByteBuf buffer) {
    }

}
