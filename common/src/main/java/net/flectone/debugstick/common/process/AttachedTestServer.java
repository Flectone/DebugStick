package net.flectone.debugstick.common.process;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.flectone.debugstick.common.ClientOptions;
import net.flectone.debugstick.common.GameVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerLogWatcher;
import net.flectone.debugstick.common.ServerStatus;
import net.flectone.debugstick.common.TestClient;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.bridge.ServerBridge;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;

/**
 * Dev-mode {@link TestServer} attaching directly to an already-running local or remote server.
 */
@NullMarked
public final class AttachedTestServer implements TestServer {

    private final String host;
    private final int port;
    private final GameVersion version;
    private final ProtocolClientDriver driver;
    private final ServerBridge nativeBridge;
    private final ServerLogWatcher logWatcher = new ServerLogWatcher();
    private final List<TestClient> connectedClients = new CopyOnWriteArrayList<>();

    public AttachedTestServer(
            String host,
            int port,
            GameVersion version,
            ProtocolClientDriver driver,
            ServerBridge nativeBridge
    ) {
        this.host = host;
        this.port = port;
        this.version = version;
        this.driver = driver;
        this.nativeBridge = nativeBridge;
    }

    @Override
    public Platform platform() {
        return Platform.EXTERNAL;
    }

    @Override
    public GameVersion version() {
        return version;
    }

    @Override
    public String host() {
        return host;
    }

    @Override
    public int port() {
        return port;
    }

    @Override
    public ServerBridge nativeBridge() {
        return nativeBridge;
    }

    @Override
    public ServerLogWatcher logWatcher() {
        return logWatcher;
    }

    @Override
    public ServerStatus pingStatus() {
        return driver.pingStatus(host, port, version, Duration.ofSeconds(10));
    }

    @Override
    public TestClient connectClient(String username) {
        return connectClient(username, builder -> {
        });
    }

    @Override
    public TestClient connectClient(String username, Consumer<ClientOptions.ClientOptionsBuilder> customizer) {
        ClientOptions.ClientOptionsBuilder builder = ClientOptions.forUsername(username);
        customizer.accept(builder);
        TestClient client = driver.connect(host, port, version, builder.build());
        connectedClients.add(client);
        return client;
    }

    @Override
    public Component connectExpectingDisconnect(String username, Consumer<ClientOptions.ClientOptionsBuilder> customizer) {
        ClientOptions.ClientOptionsBuilder builder = ClientOptions.forUsername(username);
        customizer.accept(builder);
        return driver.connectExpectingDisconnect(host, port, version, builder.build());
    }

    @Override
    public List<TestClient> connectedClients() {
        return List.copyOf(connectedClients);
    }

    @Override
    public void disconnectAllClients() {
        for (TestClient client : connectedClients) {
            try {
                client.disconnect();
            } catch (Exception ignored) {
            }
        }

        connectedClients.clear();
    }

    @Override
    public void close() {
        disconnectAllClients();
    }

}
