package net.flectone.debugstick.minecraft.inmemory;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ServerOrchestrator;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.minecraft.StandalonePacketEvents;
import org.jspecify.annotations.NullMarked;

/**
 * Orchestrator launching instant in-memory Minecraft test servers ({@link Platform#IN_MEMORY}).
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class InMemoryServerOrchestrator implements ServerOrchestrator {

    private final StandalonePacketEvents packetEvents;

    @Override
    public boolean supports(Platform platform) {
        return platform == Platform.IN_MEMORY;
    }

    @Override
    public TestServer start(ServerSpec spec) {
        return new InMemoryMinecraftServer(spec, packetEvents);
    }

}
