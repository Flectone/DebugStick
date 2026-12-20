package net.flectone.debugstick.minecraft.inmemory;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.flectone.debugstick.minecraft.MinecraftClient;
import net.flectone.debugstick.minecraft.RawPacketFrame;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Virtual server-side player state tracked by {@link InMemoryMinecraftServer}.
 */
@NullMarked
public final class InMemoryPlayer {

    private final int entityId;
    private final UUID uniqueId;
    private final String username;
    private final MinecraftClient.InMemoryClientLink clientLink;
    private final User serverUser;
    private final Set<String> permissions = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> potionEffects = new ConcurrentHashMap<>();

    private volatile String worldName = "world";
    private volatile double x = 0.0;
    private volatile double y = 64.0;
    private volatile double z = 0.0;
    private volatile String locale = "en_US";
    private volatile boolean operator;
    private volatile GameMode gameMode = GameMode.SURVIVAL;
    private volatile @Nullable String mainHandMaterial;
    private volatile @Nullable String mainHandDisplayName;

    InMemoryPlayer(
            int entityId,
            UUID uniqueId,
            String username,
            MinecraftClient.InMemoryClientLink clientLink,
            User serverUser
    ) {
        this.entityId = entityId;
        this.uniqueId = uniqueId;
        this.username = username;
        this.clientLink = clientLink;
        this.serverUser = serverUser;
    }

    public int entityId() {
        return entityId;
    }

    public UUID uniqueId() {
        return uniqueId;
    }

    public String username() {
        return username;
    }

    public MinecraftClient client() {
        return clientLink.client();
    }

    MinecraftClient.InMemoryClientLink clientLink() {
        return clientLink;
    }

    public EmbeddedChannel channel() {
        return clientLink.channel();
    }

    public User serverUser() {
        return serverUser;
    }

    public <T extends PacketWrapper<?>> T decodePacket(
            RawPacketFrame frame,
            Function<PacketReceiveEvent, T> wrapperFactory
    ) {
        return frame.decodeServerbound(serverUser, clientLink.channel(), wrapperFactory);
    }

    public String worldName() {
        return worldName;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public void setPosition(@Nullable String worldName, double x, double y, double z) {
        if (worldName != null) {
            this.worldName = worldName;
        }

        this.x = x;
        this.y = y;
        this.z = z;
    }

    public double distanceTo(InMemoryPlayer other) {
        if (!worldName.equals(other.worldName)) {
            return Double.POSITIVE_INFINITY;
        }

        double dx = x - other.x;
        double dy = y - other.y;
        double dz = z - other.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public String locale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }

    public boolean isOperator() {
        return operator;
    }

    public void setOperator(boolean operator) {
        this.operator = operator;
    }

    public void grantPermission(String permission) {
        permissions.add(permission);
    }

    public void revokePermission(String permission) {
        permissions.remove(permission);
    }

    public boolean hasPermission(String permission) {
        return operator || permissions.contains(permission);
    }

    public GameMode gameMode() {
        return gameMode;
    }

    public void setGameMode(GameMode gameMode) {
        this.gameMode = gameMode;
    }

    public void setMainHandItem(String material, @Nullable String displayName) {
        this.mainHandMaterial = material;
        this.mainHandDisplayName = displayName;
    }

    public @Nullable String mainHandMaterial() {
        return mainHandMaterial;
    }

    public @Nullable String mainHandDisplayName() {
        return mainHandDisplayName;
    }

    public void addPotionEffect(String effect, int durationTicks) {
        potionEffects.put(effect.toUpperCase(), durationTicks);
    }

    public void clearPotionEffects() {
        potionEffects.clear();
    }

    public boolean hasPotionEffect(String effect) {
        return potionEffects.containsKey(effect.toUpperCase());
    }

}
