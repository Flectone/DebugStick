package net.flectone.debugstick.common;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import lombok.experimental.Accessors;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Specification describing how a {@link TestServer} instance should be provisioned and started.
 */
@Value
@Accessors(fluent = true)
@Builder(toBuilder = true)
@NullMarked
public class ServerSpec {

    @Builder.Default
    Platform platform = Platform.IN_MEMORY;

    GameVersion version;

    @Builder.Default
    String host = "127.0.0.1";

    @Builder.Default
    int port = 0;

    @Builder.Default
    boolean onlineMode = false;

    @Builder.Default
    boolean acceptEula = true;

    @Builder.Default
    boolean enableBridge = true;

    @Nullable
    Path bridgeJar;

    @Nullable
    Path customServerJar;

    @Nullable
    Path javaExecutable;

    @Singular
    List<Path> plugins;

    @Singular
    List<String> jvmArgs;

    @Singular
    Map<String, String> serverProperties;

    @Singular
    Map<String, Path> seededPaths;

    @Builder.Default
    Duration startupTimeout = Duration.ofMinutes(2);

    @Nullable
    Path workingDirectory;

    @Nullable
    Path cacheDirectory;

}
