package net.flectone.debugstick.common;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.flectone.debugstick.common.bridge.ServerBridge;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Unified handle to a running test server (in-memory, managed real process, or attached external server).
 */
@NullMarked
public interface TestServer extends AutoCloseable {

    Platform platform();

    GameVersion version();

    String host();

    int port();

    ServerBridge nativeBridge();

    ServerLogWatcher logWatcher();

    ServerStatus pingStatus();

    TestClient connectClient(String username);

    TestClient connectClient(String username, Consumer<ClientOptions.ClientOptionsBuilder> customizer);

    default Component connectExpectingDisconnect(String username) {
        return connectExpectingDisconnect(username, builder -> {
        });
    }

    Component connectExpectingDisconnect(String username, Consumer<ClientOptions.ClientOptionsBuilder> customizer);

    List<TestClient> connectedClients();

    void disconnectAllClients();

    default Path dumpTrace(String testName, @Nullable Throwable failure) {
        return TraceDumper.dump(Path.of("build", "debugstick-traces"), testName, this, failure);
    }

    @Override
    void close();

}
