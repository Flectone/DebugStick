package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.PacketSide;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.handshaking.client.WrapperHandshakingClientHandshake;
import com.github.retrooper.packetevents.wrapper.status.client.WrapperStatusClientPing;
import com.github.retrooper.packetevents.wrapper.status.client.WrapperStatusClientRequest;
import com.github.retrooper.packetevents.wrapper.status.server.WrapperStatusServerResponse;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import net.flectone.debugstick.common.ServerStatus;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Executes a real Minecraft TCP Status Ping ({@code Handshake -> Request -> Response -> Ping -> Pong}).
 */
@Singleton
@NullMarked
@RequiredArgsConstructor(onConstructor = @__(@Inject))
public final class MinecraftStatusClient {

    private final StandalonePacketEvents packetEvents;

    public ServerStatus ping(
            EventLoopGroup eventLoopGroup,
            String host,
            int port,
            ClientVersion clientVersion,
            Duration timeout
    ) {
        packetEvents.ensureInitialized();

        CompletableFuture<ServerStatus> result = new CompletableFuture<>();
        Bootstrap bootstrap = new Bootstrap()
                .group(eventLoopGroup)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) Math.min(timeout.toMillis(), Integer.MAX_VALUE))
                .option(ChannelOption.TCP_NODELAY, true)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel socketChannel) {
                        socketChannel.pipeline().addLast("frame-decoder", new VarIntFrameDecoder());
                        socketChannel.pipeline().addLast("frame-encoder", new VarIntFrameEncoder());
                        socketChannel.pipeline().addLast("status-handler", new StatusHandler(host, port, clientVersion, result));
                    }
                });

        Channel channel = null;
        try {
            channel = bootstrap.connect(host, port).sync().channel();
            return result.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            throw new RuntimeException("Status ping failed for " + host + ":" + port, exception);
        } finally {
            if (channel != null && channel.isOpen()) {
                channel.close();
            }
        }
    }

    private static final class StatusHandler extends SimpleChannelInboundHandler<ByteBuf> {

        private final String host;
        private final int port;
        private final ClientVersion clientVersion;
        private final CompletableFuture<ServerStatus> result;
        private @Nullable User user;
        private @Nullable String rawJson;
        private long pingSentNanos;

        private StatusHandler(String host, int port, ClientVersion clientVersion, CompletableFuture<ServerStatus> result) {
            this.host = host;
            this.port = port;
            this.clientVersion = clientVersion;
            this.result = result;
        }

        @Override
        public void channelActive(ChannelHandlerContext context) {
            this.user = new User(context.channel(), ConnectionState.STATUS, clientVersion, new UserProfile(null, "status"));

            WrapperHandshakingClientHandshake handshake = new WrapperHandshakingClientHandshake(
                    clientVersion.getProtocolVersion(), host, port,
                    WrapperHandshakingClientHandshake.ConnectionIntention.STATUS
            );
            context.write(PacketEncoder.encode(context.alloc(), clientVersion, handshake).buffer());

            WrapperStatusClientRequest request = new WrapperStatusClientRequest();
            context.writeAndFlush(PacketEncoder.encode(context.alloc(), clientVersion, request).buffer())
                    .addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
        }

        @Override
        protected void channelRead0(ChannelHandlerContext context, ByteBuf message) {
            int packetId = VarIntCodec.readVarInt(message);
            PacketTypeCommon packetType = PacketType.getById(PacketSide.SERVER, ConnectionState.STATUS, clientVersion, packetId);

            if (packetType == PacketType.Status.Server.RESPONSE && user != null) {
                PacketEventAdapters.SendEvent event = new PacketEventAdapters.SendEvent(
                        packetId, packetType, clientVersion.toServerVersion(), context.channel(), user, message
                );
                WrapperStatusServerResponse response = new WrapperStatusServerResponse(event);
                this.rawJson = response.getComponentJson();
                this.pingSentNanos = System.nanoTime();

                WrapperStatusClientPing ping = new WrapperStatusClientPing(System.currentTimeMillis());
                context.writeAndFlush(PacketEncoder.encode(context.alloc(), clientVersion, ping).buffer())
                        .addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
            } else if (packetType == PacketType.Status.Server.PONG && rawJson != null) {
                long latencyMillis = Math.max(0L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - pingSentNanos));
                result.complete(parseStatus(rawJson, latencyMillis));
                context.close();
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
            result.completeExceptionally(cause);
            context.close();
        }

        @Override
        public void channelInactive(ChannelHandlerContext context) {
            if (result.isDone()) {
                return;
            }

            if (rawJson != null) {
                result.complete(parseStatus(rawJson, 0L));
            } else {
                result.completeExceptionally(new IllegalStateException("Connection closed before status response"));
            }
        }

        private static ServerStatus parseStatus(String rawJson, long latencyMillis) {
            JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();

            String versionName = "";
            int protocolVersion = -1;
            if (root.has("version") && root.get("version").isJsonObject()) {
                JsonObject version = root.getAsJsonObject("version");
                if (version.has("name")) {
                    versionName = version.get("name").getAsString();
                }

                if (version.has("protocol")) {
                    protocolVersion = version.get("protocol").getAsInt();
                }
            }

            int onlinePlayers = 0;
            int maxPlayers = 0;
            if (root.has("players") && root.get("players").isJsonObject()) {
                JsonObject players = root.getAsJsonObject("players");
                if (players.has("online")) {
                    onlinePlayers = players.get("online").getAsInt();
                }

                if (players.has("max")) {
                    maxPlayers = players.get("max").getAsInt();
                }
            }

            String descriptionJson = null;
            String descriptionPlain = "";
            if (root.has("description")) {
                JsonElement description = root.get("description");
                descriptionJson = description.toString();
                if (description.isJsonPrimitive()) {
                    descriptionPlain = description.getAsString();
                } else {
                    try {
                        Component component = GsonComponentSerializer.gson().deserializeFromTree(description);
                        descriptionPlain = PlainTextComponentSerializer.plainText().serialize(component);
                    } catch (Exception ignored) {
                        descriptionPlain = description.toString();
                    }
                }
            }

            String favicon = root.has("favicon") && !root.get("favicon").isJsonNull()
                    ? root.get("favicon").getAsString()
                    : null;

            return new ServerStatus(
                    versionName, protocolVersion, onlinePlayers, maxPlayers,
                    descriptionPlain, descriptionJson, favicon, rawJson, latencyMillis
            );
        }

    }

}
