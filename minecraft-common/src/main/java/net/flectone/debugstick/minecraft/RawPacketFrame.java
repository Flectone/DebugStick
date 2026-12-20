package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Leak-free snapshot of a packet frame, decodable lazily into any PacketEventsModern server or client wrapper.
 */
@NullMarked
public record RawPacketFrame(
        ConnectionState connectionState,
        ClientVersion clientVersion,
        int packetId,
        @Nullable PacketTypeCommon packetType,
        byte[] payloadBytes
) {

    public <T extends PacketWrapper<?>> T decodeServerbound(
            User user,
            Object channel,
            Function<PacketReceiveEvent, T> wrapperFactory
    ) {
        if (packetType == null) {
            throw new IllegalStateException("Cannot decode unmapped packet id 0x" + Integer.toHexString(packetId));
        }

        ByteBuf buffer = Unpooled.wrappedBuffer(payloadBytes);
        try {
            PacketEventAdapters.ReceiveEvent event = new PacketEventAdapters.ReceiveEvent(
                    packetId, packetType, clientVersion.toServerVersion(), channel, user, buffer
            );
            return wrapperFactory.apply(event);
        } finally {
            buffer.release();
        }
    }

    public <T extends PacketWrapper<?>> T decode(
            User user,
            Object channel,
            Function<PacketSendEvent, T> wrapperFactory
    ) {
        if (packetType == null) {
            throw new IllegalStateException("Cannot decode unmapped packet id 0x" + Integer.toHexString(packetId));
        }

        ByteBuf buffer = Unpooled.wrappedBuffer(payloadBytes);
        try {
            PacketEventAdapters.SendEvent event = new PacketEventAdapters.SendEvent(
                    packetId, packetType, clientVersion.toServerVersion(), channel, user, buffer
            );
            return wrapperFactory.apply(event);
        } finally {
            buffer.release();
        }
    }

}
