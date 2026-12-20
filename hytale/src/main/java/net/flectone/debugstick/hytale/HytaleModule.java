package net.flectone.debugstick.hytale;

import com.google.gson.Gson;
import com.google.inject.AbstractModule;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.google.inject.multibindings.Multibinder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.ClientOptions;
import net.flectone.debugstick.common.GameVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerOrchestrator;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.ServerStatus;
import net.flectone.debugstick.common.TestClient;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.process.ManagedProcessServer;
import org.jspecify.annotations.NullMarked;

/**
 * Guice module, protocol driver, and server orchestrator for Hytale dedicated servers.
 */
@NullMarked
public final class HytaleModule extends AbstractModule {

    public static final String EMBEDDED_AGENT_RESOURCE = "debugstick/agents/hytale-agent.jar";

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ProtocolClientDriver.class).addBinding().to(HytaleProtocolDriver.class);
        Multibinder.newSetBinder(binder(), ServerOrchestrator.class).addBinding().to(HytaleServerOrchestrator.class);
    }

    @Singleton
    public static final class HytaleProtocolDriver implements ProtocolClientDriver {

        @Override
        public boolean supports(Platform platform) {
            return platform == Platform.HYTALE;
        }

        @Override
        public ServerStatus pingStatus(String host, int port, GameVersion version, Duration timeout) {
            return new ServerStatus("Hytale " + version.releaseName(), version.protocolVersion(), 0, 0, "Hytale Server", null, null, "{}", 0L);
        }

        @Override
        public TestClient connect(String host, int port, GameVersion version, ClientOptions options) {
            throw new UnsupportedOperationException("Direct headless QUIC connections to Hytale require an offline QUIC transport. Use server.nativeBridge() and PacketAdapters polling.");
        }

        @Override
        public void close() {
        }

    }

    @Singleton
    @RequiredArgsConstructor(onConstructor = @__(@Inject))
    public static final class HytaleServerOrchestrator implements ServerOrchestrator {

        private final Set<ProtocolClientDriver> drivers;
        private final Gson gson;

        @Override
        public boolean supports(Platform platform) {
            return platform == Platform.HYTALE;
        }

        @Override
        public TestServer start(ServerSpec spec) {
            ProtocolClientDriver driver = drivers.stream()
                    .filter(candidate -> candidate.supports(Platform.HYTALE))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for HYTALE"));

            Path serverJar = resolveHytaleJar(spec);
            return ManagedProcessServer.launch(spec, serverJar, driver, gson, EMBEDDED_AGENT_RESOURCE, null);
        }

        private static Path resolveHytaleJar(ServerSpec spec) {
            if (spec.customServerJar() != null) {
                return spec.customServerJar();
            }

            String configured = System.getProperty("debugstick.hytale.server.jar");
            if (configured != null && !configured.isBlank() && Files.exists(Path.of(configured))) {
                return Path.of(configured);
            }

            throw new IllegalStateException("Provide HytaleServer.jar via ServerSpec.customServerJar(...) or -Ddebugstick.hytale.server.jar=<path>");
        }

    }

}
