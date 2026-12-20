package net.flectone.debugstick.common.bridge;

import com.google.gson.Gson;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * HTTP JSON-RPC client implementation of {@link ServerBridge}.
 */
@NullMarked
public final class HttpServerBridge implements ServerBridge {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private final URI baseUri;
    private final String token;
    private final Gson gson;
    private final HttpClient httpClient;

    public HttpServerBridge(String host, int port, String token, Gson gson) {
        this.baseUri = URI.create("http://" + host + ":" + port);
        this.token = token;
        this.gson = gson;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public boolean isAvailable() {
        try {
            HttpRequest request = HttpRequest.newBuilder(baseUri.resolve(BridgeProtocol.PATH_HEALTH))
                    .header(BridgeProtocol.HEADER_TOKEN, token)
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200;
        } catch (Exception exception) {
            return false;
        }
    }

    @Override
    public void executeConsoleCommand(String command) {
        sendAction(BridgeProtocol.ACTION_CONSOLE_COMMAND, Map.of("command", command));
    }

    @Override
    public void grantPermission(String playerName, String permission) {
        sendAction(BridgeProtocol.ACTION_GRANT_PERMISSION, Map.of("player", playerName, "permission", permission));
    }

    @Override
    public void revokePermission(String playerName, String permission) {
        sendAction(BridgeProtocol.ACTION_REVOKE_PERMISSION, Map.of("player", playerName, "permission", permission));
    }

    @Override
    public boolean hasPermission(String playerName, String permission) {
        Map<String, Object> data = sendAction(BridgeProtocol.ACTION_HAS_PERMISSION, Map.of("player", playerName, "permission", permission));
        return Boolean.TRUE.equals(data.get("value"));
    }

    @Override
    public void setOperator(String playerName, boolean operator) {
        sendAction(BridgeProtocol.ACTION_SET_OPERATOR, Map.of("player", playerName, "operator", operator));
    }

    @Override
    public void teleportPlayer(String playerName, @Nullable String worldName, double x, double y, double z) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("player", playerName);
        if (worldName != null) {
            parameters.put("world", worldName);
        }

        parameters.put("x", x);
        parameters.put("y", y);
        parameters.put("z", z);
        sendAction(BridgeProtocol.ACTION_TELEPORT_PLAYER, parameters);
    }

    @Override
    public void giveMainHandItem(String playerName, String materialName, int amount, @Nullable String displayName) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("player", playerName);
        parameters.put("material", materialName);
        parameters.put("amount", amount);
        if (displayName != null) {
            parameters.put("displayName", displayName);
        }

        sendAction(BridgeProtocol.ACTION_GIVE_MAIN_HAND_ITEM, parameters);
    }

    @Override
    public void setGameMode(String playerName, String gameModeName) {
        sendAction(BridgeProtocol.ACTION_SET_GAMEMODE, Map.of("player", playerName, "gameMode", gameModeName));
    }

    @Override
    public void applyPotionEffect(String playerName, String effectType, int durationTicks, int amplifier) {
        sendAction(BridgeProtocol.ACTION_APPLY_POTION_EFFECT, Map.of(
                "player", playerName, "effect", effectType, "durationTicks", durationTicks, "amplifier", amplifier
        ));
    }

    @Override
    public void clearPotionEffects(String playerName) {
        sendAction(BridgeProtocol.ACTION_CLEAR_POTION_EFFECTS, Map.of("player", playerName));
    }

    @Override
    public void killPlayer(String playerName) {
        sendAction(BridgeProtocol.ACTION_KILL_PLAYER, Map.of("player", playerName));
    }

    @Override
    public void triggerSignChange(String playerName, List<String> lines) {
        sendAction(BridgeProtocol.ACTION_TRIGGER_SIGN_CHANGE, Map.of("player", playerName, "lines", lines));
    }

    @Override
    public String readServerFile(String relativePath) {
        Map<String, Object> data = sendAction(BridgeProtocol.ACTION_READ_SERVER_FILE, Map.of("path", relativePath));
        return String.valueOf(data.getOrDefault("content", ""));
    }

    @Override
    public void writeServerFile(String relativePath, String content) {
        sendAction(BridgeProtocol.ACTION_WRITE_SERVER_FILE, Map.of("path", relativePath, "content", content));
    }

    @Override
    public Map<String, Object> queryServerInfo() {
        return sendAction(BridgeProtocol.ACTION_SERVER_INFO, Map.of());
    }

    @Override
    public Map<String, Object> executeCustomAction(String action, Map<String, Object> parameters) {
        return sendAction(action, parameters);
    }

    private Map<String, Object> sendAction(String action, Map<String, Object> parameters) {
        String body = gson.toJson(new BridgeRequest(action, parameters));
        HttpRequest request = HttpRequest.newBuilder(baseUri.resolve(BridgeProtocol.PATH_ACTION))
                .header("Content-Type", "application/json; charset=utf-8")
                .header(BridgeProtocol.HEADER_TOKEN, token)
                .timeout(REQUEST_TIMEOUT)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> httpResponse = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            BridgeResponse parsed = gson.fromJson(httpResponse.body(), BridgeResponse.class);
            if (httpResponse.statusCode() != 200 || parsed == null || !parsed.ok()) {
                String reason = parsed != null && parsed.error() != null ? parsed.error() : httpResponse.body();
                throw new IllegalStateException("Bridge action '" + action + "' failed (HTTP " + httpResponse.statusCode() + "): " + reason);
            }

            return parsed.data() != null ? parsed.data() : Map.of();
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new RuntimeException("Failed to call DebugStick bridge action '" + action + "'", exception);
        }
    }

}
