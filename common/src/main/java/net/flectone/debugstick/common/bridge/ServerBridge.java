package net.flectone.debugstick.common.bridge;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Optional server-side control bridge for configuring state, permissions, configs, and native events.
 */
@NullMarked
public interface ServerBridge {

    boolean isAvailable();

    void executeConsoleCommand(String command);

    void grantPermission(String playerName, String permission);

    void revokePermission(String playerName, String permission);

    boolean hasPermission(String playerName, String permission);

    void setOperator(String playerName, boolean operator);

    void teleportPlayer(String playerName, @Nullable String worldName, double x, double y, double z);

    void giveMainHandItem(String playerName, String materialName, int amount, @Nullable String displayName);

    void setGameMode(String playerName, String gameModeName);

    void applyPotionEffect(String playerName, String effectType, int durationTicks, int amplifier);

    void clearPotionEffects(String playerName);

    void killPlayer(String playerName);

    void triggerSignChange(String playerName, List<String> lines);

    String readServerFile(String relativePath);

    void writeServerFile(String relativePath, String content);

    Map<String, Object> queryServerInfo();

    Map<String, Object> executeCustomAction(String action, Map<String, Object> parameters);

}
