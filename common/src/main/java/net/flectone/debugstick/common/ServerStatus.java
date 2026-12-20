package net.flectone.debugstick.common;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Snapshot of a server's status ping response.
 */
@NullMarked
public record ServerStatus(
        String versionName,
        int protocolVersion,
        int onlinePlayers,
        int maxPlayers,
        String descriptionPlain,
        @Nullable String descriptionJson,
        @Nullable String favicon,
        String rawJson,
        long latencyMillis
) {
}
