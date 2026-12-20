package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.ClientOptions;
import net.flectone.debugstick.common.GameVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerStatus;
import net.flectone.debugstick.common.TestClient;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;

/**
 * Minecraft protocol driver backed by Netty and PacketEventsModern.
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class MinecraftProtocolDriver implements ProtocolClientDriver {

    private static final Set<Platform> SUPPORTED_PLATFORMS = EnumSet.of(
            Platform.PAPER, Platform.SPIGOT, Platform.FOLIA,
            Platform.FABRIC, Platform.NEOFORGE, Platform.SPONGE,
            Platform.VELOCITY, Platform.BUNGEECORD, Platform.EXTERNAL
    );

    private final StandalonePacketEvents packetEvents;
    private final MinecraftStatusClient statusClient;
    private final EventLoopGroup eventLoopGroup = new NioEventLoopGroup(2, new NettyThreadFactory());

    @Override
    public boolean supports(Platform platform) {
        return SUPPORTED_PLATFORMS.contains(platform);
    }

    @Override
    public ServerStatus pingStatus(String host, int port, GameVersion version, Duration timeout) {
        packetEvents.ensureInitialized();
        return statusClient.ping(eventLoopGroup, host, port, resolveClientVersion(version), timeout);
    }

    @Override
    public TestClient connect(String host, int port, GameVersion version, ClientOptions options) {
        packetEvents.ensureInitialized();
        return MinecraftClient.connect(eventLoopGroup, host, port, resolveClientVersion(version), options);
    }

    @Override
    public Component connectExpectingDisconnect(String host, int port, GameVersion version, ClientOptions options) {
        packetEvents.ensureInitialized();
        return MinecraftClient.connectExpectingDisconnect(eventLoopGroup, host, port, resolveClientVersion(version), options);
    }

    private static ClientVersion resolveClientVersion(GameVersion version) {
        if (version instanceof MinecraftVersion minecraftVersion) {
            return minecraftVersion.clientVersion();
        }

        ClientVersion resolved = ClientVersion.getById(version.protocolVersion());
        if (resolved == ClientVersion.UNKNOWN) {
            throw new IllegalArgumentException("Unsupported Minecraft protocol version: " + version.protocolVersion());
        }

        return resolved;
    }

    @Override
    public void close() {
        eventLoopGroup.shutdownGracefully().syncUninterruptibly();
    }

    private static final class NettyThreadFactory implements ThreadFactory {

        private final AtomicInteger counter = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "DebugStick-Netty-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }

    }

}
