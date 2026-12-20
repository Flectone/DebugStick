package net.flectone.debugstick.minecraft.velocity.agent;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.inject.Inject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.ConnectionRequestBuilder;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import net.flectone.debugstick.common.bridge.BridgeProtocol;
import net.flectone.debugstick.common.bridge.BridgeRequest;
import net.flectone.debugstick.common.bridge.BridgeResponse;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Companion Velocity proxy plugin exposing native proxy inspection and commands over HTTP.
 */
@Plugin(
        id = "debugstick-bridge",
        name = "DebugStickBridge",
        version = VelocityBridgeVersion.VERSION,
        description = "Native control bridge for DebugStick Velocity proxy tests"
)
@NullMarked
public final class VelocityBridgePlugin {

    private final ProxyServer proxyServer;
    private final Logger logger;
    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();

    private @Nullable HttpServer httpServer;
    private String token = "";

    @Inject
    public VelocityBridgePlugin(ProxyServer proxyServer, Logger logger) {
        this.proxyServer = proxyServer;
        this.logger = logger;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        String portRaw = System.getProperty(BridgeProtocol.PROPERTY_PORT);
        if (portRaw == null || portRaw.isBlank()) {
            return;
        }

        int port = Integer.parseInt(portRaw.trim());
        this.token = System.getProperty(BridgeProtocol.PROPERTY_TOKEN, "");

        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            server.createContext(BridgeProtocol.PATH_HEALTH, this::handleHealth);
            server.createContext(BridgeProtocol.PATH_ACTION, this::handleAction);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
            this.httpServer = server;
            logger.info("DebugStick Velocity bridge listening on 127.0.0.1:{}", port);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to start Velocity bridge on port " + port, exception);
        }
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        if (!isAuthorized(exchange)) {
            writeJson(exchange, 401, BridgeResponse.failure("Unauthorized"));
            return;
        }

        writeJson(exchange, 200, BridgeResponse.success(Map.of("status", "ok")));
    }

    private void handleAction(HttpExchange exchange) throws IOException {
        if (!isAuthorized(exchange)) {
            writeJson(exchange, 401, BridgeResponse.failure("Unauthorized"));
            return;
        }

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            writeJson(exchange, 405, BridgeResponse.failure("Method not allowed"));
            return;
        }

        try (InputStreamReader reader = new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8)) {
            BridgeRequest request = gson.fromJson(reader, BridgeRequest.class);
            if (request == null || request.action() == null) {
                writeJson(exchange, 400, BridgeResponse.failure("Missing action"));
                return;
            }

            Map<String, Object> parameters = request.parameters() != null ? request.parameters() : Map.of();
            writeJson(exchange, 200, BridgeResponse.success(dispatch(request.action(), parameters)));
        } catch (Exception exception) {
            writeJson(exchange, 500, BridgeResponse.failure(exception.getMessage()));
        }
    }

    private Map<String, Object> dispatch(String action, Map<String, Object> parameters) throws IOException {
        return switch (action) {
            case BridgeProtocol.ACTION_SERVER_INFO -> {
                Map<String, Object> info = new LinkedHashMap<>();
                info.put("name", proxyServer.getVersion().getName());
                info.put("version", proxyServer.getVersion().getVersion());
                info.put("onlinePlayers", proxyServer.getAllPlayers().stream().map(Player::getUsername).toList());
                info.put("servers", proxyServer.getAllServers().stream().map(s -> s.getServerInfo().getName()).toList());
                yield info;
            }
            case BridgeProtocol.ACTION_CONSOLE_COMMAND -> {
                String command = requireString(parameters, "command");
                boolean result = proxyServer.getCommandManager().executeAsync(proxyServer.getConsoleCommandSource(), command).join();
                yield Map.of("dispatched", result);
            }
            case BridgeProtocol.ACTION_READ_SERVER_FILE -> {
                Path target = resolveSafeServerPath(requireString(parameters, "path"));
                yield Map.of("content", Files.readString(target, StandardCharsets.UTF_8));
            }
            case BridgeProtocol.ACTION_WRITE_SERVER_FILE -> {
                Path target = resolveSafeServerPath(requireString(parameters, "path"));
                if (target.getParent() != null) {
                    Files.createDirectories(target.getParent());
                }

                Files.writeString(target, requireStringAllowEmpty(parameters, "content"), StandardCharsets.UTF_8);
                yield Map.of("written", target.toString());
            }
            case "switchServer" -> {
                String playerName = requireString(parameters, "player");
                String targetServerName = requireString(parameters, "server");
                Player player = proxyServer.getPlayer(playerName)
                        .orElseThrow(() -> new IllegalArgumentException("Player not connected to Velocity: " + playerName));
                RegisteredServer targetServer = proxyServer.getServer(targetServerName)
                        .orElseThrow(() -> new IllegalArgumentException("Unknown Velocity backend server: " + targetServerName));
                ConnectionRequestBuilder.Result result = player.createConnectionRequest(targetServer).connect().join();
                yield Map.of("successful", result.isSuccessful(), "status", result.getStatus().name());
            }
            case "currentServer" -> {
                String playerName = requireString(parameters, "player");
                Player player = proxyServer.getPlayer(playerName)
                        .orElseThrow(() -> new IllegalArgumentException("Player not connected to Velocity: " + playerName));
                String serverName = player.getCurrentServer()
                        .map(connection -> connection.getServerInfo().getName())
                        .orElse("");
                yield Map.of("server", serverName);
            }
            default -> throw new IllegalArgumentException("Unsupported Velocity bridge action: " + action);
        };
    }

    private static Path resolveSafeServerPath(String relativePath) {
        return BridgeProtocol.resolveSafeServerPath(Path.of(""), relativePath);
    }

    private static String requireString(Map<String, Object> parameters, String key) {
        return BridgeProtocol.requireString(parameters, key);
    }

    private static String requireStringAllowEmpty(Map<String, Object> parameters, String key) {
        return BridgeProtocol.requireStringAllowEmpty(parameters, key);
    }

    private boolean isAuthorized(HttpExchange exchange) {
        if (token.isEmpty()) {
            return true;
        }

        return token.equals(exchange.getRequestHeaders().getFirst(BridgeProtocol.HEADER_TOKEN));
    }

    private void writeJson(HttpExchange exchange, int statusCode, BridgeResponse response) throws IOException {
        byte[] bytes = gson.toJson(response).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Connection", "close");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

}
