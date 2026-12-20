package net.flectone.debugstick.common;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import lombok.Builder;
import lombok.Value;
import lombok.experimental.Accessors;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Configuration options for connecting a simulated {@link TestClient} to a server.
 */
@Value
@Accessors(fluent = true)
@Builder(toBuilder = true)
@NullMarked
public class ClientOptions {

    String username;

    @Nullable
    UUID uniqueId;

    @Builder.Default
    String locale = "en_us";

    @Builder.Default
    int viewDistance = 8;

    @Builder.Default
    boolean autoKeepAlive = true;

    @Builder.Default
    boolean autoTeleportConfirm = true;

    @Builder.Default
    boolean recordChunkPackets = false;

    @Builder.Default
    Duration connectTimeout = Duration.ofSeconds(15);

    public UUID resolvedUniqueId() {
        return uniqueId != null ? uniqueId : offlineUniqueId(username);
    }

    public static UUID offlineUniqueId(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8));
    }

    public static ClientOptionsBuilder forUsername(String username) {
        return ClientOptions.builder().username(username);
    }

    public static ClientOptions defaults(String username) {
        return forUsername(username).build();
    }

}
