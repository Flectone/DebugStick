package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import java.util.Objects;
import net.flectone.debugstick.common.GameVersion;
import org.jspecify.annotations.NullMarked;

/**
 * Strongly-typed {@link GameVersion} backed directly by PacketEventsModern's {@link ServerVersion} enum.
 */
@NullMarked
public record MinecraftVersion(ServerVersion serverVersion) implements GameVersion {

    public MinecraftVersion {
        Objects.requireNonNull(serverVersion, "serverVersion");
        if (serverVersion == ServerVersion.ERROR) {
            throw new IllegalArgumentException("ServerVersion.ERROR is not a valid Minecraft version");
        }
    }

    public static MinecraftVersion of(ServerVersion serverVersion) {
        return new MinecraftVersion(serverVersion);
    }

    public static MinecraftVersion latest() {
        return new MinecraftVersion(ServerVersion.getLatest());
    }

    public ClientVersion clientVersion() {
        return serverVersion.toClientVersion();
    }

    @Override
    public String releaseName() {
        return serverVersion.getReleaseName();
    }

    @Override
    public int protocolVersion() {
        return serverVersion.getProtocolVersion();
    }

}
