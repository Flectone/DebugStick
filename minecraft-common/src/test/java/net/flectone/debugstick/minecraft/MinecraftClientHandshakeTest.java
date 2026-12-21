package net.flectone.debugstick.minecraft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerConfigurationEnd;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerCookieRequest;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerCookieRequest;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerLoginSuccess;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerPluginRequest;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.flectone.debugstick.common.ClientOptions;
import net.flectone.debugstick.common.PacketDirection;
import net.flectone.debugstick.common.RecordedPacket;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MinecraftClient handshake protocol")
class MinecraftClientHandshakeTest {

    private static final StandalonePacketEvents PACKET_EVENTS = new StandalonePacketEvents();

    @Test
    @DisplayName("should reply to LOGIN_PLUGIN_REQUEST and COOKIE_REQUEST during Sponge/modern handshake")
    void repliesToLoginPluginRequestAndCookieRequests() {
        PACKET_EVENTS.ensureInitialized();

        List<byte[]> outboundPayloads = new ArrayList<>();
        MinecraftClient.InMemoryClientLink link = MinecraftClient.createInMemory(
                ClientVersion.V_1_21_9,
                ClientOptions.forUsername("SpgAlice").build(),
                buf -> {
                    byte[] copy = new byte[buf.readableBytes()];
                    buf.getBytes(buf.readerIndex(), copy);
                    outboundPayloads.add(copy);
                }
        );

        link.start();

        // SpongeVanilla sends LOGIN_PLUGIN_REQUEST (e.g. sponge:client_type) before LOGIN_SUCCESS
        outboundPayloads.clear();
        WrapperLoginServerPluginRequest pluginReq = new WrapperLoginServerPluginRequest(42, "sponge:client_type", new byte[0]);
        link.deliverFromServer(PacketEncoder.encode(UnpooledByteBufAllocator.DEFAULT, ClientVersion.V_1_21_9, pluginReq).buffer());

        assertEquals(1, outboundPayloads.size(), "Client must reply immediately to LOGIN_PLUGIN_REQUEST");
        ByteBuf replyBuf = Unpooled.wrappedBuffer(outboundPayloads.get(0));
        try {
            int packetId = VarIntCodec.readVarInt(replyBuf);
            int messageId = VarIntCodec.readVarInt(replyBuf);
            boolean successful = replyBuf.readBoolean();
            assertEquals(PacketType.Login.Client.LOGIN_PLUGIN_RESPONSE.getId(ClientVersion.V_1_21_9), packetId);
            assertEquals(42, messageId);
            assertFalse(successful);
            assertEquals(0, replyBuf.readableBytes());
        } finally {
            replyBuf.release();
        }

        // Login COOKIE_REQUEST
        outboundPayloads.clear();
        WrapperLoginServerCookieRequest loginCookieReq = new WrapperLoginServerCookieRequest(new ResourceLocation("test", "login_cookie"));
        link.deliverFromServer(PacketEncoder.encode(UnpooledByteBufAllocator.DEFAULT, ClientVersion.V_1_21_9, loginCookieReq).buffer());
        assertEquals(1, outboundPayloads.size(), "Client must reply to login COOKIE_REQUEST");

        // LOGIN_SUCCESS -> enters CONFIGURATION
        UUID uuid = UUID.nameUUIDFromBytes("OfflinePlayer:SpgAlice".getBytes());
        WrapperLoginServerLoginSuccess loginSuccess = new WrapperLoginServerLoginSuccess(new UserProfile(uuid, "SpgAlice"));
        link.deliverFromServer(PacketEncoder.encode(UnpooledByteBufAllocator.DEFAULT, ClientVersion.V_1_21_9, loginSuccess).buffer());

        // Configuration COOKIE_REQUEST
        outboundPayloads.clear();
        WrapperConfigServerCookieRequest configCookieReq = new WrapperConfigServerCookieRequest(new ResourceLocation("test", "cfg_cookie"));
        link.deliverFromServer(PacketEncoder.encode(UnpooledByteBufAllocator.DEFAULT, ClientVersion.V_1_21_9, configCookieReq).buffer());
        assertEquals(1, outboundPayloads.size(), "Client must reply to configuration COOKIE_REQUEST");

        // CONFIGURATION_END -> enters PLAY
        WrapperConfigServerConfigurationEnd configEnd = new WrapperConfigServerConfigurationEnd();
        link.deliverFromServer(PacketEncoder.encode(UnpooledByteBufAllocator.DEFAULT, ClientVersion.V_1_21_9, configEnd).buffer());

        // Minimal JOIN_GAME frame (entityId = 7)
        ByteBuf joinGame = Unpooled.buffer();
        VarIntCodec.writeVarInt(joinGame, PacketType.Play.Server.JOIN_GAME.getId(ClientVersion.V_1_21_9));
        joinGame.writeInt(7);
        link.deliverFromServer(joinGame);

        assertEquals(7, link.client().entityId());
        link.client().disconnect();
    }

    @Test
    @DisplayName("should defer legacy PLAY CLIENT_SETTINGS until JOIN_GAME to avoid pre-1.20.2 LOGIN/PLAY race")
    void defersLegacyClientSettingsUntilJoinGame() {
        PACKET_EVENTS.ensureInitialized();

        MinecraftClient.InMemoryClientLink link = MinecraftClient.createInMemory(
                ClientVersion.V_1_16_4,
                ClientOptions.forUsername("Leg165Alice").build(),
                buf -> {
                }
        );

        link.start();

        // Deliver LOGIN_SUCCESS on 1.16.4
        UUID uuid = UUID.nameUUIDFromBytes("OfflinePlayer:Leg165Alice".getBytes());
        WrapperLoginServerLoginSuccess loginSuccess = new WrapperLoginServerLoginSuccess(new UserProfile(uuid, "Leg165Alice"));
        link.deliverFromServer(PacketEncoder.encode(UnpooledByteBufAllocator.DEFAULT, ClientVersion.V_1_16_4, loginSuccess).buffer());

        List<RecordedPacket> outboundAfterLogin = link.client().recorder().snapshot().stream()
                .filter(packet -> packet.direction() == PacketDirection.OUTBOUND)
                .toList();
        boolean sentSettingsBeforeJoin = outboundAfterLogin.stream()
                .anyMatch(packet -> "CLIENT_SETTINGS".equals(packet.packetName()));
        assertFalse(sentSettingsBeforeJoin, "Legacy client must NOT send CLIENT_SETTINGS before JOIN_GAME");

        // Deliver JOIN_GAME
        ByteBuf joinGame = Unpooled.buffer();
        VarIntCodec.writeVarInt(joinGame, PacketType.Play.Server.JOIN_GAME.getId(ClientVersion.V_1_16_4));
        joinGame.writeInt(42);
        link.deliverFromServer(joinGame);

        boolean sentSettingsAfterJoin = link.client().recorder().snapshot().stream()
                .anyMatch(packet -> packet.direction() == PacketDirection.OUTBOUND && "CLIENT_SETTINGS".equals(packet.packetName()));
        assertTrue(sentSettingsAfterJoin, "Legacy client must send CLIENT_SETTINGS once JOIN_GAME arrives");
        assertEquals(42, link.client().entityId());

        link.client().disconnect();
    }

}
