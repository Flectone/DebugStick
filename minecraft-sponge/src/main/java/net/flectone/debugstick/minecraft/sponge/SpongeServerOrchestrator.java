package net.flectone.debugstick.minecraft.sponge;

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
 * Provisions and starts SpongeVanilla dedicated servers via the Sponge Downloads API v2.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class SpongeServerOrchestrator implements ServerOrchestrator {

    private final SpongeArtifactDownloader downloader;
    private final Set<ProtocolClientDriver> drivers;
    private final Gson gson;

    @Override
    public boolean supports(Platform platform) {
        return platform == Platform.SPONGE;
    }

    @Override
    public TestServer start(ServerSpec spec) {
        ProtocolClientDriver driver = drivers.stream()
                .filter(candidate -> candidate.supports(Platform.SPONGE))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for SPONGE"));

        Path serverJar = spec.customServerJar() != null
                ? spec.customServerJar()
                : downloader.resolveServerJar(spec.version().releaseName(), spec.cacheDirectory());

        return ManagedProcessServer.launch(spec, serverJar, driver, gson, null, null);
    }

}
