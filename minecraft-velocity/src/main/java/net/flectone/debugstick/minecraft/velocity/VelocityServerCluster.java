package net.flectone.debugstick.minecraft.velocity;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.process.ManagedProcessServer;
import net.flectone.debugstick.common.process.PortAllocator;
import net.flectone.debugstick.minecraft.bukkit.BukkitServerOrchestrator;
import net.flectone.debugstick.minecraft.bukkit.PaperArtifactDownloader;
import org.jspecify.annotations.NullMarked;

/**
 * Provisions a multi-server topology consisting of a Velocity proxy wired to one or more Paper backends.
 */
@NullMarked
public final class VelocityServerCluster implements AutoCloseable {

    public static final String EMBEDDED_AGENT_RESOURCE = "debugstick/agents/velocity-agent.jar";

    public enum ForwardingMode {

        MODERN,
        LEGACY

    }

    private final TestServer proxy;
    private final Map<String, TestServer> backends;
    private final ForwardingMode forwardingMode;

    private VelocityServerCluster(TestServer proxy, Map<String, TestServer> backends, ForwardingMode forwardingMode) {
        this.proxy = proxy;
        this.backends = Map.copyOf(backends);
        this.forwardingMode = forwardingMode;
    }

    public TestServer proxy() {
        return proxy;
    }

    public ForwardingMode forwardingMode() {
        return forwardingMode;
    }

    public Map<String, Object> switchPlayerServer(String playerName, String backendName) {
        return proxy.nativeBridge().executeCustomAction(
                "switchServer", Map.of("player", playerName, "server", backendName)
        );
    }

    public String currentServerOf(String playerName) {
        Map<String, Object> response = proxy.nativeBridge().executeCustomAction(
                "currentServer", Map.of("player", playerName)
        );
        return String.valueOf(response.getOrDefault("server", ""));
    }

    public TestServer backend(String name) {
        TestServer server = backends.get(name);
        if (server == null) {
            throw new IllegalArgumentException("Unknown cluster backend: " + name);
        }

        return server;
    }

    public Map<String, TestServer> backends() {
        return backends;
    }

    @Override
    public void close() {
        try {
            proxy.close();
        } finally {
            for (TestServer backend : backends.values()) {
                try {
                    backend.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Singleton
    @RequiredArgsConstructor(onConstructor = @__(@Inject))
    public static final class Factory {

        private final PaperArtifactDownloader downloader;
        private final Set<ProtocolClientDriver> drivers;
        private final Gson gson;

        public VelocityServerCluster start(ServerSpec proxySpec, Map<String, ServerSpec> backendSpecs) {
            return start(proxySpec, backendSpecs, ForwardingMode.MODERN);
        }

        public VelocityServerCluster start(
                ServerSpec proxySpec,
                Map<String, ServerSpec> backendSpecs,
                ForwardingMode forwardingMode
        ) {
            if (backendSpecs.isEmpty()) {
                throw new IllegalArgumentException("Cluster requires at least one backend server");
            }

            ProtocolClientDriver driver = drivers.stream()
                    .filter(candidate -> candidate.supports(Platform.PAPER))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for Minecraft"));

            String forwardingSecret = UUID.randomUUID().toString().replace("-", "");
            Map<String, TestServer> startedBackends = new LinkedHashMap<>();
            try {
                for (Map.Entry<String, ServerSpec> entry : backendSpecs.entrySet()) {
                    ServerSpec backendSpec = entry.getValue().toBuilder().onlineMode(false).build();
                    Path backendJar = backendSpec.customServerJar() != null
                            ? backendSpec.customServerJar()
                            : downloader.resolveServerJar(backendSpec.platform(), backendSpec.version().releaseName(), backendSpec.cacheDirectory());

                    ManagedProcessServer backend = ManagedProcessServer.launch(
                            backendSpec,
                            backendJar,
                            driver,
                            gson,
                            BukkitServerOrchestrator.EMBEDDED_AGENT_RESOURCE,
                            workDir -> configureBackendForwarding(workDir, forwardingMode, forwardingSecret)
                    );
                    startedBackends.put(entry.getKey(), backend);
                }

                Path velocityJar = proxySpec.customServerJar() != null
                        ? proxySpec.customServerJar()
                        : downloader.resolveServerJar(Platform.VELOCITY, proxySpec.version().releaseName(), proxySpec.cacheDirectory());

                int proxyPort = proxySpec.port() > 0 ? proxySpec.port() : PortAllocator.findFreePort();
                ServerSpec effectiveProxySpec = proxySpec.toBuilder()
                        .platform(Platform.VELOCITY)
                        .port(proxyPort)
                        .onlineMode(false)
                        .build();

                ManagedProcessServer proxy = ManagedProcessServer.launch(
                        effectiveProxySpec,
                        velocityJar,
                        driver,
                        gson,
                        EMBEDDED_AGENT_RESOURCE,
                        workDir -> writeVelocityConfig(workDir, effectiveProxySpec, proxyPort, startedBackends, forwardingMode, forwardingSecret)
                );

                return new VelocityServerCluster(proxy, startedBackends, forwardingMode);
            } catch (Throwable throwable) {
                for (TestServer backend : startedBackends.values()) {
                    try {
                        backend.close();
                    } catch (Exception ignored) {
                    }
                }

                throw throwable;
            }
        }

        private static void configureBackendForwarding(
                Path workingDirectory,
                ForwardingMode forwardingMode,
                String forwardingSecret
        ) {
            try {
                if (forwardingMode == ForwardingMode.MODERN) {
                    Path configDir = workingDirectory.resolve("config");
                    Files.createDirectories(configDir);
                    String paperGlobal = """
                            proxies:
                              velocity:
                                enabled: true
                                online-mode: false
                                secret: '%s'
                            """.formatted(forwardingSecret);
                    Files.writeString(configDir.resolve("paper-global.yml"), paperGlobal, StandardCharsets.UTF_8);
                } else {
                    Files.writeString(workingDirectory.resolve("spigot.yml"), "settings:\n  bungeecord: true\n", StandardCharsets.UTF_8);
                }
            } catch (IOException exception) {
                throw new RuntimeException("Failed to configure proxy forwarding for cluster backend", exception);
            }
        }

        private static void writeVelocityConfig(
                Path workingDirectory,
                ServerSpec proxySpec,
                int proxyPort,
                Map<String, TestServer> backends,
                ForwardingMode forwardingMode,
                String forwardingSecret
        ) {
            StringBuilder serversSection = new StringBuilder();
            StringBuilder tryOrder = new StringBuilder();

            for (Map.Entry<String, TestServer> entry : backends.entrySet()) {
                TestServer backend = entry.getValue();
                serversSection.append(entry.getKey()).append(" = \"").append(backend.host()).append(':').append(backend.port()).append("\"\n");

                if (!tryOrder.isEmpty()) {
                    tryOrder.append(", ");
                }

                tryOrder.append('"').append(entry.getKey()).append('"');
            }

            String forwardingModeValue = forwardingMode == ForwardingMode.MODERN ? "modern" : "legacy";
            String toml = """
                    config-version = "2.7"
                    bind = "%s:%d"
                    motd = "DebugStick Velocity Cluster"
                    show-max-players = 100
                    online-mode = false
                    force-key-authentication = false
                    prevent-client-proxy-connections = false
                    player-info-forwarding-mode = "%s"
                    forwarding-secret-file = "forwarding.secret"
                    announce-forge = false

                    [servers]
                    %stry = [%s]

                    [forced-hosts]

                    [advanced]
                    login-ratelimit = 0
                    """.formatted(proxySpec.host(), proxyPort, forwardingModeValue, serversSection, tryOrder);

            try {
                Files.writeString(workingDirectory.resolve("forwarding.secret"), forwardingSecret, StandardCharsets.UTF_8);
                Files.writeString(workingDirectory.resolve("velocity.toml"), toml, StandardCharsets.UTF_8);
            } catch (IOException exception) {
                throw new RuntimeException("Failed to write velocity.toml for cluster", exception);
            }
        }

    }

}
