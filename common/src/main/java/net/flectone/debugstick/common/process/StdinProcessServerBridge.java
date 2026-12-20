package net.flectone.debugstick.common.process;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.bridge.ServerBridge;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Zero-agent {@link ServerBridge} backed directly by the managed server process's console stdin
 * and working directory. Enables console commands, player teleports, operator toggles, potion
 * effects, item replacement, and config file mutations on platforms without an HTTP bridge agent
 * (such as Fabric, NeoForge, or vanilla servers).
 */
@NullMarked
public final class StdinProcessServerBridge implements ServerBridge {

    private final Process process;
    private final Path workingDirectory;
    private final Platform platform;
    private final String versionName;
    private final Object stdinLock = new Object();

    public StdinProcessServerBridge(
            Process process,
            Path workingDirectory,
            Platform platform,
            String versionName
    ) {
        this.process = process;
        this.workingDirectory = workingDirectory;
        this.platform = platform;
        this.versionName = versionName;
    }

    @Override
    public boolean isAvailable() {
        return process.isAlive();
    }

    @Override
    public void executeConsoleCommand(String command) {
        if (!process.isAlive()) {
            throw new IllegalStateException("Server process is not alive");
        }

        String normalized = command.startsWith("/") ? command.substring(1) : command;
        synchronized (stdinLock) {
            try {
                Writer writer = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
                writer.write(normalized);
                writer.write('\n');
                writer.flush();
            } catch (IOException exception) {
                throw new RuntimeException("Failed to write console command: " + normalized, exception);
            }
        }
    }

    @Override
    public void grantPermission(String playerName, String permission) {
        throw new UnsupportedOperationException("Fine-grained permission grants require an HTTP bridge agent (use setOperator on " + platform + ")");
    }

    @Override
    public void revokePermission(String playerName, String permission) {
        throw new UnsupportedOperationException("Fine-grained permission revokes require an HTTP bridge agent (use setOperator on " + platform + ")");
    }

    @Override
    public boolean hasPermission(String playerName, String permission) {
        throw new UnsupportedOperationException("Fine-grained permission queries require an HTTP bridge agent on " + platform);
    }

    @Override
    public void setOperator(String playerName, boolean operator) {
        executeConsoleCommand((operator ? "op " : "deop ") + playerName);
    }

    @Override
    public void teleportPlayer(String playerName, @Nullable String worldName, double x, double y, double z) {
        executeConsoleCommand(String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f", playerName, x, y, z));
    }

    @Override
    public void giveMainHandItem(String playerName, String materialName, int amount, @Nullable String displayName) {
        String id = materialName.toLowerCase(Locale.ROOT);
        if (!id.contains(":")) {
            id = "minecraft:" + id;
        }

        executeConsoleCommand("item replace entity " + playerName + " weapon.mainhand with " + id + " " + Math.max(1, amount));
    }

    @Override
    public void setGameMode(String playerName, String gameModeName) {
        executeConsoleCommand("gamemode " + gameModeName.toLowerCase(Locale.ROOT) + " " + playerName);
    }

    @Override
    public void applyPotionEffect(String playerName, String effectType, int durationTicks, int amplifier) {
        String id = effectType.toLowerCase(Locale.ROOT);
        if (!id.contains(":")) {
            id = "minecraft:" + id;
        }

        int seconds = Math.max(1, durationTicks / 20);
        executeConsoleCommand("effect give " + playerName + " " + id + " " + seconds + " " + Math.max(0, amplifier));
    }

    @Override
    public void clearPotionEffects(String playerName) {
        executeConsoleCommand("effect clear " + playerName);
    }

    @Override
    public void killPlayer(String playerName) {
        executeConsoleCommand("kill " + playerName);
    }

    @Override
    public void triggerSignChange(String playerName, List<String> lines) {
        throw new UnsupportedOperationException("Direct SignChangeEvent trigger requires Bukkit bridge agent; use client.updateSign(...) instead");
    }

    @Override
    public String readServerFile(String relativePath) {
        Path resolved = resolveSafe(relativePath);
        try {
            return Files.readString(resolved, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new RuntimeException("Failed to read server file: " + relativePath, exception);
        }
    }

    @Override
    public void writeServerFile(String relativePath, String content) {
        Path resolved = resolveSafe(relativePath);
        try {
            Path parent = resolved.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            Files.writeString(resolved, content, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new RuntimeException("Failed to write server file: " + relativePath, exception);
        }
    }

    @Override
    public Map<String, Object> queryServerInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("platform", platform.name());
        info.put("version", versionName);
        info.put("bridgeType", "stdin-process");
        return info;
    }

    @Override
    public Map<String, Object> executeCustomAction(String action, Map<String, Object> parameters) {
        throw new UnsupportedOperationException("Custom bridge actions require an HTTP bridge agent on " + platform);
    }

    private Path resolveSafe(String relativePath) {
        Path normalized = workingDirectory.resolve(relativePath).normalize();
        if (!normalized.startsWith(workingDirectory.normalize())) {
            throw new SecurityException("Path escapes server working directory: " + relativePath);
        }

        return normalized;
    }

}
