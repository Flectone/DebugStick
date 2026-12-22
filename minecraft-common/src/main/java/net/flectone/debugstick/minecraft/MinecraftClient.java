package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.PacketSide;
import com.github.retrooper.packetevents.protocol.chat.ChatTypes;
import com.github.retrooper.packetevents.protocol.chat.LastSeenMessages;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_19;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_19_1;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_19_3;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.nbt.NBT;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.protocol.player.HumanoidArm;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.util.crypto.MessageSignData;
import com.github.retrooper.packetevents.util.crypto.SaltSignature;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.common.client.WrapperCommonClientSettings;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientAcceptCodeOfConduct;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientConfigurationEndAck;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientCookieResponse;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientKeepAlive;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientPong;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientSelectKnownPacks;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientSettings;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerCookieRequest;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerDisconnect;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerKeepAlive;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerPing;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerSelectKnownPacks;
import com.github.retrooper.packetevents.wrapper.handshaking.client.WrapperHandshakingClientHandshake;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientCookieResponse;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientLoginStart;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientLoginSuccessAck;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientPluginResponse;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerCookieRequest;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerDisconnect;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerLoginSuccess;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerPluginRequest;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerSetCompression;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAnimation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatCommand;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatCommandUnsigned;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatMessage;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClientTickEnd;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientConfigurationAck;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCookieResponse;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCustomClickAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientEntityAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientKeepAlive;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientNameItem;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerLoaded;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPong;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientResourcePackStatus;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientSettings;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTabComplete;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientUpdateSign;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientUseItem;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerActionBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBossBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCookieRequest;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisconnect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisguisedChat;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntitySoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerKeepAlive;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPing;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerListHeaderAndFooter;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleSubtitle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleText;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerShowDialog;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import net.flectone.debugstick.common.ChatMessage;
import net.flectone.debugstick.common.ClientOptions;
import net.flectone.debugstick.common.PacketDirection;
import net.flectone.debugstick.common.PacketRecorder;
import net.flectone.debugstick.common.TestClient;
import net.flectone.debugstick.minecraft.state.BossBarState;
import net.flectone.debugstick.minecraft.state.ClientState;
import net.flectone.debugstick.minecraft.state.CommandState;
import net.flectone.debugstick.minecraft.state.DialogState;
import net.flectone.debugstick.minecraft.state.EntityTracker;
import net.flectone.debugstick.minecraft.state.InventoryState;
import net.flectone.debugstick.minecraft.state.ParticleState;
import net.flectone.debugstick.minecraft.state.PluginMessageState;
import net.flectone.debugstick.minecraft.state.ResourcePackState;
import net.flectone.debugstick.minecraft.state.ScoreboardState;
import net.flectone.debugstick.minecraft.state.ServerLinksState;
import net.flectone.debugstick.minecraft.state.SoundState;
import net.flectone.debugstick.minecraft.state.TabListState;
import net.flectone.debugstick.minecraft.state.TitleState;
import net.flectone.debugstick.minecraft.state.ToastState;
import net.flectone.debugstick.minecraft.state.WorldState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure-Java headless Minecraft client built on Netty and PacketEventsModern.
 *
 * <p>Works identically over real TCP sockets (Paper, Fabric, Velocity, etc.) and over in-memory
 * Netty {@link EmbeddedChannel} pipes ({@link net.flectone.debugstick.minecraft.inmemory.InMemoryMinecraftServer}),
 * recording 100% of wire packets and maintaining a live {@link ClientState} mirror.
 */
@NullMarked
public final class MinecraftClient implements TestClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(MinecraftClient.class);

    private final ClientOptions options;
    private final ClientVersion clientVersion;
    private final PacketRecorder recorder;
    private final ClientState clientState = new ClientState();
    private final CompletableFuture<Void> playReadyFuture = new CompletableFuture<>();
    private final CompletableFuture<Component> disconnectFuture = new CompletableFuture<>();
    private final AtomicReference<ConnectionState> connectionState = new AtomicReference<>(ConnectionState.HANDSHAKING);
    private final AtomicInteger tabCompleteTransactionId = new AtomicInteger(1);
    private final AtomicInteger actionSequence = new AtomicInteger(1);
    private final AtomicInteger joinCount = new AtomicInteger(0);
    private final Object joinLock = new Object();

    private volatile @Nullable Channel channel;
    private volatile @Nullable User user;
    private volatile UUID resolvedUniqueId;
    private volatile int entityId = -1;
    private volatile boolean playerLoadedSent;
    private volatile double x;
    private volatile double y;
    private volatile double z;
    private volatile float yaw;
    private volatile float pitch;

    private MinecraftClient(ClientOptions options, ClientVersion clientVersion) {
        this.options = options;
        this.clientVersion = clientVersion;
        this.recorder = new PacketRecorder(options.username());
        this.resolvedUniqueId = options.resolvedUniqueId();
    }

    public static MinecraftClient connect(
            EventLoopGroup eventLoopGroup,
            String host,
            int port,
            ClientVersion clientVersion,
            ClientOptions options
    ) {
        StandalonePacketEvents.initialize();
        MinecraftClient client = new MinecraftClient(options, clientVersion);
        client.openTcpConnection(eventLoopGroup, host, port, false);
        return client;
    }

    public static Component connectExpectingDisconnect(
            EventLoopGroup eventLoopGroup,
            String host,
            int port,
            ClientVersion clientVersion,
            ClientOptions options
    ) {
        StandalonePacketEvents.initialize();
        MinecraftClient client = new MinecraftClient(options, clientVersion);
        try {
            client.openTcpConnection(eventLoopGroup, host, port, true);
            return client.disconnectFuture.get(options.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (AssertionError error) {
            throw error;
        } catch (Exception exception) {
            throw new AssertionError("Expected disconnect for client '" + options.username() + "' but failed: " + exception.getMessage(), exception);
        } finally {
            client.disconnect();
        }
    }

    /**
     * Connects this client to an in-memory Netty {@link EmbeddedChannel} without opening a TCP socket.
     */
    public static InMemoryClientLink createInMemory(
            ClientVersion clientVersion,
            ClientOptions options,
            Consumer<ByteBuf> serverboundSink
    ) {
        StandalonePacketEvents.initialize();
        MinecraftClient client = new MinecraftClient(options, clientVersion);
        EmbeddedChannel embeddedChannel = new EmbeddedChannel(
                new ChannelOutboundHandlerAdapter() {
                    @Override
                    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
                        if (message instanceof ByteBuf buffer) {
                            try {
                                serverboundSink.accept(buffer);
                                promise.setSuccess();
                            } catch (Throwable throwable) {
                                promise.setFailure(throwable);
                            } finally {
                                if (buffer.refCnt() > 0) {
                                    buffer.release();
                                }
                            }
                            return;
                        }

                        context.write(message, promise);
                    }
                }
        );
        client.channel = embeddedChannel;
        return new InMemoryClientLink(client, embeddedChannel);
    }

    public void awaitPlayReady() {
        try {
            playReadyFuture.get(options.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            disconnect();
            throw new RuntimeException("In-memory client '" + options.username() + "' failed to reach PLAY state", exception);
        }
    }

    public Component awaitExpectedDisconnect() {
        try {
            CompletableFuture.anyOf(playReadyFuture.exceptionally(ignored -> null), disconnectFuture)
                    .get(options.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
            if (!disconnectFuture.isDone()) {
                throw new AssertionError("Expected client '" + options.username() + "' to be disconnected, but it entered PLAY state");
            }

            return disconnectFuture.get(options.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (AssertionError error) {
            throw error;
        } catch (Exception exception) {
            throw new AssertionError("Expected disconnect for client '" + options.username() + "' but failed", exception);
        } finally {
            disconnect();
        }
    }

    private void openTcpConnection(EventLoopGroup eventLoopGroup, String host, int port, boolean expectDisconnect) {
        Bootstrap bootstrap = new Bootstrap()
                .group(eventLoopGroup)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) Math.min(options.connectTimeout().toMillis(), Integer.MAX_VALUE))
                .option(ChannelOption.TCP_NODELAY, true)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel socketChannel) {
                        socketChannel.pipeline().addLast("frame-decoder", new VarIntFrameDecoder());
                        socketChannel.pipeline().addLast("frame-encoder", new VarIntFrameEncoder());
                        socketChannel.pipeline().addLast("minecraft-handler", new ClientChannelHandler(host, port));
                    }
                });

        try {
            this.channel = bootstrap.connect(host, port).sync().channel();
            if (expectDisconnect) {
                CompletableFuture.anyOf(playReadyFuture.exceptionally(ignored -> null), disconnectFuture)
                        .get(options.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
                if (!disconnectFuture.isDone()) {
                    throw new AssertionError("Expected client '" + options.username() + "' to be disconnected, but it entered PLAY state");
                }

                return;
            }

            playReadyFuture.get(options.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (AssertionError error) {
            disconnect();
            throw error;
        } catch (Exception exception) {
            disconnect();
            throw new RuntimeException(
                    "Failed to connect client '" + options.username() + "' to " + host + ":" + port
                            + " (version=" + clientVersion + ", state=" + connectionState.get() + ")",
                    exception
            );
        }
    }

    @Override
    public String username() {
        return options.username();
    }

    @Override
    public UUID uniqueId() {
        return resolvedUniqueId;
    }

    @Override
    public boolean isConnected() {
        Channel activeChannel = this.channel;
        return activeChannel != null && activeChannel.isActive();
    }

    public ClientVersion clientVersion() {
        return clientVersion;
    }

    public ConnectionState connectionState() {
        return connectionState.get();
    }

    public int entityId() {
        return entityId;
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

    public ClientState state() {
        return clientState;
    }

    public EntityTracker entities() {
        return clientState.entities();
    }

    public TabListState tabList() {
        return clientState.tabList();
    }

    public ScoreboardState scoreboard() {
        return clientState.scoreboard();
    }

    public InventoryState inventory() {
        return clientState.inventory();
    }

    public BossBarState bossBars() {
        return clientState.bossBars();
    }

    public TitleState titles() {
        return clientState.titles();
    }

    public SoundState sounds() {
        return clientState.sounds();
    }

    public ParticleState particles() {
        return clientState.particles();
    }

    public CommandState commands() {
        return clientState.commands();
    }

    public PluginMessageState pluginMessages() {
        return clientState.pluginMessages();
    }

    public ToastState toasts() {
        return clientState.toasts();
    }

    public ResourcePackState resourcePacks() {
        return clientState.resourcePacks();
    }

    public DialogState dialogs() {
        return clientState.dialogs();
    }

    public ServerLinksState serverLinks() {
        return clientState.serverLinks();
    }

    public WorldState world() {
        return clientState.world();
    }

    public int joinCount() {
        return joinCount.get();
    }

    public void awaitNextJoin(int previousJoinCount, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        synchronized (joinLock) {
            while (joinCount.get() <= previousJoinCount) {
                long remainingMs = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()));
                if (System.nanoTime() >= deadline) {
                    throw new AssertionError(
                            "Timed out after " + timeout.toMillis() + "ms waiting for client '" + username()
                                    + "' to receive next JOIN_GAME (joinCount=" + joinCount.get() + ")"
                    );
                }

                try {
                    joinLock.wait(remainingMs);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("Interrupted while waiting for server switch of '" + username() + "'", exception);
                }
            }
        }
    }

    @Override
    public long mark() {
        return recorder.mark();
    }

    @Override
    public PacketRecorder recorder() {
        return recorder;
    }

    @Override
    public void sendChat(String message) {
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19_3)) {
            MessageSignData signData = new MessageSignData(new SaltSignature(0L, new byte[0]), Instant.now());
            LastSeenMessages.Update lastSeen = new LastSeenMessages.Update(0, new BitSet(20));
            sendPacket(new WrapperPlayClientChatMessage(message, signData, lastSeen), "chat=\"" + message + "\"");
        } else if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19_1)) {
            MessageSignData signData = new MessageSignData(new SaltSignature(0L, new byte[0]), Instant.now());
            LastSeenMessages.LegacyUpdate legacy = new LastSeenMessages.LegacyUpdate(new LastSeenMessages(List.of()), null);
            sendPacket(new WrapperPlayClientChatMessage(message, signData, legacy), "chat=\"" + message + "\"");
        } else if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19)) {
            MessageSignData signData = new MessageSignData(new SaltSignature(0L, new byte[0]), Instant.now());
            sendPacket(new WrapperPlayClientChatMessage(message, signData, (LastSeenMessages.Update) null), "chat=\"" + message + "\"");
        } else {
            sendPacket(new WrapperPlayClientChatMessage(message, null, (LastSeenMessages.Update) null), "chat=\"" + message + "\"");
        }
    }

    @Override
    public void sendCommand(String command) {
        String normalizedCommand = command.startsWith("/") ? command.substring(1) : command;
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_20_5)) {
            sendPacket(new WrapperPlayClientChatCommandUnsigned(normalizedCommand), "command=\"/" + normalizedCommand + "\"");
        } else if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19_3)) {
            MessageSignData signData = new MessageSignData(new SaltSignature(0L, new byte[0]), Instant.now());
            LastSeenMessages.Update lastSeen = new LastSeenMessages.Update(0, new BitSet(20));
            sendPacket(new WrapperPlayClientChatCommand(normalizedCommand, signData, List.of(), lastSeen), "command=\"/" + normalizedCommand + "\"");
        } else if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_19_1)) {
            MessageSignData signData = new MessageSignData(new SaltSignature(0L, new byte[0]), Instant.now());
            LastSeenMessages.LegacyUpdate legacy = new LastSeenMessages.LegacyUpdate(new LastSeenMessages(List.of()), null);
            sendPacket(new WrapperPlayClientChatCommand(normalizedCommand, signData, List.of(), legacy), "command=\"/" + normalizedCommand + "\"");
        } else {
            sendChat("/" + normalizedCommand);
        }
    }

    public void moveTo(double targetX, double targetY, double targetZ) {
        moveTo(targetX, targetY, targetZ, yaw, pitch, true);
    }

    public void moveTo(double targetX, double targetY, double targetZ, float targetYaw, float targetPitch, boolean onGround) {
        this.x = targetX;
        this.y = targetY;
        this.z = targetZ;
        this.yaw = targetYaw;
        this.pitch = targetPitch;
        sendPacket(
                new WrapperPlayClientPlayerPositionAndRotation(new Vector3d(targetX, targetY, targetZ), targetYaw, targetPitch, onGround),
                String.format("move=(%.1f, %.1f, %.1f)", targetX, targetY, targetZ)
        );
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_21_2)) {
            sendPacket(new WrapperPlayClientClientTickEnd(), "tick-end");
        }
    }

    public void setSneaking(boolean sneaking) {
        WrapperPlayClientEntityAction.Action action = sneaking
                ? WrapperPlayClientEntityAction.Action.START_SNEAKING
                : WrapperPlayClientEntityAction.Action.STOP_SNEAKING;
        sendPacket(new WrapperPlayClientEntityAction(entityId, action, 0), "sneaking=" + sneaking);
    }

    public void clickWindowSlot(int windowId, int slot, int button) {
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_21_5)) {
            sendPacket(
                    new WrapperPlayClientClickWindow(windowId, 0, slot, button, WrapperPlayClientClickWindow.WindowClickType.PICKUP, Map.of(), null),
                    "clickWindow id=" + windowId + " slot=" + slot
            );
        } else {
            sendPacket(
                    new WrapperPlayClientClickWindow(windowId, Optional.of(0), slot, button, Optional.of(0), WrapperPlayClientClickWindow.WindowClickType.PICKUP, Optional.of(Map.of()), ItemStack.EMPTY),
                    "clickWindow id=" + windowId + " slot=" + slot
            );
        }
    }

    public void closeWindow(int windowId) {
        sendPacket(new WrapperPlayClientCloseWindow(windowId), "closeWindow id=" + windowId);
    }

    public void sendCustomClickAction(ResourceLocation actionId, @Nullable NBT payload) {
        sendPacket(new WrapperPlayClientCustomClickAction(actionId, payload), "customClick=" + actionId);
    }

    public void interactEntity(int targetEntityId, boolean sneaking) {
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_26_1)) {
            sendPacket(new WrapperPlayClientInteractEntity(targetEntityId, InteractionHand.MAIN_HAND, Vector3d.zero(), sneaking), "interactEntity=" + targetEntityId);
        } else {
            // Vanilla Minecraft right-click sends INTERACT_AT (with target offset) followed by INTERACT
            sendPacket(new WrapperPlayClientInteractEntity(targetEntityId, WrapperPlayClientInteractEntity.InteractAction.INTERACT_AT, InteractionHand.MAIN_HAND, Optional.of(new Vector3f(0f, 1f, 0f)), Optional.of(sneaking)), "interactEntityAt=" + targetEntityId);
            sendPacket(new WrapperPlayClientInteractEntity(targetEntityId, WrapperPlayClientInteractEntity.InteractAction.INTERACT, InteractionHand.MAIN_HAND, Optional.empty(), Optional.of(sneaking)), "interactEntity=" + targetEntityId);
        }
    }

    public void updateLocale(String locale) {
        WrapperPlayClientSettings settings = new WrapperPlayClientSettings(
                locale, options.viewDistance(), WrapperCommonClientSettings.ChatVisibility.FULL,
                true, (byte) 0x7F, HumanoidArm.RIGHT, false, true, WrapperCommonClientSettings.ParticleStatus.ALL
        );
        sendPacket(settings, "locale=" + locale);
    }

    public int requestTabComplete(String input) {
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_13)) {
            int transactionId = tabCompleteTransactionId.getAndIncrement();
            sendPacket(new WrapperPlayClientTabComplete(transactionId, input, null), "tabComplete=\"" + input + "\"");
            return transactionId;
        }

        sendPacket(new WrapperPlayClientTabComplete(input, false, null), "tabComplete=\"" + input + "\"");
        return -1;
    }

    public void sendPluginMessage(String channelName, byte[] data) {
        sendPacket(new WrapperPlayClientPluginMessage(channelName, data), "pluginMessage=" + channelName + " (" + data.length + "B)");
    }

    public void selectHotbarSlot(int slot) {
        sendPacket(new WrapperPlayClientHeldItemChange(slot), "hotbarSlot=" + slot);
    }

    public void swingArm(InteractionHand hand) {
        sendPacket(new WrapperPlayClientAnimation(hand), "swing=" + hand);
    }

    public void useItem(InteractionHand hand) {
        sendPacket(new WrapperPlayClientUseItem(hand, actionSequence.getAndIncrement(), yaw, pitch), "useItem=" + hand);
    }

    public void placeBlock(Vector3i blockPosition, BlockFace face, InteractionHand hand) {
        sendPacket(
                new WrapperPlayClientPlayerBlockPlacement(
                        hand, blockPosition, face, new Vector3f(0.5f, 0.5f, 0.5f),
                        ItemStack.EMPTY, false, false, actionSequence.getAndIncrement()
                ),
                "placeBlock=" + blockPosition
        );
    }

    public void digBlock(DiggingAction action, Vector3i blockPosition, BlockFace face) {
        sendPacket(
                new WrapperPlayClientPlayerDigging(action, blockPosition, face, actionSequence.getAndIncrement()),
                "digBlock=" + action + "@" + blockPosition
        );
    }

    public void updateSign(Vector3i blockPosition, String... lines) {
        String[] normalized = new String[4];
        for (int i = 0; i < 4; i++) {
            normalized[i] = i < lines.length && lines[i] != null ? lines[i] : "";
        }

        sendPacket(new WrapperPlayClientUpdateSign(blockPosition, normalized, true), "updateSign=" + blockPosition);
    }

    public void renameAnvilItem(String newName) {
        sendPacket(new WrapperPlayClientNameItem(newName), "renameAnvil=\"" + newName + "\"");
    }

    public void respondResourcePack(UUID packId, WrapperPlayClientResourcePackStatus.Result result) {
        if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_20_3)) {
            sendPacket(new WrapperPlayClientResourcePackStatus(packId, result), "resourcePack=" + result);
        } else {
            sendPacket(new WrapperPlayClientResourcePackStatus(result), "resourcePack=" + result);
        }
    }

    public void sendPacket(PacketWrapper<?> wrapper) {
        sendPacket(wrapper, null);
    }

    public void sendPacket(PacketWrapper<?> wrapper, @Nullable String summary) {
        Channel activeChannel = this.channel;
        if (activeChannel == null || !activeChannel.isActive()) {
            throw new IllegalStateException("Client '" + options.username() + "' is not connected");
        }

        Runnable sendTask = () -> {
            PacketEncoder.EncodedPacket encoded = PacketEncoder.encode(activeChannel.alloc(), clientVersion, wrapper);
            int byteLength = encoded.buffer().readableBytes();
            recorder.recordPacket(
                    PacketDirection.OUTBOUND, connectionState.get().name(),
                    encoded.packetId(), encoded.packetName(), byteLength, summary, wrapper
            );
            activeChannel.writeAndFlush(encoded.buffer()).addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
        };

        if (activeChannel.eventLoop().inEventLoop()) {
            sendTask.run();
        } else {
            activeChannel.eventLoop().execute(sendTask);
        }
    }

    public <T extends PacketWrapper<?>> PacketExpectation<T> expectPacket(
            PacketTypeCommon packetType,
            Function<PacketSendEvent, T> wrapperFactory
    ) {
        User currentUser = this.user;
        Channel currentChannel = this.channel;
        if (currentUser == null || currentChannel == null) {
            throw new IllegalStateException("Client '" + options.username() + "' has no active Netty context");
        }

        return new PacketExpectation<>(recorder, currentUser, currentChannel, packetType, wrapperFactory);
    }

    public PacketExpectation<WrapperPlayServerSetTitleText> expectTitle() {
        return expectPacket(PacketType.Play.Server.SET_TITLE_TEXT, WrapperPlayServerSetTitleText::new);
    }

    public PacketExpectation<WrapperPlayServerSetTitleSubtitle> expectSubtitle() {
        return expectPacket(PacketType.Play.Server.SET_TITLE_SUBTITLE, WrapperPlayServerSetTitleSubtitle::new);
    }

    public PacketExpectation<WrapperPlayServerBossBar> expectBossBar() {
        return expectPacket(PacketType.Play.Server.BOSS_BAR, WrapperPlayServerBossBar::new);
    }

    public PacketExpectation<WrapperPlayServerUpdateAdvancements> expectToast() {
        return expectPacket(PacketType.Play.Server.UPDATE_ADVANCEMENTS, WrapperPlayServerUpdateAdvancements::new);
    }

    public PacketExpectation<WrapperPlayServerSoundEffect> expectSound() {
        return expectPacket(PacketType.Play.Server.SOUND_EFFECT, WrapperPlayServerSoundEffect::new);
    }

    public PacketExpectation<WrapperPlayServerEntitySoundEffect> expectEntitySound() {
        return expectPacket(PacketType.Play.Server.ENTITY_SOUND_EFFECT, WrapperPlayServerEntitySoundEffect::new);
    }

    public PacketExpectation<WrapperPlayServerTeams> expectTeam() {
        return expectPacket(PacketType.Play.Server.TEAMS, WrapperPlayServerTeams::new);
    }

    public PacketExpectation<WrapperPlayServerPlayerListHeaderAndFooter> expectTabHeaderFooter() {
        return expectPacket(PacketType.Play.Server.PLAYER_LIST_HEADER_AND_FOOTER, WrapperPlayServerPlayerListHeaderAndFooter::new);
    }

    public PacketExpectation<WrapperPlayServerOpenWindow> expectOpenWindow() {
        return expectPacket(PacketType.Play.Server.OPEN_WINDOW, WrapperPlayServerOpenWindow::new);
    }

    public PacketExpectation<WrapperPlayServerShowDialog> expectDialog() {
        return expectPacket(PacketType.Play.Server.SHOW_DIALOG, WrapperPlayServerShowDialog::new);
    }

    public PacketExpectation<WrapperPlayServerSpawnEntity> expectSpawnEntity() {
        return expectPacket(PacketType.Play.Server.SPAWN_ENTITY, WrapperPlayServerSpawnEntity::new);
    }

    public PacketExpectation<WrapperPlayServerSetPassengers> expectSetPassengers() {
        return expectPacket(PacketType.Play.Server.SET_PASSENGERS, WrapperPlayServerSetPassengers::new);
    }

    public PacketExpectation<WrapperPlayServerDestroyEntities> expectDestroyEntities() {
        return expectPacket(PacketType.Play.Server.DESTROY_ENTITIES, WrapperPlayServerDestroyEntities::new);
    }

    public PacketExpectation<WrapperPlayServerPlayerPositionAndLook> expectTeleport() {
        return expectPacket(PacketType.Play.Server.PLAYER_POSITION_AND_LOOK, WrapperPlayServerPlayerPositionAndLook::new);
    }

    public Component awaitDisconnect(Duration timeout) {
        try {
            return disconnectFuture.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            throw new AssertionError("Timed out after " + timeout.toMillis() + "ms waiting for disconnect of '" + username() + "'", exception);
        }
    }

    @Override
    public void disconnect() {
        Channel activeChannel = this.channel;
        if (activeChannel != null && activeChannel.isOpen()) {
            activeChannel.close().syncUninterruptibly();
        }
    }

    private void sendClientSettings(ConnectionState targetState) {
        if (targetState == ConnectionState.CONFIGURATION) {
            WrapperConfigClientSettings settings = new WrapperConfigClientSettings(
                    options.locale(), options.viewDistance(), WrapperCommonClientSettings.ChatVisibility.FULL,
                    true, (byte) 0x7F, HumanoidArm.RIGHT, false, true, WrapperCommonClientSettings.ParticleStatus.ALL
            );
            sendPacket(settings, "locale=" + options.locale());
        } else if (targetState == ConnectionState.PLAY) {
            updateLocale(options.locale());
        }
    }

    public static final class InMemoryClientLink {

        private final MinecraftClient client;
        private final EmbeddedChannel channel;
        private final Deque<ByteBuf> inboundQueue = new ArrayDeque<>();
        private boolean draining;

        private InMemoryClientLink(MinecraftClient client, EmbeddedChannel channel) {
            this.client = client;
            this.channel = channel;
        }

        public MinecraftClient client() {
            return client;
        }

        public EmbeddedChannel channel() {
            return channel;
        }

        public void start() {
            channel.pipeline().addLast("minecraft-handler", client.new ClientChannelHandler("in-memory", 0));
            synchronized (inboundQueue) {
                draining = true;
            }

            try {
                channel.pipeline().fireChannelActive();
            } finally {
                synchronized (inboundQueue) {
                    draining = false;
                }
            }

            drainInbound();
        }

        public void deliverFromServer(ByteBuf packetBuffer) {
            synchronized (inboundQueue) {
                if (!channel.isOpen()) {
                    packetBuffer.release();
                    return;
                }

                inboundQueue.addLast(packetBuffer);
            }

            drainInbound();
        }

        private void drainInbound() {
            synchronized (inboundQueue) {
                if (draining) {
                    return;
                }

                draining = true;
            }

            try {
                while (true) {
                    ByteBuf next;
                    synchronized (inboundQueue) {
                        next = inboundQueue.pollFirst();
                        if (next == null) {
                            draining = false;
                            return;
                        }
                    }

                    if (!channel.isOpen()) {
                        next.release();
                        continue;
                    }

                    channel.writeInbound(next);
                    channel.runPendingTasks();
                }
            } catch (Throwable throwable) {
                synchronized (inboundQueue) {
                    draining = false;
                }
                throw throwable;
            }
        }

    }

    private final class ClientChannelHandler extends SimpleChannelInboundHandler<ByteBuf> {

        private final String host;
        private final int port;

        private ClientChannelHandler(String host, int port) {
            this.host = host;
            this.port = port;
        }

        @Override
        public void channelActive(ChannelHandlerContext context) {
            MinecraftClient.this.channel = context.channel();
            UserProfile profile = new UserProfile(resolvedUniqueId, options.username());
            MinecraftClient.this.user = new User(context.channel(), ConnectionState.HANDSHAKING, clientVersion, profile);

            WrapperHandshakingClientHandshake handshake = new WrapperHandshakingClientHandshake(
                    clientVersion.getProtocolVersion(), host, port,
                    WrapperHandshakingClientHandshake.ConnectionIntention.LOGIN
            );
            sendPacket(handshake, "protocol=" + clientVersion.getProtocolVersion());
            transitionState(ConnectionState.LOGIN);

            WrapperLoginClientLoginStart loginStart = new WrapperLoginClientLoginStart(
                    clientVersion, options.username(), null, resolvedUniqueId
            );
            sendPacket(loginStart, "username=" + options.username());
        }

        @Override
        protected void channelRead0(ChannelHandlerContext context, ByteBuf message) {
            ConnectionState state = connectionState.get();
            int packetId = VarIntCodec.readVarInt(message);
            int payloadLength = message.readableBytes();

            byte[] payloadBytes = new byte[payloadLength];
            message.readBytes(payloadBytes);

            PacketTypeCommon packetType = PacketType.getById(PacketSide.SERVER, state, clientVersion, packetId);
            String packetName = packetType != null ? packetType.getName() : "UNKNOWN_0x" + Integer.toHexString(packetId);
            RawPacketFrame frame = new RawPacketFrame(state, clientVersion, packetId, packetType, payloadBytes);

            User currentUser = MinecraftClient.this.user;
            if (currentUser == null) {
                return;
            }

            switch (state) {
                case LOGIN -> handleLogin(context, currentUser, frame, packetName);
                case CONFIGURATION -> handleConfiguration(context, currentUser, frame, packetName);
                case PLAY -> handlePlay(context, currentUser, frame, packetName);
                default -> recorder.recordPacket(PacketDirection.INBOUND, state.name(), packetId, packetName, payloadLength, null, frame);
            }
        }

        private void handleLogin(ChannelHandlerContext context, User currentUser, RawPacketFrame frame, String packetName) {
            PacketTypeCommon type = frame.packetType();

            if (type == PacketType.Login.Server.SET_COMPRESSION) {
                WrapperLoginServerSetCompression compression = frame.decode(currentUser, context.channel(), WrapperLoginServerSetCompression::new);
                int threshold = compression.getThreshold();
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.LOGIN.name(), frame.packetId(), packetName, frame.payloadBytes().length, "threshold=" + threshold, frame);

                if (threshold >= 0 && !(context.channel() instanceof EmbeddedChannel)) {
                    if (context.pipeline().get("compression-decoder") == null) {
                        context.pipeline().addBefore("minecraft-handler", "compression-decoder", new PacketCompressionDecoder());
                    }

                    if (context.pipeline().get("compression-encoder") == null) {
                        context.pipeline().addAfter("frame-encoder", "compression-encoder", new PacketCompressionEncoder(threshold));
                    }
                }
            } else if (type == PacketType.Login.Server.LOGIN_PLUGIN_REQUEST) {
                WrapperLoginServerPluginRequest request = frame.decode(currentUser, context.channel(), WrapperLoginServerPluginRequest::new);
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.LOGIN.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, "id=" + request.getMessageId() + " channel=" + request.getChannelName(), frame
                );
                sendPacket(
                        new WrapperLoginClientPluginResponse(clientVersion, request.getMessageId(), false, null),
                        "id=" + request.getMessageId() + " understood=false"
                );
            } else if (type == PacketType.Login.Server.COOKIE_REQUEST) {
                WrapperLoginServerCookieRequest request = frame.decode(currentUser, context.channel(), WrapperLoginServerCookieRequest::new);
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.LOGIN.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, "key=" + request.getKey(), frame
                );
                sendPacket(new WrapperLoginClientCookieResponse(request.getKey(), null), "key=" + request.getKey());
            } else if (type == PacketType.Login.Server.LOGIN_SUCCESS) {
                WrapperLoginServerLoginSuccess success = frame.decode(currentUser, context.channel(), WrapperLoginServerLoginSuccess::new);
                if (success.getUserProfile().getUUID() != null) {
                    resolvedUniqueId = success.getUserProfile().getUUID();
                    currentUser.getProfile().setUUID(resolvedUniqueId);
                }

                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.LOGIN.name(), frame.packetId(), packetName, frame.payloadBytes().length, "uuid=" + resolvedUniqueId, frame);

                if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_20_2)) {
                    sendPacket(new WrapperLoginClientLoginSuccessAck(), "ack");
                    transitionState(ConnectionState.CONFIGURATION);
                    sendClientSettings(ConnectionState.CONFIGURATION);
                } else {
                    transitionState(ConnectionState.PLAY);
                }
            } else if (type == PacketType.Login.Server.DISCONNECT) {
                WrapperLoginServerDisconnect disconnect = frame.decode(currentUser, context.channel(), WrapperLoginServerDisconnect::new);
                Component reason = disconnect.getReason();
                String plain = PlainTextComponentSerializer.plainText().serialize(reason);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.LOGIN.name(), frame.packetId(), packetName, frame.payloadBytes().length, "reason=\"" + plain + "\"", frame);
                disconnectFuture.complete(reason);
                playReadyFuture.completeExceptionally(new IllegalStateException("Disconnected during LOGIN: " + plain));
                context.close();
            } else {
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.LOGIN.name(), frame.packetId(), packetName, frame.payloadBytes().length, null, frame);
            }
        }

        private void handleConfiguration(ChannelHandlerContext context, User currentUser, RawPacketFrame frame, String packetName) {
            PacketTypeCommon type = frame.packetType();

            if (type == PacketType.Configuration.Server.SELECT_KNOWN_PACKS) {
                WrapperConfigServerSelectKnownPacks packs = frame.decode(currentUser, context.channel(), WrapperConfigServerSelectKnownPacks::new);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName, frame.payloadBytes().length, "packs=" + packs.getKnownPacks().size(), frame);
                sendPacket(new WrapperConfigClientSelectKnownPacks(packs.getKnownPacks()), "known-packs-ack");
            } else if (type == PacketType.Configuration.Server.KEEP_ALIVE) {
                WrapperConfigServerKeepAlive keepAlive = frame.decode(currentUser, context.channel(), WrapperConfigServerKeepAlive::new);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName, frame.payloadBytes().length, "id=" + keepAlive.getId(), frame);
                if (options.autoKeepAlive()) {
                    sendPacket(new WrapperConfigClientKeepAlive(keepAlive.getId()), "id=" + keepAlive.getId());
                }
            } else if (type == PacketType.Configuration.Server.PING) {
                WrapperConfigServerPing ping = frame.decode(currentUser, context.channel(), WrapperConfigServerPing::new);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName, frame.payloadBytes().length, "id=" + ping.getId(), frame);
                sendPacket(new WrapperConfigClientPong(ping.getId()), "id=" + ping.getId());
            } else if (type == PacketType.Configuration.Server.COOKIE_REQUEST) {
                WrapperConfigServerCookieRequest request = frame.decode(currentUser, context.channel(), WrapperConfigServerCookieRequest::new);
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, "key=" + request.getKey(), frame
                );
                sendPacket(new WrapperConfigClientCookieResponse(request.getKey(), null), "key=" + request.getKey());
            } else if (type == PacketType.Configuration.Server.CODE_OF_CONDUCT) {
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName, frame.payloadBytes().length, "accepting", frame);
                sendPacket(new WrapperConfigClientAcceptCodeOfConduct(), "accepted");
            } else if (type == PacketType.Configuration.Server.CONFIGURATION_END) {
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName, frame.payloadBytes().length, "finish", frame);
                sendPacket(new WrapperConfigClientConfigurationEndAck(), "config-end-ack");
                transitionState(ConnectionState.PLAY);
            } else if (type == PacketType.Configuration.Server.DISCONNECT) {
                WrapperConfigServerDisconnect disconnect = frame.decode(currentUser, context.channel(), WrapperConfigServerDisconnect::new);
                Component reason = disconnect.getReason();
                String plain = PlainTextComponentSerializer.plainText().serialize(reason);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName, frame.payloadBytes().length, "reason=\"" + plain + "\"", frame);
                disconnectFuture.complete(reason);
                playReadyFuture.completeExceptionally(new IllegalStateException("Disconnected during CONFIGURATION: " + plain));
                context.close();
            } else {
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.CONFIGURATION.name(), frame.packetId(), packetName, frame.payloadBytes().length, null, frame);
            }
        }

        private void handlePlay(ChannelHandlerContext context, User currentUser, RawPacketFrame frame, String packetName) {
            PacketTypeCommon type = frame.packetType();

            clientState.onPlayPacket(currentUser, context.channel(), frame);

            if (type == PacketType.Play.Server.JOIN_GAME) {
                byte[] bytes = frame.payloadBytes();
                if (bytes.length >= 4) {
                    MinecraftClient.this.entityId = ((bytes[0] & 0xFF) << 24)
                            | ((bytes[1] & 0xFF) << 16)
                            | ((bytes[2] & 0xFF) << 8)
                            | (bytes[3] & 0xFF);
                    currentUser.setEntityId(MinecraftClient.this.entityId);
                }

                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName, bytes.length, "spawned entityId=" + MinecraftClient.this.entityId, frame);
                playerLoadedSent = false;
                if (!clientVersion.isNewerThanOrEquals(ClientVersion.V_1_20_2)) {
                    sendClientSettings(ConnectionState.PLAY);
                }
                synchronized (joinLock) {
                    joinCount.incrementAndGet();
                    joinLock.notifyAll();
                }

                playReadyFuture.complete(null);
            } else if (type == PacketType.Play.Server.COOKIE_REQUEST) {
                WrapperPlayServerCookieRequest request = frame.decode(currentUser, context.channel(), WrapperPlayServerCookieRequest::new);
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, "key=" + request.getKey(), frame
                );
                sendPacket(new WrapperPlayClientCookieResponse(request.getKey(), null), "key=" + request.getKey());
            } else if (type == PacketType.Play.Server.KEEP_ALIVE) {
                WrapperPlayServerKeepAlive keepAlive = frame.decode(currentUser, context.channel(), WrapperPlayServerKeepAlive::new);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName, frame.payloadBytes().length, "id=" + keepAlive.getId(), frame);
                if (options.autoKeepAlive()) {
                    sendPacket(new WrapperPlayClientKeepAlive(keepAlive.getId()), "id=" + keepAlive.getId());
                }
            } else if (type == PacketType.Play.Server.PING) {
                WrapperPlayServerPing ping = frame.decode(currentUser, context.channel(), WrapperPlayServerPing::new);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName, frame.payloadBytes().length, "id=" + ping.getId(), frame);
                sendPacket(new WrapperPlayClientPong(ping.getId()), "id=" + ping.getId());
            } else if (type == PacketType.Play.Server.PLAYER_POSITION_AND_LOOK) {
                WrapperPlayServerPlayerPositionAndLook position = frame.decode(currentUser, context.channel(), WrapperPlayServerPlayerPositionAndLook::new);
                MinecraftClient.this.x = position.getX();
                MinecraftClient.this.y = position.getY();
                MinecraftClient.this.z = position.getZ();
                MinecraftClient.this.yaw = position.getYaw();
                MinecraftClient.this.pitch = position.getPitch();
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length,
                        String.format("teleportId=%d position=(%.1f, %.1f, %.1f)", position.getTeleportId(), x, y, z),
                        frame
                );

                if (options.autoTeleportConfirm()) {
                    if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_9)) {
                        sendPacket(
                                new WrapperPlayClientTeleportConfirm(position.getTeleportId(), x, y, z, yaw, pitch),
                                "teleportId=" + position.getTeleportId()
                        );
                    }

                    if (!clientVersion.isNewerThanOrEquals(ClientVersion.V_26_3)) {
                        sendPacket(new WrapperPlayClientPlayerPositionAndRotation(new Vector3d(x, y, z), yaw, pitch, true), "ack-position");
                    }

                    if (clientVersion.isNewerThanOrEquals(ClientVersion.V_1_21_2)) {
                        sendPacket(new WrapperPlayClientClientTickEnd(), "tick-end");
                    }

                    if (!playerLoadedSent && clientVersion.isNewerThanOrEquals(ClientVersion.V_1_21_4)) {
                        playerLoadedSent = true;
                        sendPacket(new WrapperPlayClientPlayerLoaded(), "player-loaded");
                    }
                }
            } else if (type == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                WrapperPlayServerSystemChatMessage chat = frame.decode(currentUser, context.channel(), WrapperPlayServerSystemChatMessage::new);
                ChatMessage record = ChatMessage.of(chat.getMessage(), chat.isOverlay());
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, (record.overlay() ? "actionbar=" : "chat=") + "\"" + record.plainText() + "\"",
                        record, frame
                );
            } else if (type == PacketType.Play.Server.DISGUISED_CHAT) {
                WrapperPlayServerDisguisedChat chat = frame.decode(currentUser, context.channel(), WrapperPlayServerDisguisedChat::new);
                Component sender = chat.getChatFormatting() != null ? chat.getChatFormatting().getName() : null;
                ChatMessage record = ChatMessage.of(chat.getMessage(), sender, false);
                String senderLabel = record.senderPlain() != null ? "<" + record.senderPlain() + "> " : "";
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, "disguisedChat=\"" + senderLabel + record.plainText() + "\"",
                        record, frame
                );
            } else if (type == PacketType.Play.Server.ACTION_BAR) {
                WrapperPlayServerActionBar actionBar = frame.decode(currentUser, context.channel(), WrapperPlayServerActionBar::new);
                ChatMessage record = ChatMessage.of(actionBar.getActionBarText(), true);
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, "actionbar=\"" + record.plainText() + "\"",
                        record, frame
                );
            } else if (type == PacketType.Play.Server.CHAT_MESSAGE) {
                decodePlayerChat(context, currentUser, frame, packetName);
            } else if (type == PacketType.Play.Server.CONFIGURATION_START) {
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName, frame.payloadBytes().length, "reconfigure", frame);
                clientState.resetOnServerSwitch();
                sendPacket(new WrapperPlayClientConfigurationAck(), "reconfigure-ack");
                transitionState(ConnectionState.CONFIGURATION);
                sendClientSettings(ConnectionState.CONFIGURATION);
            } else if (type == PacketType.Play.Server.DISCONNECT) {
                WrapperPlayServerDisconnect disconnect = frame.decode(currentUser, context.channel(), WrapperPlayServerDisconnect::new);
                Component reason = disconnect.getReason();
                String plain = PlainTextComponentSerializer.plainText().serialize(reason);
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName, frame.payloadBytes().length, "reason=\"" + plain + "\"", frame);
                disconnectFuture.complete(reason);
                context.close();
            } else if (options.recordChunkPackets() || (type != PacketType.Play.Server.CHUNK_DATA && type != PacketType.Play.Server.UPDATE_LIGHT)) {
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName, frame.payloadBytes().length, null, frame);
            }
        }

        private void decodePlayerChat(ChannelHandlerContext context, User currentUser, RawPacketFrame frame, String packetName) {
            try {
                WrapperPlayServerChatMessage chat = frame.decode(currentUser, context.channel(), WrapperPlayServerChatMessage::new);
                Component component = chat.getMessage().getChatContent();
                Component sender = null;

                if (chat.getMessage() instanceof ChatMessage_v1_19_3 modern) {
                    component = modern.getUnsignedChatContent().orElse(component);
                    if (modern.getChatFormatting() != null) {
                        sender = modern.getChatFormatting().getName();
                    }
                } else if (chat.getMessage() instanceof ChatMessage_v1_19_1 signed) {
                    if (signed.getUnsignedChatContent() != null) {
                        component = signed.getUnsignedChatContent();
                    }

                    if (signed.getChatFormatting() != null) {
                        sender = signed.getChatFormatting().getName();
                    }
                } else if (chat.getMessage() instanceof ChatMessage_v1_19 legacySigned) {
                    if (legacySigned.getUnsignedChatContent() != null) {
                        component = legacySigned.getUnsignedChatContent();
                    }

                    sender = legacySigned.getSenderDisplayName();
                }

                boolean overlay = chat.getMessage().getType() == ChatTypes.GAME_INFO;
                ChatMessage record = ChatMessage.of(component, sender, overlay);
                String senderLabel = record.senderPlain() != null ? "<" + record.senderPlain() + "> " : "";
                recorder.recordPacket(
                        PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName,
                        frame.payloadBytes().length, (overlay ? "actionbar=" : "playerChat=") + "\"" + senderLabel + record.plainText() + "\"",
                        record, frame
                );
            } catch (Exception exception) {
                LOGGER.debug("Falling back to raw frame for CHAT_MESSAGE: {}", exception.getMessage());
                recorder.recordPacket(PacketDirection.INBOUND, ConnectionState.PLAY.name(), frame.packetId(), packetName, frame.payloadBytes().length, "raw-chat-decode-fallback", frame);
            }
        }

        private void transitionState(ConnectionState nextState) {
            connectionState.set(nextState);
            User currentUser = MinecraftClient.this.user;
            if (currentUser != null) {
                currentUser.setConnectionState(nextState);
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
            LOGGER.warn("Netty error on client '{}': {}", options.username(), cause.getMessage());
            playReadyFuture.completeExceptionally(cause);
            context.close();
        }

        @Override
        public void channelInactive(ChannelHandlerContext context) {
            if (!playReadyFuture.isDone()) {
                playReadyFuture.completeExceptionally(new IllegalStateException("Channel closed before entering PLAY state (state=" + connectionState.get() + ")"));
            }
        }

    }

}
