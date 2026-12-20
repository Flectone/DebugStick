package net.flectone.debugstick.minecraft.bukkit.agent;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import net.flectone.debugstick.common.bridge.BridgeProtocol;
import net.flectone.debugstick.common.bridge.BridgeRequest;
import net.flectone.debugstick.common.bridge.BridgeResponse;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Companion Spigot/Paper/Folia plugin exposing native server operations over a local HTTP control channel.
 */
@NullMarked
public final class BukkitBridgePlugin extends JavaPlugin implements Listener {

    private static final Map<String, Function<Map<String, Object>, Map<String, Object>>> CUSTOM_HANDLERS = new ConcurrentHashMap<>();

    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final Map<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();

    private @Nullable HttpServer httpServer;
    private String token = "";

    public static void registerCustomHandler(String action, Function<Map<String, Object>, Map<String, Object>> handler) {
        CUSTOM_HANDLERS.put(action, handler);
    }

    @Override
    public void onEnable() {
        String portRaw = System.getProperty(BridgeProtocol.PROPERTY_PORT);
        if (portRaw == null || portRaw.isBlank()) {
            return;
        }

        int port = Integer.parseInt(portRaw.trim());
        this.token = System.getProperty(BridgeProtocol.PROPERTY_TOKEN, "");

        Bukkit.getPluginManager().registerEvents(this, this);

        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            server.createContext(BridgeProtocol.PATH_HEALTH, this::handleHealth);
            server.createContext(BridgeProtocol.PATH_ACTION, this::handleAction);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
            this.httpServer = server;
            getLogger().info("DebugStickBridge listening on 127.0.0.1:" + port);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to start DebugStickBridge HTTP server on port " + port, exception);
        }
    }

    @Override
    public void onDisable() {
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }

        attachments.clear();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        PermissionAttachment removed = attachments.remove(event.getPlayer().getUniqueId());
        if (removed != null) {
            try {
                event.getPlayer().removeAttachment(removed);
            } catch (IllegalArgumentException ignored) {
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
            Map<String, Object> result = dispatchSafely(request.action(), parameters);
            writeJson(exchange, 200, BridgeResponse.success(result));
        } catch (Throwable throwable) {
            Throwable root = throwable.getCause() != null ? throwable.getCause() : throwable;
            getLogger().warning("DebugStickBridge error handling action: " + root);
            writeJson(exchange, 500, BridgeResponse.failure(root.getClass().getSimpleName() + ": " + root.getMessage()));
        }
    }

    private Map<String, Object> dispatchSafely(String action, Map<String, Object> parameters) throws Exception {
        if (BridgeProtocol.ACTION_READ_SERVER_FILE.equals(action)) {
            Path target = resolveSafeServerPath(requireString(parameters, "path"));
            return Map.of("content", Files.readString(target, StandardCharsets.UTF_8));
        }

        if (BridgeProtocol.ACTION_WRITE_SERVER_FILE.equals(action)) {
            Path target = resolveSafeServerPath(requireString(parameters, "path"));
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
            }

            Files.writeString(target, requireStringAllowEmpty(parameters, "content"), StandardCharsets.UTF_8);
            return Map.of("written", target.toString());
        }

        if (isFoliaServer() && isPlayerScopedAction(action)) {
            return runOnFoliaPlayerEntity(action, parameters);
        }

        return runOnServerThread(() -> dispatchAction(action, parameters));
    }

    private static boolean isPlayerScopedAction(String action) {
        return switch (action) {
            case BridgeProtocol.ACTION_GRANT_PERMISSION,
                 BridgeProtocol.ACTION_REVOKE_PERMISSION,
                 BridgeProtocol.ACTION_HAS_PERMISSION,
                 BridgeProtocol.ACTION_SET_OPERATOR,
                 BridgeProtocol.ACTION_TELEPORT_PLAYER,
                 BridgeProtocol.ACTION_GIVE_MAIN_HAND_ITEM,
                 BridgeProtocol.ACTION_SET_GAMEMODE,
                 BridgeProtocol.ACTION_APPLY_POTION_EFFECT,
                 BridgeProtocol.ACTION_CLEAR_POTION_EFFECTS,
                 BridgeProtocol.ACTION_KILL_PLAYER,
                 BridgeProtocol.ACTION_TRIGGER_SIGN_CHANGE -> true;
            default -> false;
        };
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> runOnFoliaPlayerEntity(String action, Map<String, Object> parameters) throws Exception {
        Player player = requireOnlinePlayer(parameters);
        if (BridgeProtocol.ACTION_TELEPORT_PLAYER.equals(action)) {
            Location target = resolveTeleportLocation(player, parameters);
            Method teleportAsync = player.getClass().getMethod("teleportAsync", Location.class);
            CompletableFuture<Boolean> teleportFuture = (CompletableFuture<Boolean>) teleportAsync.invoke(player, target);
            boolean teleported = Boolean.TRUE.equals(teleportFuture.get(10, TimeUnit.SECONDS));
            return Map.of("teleported", teleported, "world", target.getWorld().getName());
        }

        CompletableFuture<Map<String, Object>> future = new CompletableFuture<>();
        Object entityScheduler = player.getClass().getMethod("getScheduler").invoke(player);
        Method runMethod = entityScheduler.getClass().getMethod("run", Plugin.class, Consumer.class, Runnable.class);
        Consumer<Object> task = ignored -> {
            try {
                future.complete(dispatchAction(action, parameters));
            } catch (Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        };
        Runnable retired = () -> future.completeExceptionally(new IllegalStateException("Player retired before action ran: " + player.getName()));

        Object scheduled = runMethod.invoke(entityScheduler, this, task, retired);
        if (scheduled == null) {
            throw new IllegalStateException("Failed to schedule Folia entity task for player: " + player.getName());
        }

        return future.get(10, TimeUnit.SECONDS);
    }

    private Map<String, Object> dispatchAction(String action, Map<String, Object> parameters) {
        return switch (action) {
            case BridgeProtocol.ACTION_SERVER_INFO -> queryServerInfo();
            case BridgeProtocol.ACTION_CONSOLE_COMMAND -> Map.of(
                    "dispatched", Bukkit.dispatchCommand(Bukkit.getConsoleSender(), requireString(parameters, "command"))
            );
            case BridgeProtocol.ACTION_GRANT_PERMISSION -> setPermission(parameters, true);
            case BridgeProtocol.ACTION_REVOKE_PERMISSION -> setPermission(parameters, false);
            case BridgeProtocol.ACTION_HAS_PERMISSION -> Map.of(
                    "value", requireOnlinePlayer(parameters).hasPermission(requireString(parameters, "permission"))
            );
            case BridgeProtocol.ACTION_SET_OPERATOR -> {
                Player player = requireOnlinePlayer(parameters);
                boolean operator = Boolean.TRUE.equals(parameters.get("operator"));
                player.setOp(operator);
                yield Map.of("player", player.getName(), "operator", operator);
            }
            case BridgeProtocol.ACTION_TELEPORT_PLAYER -> teleportPlayer(parameters);
            case BridgeProtocol.ACTION_GIVE_MAIN_HAND_ITEM -> giveMainHandItem(parameters);
            case BridgeProtocol.ACTION_SET_GAMEMODE -> {
                Player player = requireOnlinePlayer(parameters);
                GameMode gameMode = GameMode.valueOf(requireString(parameters, "gameMode").toUpperCase(Locale.ROOT));
                player.setGameMode(gameMode);
                yield Map.of("player", player.getName(), "gameMode", gameMode.name());
            }
            case BridgeProtocol.ACTION_APPLY_POTION_EFFECT -> applyPotionEffect(parameters);
            case BridgeProtocol.ACTION_CLEAR_POTION_EFFECTS -> {
                Player player = requireOnlinePlayer(parameters);
                for (PotionEffect effect : List.copyOf(player.getActivePotionEffects())) {
                    player.removePotionEffect(effect.getType());
                }

                yield Map.of("cleared", true);
            }
            case BridgeProtocol.ACTION_KILL_PLAYER -> {
                Player player = requireOnlinePlayer(parameters);
                player.setHealth(0.0);
                yield Map.of("killed", player.getName());
            }
            case BridgeProtocol.ACTION_TRIGGER_SIGN_CHANGE -> triggerSignChange(parameters);
            default -> {
                Function<Map<String, Object>, Map<String, Object>> custom = CUSTOM_HANDLERS.get(action);
                if (custom == null) {
                    throw new IllegalArgumentException("Unknown bridge action: " + action);
                }

                Map<String, Object> result = custom.apply(parameters);
                yield result != null ? result : Map.of();
            }
        };
    }

    private Map<String, Object> setPermission(Map<String, Object> parameters, boolean value) {
        Player player = requireOnlinePlayer(parameters);
        String permission = requireString(parameters, "permission");
        PermissionAttachment attachment = attachments.computeIfAbsent(player.getUniqueId(), unused -> player.addAttachment(this));
        attachment.setPermission(permission, value);
        player.recalculatePermissions();
        return Map.of("player", player.getName(), "permission", permission, "value", value);
    }

    private Map<String, Object> teleportPlayer(Map<String, Object> parameters) {
        Player player = requireOnlinePlayer(parameters);
        Location target = resolveTeleportLocation(player, parameters);
        boolean teleported = player.teleport(target);
        return Map.of("teleported", teleported, "world", target.getWorld().getName());
    }

    private Location resolveTeleportLocation(Player player, Map<String, Object> parameters) {
        String worldName = parameters.get("world") instanceof String text ? text : null;
        World world = worldName != null ? Bukkit.getWorld(worldName) : player.getWorld();

        if (world == null) {
            throw new IllegalArgumentException("World not found: " + worldName);
        }

        double x = toDouble(parameters.get("x"));
        double y = toDouble(parameters.get("y"));
        double z = toDouble(parameters.get("z"));
        return new Location(world, x, y, z);
    }

    private Map<String, Object> giveMainHandItem(Map<String, Object> parameters) {
        Player player = requireOnlinePlayer(parameters);
        String materialName = requireString(parameters, "material").toUpperCase(Locale.ROOT);
        Material material = Material.matchMaterial(materialName);

        if (material == null) {
            throw new IllegalArgumentException("Unknown material: " + materialName);
        }

        int amount = parameters.get("amount") instanceof Number number ? number.intValue() : 1;
        ItemStack stack = new ItemStack(material, amount);
        if (parameters.get("displayName") instanceof String displayName) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(displayName);
                stack.setItemMeta(meta);
            }
        }

        setMainHandItemCompat(player, stack);
        return Map.of("material", material.name(), "amount", amount);
    }

    @SuppressWarnings("deprecation")
    private static void setMainHandItemCompat(Player player, ItemStack stack) {
        try {
            player.getInventory().setItemInMainHand(stack);
        } catch (NoSuchMethodError legacy18) {
            player.getInventory().setItemInHand(stack);
        }
    }

    private Map<String, Object> applyPotionEffect(Map<String, Object> parameters) {
        Player player = requireOnlinePlayer(parameters);
        String effectName = requireString(parameters, "effect").toUpperCase(Locale.ROOT);
        PotionEffectType effectType = PotionEffectType.getByName(effectName);

        if (effectType == null) {
            throw new IllegalArgumentException("Unknown potion effect: " + effectName);
        }

        int durationTicks = parameters.get("durationTicks") instanceof Number number ? number.intValue() : 200;
        int amplifier = parameters.get("amplifier") instanceof Number number ? number.intValue() : 0;
        player.addPotionEffect(new PotionEffect(effectType, durationTicks, amplifier));
        return Map.of("effect", effectType.getName(), "durationTicks", durationTicks);
    }

    @SuppressWarnings("deprecation")
    private Map<String, Object> triggerSignChange(Map<String, Object> parameters) {
        Player player = requireOnlinePlayer(parameters);
        String[] lines = new String[]{"", "", "", ""};
        if (parameters.get("lines") instanceof List<?> list) {
            for (int index = 0; index < Math.min(4, list.size()); index++) {
                lines[index] = String.valueOf(list.get(index));
            }
        }

        Block block = player.getLocation().getBlock();
        SignChangeEvent event = new SignChangeEvent(block, player, lines);
        Bukkit.getPluginManager().callEvent(event);
        return Map.of("cancelled", event.isCancelled(), "lines", Arrays.asList(event.getLines()));
    }

    private Map<String, Object> queryServerInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("name", Bukkit.getName());
        info.put("version", Bukkit.getVersion());
        info.put("bukkitVersion", Bukkit.getBukkitVersion());
        info.put("onlinePlayers", Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
        info.put("plugins", Arrays.stream(Bukkit.getPluginManager().getPlugins()).map(Plugin::getName).toList());
        return info;
    }

    private Path resolveSafeServerPath(String relativePath) {
        return BridgeProtocol.resolveSafeServerPath(Bukkit.getWorldContainer().toPath(), relativePath);
    }

    private Player requireOnlinePlayer(Map<String, Object> parameters) {
        String name = requireString(parameters, "player");
        Player player = Bukkit.getPlayerExact(name);
        if (player == null) {
            throw new IllegalStateException("Player is not online: " + name);
        }

        return player;
    }

    private static String requireString(Map<String, Object> parameters, String key) {
        return BridgeProtocol.requireString(parameters, key);
    }

    private static String requireStringAllowEmpty(Map<String, Object> parameters, String key) {
        return BridgeProtocol.requireStringAllowEmpty(parameters, key);
    }

    private static double toDouble(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }

        throw new IllegalArgumentException("Expected numeric coordinate, got: " + value);
    }

    private <T> T runOnServerThread(Callable<T> task) throws Exception {
        if (isFoliaServer()) {
            return runOnFoliaGlobalRegion(task);
        }

        if (Bukkit.isPrimaryThread()) {
            return task.call();
        }

        Future<T> future = Bukkit.getScheduler().callSyncMethod(this, task);
        return future.get(10, TimeUnit.SECONDS);
    }

    private static boolean isFoliaServer() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    private <T> T runOnFoliaGlobalRegion(Callable<T> task) throws Exception {
        CompletableFuture<T> future = new CompletableFuture<>();
        Object globalScheduler = Bukkit.class.getMethod("getGlobalRegionScheduler").invoke(null);
        Method executeMethod = globalScheduler.getClass().getMethod("run", Plugin.class, Consumer.class);
        Consumer<Object> runner = ignored -> {
            try {
                future.complete(task.call());
            } catch (Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        };

        executeMethod.invoke(globalScheduler, this, runner);
        return future.get(10, TimeUnit.SECONDS);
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
