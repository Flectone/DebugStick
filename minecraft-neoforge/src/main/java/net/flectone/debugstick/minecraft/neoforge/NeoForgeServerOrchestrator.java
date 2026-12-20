package net.flectone.debugstick.minecraft.neoforge;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerOrchestrator;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.process.ManagedProcessServer;
import org.jspecify.annotations.NullMarked;

/**
 * Provisions and starts NeoForge dedicated servers with cached library installations and isolated working directories.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class NeoForgeServerOrchestrator implements ServerOrchestrator {

    private final NeoForgeArtifactDownloader downloader;
    private final Set<ProtocolClientDriver> drivers;
    private final Gson gson;

    @Override
    public boolean supports(Platform platform) {
        return platform == Platform.NEOFORGE;
    }

    @Override
    public TestServer start(ServerSpec spec) {
        ProtocolClientDriver driver = drivers.stream()
                .filter(candidate -> candidate.supports(Platform.NEOFORGE))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for NEOFORGE"));

        NeoForgeArtifactDownloader.InstalledNeoForge installation = downloader.resolveInstallation(
                spec.version().releaseName(), spec.cacheDirectory(), spec.javaExecutable()
        );

        return ManagedProcessServer.launchWithArgsFile(
                spec,
                workingDirectory -> createResolvedArgsFile(workingDirectory, installation),
                driver,
                gson,
                null
        );
    }

    private static Path createResolvedArgsFile(
            Path workingDirectory,
            NeoForgeArtifactDownloader.InstalledNeoForge installation
    ) {
        try {
            String rawArgs = Files.readString(installation.argsFile(), StandardCharsets.UTF_8);
            String absLibraries = installation.installDirectory().resolve("libraries").toAbsolutePath().toString().replace('\\', '/');

            String resolved = rawArgs
                    .replace("libraries/", absLibraries + "/")
                    .replace("libraries\\", absLibraries + "/")
                    .replace("=libraries", "=" + absLibraries);

            Path target = workingDirectory.resolve("debugstick-neoforge.args");
            Files.writeString(target, resolved, StandardCharsets.UTF_8);
            return target;
        } catch (IOException exception) {
            throw new RuntimeException("Failed to prepare resolved NeoForge args file", exception);
        }
    }

}
