package net.flectone.debugstick.minecraft.velocity;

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
import net.flectone.debugstick.minecraft.bukkit.PaperArtifactDownloader;
import org.jspecify.annotations.NullMarked;

/**
 * Orchestrator for standalone Velocity proxy instances.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class VelocityServerOrchestrator implements ServerOrchestrator {

    private final PaperArtifactDownloader downloader;
    private final Set<ProtocolClientDriver> drivers;
    private final Gson gson;

    @Override
    public boolean supports(Platform platform) {
        return platform == Platform.VELOCITY;
    }

    @Override
    public TestServer start(ServerSpec spec) {
        ProtocolClientDriver driver = drivers.stream()
                .filter(candidate -> candidate.supports(Platform.VELOCITY))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for VELOCITY"));

        Path velocityJar = spec.customServerJar() != null
                ? spec.customServerJar()
                : downloader.resolveServerJar(Platform.VELOCITY, spec.version().releaseName(), spec.cacheDirectory());

        return ManagedProcessServer.launch(spec, velocityJar, driver, gson, VelocityServerCluster.EMBEDDED_AGENT_RESOURCE, null);
    }

}
