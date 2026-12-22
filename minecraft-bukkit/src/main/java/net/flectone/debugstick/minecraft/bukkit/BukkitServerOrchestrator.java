package net.flectone.debugstick.minecraft.bukkit;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerOrchestrator;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.process.ManagedProcessServer;
import net.flectone.debugstick.minecraft.MinecraftVersion;
import org.jspecify.annotations.NullMarked;

/**
 * Provisions and starts Spigot, Paper, and Folia servers with the embedded Bukkit native bridge agent.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class BukkitServerOrchestrator implements ServerOrchestrator {

    public static final String EMBEDDED_AGENT_RESOURCE = "debugstick/agents/bukkit-agent.jar";
    private static final Set<Platform> SUPPORTED = EnumSet.of(Platform.PAPER, Platform.FOLIA, Platform.SPIGOT);

    private final PaperArtifactDownloader downloader;
    private final Set<ProtocolClientDriver> drivers;
    private final Gson gson;

    @Override
    public boolean supports(Platform platform) {
        return SUPPORTED.contains(platform);
    }

    @Override
    public TestServer start(ServerSpec spec) {
        ProtocolClientDriver driver = drivers.stream()
                .filter(candidate -> candidate.supports(spec.platform()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for " + spec.platform()));

        Path serverJar = spec.customServerJar() != null
                ? spec.customServerJar()
                : downloader.resolveServerJar(spec.platform(), spec.version().releaseName(), spec.cacheDirectory());

        ServerSpec effectiveSpec = withLegacyJavaFlagsIfNeeded(spec);
        return ManagedProcessServer.launch(effectiveSpec, serverJar, driver, gson, EMBEDDED_AGENT_RESOURCE, null);
    }

    static ServerSpec withLegacyJavaFlagsIfNeeded(ServerSpec spec) {
        if (!(spec.version() instanceof MinecraftVersion minecraftVersion)) {
            return spec;
        }

        if (!minecraftVersion.serverVersion().isOlderThan(ServerVersion.V_1_17)) {
            return spec;
        }

        ServerSpec.ServerSpecBuilder builder = spec.toBuilder();
        if (spec.jvmArgs().stream().noneMatch(arg -> arg.startsWith("-DPaper.IgnoreJavaVersion="))) {
            builder.jvmArg("-DPaper.IgnoreJavaVersion=true");
        }

        if (spec.jvmArgs().stream().noneMatch(arg -> arg.startsWith("-Dignore.JavaVersion="))) {
            builder.jvmArg("-Dignore.JavaVersion=true");
        }

        if (spec.jvmArgs().stream().noneMatch(arg -> arg.startsWith("-DIReallyKnowWhatIAmDoingISwear="))) {
            builder.jvmArg("-DIReallyKnowWhatIAmDoingISwear=true");
        }

        return builder.build();
    }

}
