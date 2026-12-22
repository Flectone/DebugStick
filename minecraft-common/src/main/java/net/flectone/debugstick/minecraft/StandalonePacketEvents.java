package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.ProtocolVersion;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;
import com.google.inject.Singleton;
import io.github.retrooper.packetevents.impl.netty.BuildData;
import io.github.retrooper.packetevents.impl.netty.factory.NettyPacketEventsBuilder;
import io.github.retrooper.packetevents.impl.netty.manager.player.PlayerManagerAbstract;
import io.github.retrooper.packetevents.impl.netty.manager.protocol.ProtocolManagerAbstract;
import io.github.retrooper.packetevents.impl.netty.manager.server.ServerManagerAbstract;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Bootstraps PacketEventsModern in standalone client/in-memory mode.
 */
@Singleton
@NullMarked
public final class StandalonePacketEvents {

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

    public void ensureInitialized() {
        initialize();
    }

    public static void initialize() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }

        if (PacketEvents.getAPI() != null && PacketEvents.getAPI().isLoaded()) {
            return;
        }

        PacketEventsSettings settings = new PacketEventsSettings()
                .checkForUpdates(false)
                .reEncodeByDefault(false)
                .debug(false);

        PacketEventsAPI<BuildData> api = NettyPacketEventsBuilder.build(
                new BuildData("debugstick"),
                new StandaloneChannelInjector(),
                new StandaloneProtocolManager(),
                new StandaloneServerManager(),
                new StandalonePlayerManager(),
                settings
        );

        PacketEvents.setAPI(api);
        api.load();
        api.init();
    }

    private static final class StandaloneChannelInjector implements ChannelInjector {

        @Override
        public boolean isServerBound() {
            return false;
        }

        @Override
        public void inject() {
        }

        @Override
        public void uninject() {
        }

        @Override
        public void updateUser(Object channel, User user) {
        }

        @Override
        public void setPlayer(Object channel, Object player) {
        }

        @Override
        public boolean isPlayerSet(Object channel) {
            return false;
        }

        @Override
        public boolean isProxy() {
            return false;
        }

    }

    private static final class StandaloneServerManager extends ServerManagerAbstract {

        @Override
        public ServerVersion getVersion() {
            return ServerVersion.getLatest();
        }

    }

    private static final class StandaloneProtocolManager extends ProtocolManagerAbstract {

        @Override
        public ProtocolVersion getPlatformVersion() {
            return ProtocolVersion.UNKNOWN;
        }

    }

    private static final class StandalonePlayerManager extends PlayerManagerAbstract {

        @Override
        public int getPing(Object player) {
            return 0;
        }

        @Override
        public @Nullable Object getChannel(Object player) {
            return null;
        }

        @Override
        public ClientVersion getClientVersion(Object player) {
            return ClientVersion.getLatest();
        }

    }

}
