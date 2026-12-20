package net.flectone.debugstick.common;

import java.time.Duration;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;

/**
 * Protocol-level client driver responsible for connecting simulated clients and querying status.
 */
@NullMarked
public interface ProtocolClientDriver extends AutoCloseable {

    boolean supports(Platform platform);

    ServerStatus pingStatus(String host, int port, GameVersion version, Duration timeout);

    TestClient connect(String host, int port, GameVersion version, ClientOptions options);

    default Component connectExpectingDisconnect(String host, int port, GameVersion version, ClientOptions options) {
        throw new UnsupportedOperationException("connectExpectingDisconnect is not supported by " + getClass().getSimpleName());
    }

    @Override
    void close();

}
