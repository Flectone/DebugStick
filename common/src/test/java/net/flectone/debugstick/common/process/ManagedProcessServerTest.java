package net.flectone.debugstick.common.process;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.flectone.debugstick.common.GameVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.bridge.BridgeProtocol;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ManagedProcessServer")
class ManagedProcessServerTest {

    @Test
    @DisplayName("should append default heap flags and nogui when jvmArgs are empty")
    void shouldAppendDefaultHeapFlagsAndNoguiWhenJvmArgsEmpty(@TempDir Path tempDir) {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(version("1.21.4", 769))
                .build();
        Path serverJar = tempDir.resolve("paper.jar");

        // when
        List<String> command = ManagedProcessServer.buildLaunchCommand(spec, serverJar, null, -1, "");

        // then
        assertTrue(command.contains("-Xms512M"));
        assertTrue(command.contains("-Xmx1G"));
        assertTrue(command.contains("-jar"));
        assertTrue(command.contains(serverJar.toAbsolutePath().toString()));
        assertTrue(command.contains("nogui"));
        assertFalse(command.contains("--nogui"));
    }

    @Test
    @DisplayName("should preserve default heap flags when only system properties are passed")
    void shouldPreserveDefaultHeapFlagsWhenOnlySystemPropertiesPassed(@TempDir Path tempDir) {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(version("1.16.5", 754))
                .jvmArgs(List.of("-DPaper.IgnoreJavaVersion=true", "-Dignore.JavaVersion=true"))
                .build();
        Path serverJar = tempDir.resolve("paper-1.16.5.jar");

        // when
        List<String> command = ManagedProcessServer.buildLaunchCommand(spec, serverJar, null, -1, "");

        // then
        assertTrue(command.contains("-Xms512M"));
        assertTrue(command.contains("-Xmx1G"));
        assertTrue(command.contains("-DPaper.IgnoreJavaVersion=true"));
        assertTrue(command.contains("-Dignore.JavaVersion=true"));
    }

    @Test
    @DisplayName("should add only default Xmx when custom Xms is supplied without Xmx")
    void shouldAddOnlyDefaultXmxWhenCustomXmsSuppliedWithoutXmx(@TempDir Path tempDir) {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.FABRIC)
                .version(version("1.21.4", 769))
                .jvmArgs(List.of("-Xms256M"))
                .build();
        Path serverJar = tempDir.resolve("fabric.jar");

        // when
        List<String> command = ManagedProcessServer.buildLaunchCommand(spec, serverJar, null, -1, "");

        // then
        assertFalse(command.contains("-Xms512M"));
        assertTrue(command.contains("-Xms256M"));
        assertTrue(command.contains("-Xmx1G"));
    }

    @Test
    @DisplayName("should skip default heap flags when custom Xmx is configured")
    void shouldSkipDefaultHeapFlagsWhenCustomXmxConfigured(@TempDir Path tempDir) {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(version("1.21.4", 769))
                .jvmArgs(List.of("-Xmx2G"))
                .build();
        Path serverJar = tempDir.resolve("paper.jar");

        // when
        List<String> command = ManagedProcessServer.buildLaunchCommand(spec, serverJar, null, -1, "");

        // then
        assertFalse(command.contains("-Xms512M"));
        assertFalse(command.contains("-Xmx1G"));
        assertTrue(command.contains("-Xmx2G"));
    }

    @Test
    @DisplayName("should launch with args file and bridge properties while skipping nogui on Velocity and Hytale")
    void shouldUseArgsFileAndBridgePropertiesAndSkipNoguiForProxyAndHytale(@TempDir Path tempDir) {
        // given
        Path argsFile = tempDir.resolve("unix_args.txt");
        ServerSpec neoForgeSpec = ServerSpec.builder().platform(Platform.NEOFORGE).version(version("1.21.4", 769)).build();
        ServerSpec velocitySpec = ServerSpec.builder().platform(Platform.VELOCITY).version(version("3.4.0", 769)).build();
        ServerSpec hytaleSpec = ServerSpec.builder().platform(Platform.HYTALE).version(version("0.8.1", 1)).build();
        Path jar = tempDir.resolve("server.jar");

        // when
        List<String> neoForgeCmd = ManagedProcessServer.buildLaunchCommand(neoForgeSpec, null, argsFile, 19001, "secret-token");
        List<String> velocityCmd = ManagedProcessServer.buildLaunchCommand(velocitySpec, jar, null, 19002, "vel-token");
        List<String> hytaleCmd = ManagedProcessServer.buildLaunchCommand(hytaleSpec, jar, null, -1, "");

        // then
        assertTrue(neoForgeCmd.contains("@" + argsFile.toAbsolutePath()));
        assertFalse(neoForgeCmd.contains("-jar"));
        assertTrue(neoForgeCmd.contains("-D" + BridgeProtocol.PROPERTY_PORT + "=19001"));
        assertTrue(neoForgeCmd.contains("-D" + BridgeProtocol.PROPERTY_TOKEN + "=secret-token"));
        assertTrue(neoForgeCmd.contains("nogui"));

        assertFalse(velocityCmd.contains("nogui"));
        assertFalse(hytaleCmd.contains("nogui"));
    }

    @Test
    @DisplayName("should reject launch command when neither serverJar nor jvmArgsFile is provided")
    void shouldRejectLaunchCommandWithoutJarOrArgsFile() {
        // given
        ServerSpec spec = ServerSpec.builder().platform(Platform.PAPER).version(version("1.21.4", 769)).build();

        // when / then
        assertThrows(IllegalArgumentException.class, () ->
                ManagedProcessServer.buildLaunchCommand(spec, null, null, -1, "")
        );
    }

    @Test
    @DisplayName("should select expected ready log patterns and extension directories per platform")
    void shouldSelectExpectedReadyPatternsAndExtensionDirectories() {
        // given / when / then
        assertTrue(ManagedProcessServer.readyPatternFor(Platform.PAPER).matcher("Done (3.241s)! For help, type \"help\"").find());
        assertTrue(ManagedProcessServer.readyPatternFor(Platform.VELOCITY).matcher("Done (0.51s)!").find());
        assertTrue(ManagedProcessServer.readyPatternFor(Platform.HYTALE).matcher("Server started on port 5520").find());

        assertEquals("plugins", ManagedProcessServer.extensionDirectoryName(Platform.PAPER));
        assertEquals("plugins", ManagedProcessServer.extensionDirectoryName(Platform.VELOCITY));
        assertEquals("mods", ManagedProcessServer.extensionDirectoryName(Platform.SPONGE));
        assertEquals("mods", ManagedProcessServer.extensionDirectoryName(Platform.FABRIC));
        assertEquals("mods", ManagedProcessServer.extensionDirectoryName(Platform.NEOFORGE));
        assertEquals("mods", ManagedProcessServer.extensionDirectoryName(Platform.HYTALE));
    }

    @Test
    @DisplayName("should write eula and merge default and custom server properties")
    void shouldWriteEulaAndMergeServerProperties(@TempDir Path tempDir) throws IOException {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(version("1.21.4", 769))
                .acceptEula(true)
                .serverProperties(Map.of("motd", "Custom Pulse Test", "view-distance", "8"))
                .build();

        // when
        ManagedProcessServer.prepareMinecraftBackendDirectory(tempDir, spec, 25577);

        // then
        String eula = Files.readString(tempDir.resolve("eula.txt"), StandardCharsets.UTF_8);
        String props = Files.readString(tempDir.resolve("server.properties"), StandardCharsets.UTF_8);
        assertTrue(eula.contains("eula=true"));
        assertTrue(props.contains("server-port=25577"));
        assertTrue(props.contains("online-mode=false"));
        assertTrue(props.contains("level-type=minecraft\\:flat"));
        assertTrue(props.contains("motd=Custom Pulse Test"));
        assertTrue(props.contains("view-distance=8"));
    }

    @Test
    @DisplayName("should write legacy FLAT level-type for Minecraft versions older than 1.19")
    void shouldWriteLegacyFlatLevelTypeBefore119(@TempDir Path tempDir) throws IOException {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(version("1.16.5", 754))
                .build();

        // when
        ManagedProcessServer.prepareMinecraftBackendDirectory(tempDir, spec, 25578);

        // then
        String props = Files.readString(tempDir.resolve("server.properties"), StandardCharsets.UTF_8);
        assertTrue(props.contains("level-type=FLAT"));
    }

    @Test
    @DisplayName("should recursively copy seeded directories and files into working directory")
    void shouldCopySeededPathsIntoWorkingDirectory(@TempDir Path tempDir) throws IOException {
        // given
        Path sourceDir = tempDir.resolve("cached-libs");
        Files.createDirectories(sourceDir.resolve("nested"));
        Files.writeString(sourceDir.resolve("nested/lib.jar"), "jar-bytes", StandardCharsets.UTF_8);
        Path sourceFile = tempDir.resolve("extra.yml");
        Files.writeString(sourceFile, "key: value", StandardCharsets.UTF_8);

        Path workDir = tempDir.resolve("server-work");
        Files.createDirectories(workDir);

        // when
        ManagedProcessServer.copySeededPaths(workDir, Map.of(
                "plugins/FlectonePulse/libraries", sourceDir,
                "plugins/FlectonePulse/config.yml", sourceFile
        ));

        // then
        assertEquals("jar-bytes", Files.readString(workDir.resolve("plugins/FlectonePulse/libraries/nested/lib.jar"), StandardCharsets.UTF_8));
        assertEquals("key: value", Files.readString(workDir.resolve("plugins/FlectonePulse/config.yml"), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("should reject invalid seeded paths and ignore self-copy targets")
    void shouldValidateSeededPathTargetsAndSources(@TempDir Path tempDir) throws IOException {
        // given
        Path workDir = tempDir.resolve("server-work");
        Path existingDir = workDir.resolve("plugins/cache");
        Files.createDirectories(existingDir);
        Path sourceFile = tempDir.resolve("config.yml");
        Files.writeString(sourceFile, "ok: true", StandardCharsets.UTF_8);

        // when / then
        assertThrows(IllegalArgumentException.class, () ->
                ManagedProcessServer.copySeededPaths(workDir, Map.of("plugins/missing", tempDir.resolve("missing")))
        );
        assertThrows(IllegalArgumentException.class, () ->
                ManagedProcessServer.copySeededPaths(workDir, Map.of("../escape.yml", sourceFile))
        );
        assertThrows(IllegalArgumentException.class, () ->
                ManagedProcessServer.copySeededPaths(workDir, Map.of(".", sourceFile))
        );
        assertThrows(IllegalArgumentException.class, () ->
                ManagedProcessServer.copySeededPaths(workDir, Map.of("plugins/cache/sub", existingDir))
        );

        ManagedProcessServer.copySeededPaths(workDir, Map.of("plugins/cache", existingDir));
        assertTrue(Files.isDirectory(existingDir));
    }

    private static GameVersion version(String releaseName, int protocolVersion) {
        return new StubVersion(releaseName, protocolVersion);
    }

    private record StubVersion(String releaseName, int protocolVersion) implements GameVersion {
    }

}
