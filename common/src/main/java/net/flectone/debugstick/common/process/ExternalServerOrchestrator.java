package net.flectone.debugstick.common.process;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerOrchestrator;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.bridge.NoOpServerBridge;
import org.jspecify.annotations.NullMarked;

/**
 * Attaches to an already-running external server instance without launching a child process.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class ExternalServerOrchestrator implements ServerOrchestrator {

    private final Set<ProtocolClientDriver> drivers;

    @Override
    public boolean supports(Platform platform) {
        return platform == Platform.EXTERNAL;
    }

    @Override
    public TestServer start(ServerSpec spec) {
        ProtocolClientDriver driver = drivers.stream()
                .filter(candidate -> candidate.supports(Platform.EXTERNAL))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No ProtocolClientDriver registered for EXTERNAL"));

        int port = spec.port() > 0 ? spec.port() : 25565;
        return new AttachedTestServer(spec.host(), port, spec.version(), driver, NoOpServerBridge.INSTANCE);
    }

}
