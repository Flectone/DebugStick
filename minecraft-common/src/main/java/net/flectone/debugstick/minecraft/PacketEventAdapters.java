package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Public adapters exposing PacketEventsModern event constructors for lazy wire-frame decoding
 * and in-memory {@link com.github.retrooper.packetevents.event.EventManager} interception.
 */
@NullMarked
public final class PacketEventAdapters {

    private PacketEventAdapters() {
    }

    public static final class SendEvent extends PacketSendEvent {

        public SendEvent(
                int packetId,
                PacketTypeCommon packetType,
                ServerVersion serverVersion,
                Object channel,
                User user,
                Object byteBuf
        ) {
            this(packetId, packetType, serverVersion, channel, user, null, byteBuf);
        }

        public SendEvent(
                int packetId,
                PacketTypeCommon packetType,
                ServerVersion serverVersion,
                Object channel,
                User user,
                @Nullable Object player,
                Object byteBuf
        ) {
            super(packetId, packetType, serverVersion, channel, user, player, byteBuf);
        }

    }

    public static final class ReceiveEvent extends PacketReceiveEvent {

        public ReceiveEvent(
                int packetId,
                PacketTypeCommon packetType,
                ServerVersion serverVersion,
                Object channel,
                User user,
                Object byteBuf
        ) {
            this(packetId, packetType, serverVersion, channel, user, null, byteBuf);
        }

        public ReceiveEvent(
                int packetId,
                PacketTypeCommon packetType,
                ServerVersion serverVersion,
                Object channel,
                User user,
                @Nullable Object player,
                Object byteBuf
        ) {
            super(packetId, packetType, serverVersion, channel, user, player, byteBuf);
        }

    }

}
