package net.flectone.debugstick.common.bridge;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Placeholder {@link ServerBridge} returned when no native bridge agent is attached.
 */
@NullMarked
public final class NoOpServerBridge implements ServerBridge {

    public static final NoOpServerBridge INSTANCE = new NoOpServerBridge();

    private NoOpServerBridge() {
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    private UnsupportedOperationException unavailable() {
        return new UnsupportedOperationException("Native ServerBridge is not enabled for this server.");
    }

    @Override
    public void executeConsoleCommand(String command) {
        throw unavailable();
    }

    @Override
    public void grantPermission(String playerName, String permission) {
        throw unavailable();
    }

    @Override
    public void revokePermission(String playerName, String permission) {
        throw unavailable();
    }

    @Override
    public boolean hasPermission(String playerName, String permission) {
        throw unavailable();
    }

    @Override
    public void setOperator(String playerName, boolean operator) {
        throw unavailable();
    }

    @Override
    public void teleportPlayer(String playerName, @Nullable String worldName, double x, double y, double z) {
        throw unavailable();
    }

    @Override
    public void giveMainHandItem(String playerName, String materialName, int amount, @Nullable String displayName) {
        throw unavailable();
    }

    @Override
    public void setGameMode(String playerName, String gameModeName) {
        throw unavailable();
    }

    @Override
    public void applyPotionEffect(String playerName, String effectType, int durationTicks, int amplifier) {
        throw unavailable();
    }

    @Override
    public void clearPotionEffects(String playerName) {
        throw unavailable();
    }

    @Override
    public void killPlayer(String playerName) {
        throw unavailable();
    }

    @Override
    public void triggerSignChange(String playerName, List<String> lines) {
        throw unavailable();
    }

    @Override
    public String readServerFile(String relativePath) {
        throw unavailable();
    }

    @Override
    public void writeServerFile(String relativePath, String content) {
        throw unavailable();
    }

    @Override
    public Map<String, Object> queryServerInfo() {
        throw unavailable();
    }

    @Override
    public Map<String, Object> executeCustomAction(String action, Map<String, Object> parameters) {
        throw unavailable();
    }

}
