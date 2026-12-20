package net.flectone.debugstick.common;

import java.time.Instant;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Immutable record of a single packet sent or received by a {@link TestClient}.
 */
@NullMarked
public record RecordedPacket(
        long sequence,
        Instant timestamp,
        String clientName,
        PacketDirection direction,
        String stateName,
        int packetId,
        String packetName,
        int payloadBytes,
        @Nullable String summary,
        @Nullable Object payload,
        @Nullable Object rawFrame
) {

    public String formatLine() {
        String arrow = direction == PacketDirection.INBOUND ? "S->C" : "C->S";
        String detail = summary != null && !summary.isBlank() ? " | " + summary : "";

        return String.format(
                "[%s] #%d [%s] %s (%s) id=0x%02X %s (%dB)%s",
                timestamp, sequence, clientName, arrow, stateName, packetId, packetName, payloadBytes, detail
        );
    }

}
