package net.flectone.debugstick.minecraft.fabric;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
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
 * Provisions and starts Fabric dedicated servers via the Fabric Meta API.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class FabricServerOrchestrator implements ServerOrchestrator {

    private final FabricArtifactDownloader downloader;
    private final Set<ProtocolClientDriver> drivers;
    private final Gson gson;

    @Override
    public boolean supports(Platform platform) {
        return platform == Platform.FABRIC;
    }

    @Override
    public TestServer start(ServerSpec spec) {
        ProtocolClientDriver driver = drivers.stream()
                .filter(candidate -> candidate.supports(Platform.FABRIC))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for FABRIC"));

        Path serverJar = spec.customServerJar() != null
                ? spec.customServerJar()
                : downloader.resolveServerJar(spec.version().releaseName(), spec.cacheDirectory());

        ServerSpec effectiveSpec = spec;
        boolean hasFabricApi = spec.plugins().stream()
                .anyMatch(path -> path.getFileName().toString().toLowerCase().startsWith("fabric-api"));
        if (!spec.plugins().isEmpty() && !hasFabricApi) {
            Path fabricApiJar = downloader.resolveFabricApiJar(spec.version().releaseName(), spec.cacheDirectory());
            if (fabricApiJar != null) {
                effectiveSpec = spec.toBuilder().plugin(fabricApiJar).build();
            }
        }

        return ManagedProcessServer.launch(effectiveSpec, serverJar, driver, gson, null, null);
    }

}
