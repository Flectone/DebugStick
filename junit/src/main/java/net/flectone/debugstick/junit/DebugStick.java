package net.flectone.debugstick.junit;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.google.inject.Guice;
import com.google.inject.Inject;
import com.google.inject.Injector;
import com.google.inject.Module;
import com.google.inject.Singleton;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.DebugStickCommonModule;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerOrchestrator;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.hytale.HytaleModule;
import net.flectone.debugstick.minecraft.MinecraftModule;
import net.flectone.debugstick.minecraft.MinecraftVersion;
import net.flectone.debugstick.minecraft.bukkit.BukkitModule;
import net.flectone.debugstick.minecraft.fabric.FabricModule;
import net.flectone.debugstick.minecraft.inmemory.InMemoryMinecraftServer;
import net.flectone.debugstick.minecraft.neoforge.NeoForgeModule;
import net.flectone.debugstick.minecraft.sponge.SpongeModule;
import net.flectone.debugstick.minecraft.velocity.VelocityModule;
import net.flectone.debugstick.minecraft.velocity.VelocityServerCluster;
import org.jspecify.annotations.NullMarked;

/**
 * Guice-backed entrypoint for starting in-memory servers, real servers, Velocity clusters, or attached dev servers.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class DebugStick implements AutoCloseable {

    private final Set<ServerOrchestrator> orchestrators;
    private final Set<ProtocolClientDriver> drivers;
    private final VelocityServerCluster.Factory clusterFactory;

    public static DebugStick create(Module... extraModules) {
        List<Module> modules = new ArrayList<>();
        modules.add(new DebugStickCommonModule());
        modules.add(new MinecraftModule());
        modules.add(new BukkitModule());
        modules.add(new VelocityModule());
        modules.add(new FabricModule());
        modules.add(new NeoForgeModule());
        modules.add(new SpongeModule());
        modules.add(new HytaleModule());
        modules.addAll(Arrays.asList(extraModules));

        Injector injector = Guice.createInjector(modules);
        return injector.getInstance(DebugStick.class);
    }

    public TestServer startServer(ServerSpec spec) {
        ServerOrchestrator orchestrator = orchestrators.stream()
                .filter(candidate -> candidate.supports(spec.platform()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No ServerOrchestrator registered for platform: " + spec.platform()));

        return orchestrator.start(spec);
    }

    public InMemoryMinecraftServer startInMemory(ServerVersion serverVersion) {
        return (InMemoryMinecraftServer) startServer(ServerSpec.builder()
                .platform(Platform.IN_MEMORY)
                .version(MinecraftVersion.of(serverVersion))
                .build());
    }

    public VelocityServerCluster startVelocityCluster(ServerSpec proxySpec, Map<String, ServerSpec> backendSpecs) {
        return clusterFactory.start(proxySpec, backendSpecs);
    }

    public VelocityServerCluster startVelocityCluster(
            ServerSpec proxySpec,
            Map<String, ServerSpec> backendSpecs,
            VelocityServerCluster.ForwardingMode forwardingMode
    ) {
        return clusterFactory.start(proxySpec, backendSpecs, forwardingMode);
    }

    public TestServer attachServer(String host, int port, ServerVersion serverVersion) {
        return startServer(ServerSpec.builder()
                .platform(Platform.EXTERNAL)
                .host(host)
                .port(port)
                .version(MinecraftVersion.of(serverVersion))
                .enableBridge(false)
                .build());
    }

    @Override
    public void close() {
        for (ProtocolClientDriver driver : drivers) {
            try {
                driver.close();
            } catch (Exception ignored) {
            }
        }
    }

}
