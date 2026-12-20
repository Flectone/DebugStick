package net.flectone.debugstick.minecraft.inmemory;

import com.github.retrooper.packetevents.event.EventManager;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.PacketSide;
import com.github.retrooper.packetevents.protocol.chat.ChatType;
import com.github.retrooper.packetevents.protocol.chat.ChatTypes;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessageLegacy;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_16;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerConfigurationEnd;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerDisconnect;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerLoginSuccess;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatCommand;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatCommandUnsigned;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatMessage;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientSettings;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.flectone.debugstick.common.ClientOptions;
import net.flectone.debugstick.common.GameVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ServerLogWatcher;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.ServerStatus;
import net.flectone.debugstick.common.TestClient;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.common.bridge.ServerBridge;
import net.flectone.debugstick.minecraft.MinecraftClient;
import net.flectone.debugstick.minecraft.MinecraftVersion;
import net.flectone.debugstick.minecraft.PacketEncoder;
import net.flectone.debugstick.minecraft.PacketEventAdapters;
import net.flectone.debugstick.minecraft.RawPacketFrame;
import net.flectone.debugstick.minecraft.StandalonePacketEvents;
import net.flectone.debugstick.minecraft.VarIntCodec;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Pure-JVM in-memory Minecraft test server powered by Netty {@link io.netty.channel.embedded.EmbeddedChannel}
 * and PacketEventsModern.
 *
 * <p>Starts in milliseconds with zero external JARs or child JVMs, while still running real
 * PacketEventsModern byte-level serialization and deserialization for any {@code ServerVersion} (1.8.8–latest).
 */
@NullMarked
public final class InMemoryMinecraftServer implements TestServer {

    private final MinecraftVersion version;
    private final ClientVersion clientVersion;
    private final ServerLogWatcher logWatcher = new ServerLogWatcher();
    private final AtomicInteger entityIdGenerator = new AtomicInteger(100);
    private final AtomicInteger teleportIdGenerator = new AtomicInteger(1);

    private final Map<String, InMemoryPlayer> playersByName = new ConcurrentHashMap<>();
    private final Map<String, Component> bannedPlayers = new ConcurrentHashMap<>();
    private final Map<String, String> virtualFiles = new ConcurrentHashMap<>();
    private final Map<PacketTypeCommon, List<BiConsumer<InMemoryPlayer, RawPacketFrame>>> packetListeners = new ConcurrentHashMap<>();
    private final List<BiConsumer<InMemoryPlayer, String>> chatHandlers = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<InMemoryPlayer, String>> commandHandlers = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<InMemoryPlayer, List<String>>> signHandlers = new CopyOnWriteArrayList<>();
    private final Map<String, BiConsumer<InMemoryPlayer, Map<String, Object>>> customBridgeHandlers = new ConcurrentHashMap<>();
    private final EventManager eventManager = new EventManager();
    private volatile boolean hasPacketEventsListeners;

    private volatile String motd = "DebugStick In-Memory Server";
    private final ServerBridge nativeBridge = new InMemoryServerBridge();

    public InMemoryMinecraftServer(ServerSpec spec, StandalonePacketEvents packetEvents) {
        packetEvents.ensureInitialized();
        if (!(spec.version() instanceof MinecraftVersion minecraftVersion)) {
            throw new IllegalArgumentException("InMemoryMinecraftServer requires a MinecraftVersion");
        }

        this.version = minecraftVersion;
        this.clientVersion = minecraftVersion.clientVersion();
        String configuredMotd = spec.serverProperties().get("motd");
        if (configuredMotd != null) {
            this.motd = configuredMotd;
        }
    }

    public void setMotd(String motd) {
        this.motd = motd;
    }

    public void banPlayer(String username, Component reason) {
        bannedPlayers.put(username.toLowerCase(Locale.ROOT), reason);
    }

    public void pardonPlayer(String username) {
        bannedPlayers.remove(username.toLowerCase(Locale.ROOT));
    }

    public @Nullable InMemoryPlayer player(String username) {
        return playersByName.get(username.toLowerCase(Locale.ROOT));
    }

    public Collection<InMemoryPlayer> onlinePlayers() {
        return List.copyOf(playersByName.values());
    }

    public EventManager eventManager() {
        return eventManager;
    }

    public PacketListenerCommon registerPacketListener(PacketListenerCommon listener) {
        hasPacketEventsListeners = true;
        return eventManager.registerListener(listener);
    }

    public PacketListenerCommon registerPacketListener(PacketListener listener, PacketListenerPriority priority) {
        hasPacketEventsListeners = true;
        return eventManager.registerListener(listener, priority);
    }

    public void unregisterPacketListener(PacketListenerCommon listener) {
        eventManager.unregisterListener(listener);
    }

    public void unregisterAllPacketListeners() {
        eventManager.unregisterAllListeners();
        hasPacketEventsListeners = false;
    }

    public void onClientPacket(PacketTypeCommon packetType, BiConsumer<InMemoryPlayer, RawPacketFrame> listener) {
        packetListeners.computeIfAbsent(packetType, unused -> new CopyOnWriteArrayList<>()).add(listener);
    }

    public void onChat(BiConsumer<InMemoryPlayer, String> handler) {
        chatHandlers.add(handler);
    }

    public void onCommand(BiConsumer<InMemoryPlayer, String> handler) {
        commandHandlers.add(handler);
    }

    public void onSignChange(BiConsumer<InMemoryPlayer, List<String>> handler) {
        signHandlers.add(handler);
    }

    public void sendPacket(String username, PacketWrapper<?> wrapper) {
        InMemoryPlayer player = requirePlayer(username);
        sendPacket(player, wrapper);
    }

    public void sendPacket(InMemoryPlayer player, PacketWrapper<?> wrapper) {
        PacketEncoder.EncodedPacket encoded = PacketEncoder.encode(player.channel().alloc(), clientVersion, wrapper);
        if (!hasPacketEventsListeners) {
            player.clientLink().deliverFromServer(encoded.buffer());
            return;
        }

        PacketTypeCommon packetType = wrapper.getPacketTypeData().getPacketType();
        if (packetType == null) {
            packetType = PacketType.getById(PacketSide.SERVER, player.serverUser().getConnectionState(), clientVersion, encoded.packetId());
        }

        if (packetType == null) {
            player.clientLink().deliverFromServer(encoded.buffer());
            return;
        }

        ByteBuf duplicate = encoded.buffer().duplicate();
        VarIntCodec.readVarInt(duplicate);
        ByteBuf payloadSlice = duplicate.slice();

        PacketEventAdapters.SendEvent sendEvent = new PacketEventAdapters.SendEvent(
                encoded.packetId(), packetType, version.serverVersion(),
                player.channel(), player.serverUser(), player, payloadSlice
        );
        eventManager.callEvent(sendEvent);

        if (sendEvent.isCancelled()) {
            encoded.buffer().release();
            return;
        }

        ByteBuf finalBuffer = encoded.buffer();
        if (sendEvent.needsReEncode() && sendEvent.getLastUsedWrapper() != null) {
            encoded.buffer().release();
            finalBuffer = PacketEncoder.encode(player.channel().alloc(), clientVersion, sendEvent.getLastUsedWrapper()).buffer();
        }

        player.clientLink().deliverFromServer(finalBuffer);
        if (sendEvent.hasPostTasks()) {
            for (Runnable postTask : sendEvent.getPostTasks()) {
                postTask.run();
            }
        }
    }

    public void sendPacketSilently(String username, PacketWrapper<?> wrapper) {
        sendPacketSilently(requirePlayer(username), wrapper);
    }

    public void sendPacketSilently(InMemoryPlayer player, PacketWrapper<?> wrapper) {
        PacketEncoder.EncodedPacket encoded = PacketEncoder.encode(player.channel().alloc(), clientVersion, wrapper);
        player.clientLink().deliverFromServer(encoded.buffer());
    }

    public void broadcastPacket(PacketWrapper<?> wrapper) {
        for (InMemoryPlayer player : playersByName.values()) {
            sendPacket(player, wrapper);
        }
    }

    public void broadcastPacketSilently(PacketWrapper<?> wrapper) {
        for (InMemoryPlayer player : playersByName.values()) {
            sendPacketSilently(player, wrapper);
        }
    }

    public void sendPacketInRange(String originUsername, double radius, PacketWrapper<?> wrapper) {
        InMemoryPlayer origin = requirePlayer(originUsername);
        for (InMemoryPlayer candidate : playersByName.values()) {
            if (origin.distanceTo(candidate) <= radius) {
                sendPacket(candidate, wrapper);
            }
        }
    }

    @Override
    public Platform platform() {
        return Platform.IN_MEMORY;
    }

    @Override
    public GameVersion version() {
        return version;
    }

    @Override
    public String host() {
        return "in-memory";
    }

    @Override
    public int port() {
        return 0;
    }

    @Override
    public ServerBridge nativeBridge() {
        return nativeBridge;
    }

    @Override
    public ServerLogWatcher logWatcher() {
        return logWatcher;
    }

    @Override
    public ServerStatus pingStatus() {
        return new ServerStatus(
                "DebugStick In-Memory " + version.releaseName(),
                version.protocolVersion(),
                playersByName.size(),
                100,
                motd,
                null,
                null,
                "{}",
                0L
        );
    }

    @Override
    public TestClient connectClient(String username) {
        return connectClient(username, builder -> {
        });
    }

    @Override
    public TestClient connectClient(String username, Consumer<ClientOptions.ClientOptionsBuilder> customizer) {
        ClientOptions.ClientOptionsBuilder builder = ClientOptions.forUsername(username);
        customizer.accept(builder);
        ClientOptions options = builder.build();

        MinecraftClient client = attachClient(options, false);
        client.awaitPlayReady();
        return client;
    }

    @Override
    public Component connectExpectingDisconnect(String username, Consumer<ClientOptions.ClientOptionsBuilder> customizer) {
        ClientOptions.ClientOptionsBuilder builder = ClientOptions.forUsername(username);
        customizer.accept(builder);
        ClientOptions options = builder.build();

        MinecraftClient client = attachClient(options, true);
        return client.awaitExpectedDisconnect();
    }

    private MinecraftClient attachClient(ClientOptions options, boolean expectDisconnect) {
        AtomicReference<ConnectionState> serverState = new AtomicReference<>(ConnectionState.HANDSHAKING);
        AtomicReference<@Nullable InMemoryPlayer> playerRef = new AtomicReference<>();
        AtomicReference<MinecraftClient.@Nullable InMemoryClientLink> linkRef = new AtomicReference<>();

        MinecraftClient.InMemoryClientLink link = MinecraftClient.createInMemory(
                clientVersion,
                options,
                serverboundBuffer -> handleServerboundPacket(options, serverState, playerRef, linkRef, serverboundBuffer)
        );
        linkRef.set(link);
        link.start();

        if (!expectDisconnect && playerRef.get() != null) {
            InMemoryPlayer joined = playerRef.get();
            playersByName.put(options.username().toLowerCase(Locale.ROOT), joined);
            broadcastPlayerJoinTabInfo(joined);
        }

        return link.client();
    }

    private void handleServerboundPacket(
            ClientOptions options,
            AtomicReference<ConnectionState> serverState,
            AtomicReference<@Nullable InMemoryPlayer> playerRef,
            AtomicReference<MinecraftClient.@Nullable InMemoryClientLink> linkRef,
            ByteBuf buffer
    ) {
        ConnectionState currentState = serverState.get();
        int packetId = VarIntCodec.readVarInt(buffer);
        byte[] payload = new byte[buffer.readableBytes()];
        buffer.readBytes(payload);

        PacketTypeCommon packetType = PacketType.getById(PacketSide.CLIENT, currentState, clientVersion, packetId);
        RawPacketFrame frame = new RawPacketFrame(currentState, clientVersion, packetId, packetType, payload);
        MinecraftClient.InMemoryClientLink link = linkRef.get();
        if (link == null) {
            return;
        }

        if (currentState == ConnectionState.HANDSHAKING) {
            serverState.set(ConnectionState.LOGIN);
            return;
        }

        if (currentState == ConnectionState.LOGIN) {
            if (packetType == PacketType.Login.Client.LOGIN_START) {
                Component banReason = bannedPlayers.get(options.username().toLowerCase(Locale.ROOT));
                if (banReason != null) {
                    deliverDirect(link, new WrapperLoginServerDisconnect(banReason));
                    return;
                }

                UUID uuid = options.resolvedUniqueId();
                UserProfile profile = new UserProfile(uuid, options.username());
                int entityId = entityIdGenerator.incrementAndGet();
                User serverUser = new User(link.channel(), ConnectionState.LOGIN, clientVersion, profile);
                serverUser.setEntityId(entityId);

                InMemoryPlayer player = new InMemoryPlayer(entityId, uuid, options.username(), link, serverUser);
                player.setLocale(options.locale());
                playerRef.set(player);

                deliverDirect(link, new WrapperLoginServerLoginSuccess(profile));

                if (!clientVersion.isNewerThanOrEquals(ClientVersion.V_1_20_2)) {
                    serverState.set(ConnectionState.PLAY);
                    serverUser.setConnectionState(ConnectionState.PLAY);
                    sendSyntheticJoinGame(link, entityId);
                }
            } else if (packetType == PacketType.Login.Client.LOGIN_SUCCESS_ACK) {
                serverState.set(ConnectionState.CONFIGURATION);
                InMemoryPlayer player = playerRef.get();
                if (player != null) {
                    player.serverUser().setConnectionState(ConnectionState.CONFIGURATION);
                }

                deliverDirect(link, new WrapperConfigServerConfigurationEnd());
            }
            return;
        }

        if (currentState == ConnectionState.CONFIGURATION) {
            if (packetType == PacketType.Configuration.Client.CONFIGURATION_END_ACK) {
                serverState.set(ConnectionState.PLAY);
                InMemoryPlayer player = playerRef.get();
                if (player != null) {
                    player.serverUser().setConnectionState(ConnectionState.PLAY);
                    sendSyntheticJoinGame(link, player.entityId());
                }
            }
            return;
        }

        InMemoryPlayer player = playerRef.get();
        if (player == null || packetType == null) {
            return;
        }

        dispatchPlayServerbound(player, packetType, frame);
    }

    private void dispatchPlayServerbound(InMemoryPlayer player, PacketTypeCommon packetType, RawPacketFrame frame) {
        RawPacketFrame effectiveFrame = frame;
        if (hasPacketEventsListeners) {
            ByteBuf payloadBuf = Unpooled.wrappedBuffer(frame.payloadBytes());
            try {
                PacketEventAdapters.ReceiveEvent receiveEvent = new PacketEventAdapters.ReceiveEvent(
                        frame.packetId(), packetType, version.serverVersion(),
                        player.channel(), player.serverUser(), player, payloadBuf
                );
                eventManager.callEvent(receiveEvent);

                if (receiveEvent.isCancelled()) {
                    return;
                }

                if (receiveEvent.needsReEncode() && receiveEvent.getLastUsedWrapper() != null) {
                    PacketEncoder.EncodedPacket reEncoded = PacketEncoder.encode(
                            player.channel().alloc(), clientVersion, receiveEvent.getLastUsedWrapper()
                    );
                    try {
                        int reEncodedId = VarIntCodec.readVarInt(reEncoded.buffer());
                        byte[] newPayload = new byte[reEncoded.buffer().readableBytes()];
                        reEncoded.buffer().readBytes(newPayload);
                        effectiveFrame = new RawPacketFrame(frame.connectionState(), clientVersion, reEncodedId, packetType, newPayload);
                    } finally {
                        reEncoded.buffer().release();
                    }
                }

                if (receiveEvent.hasPostTasks()) {
                    for (Runnable postTask : receiveEvent.getPostTasks()) {
                        postTask.run();
                    }
                }
            } finally {
                payloadBuf.release();
            }
        }

        if (packetType == PacketType.Play.Client.CHAT_MESSAGE) {
            WrapperPlayClientChatMessage chat = effectiveFrame.decodeServerbound(player.serverUser(), player.channel(), WrapperPlayClientChatMessage::new);
            handleChat(player, chat.getMessage());
        } else if (packetType == PacketType.Play.Client.CHAT_COMMAND_UNSIGNED) {
            WrapperPlayClientChatCommandUnsigned command = effectiveFrame.decodeServerbound(player.serverUser(), player.channel(), WrapperPlayClientChatCommandUnsigned::new);
            handleCommand(player, command.getCommand());
        } else if (packetType == PacketType.Play.Client.CHAT_COMMAND) {
            WrapperPlayClientChatCommand command = effectiveFrame.decodeServerbound(player.serverUser(), player.channel(), WrapperPlayClientChatCommand::new);
            handleCommand(player, command.getCommand());
        } else if (packetType == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
            WrapperPlayClientPlayerPositionAndRotation move = effectiveFrame.decodeServerbound(
                    player.serverUser(), player.channel(), WrapperPlayClientPlayerPositionAndRotation::new);
            player.setPosition(null, move.getPosition().getX(), move.getPosition().getY(), move.getPosition().getZ());
        } else if (packetType == PacketType.Play.Client.CLIENT_SETTINGS) {
            WrapperPlayClientSettings settings = effectiveFrame.decodeServerbound(player.serverUser(), player.channel(), WrapperPlayClientSettings::new);
            player.setLocale(settings.getLocale());
        }

        List<BiConsumer<InMemoryPlayer, RawPacketFrame>> listeners = packetListeners.get(packetType);
        if (listeners != null) {
            for (BiConsumer<InMemoryPlayer, RawPacketFrame> listener : listeners) {
                listener.accept(player, effectiveFrame);
            }
        }
    }

    private void handleChat(InMemoryPlayer sender, String message) {
        if (!chatHandlers.isEmpty()) {
            for (BiConsumer<InMemoryPlayer, String> handler : chatHandlers) {
                handler.accept(sender, message);
            }
            return;
        }

        broadcastPacket(createSystemChatPacket(Component.text("<" + sender.username() + "> " + message), false));
    }

    private PacketWrapper<?> createSystemChatPacket(Component component, boolean overlay) {
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19)) {
            return new WrapperPlayServerSystemChatMessage(overlay, component);
        }

        ChatType chatType = overlay ? ChatTypes.GAME_INFO : ChatTypes.SYSTEM;
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_16)) {
            return new WrapperPlayServerChatMessage(new ChatMessage_v1_16(component, chatType, new UUID(0L, 0L)));
        }

        return new WrapperPlayServerChatMessage(new ChatMessageLegacy(component, chatType));
    }

    private void handleCommand(InMemoryPlayer sender, String command) {
        for (BiConsumer<InMemoryPlayer, String> handler : commandHandlers) {
            handler.accept(sender, command);
        }
    }

    private void broadcastPlayerJoinTabInfo(InMemoryPlayer joined) {
        if (!clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19_3)) {
            WrapperPlayServerPlayerInfo.PlayerData joinedData = new WrapperPlayServerPlayerInfo.PlayerData(
                    Component.text(joined.username()),
                    new UserProfile(joined.uniqueId(), joined.username()),
                    joined.gameMode(),
                    0
            );
            broadcastPacket(new WrapperPlayServerPlayerInfo(WrapperPlayServerPlayerInfo.Action.ADD_PLAYER, joinedData));

            for (InMemoryPlayer existing : playersByName.values()) {
                if (!existing.uniqueId().equals(joined.uniqueId())) {
                    WrapperPlayServerPlayerInfo.PlayerData existingData = new WrapperPlayServerPlayerInfo.PlayerData(
                            Component.text(existing.username()),
                            new UserProfile(existing.uniqueId(), existing.username()),
                            existing.gameMode(),
                            0
                    );
                    sendPacket(joined, new WrapperPlayServerPlayerInfo(WrapperPlayServerPlayerInfo.Action.ADD_PLAYER, existingData));
                }
            }
            return;
        }

        EnumSet<WrapperPlayServerPlayerInfoUpdate.Action> actions = EnumSet.of(
                WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED,
                WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_DISPLAY_NAME
        );

        WrapperPlayServerPlayerInfoUpdate.PlayerInfo joinedInfo = new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                new UserProfile(joined.uniqueId(), joined.username()),
                true, 0, joined.gameMode(), Component.text(joined.username()), null
        );
        broadcastPacket(new WrapperPlayServerPlayerInfoUpdate(actions, List.of(joinedInfo)));

        for (InMemoryPlayer existing : playersByName.values()) {
            if (!existing.uniqueId().equals(joined.uniqueId())) {
                WrapperPlayServerPlayerInfoUpdate.PlayerInfo existingInfo = new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                        new UserProfile(existing.uniqueId(), existing.username()),
                        true, 0, existing.gameMode(), Component.text(existing.username()), null
                );
                sendPacket(joined, new WrapperPlayServerPlayerInfoUpdate(actions, List.of(existingInfo)));
            }
        }
    }

    private void sendSyntheticJoinGame(MinecraftClient.InMemoryClientLink link, int entityId) {
        int packetId = PacketType.Play.Server.JOIN_GAME.getId(clientVersion);
        ByteBuf buffer = Unpooled.buffer();
        VarIntCodec.writeVarInt(buffer, packetId);
        buffer.writeInt(entityId);
        link.deliverFromServer(buffer);
    }

    private void deliverDirect(MinecraftClient.InMemoryClientLink link, PacketWrapper<?> wrapper) {
        PacketEncoder.EncodedPacket encoded = PacketEncoder.encode(link.channel().alloc(), clientVersion, wrapper);
        link.deliverFromServer(encoded.buffer());
    }

    private InMemoryPlayer requirePlayer(String username) {
        InMemoryPlayer player = playersByName.get(username.toLowerCase(Locale.ROOT));
        if (player == null) {
            throw new IllegalStateException("In-memory player is not online: " + username);
        }

        return player;
    }

    @Override
    public List<TestClient> connectedClients() {
        return playersByName.values().stream().map(player -> (TestClient) player.client()).toList();
    }

    @Override
    public void disconnectAllClients() {
        List<UUID> removedIds = playersByName.values().stream().map(InMemoryPlayer::uniqueId).toList();
        for (InMemoryPlayer player : playersByName.values()) {
            try {
                player.client().disconnect();
            } catch (Exception ignored) {
            }
        }

        playersByName.clear();
        if (!removedIds.isEmpty() && clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19_3)) {
            // Remaining state cleanly cleared
            new WrapperPlayServerPlayerInfoRemove(removedIds);
        }
    }

    @Override
    public void close() {
        disconnectAllClients();
    }

    private final class InMemoryServerBridge implements ServerBridge {

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public void executeConsoleCommand(String command) {
            String trimmed = command.trim();
            if (trimmed.startsWith("ban ")) {
                String[] parts = trimmed.split("\\s+", 3);
                String target = parts[1];
                String reason = parts.length >= 3 ? parts[2] : "Banned by operator";
                banPlayer(target, Component.text(reason));
            } else if (trimmed.startsWith("pardon ")) {
                pardonPlayer(trimmed.substring("pardon ".length()).trim());
            } else if (trimmed.startsWith("say ")) {
                broadcastPacket(createSystemChatPacket(Component.text("[Server] " + trimmed.substring(4)), false));
            }
        }

        @Override
        public void grantPermission(String playerName, String permission) {
            requirePlayer(playerName).grantPermission(permission);
        }

        @Override
        public void revokePermission(String playerName, String permission) {
            requirePlayer(playerName).revokePermission(permission);
        }

        @Override
        public boolean hasPermission(String playerName, String permission) {
            return requirePlayer(playerName).hasPermission(permission);
        }

        @Override
        public void setOperator(String playerName, boolean operator) {
            requirePlayer(playerName).setOperator(operator);
        }

        @Override
        public void teleportPlayer(String playerName, @Nullable String worldName, double x, double y, double z) {
            InMemoryPlayer player = requirePlayer(playerName);
            player.setPosition(worldName, x, y, z);

            WrapperPlayServerPlayerPositionAndLook packet = new WrapperPlayServerPlayerPositionAndLook(
                    x, y, z, 0f, 0f, (byte) 0, teleportIdGenerator.incrementAndGet(), false
            );
            sendPacket(player, packet);
        }

        @Override
        public void giveMainHandItem(String playerName, String materialName, int amount, @Nullable String displayName) {
            requirePlayer(playerName).setMainHandItem(materialName, displayName);
        }

        @Override
        public void setGameMode(String playerName, String gameModeName) {
            requirePlayer(playerName).setGameMode(GameMode.valueOf(gameModeName.toUpperCase(Locale.ROOT)));
        }

        @Override
        public void applyPotionEffect(String playerName, String effectType, int durationTicks, int amplifier) {
            requirePlayer(playerName).addPotionEffect(effectType, durationTicks);
        }

        @Override
        public void clearPotionEffects(String playerName) {
            requirePlayer(playerName).clearPotionEffects();
        }

        @Override
        public void killPlayer(String playerName) {
            InMemoryPlayer player = requirePlayer(playerName);
            broadcastPacket(createSystemChatPacket(Component.text(player.username() + " died"), false));
        }

        @Override
        public void triggerSignChange(String playerName, List<String> lines) {
            InMemoryPlayer player = requirePlayer(playerName);
            for (BiConsumer<InMemoryPlayer, List<String>> handler : signHandlers) {
                handler.accept(player, lines);
            }
        }

        @Override
        public String readServerFile(String relativePath) {
            String content = virtualFiles.get(relativePath);
            if (content == null) {
                throw new IllegalArgumentException("Virtual file not found: " + relativePath);
            }

            return content;
        }

        @Override
        public void writeServerFile(String relativePath, String content) {
            virtualFiles.put(relativePath, content);
        }

        @Override
        public Map<String, Object> queryServerInfo() {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("name", "DebugStick-InMemory");
            info.put("version", version.releaseName());
            info.put("onlinePlayers", playersByName.values().stream().map(InMemoryPlayer::username).toList());
            return info;
        }

        @Override
        public Map<String, Object> executeCustomAction(String action, Map<String, Object> parameters) {
            BiConsumer<InMemoryPlayer, Map<String, Object>> handler = customBridgeHandlers.get(action);
            if (handler == null) {
                throw new IllegalArgumentException("Unknown custom in-memory bridge action: " + action);
            }

            String playerName = String.valueOf(parameters.get("player"));
            handler.accept(requirePlayer(playerName), parameters);
            return Map.of("ok", true);
        }

    }

}
