package net.flectone.debugstick.hytale.agent;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.console.ConsoleSender;
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.adapter.PacketFilter;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketWatcher;
import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.flectone.debugstick.common.bridge.BridgeProtocol;
import net.flectone.debugstick.common.bridge.BridgeRequest;
import net.flectone.debugstick.common.bridge.BridgeResponse;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Native Hytale companion plugin capturing inbound/outbound protocol traffic via {@link PacketAdapters}
 * and exposing server control over the DebugStick HTTP bridge.
 */
@NullMarked
public final class HytaleBridgePlugin extends JavaPlugin {

    private static final int MAX_BUFFERED_PACKETS = 4096;

    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final AtomicLong packetSequence = new AtomicLong(0);
    private final AtomicInteger bufferedPacketCount = new AtomicInteger(0);
    private final ConcurrentLinkedDeque<Map<String, Object>> capturedPackets = new ConcurrentLinkedDeque<>();

    private @Nullable PacketFilter serverInboundFilter;
    private @Nullable PacketFilter serverOutboundFilter;
    private @Nullable HttpServer httpServer;
    private String token = "";

    public HytaleBridgePlugin(@NonNull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void start() {
        String portRaw = System.getProperty(BridgeProtocol.PROPERTY_PORT);
        if (portRaw == null || portRaw.isBlank()) {
            return;
        }

        int port = Integer.parseInt(portRaw.trim());
        this.token = System.getProperty(BridgeProtocol.PROPERTY_TOKEN, "");

        // Direction is recorded from the client's perspective to match DebugStick's PacketDirection:
        // server-inbound packets are sent BY the client ("OUTBOUND"), server-outbound packets are received BY the client ("INBOUND").
        PlayerPacketWatcher clientToServerWatcher = (playerRef, packet) -> capturePacket("OUTBOUND", playerRef, packet);
        PlayerPacketWatcher serverToClientWatcher = (playerRef, packet) -> capturePacket("INBOUND", playerRef, packet);
        this.serverInboundFilter = PacketAdapters.registerInbound(clientToServerWatcher);
        this.serverOutboundFilter = PacketAdapters.registerOutbound(serverToClientWatcher);

        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            server.createContext(BridgeProtocol.PATH_HEALTH, this::handleHealth);
            server.createContext(BridgeProtocol.PATH_ACTION, this::handleAction);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
            this.httpServer = server;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to start Hytale DebugStick bridge on port " + port, exception);
        }
    }

    @Override
    protected void shutdown() {
        if (serverInboundFilter != null) {
            PacketAdapters.deregisterInbound(serverInboundFilter);
            serverInboundFilter = null;
        }

        if (serverOutboundFilter != null) {
            PacketAdapters.deregisterOutbound(serverOutboundFilter);
            serverOutboundFilter = null;
        }

        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
    }

    private void capturePacket(String clientDirection, PlayerRef playerRef, Packet packet) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("sequence", packetSequence.incrementAndGet());
        entry.put("timestamp", Instant.now().toString());
        entry.put("direction", clientDirection);
        entry.put("player", playerRef.getUsername());
        entry.put("uniqueId", playerRef.getUuid().toString());
        entry.put("packetId", packet.getId());
        entry.put("packetName", packet.getClass().getSimpleName());
        entry.put("summary", packet.toString());

        capturedPackets.addLast(entry);
        if (bufferedPacketCount.incrementAndGet() > MAX_BUFFERED_PACKETS) {
            if (capturedPackets.pollFirst() != null) {
                bufferedPacketCount.decrementAndGet();
            }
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
                info.put("platform", "HYTALE");
                info.put("serverName", HytaleServer.get().getServerName());
                info.put("onlinePlayers", Universe.get().getPlayers().stream().map(PlayerRef::getUsername).toList());
                yield info;
            }
            case BridgeProtocol.ACTION_CONSOLE_COMMAND -> {
                CommandManager.get().handleCommand(ConsoleSender.INSTANCE, requireString(parameters, "command"));
                yield Map.of("dispatched", true);
            }
            case BridgeProtocol.ACTION_GRANT_PERMISSION -> {
                PlayerRef player = findOnlinePlayer(requireString(parameters, "player"));
                String permission = requireString(parameters, "permission");
                PermissionsModule.get().addUserPermission(player.getUuid(), Set.of(permission));
                yield Map.of("player", player.getUsername(), "permission", permission, "value", true);
            }
            case BridgeProtocol.ACTION_REVOKE_PERMISSION -> {
                PlayerRef player = findOnlinePlayer(requireString(parameters, "player"));
                String permission = requireString(parameters, "permission");
                PermissionsModule.get().removeUserPermission(player.getUuid(), Set.of(permission));
                yield Map.of("player", player.getUsername(), "permission", permission, "value", false);
            }
            case BridgeProtocol.ACTION_HAS_PERMISSION -> {
                PlayerRef player = findOnlinePlayer(requireString(parameters, "player"));
                String permission = requireString(parameters, "permission");
                yield Map.of("value", PermissionsModule.get().hasPermission(player.getUuid(), permission));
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
            case BridgeProtocol.ACTION_POLL_PACKETS -> {
                long afterSequence = parameters.get("afterSequence") instanceof Number number ? number.longValue() : 0L;
                List<Map<String, Object>> matching = new ArrayList<>();
                for (Map<String, Object> entry : capturedPackets) {
                    if (((Number) entry.get("sequence")).longValue() > afterSequence) {
                        matching.add(entry);
                    }
                }

                yield Map.of("packets", matching);
            }
            default -> throw new IllegalArgumentException("Unsupported Hytale bridge action: " + action);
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

    private static PlayerRef findOnlinePlayer(String username) {
        return Universe.get().getPlayers().stream()
                .filter(player -> player.getUsername().equalsIgnoreCase(username))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Hytale player is not online: " + username));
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
