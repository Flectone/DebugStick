package net.flectone.debugstick.common.process;

import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.flectone.debugstick.common.ClientOptions;
import net.flectone.debugstick.common.GameVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerLogWatcher;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.ServerStatus;
import net.flectone.debugstick.common.TestClient;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.bridge.BridgeProtocol;
import net.flectone.debugstick.common.bridge.HttpServerBridge;
import net.flectone.debugstick.common.bridge.ServerBridge;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Manages the lifecycle of a real local server or proxy child process with automatic embedded agent installation.
 */
@NullMarked
public final class ManagedProcessServer implements TestServer {

    private static final int PROTOCOL_1_19 = 759;
    private static final Logger LOGGER = LoggerFactory.getLogger(ManagedProcessServer.class);
    private static final Pattern MINECRAFT_READY_PATTERN = Pattern.compile("Done \\([^)]+\\)! For help, type \"help\"");
    private static final Pattern VELOCITY_READY_PATTERN = Pattern.compile("Done \\([^)]+\\)!");
    private static final Pattern HYTALE_READY_PATTERN = Pattern.compile("(?i)(Server started|Listening on)");
    private static final Set<Process> ACTIVE_PROCESSES = ConcurrentHashMap.newKeySet();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (Process active : ACTIVE_PROCESSES) {
                if (active.isAlive()) {
                    active.destroyForcibly();
                }
            }

            ACTIVE_PROCESSES.clear();
        }, "debugstick-process-cleanup"));
    }

    private final ServerSpec spec;
    private final int port;
    private final Path workingDirectory;
    private final boolean deleteWorkingDirOnClose;
    private final Process process;
    private final ProtocolClientDriver driver;
    private final ServerLogWatcher logWatcher;
    private final ServerBridge nativeBridge;
    private final List<TestClient> connectedClients = new CopyOnWriteArrayList<>();

    private ManagedProcessServer(
            ServerSpec spec,
            int port,
            Path workingDirectory,
            boolean deleteWorkingDirOnClose,
            Process process,
            ProtocolClientDriver driver,
            ServerLogWatcher logWatcher,
            ServerBridge nativeBridge
    ) {
        this.spec = spec;
        this.port = port;
        this.workingDirectory = workingDirectory;
        this.deleteWorkingDirOnClose = deleteWorkingDirOnClose;
        this.process = process;
        this.driver = driver;
        this.logWatcher = logWatcher;
        this.nativeBridge = nativeBridge;
    }

    public static ManagedProcessServer launch(
            ServerSpec spec,
            Path serverJar,
            ProtocolClientDriver driver,
            Gson gson,
            @Nullable String embeddedAgentResource,
            @Nullable Consumer<Path> preStartCustomizer
    ) {
        return launchInternal(spec, serverJar, null, driver, gson, embeddedAgentResource, preStartCustomizer);
    }

    public static ManagedProcessServer launchWithArgsFile(
            ServerSpec spec,
            Function<Path, Path> argsFileFactory,
            ProtocolClientDriver driver,
            Gson gson,
            @Nullable Consumer<Path> preStartCustomizer
    ) {
        return launchInternal(spec, null, argsFileFactory, driver, gson, null, preStartCustomizer);
    }

    private static ManagedProcessServer launchInternal(
            ServerSpec spec,
            @Nullable Path serverJar,
            @Nullable Function<Path, Path> argsFileFactory,
            ProtocolClientDriver driver,
            Gson gson,
            @Nullable String embeddedAgentResource,
            @Nullable Consumer<Path> preStartCustomizer
    ) {
        int serverPort = spec.port() > 0 ? spec.port() : PortAllocator.findFreePort();
        boolean temporaryDirectory = spec.workingDirectory() == null;
        Path workingDirectory;
        Path jvmArgsFile = null;

        try {
            workingDirectory = temporaryDirectory
                    ? Files.createTempDirectory("debugstick-" + spec.platform().name().toLowerCase() + "-")
                    : spec.workingDirectory();
            Files.createDirectories(workingDirectory);
            prepareServerDirectory(workingDirectory, spec, serverPort);

            if (preStartCustomizer != null) {
                preStartCustomizer.accept(workingDirectory);
            }

            if (argsFileFactory != null) {
                jvmArgsFile = argsFileFactory.apply(workingDirectory);
            }
        } catch (IOException exception) {
            throw new RuntimeException("Failed to prepare test server directory", exception);
        }

        int bridgePort = -1;
        String bridgeToken = "";
        if (spec.enableBridge()) {
            boolean installed = installBridgeAgent(workingDirectory, spec, embeddedAgentResource);
            if (installed) {
                bridgePort = PortAllocator.findFreePort();
                bridgeToken = UUID.randomUUID().toString();
            }
        }

        List<String> command = buildLaunchCommand(spec, serverJar, jvmArgsFile, bridgePort, bridgeToken);
        LOGGER.info("Starting {} {} on {}:{} (workDir={})", spec.platform(), spec.version().releaseName(), spec.host(), serverPort, workingDirectory);

        ServerLogWatcher logWatcher = new ServerLogWatcher();
        Process process;
        try {
            process = new ProcessBuilder(command)
                    .directory(workingDirectory.toFile())
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException exception) {
            throw new RuntimeException("Failed to start server process", exception);
        }

        ACTIVE_PROCESSES.add(process);

        Process startedProcess = process;
        Thread.ofVirtual().name("debugstick-server-log-" + serverPort).start(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(startedProcess.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    logWatcher.append(line);
                    LOGGER.debug("[server:{}] {}", serverPort, line);
                }
            } catch (IOException ignored) {
            } finally {
                try {
                    startedProcess.waitFor(2, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }

                if (!startedProcess.isAlive()) {
                    ACTIVE_PROCESSES.remove(startedProcess);
                    logWatcher.markProcessExited(startedProcess.exitValue());
                }
            }
        });

        startedProcess.onExit().thenAccept(exited -> {
            ACTIVE_PROCESSES.remove(exited);
            logWatcher.markProcessExited(exited.exitValue());
        });

        ServerBridge bridge = bridgePort > 0
                ? new HttpServerBridge("127.0.0.1", bridgePort, bridgeToken, gson)
                : new StdinProcessServerBridge(process, workingDirectory, spec.platform(), spec.version().releaseName());

        ManagedProcessServer server = new ManagedProcessServer(
                spec, serverPort, workingDirectory, temporaryDirectory, process, driver, logWatcher, bridge
        );

        try {
            logWatcher.awaitLog(readyPatternFor(spec.platform()), spec.startupTimeout());
            if (bridge instanceof HttpServerBridge httpBridge) {
                waitForBridge(httpBridge, startedProcess, logWatcher, Duration.ofSeconds(10));
            }

            LOGGER.info("{} {} is ready on {}:{}", spec.platform(), spec.version().releaseName(), spec.host(), serverPort);
            return server;
        } catch (Throwable throwable) {
            server.close();
            throw throwable;
        }
    }

    private static boolean installBridgeAgent(
            Path workingDirectory,
            ServerSpec spec,
            @Nullable String embeddedAgentResource
    ) {
        Path extensionDir = workingDirectory.resolve(extensionDirectoryName(spec.platform()));
        try {
            Files.createDirectories(extensionDir);
            if (spec.bridgeJar() != null && Files.exists(spec.bridgeJar())) {
                Files.copy(spec.bridgeJar(), extensionDir.resolve(spec.bridgeJar().getFileName()), StandardCopyOption.REPLACE_EXISTING);
                return true;
            }

            if (embeddedAgentResource != null) {
                try (InputStream stream = ManagedProcessServer.class.getClassLoader().getResourceAsStream(embeddedAgentResource)) {
                    if (stream != null) {
                        Path target = extensionDir.resolve("debugstick-agent.jar");
                        Files.copy(stream, target, StandardCopyOption.REPLACE_EXISTING);
                        return true;
                    }
                }
            }

            return false;
        } catch (IOException exception) {
            throw new RuntimeException("Failed to install DebugStick bridge agent", exception);
        }
    }

    static List<String> buildLaunchCommand(
            ServerSpec spec,
            @Nullable Path serverJar,
            @Nullable Path jvmArgsFile,
            int bridgePort,
            String bridgeToken
    ) {
        List<String> command = new ArrayList<>();
        Path javaBin = spec.javaExecutable() != null
                ? spec.javaExecutable()
                : Path.of(System.getProperty("java.home"), "bin", "java");
        command.add(javaBin.toString());

        boolean hasXms = spec.jvmArgs().stream().anyMatch(arg -> arg.startsWith("-Xms"));
        boolean hasXmx = spec.jvmArgs().stream().anyMatch(arg -> arg.startsWith("-Xmx"));
        if (!hasXms && !hasXmx) {
            command.add("-Xms512M");
            command.add("-Xmx1G");
        } else if (!hasXmx) {
            command.add("-Xmx1G");
        }

        command.addAll(spec.jvmArgs());

        if (bridgePort > 0) {
            command.add("-D" + BridgeProtocol.PROPERTY_PORT + "=" + bridgePort);
            command.add("-D" + BridgeProtocol.PROPERTY_TOKEN + "=" + bridgeToken);
        }

        if (jvmArgsFile != null) {
            command.add("@" + jvmArgsFile.toAbsolutePath());
        } else if (serverJar != null) {
            command.add("-jar");
            command.add(serverJar.toAbsolutePath().toString());
        } else {
            throw new IllegalArgumentException("Either serverJar or jvmArgsFile must be provided");
        }

        if (spec.platform() != Platform.VELOCITY && spec.platform() != Platform.HYTALE) {
            command.add("nogui");
        }

        return command;
    }

    static Pattern readyPatternFor(Platform platform) {
        return switch (platform) {
            case VELOCITY -> VELOCITY_READY_PATTERN;
            case HYTALE -> HYTALE_READY_PATTERN;
            default -> MINECRAFT_READY_PATTERN;
        };
    }

    static String extensionDirectoryName(Platform platform) {
        return switch (platform) {
            case FABRIC, NEOFORGE, SPONGE, HYTALE -> "mods";
            default -> "plugins";
        };
    }

    private static void prepareServerDirectory(Path workingDirectory, ServerSpec spec, int port) throws IOException {
        if (spec.platform() == Platform.VELOCITY) {
            prepareVelocityDirectory(workingDirectory, spec, port);
        } else if (spec.platform() != Platform.HYTALE) {
            prepareMinecraftBackendDirectory(workingDirectory, spec, port);
        }

        Path extensionDir = workingDirectory.resolve(extensionDirectoryName(spec.platform()));
        Files.createDirectories(extensionDir);

        for (Path pluginJar : spec.plugins()) {
            if (!Files.exists(pluginJar)) {
                throw new IllegalArgumentException("Plugin JAR does not exist: " + pluginJar);
            }

            Files.copy(pluginJar, extensionDir.resolve(pluginJar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }

        copySeededPaths(workingDirectory, spec.seededPaths());
    }

    static void copySeededPaths(Path workingDirectory, Map<String, Path> seededPaths) throws IOException {
        if (seededPaths.isEmpty()) {
            return;
        }

        Path normalizedRoot = workingDirectory.toAbsolutePath().normalize();
        for (Map.Entry<String, Path> entry : seededPaths.entrySet()) {
            Path source = entry.getValue().toAbsolutePath().normalize();
            if (!Files.exists(source)) {
                throw new IllegalArgumentException("Seeded path does not exist: " + source);
            }

            Path target = normalizedRoot.resolve(entry.getKey()).normalize();
            if (!target.startsWith(normalizedRoot)) {
                throw new IllegalArgumentException("Seeded target escapes working directory: " + entry.getKey());
            }

            if (source.equals(target)) {
                continue;
            }

            if (Files.isDirectory(source)) {
                if (target.startsWith(source)) {
                    throw new IllegalArgumentException(
                            "Seeded target cannot be inside source directory: " + entry.getKey()
                    );
                }

                try (Stream<Path> walk = Files.walk(source)) {
                    for (Path current : walk.toList()) {
                        Path relative = source.relativize(current);
                        Path destination = target.resolve(relative);
                        if (Files.isDirectory(current)) {
                            Files.createDirectories(destination);
                        } else {
                            if (destination.getParent() != null) {
                                Files.createDirectories(destination.getParent());
                            }
                            Files.copy(current, destination, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
            } else {
                if (target.equals(normalizedRoot)) {
                    throw new IllegalArgumentException(
                            "Seeded file target must specify a file path within working directory: " + entry.getKey()
                    );
                }

                if (target.getParent() != null) {
                    Files.createDirectories(target.getParent());
                }
                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    static void prepareMinecraftBackendDirectory(Path workingDirectory, ServerSpec spec, int port) throws IOException {
        if (spec.acceptEula()) {
            Files.writeString(workingDirectory.resolve("eula.txt"), "eula=true\n", StandardCharsets.UTF_8);
        }

        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("server-ip", spec.host());
        properties.put("server-port", String.valueOf(port));
        properties.put("online-mode", String.valueOf(spec.onlineMode()));
        properties.put("white-list", "false");
        properties.put("enforce-whitelist", "false");
        properties.put("network-compression-threshold", "-1");
        properties.put("enforce-secure-profile", "false");
        boolean legacyLevelType = spec.version().protocolVersion() > 0 && spec.version().protocolVersion() < PROTOCOL_1_19;
        properties.put("level-type", legacyLevelType ? "FLAT" : "minecraft\\:flat");
        properties.put("generate-structures", "false");
        properties.put("spawn-monsters", "false");
        properties.put("spawn-animals", "false");
        properties.put("spawn-npcs", "false");
        properties.put("spawn-protection", "0");
        properties.put("allow-flight", "true");
        properties.put("view-distance", "4");
        properties.put("simulation-distance", "4");
        properties.put("enable-status", "true");
        properties.put("pause-when-empty-seconds", "-1");
        properties.put("motd", "DebugStick Test Server");
        properties.putAll(spec.serverProperties());

        StringBuilder content = new StringBuilder();
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            content.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }

        Files.writeString(workingDirectory.resolve("server.properties"), content.toString(), StandardCharsets.UTF_8);
    }

    private static void prepareVelocityDirectory(Path workingDirectory, ServerSpec spec, int port) throws IOException {
        if (Files.exists(workingDirectory.resolve("velocity.toml"))) {
            return;
        }

        String toml = """
                config-version = "2.7"
                bind = "%s:%d"
                motd = "DebugStick Velocity Proxy"
                show-max-players = 100
                online-mode = %s
                force-key-authentication = false
                prevent-client-proxy-connections = false
                player-info-forwarding-mode = "legacy"
                forwarding-secret-file = "forwarding.secret"
                announce-forge = false

                [servers]
                lobby = "127.0.0.1:25566"
                try = ["lobby"]

                [forced-hosts]

                [advanced]
                login-ratelimit = 0
                """.formatted(spec.host(), port, spec.onlineMode());
        Files.writeString(workingDirectory.resolve("velocity.toml"), toml, StandardCharsets.UTF_8);
    }

    private static void waitForBridge(
            HttpServerBridge bridge,
            Process process,
            ServerLogWatcher logWatcher,
            Duration timeout
    ) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (bridge.isAvailable()) {
                return;
            }

            if (!process.isAlive()) {
                throw new IllegalStateException(
                        "Server process exited with code " + process.exitValue()
                                + " before DebugStick bridge became ready\nRecent logs:\n"
                                + String.join("\n", logWatcher.recentLines(40))
                );
            }

            try {
                Thread.sleep(100);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for DebugStick bridge", exception);
            }
        }

        throw new IllegalStateException("DebugStick native bridge did not become ready within " + timeout);
    }

    @Override
    public Platform platform() {
        return spec.platform();
    }

    @Override
    public GameVersion version() {
        return spec.version();
    }

    @Override
    public String host() {
        return spec.host();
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
        return driver.pingStatus(spec.host(), port, spec.version(), Duration.ofSeconds(10));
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
        try {
            TestClient client = driver.connect(spec.host(), port, spec.version(), builder.build());
            connectedClients.add(client);
            return client;
        } catch (RuntimeException exception) {
            List<String> recentLogs = logWatcher.recentLines(25);
            if (recentLogs.isEmpty()) {
                throw exception;
            }

            throw new RuntimeException(
                    exception.getMessage() + "\nRecent server logs:\n" + String.join("\n", recentLogs),
                    exception
            );
        }
    }

    @Override
    public Component connectExpectingDisconnect(String username, Consumer<ClientOptions.ClientOptionsBuilder> customizer) {
        ClientOptions.ClientOptionsBuilder builder = ClientOptions.forUsername(username);
        customizer.accept(builder);
        return driver.connectExpectingDisconnect(spec.host(), port, spec.version(), builder.build());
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

        if (process.isAlive()) {
            String stopCommand = spec.platform() == Platform.VELOCITY ? "shutdown\n" : "stop\n";
            try (Writer writer = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8)) {
                writer.write(stopCommand);
                writer.flush();
            } catch (IOException ignored) {
            }

            try {
                if (!process.waitFor(15, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    process.waitFor(5, TimeUnit.SECONDS);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }

        ACTIVE_PROCESSES.remove(process);

        if (deleteWorkingDirOnClose) {
            ArtifactCacheFiles.deleteDirectoryQuietly(workingDirectory);
        }
    }

}
