package net.flectone.debugstick.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import net.flectone.debugstick.common.ChatMessage;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.minecraft.MinecraftClient;
import net.flectone.debugstick.minecraft.MinecraftVersion;
import net.flectone.debugstick.minecraft.velocity.VelocityServerCluster;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("live")
class VelocityClusterLiveTest {

    @Test
    void clientsChatAndSwitchBackendsOverModernForwardingVelocityCluster() {
        MinecraftVersion version = MinecraftVersion.of(ServerVersion.V_1_21_4);

        ServerSpec proxySpec = ServerSpec.builder().platform(Platform.VELOCITY).version(version).enableBridge(true).build();
        ServerSpec lobbySpec = ServerSpec.builder().platform(Platform.PAPER).version(version).enableBridge(true).build();
        ServerSpec survivalSpec = ServerSpec.builder().platform(Platform.PAPER).version(version).enableBridge(true).build();

        Map<String, ServerSpec> backends = new LinkedHashMap<>();
        backends.put("lobby", lobbySpec);
        backends.put("survival", survivalSpec);

        try (DebugStick debugStick = DebugStick.create();
             VelocityServerCluster cluster = debugStick.startVelocityCluster(proxySpec, backends, VelocityServerCluster.ForwardingMode.MODERN)) {

            assertEquals(VelocityServerCluster.ForwardingMode.MODERN, cluster.forwardingMode());
            assertTrue(cluster.proxy().pingStatus().descriptionPlain().contains("DebugStick Velocity Cluster"));
            String registeredServers = cluster.proxy().nativeBridge().queryServerInfo().get("servers").toString();
            assertTrue(registeredServers.contains("lobby") && registeredServers.contains("survival"));

            MinecraftClient alice = (MinecraftClient) cluster.proxy().connectClient("ProxyAlice");
            MinecraftClient bob = (MinecraftClient) cluster.proxy().connectClient("ProxyBob");

            assertEquals("lobby", cluster.currentServerOf("ProxyAlice"));
            assertEquals("lobby", cluster.currentServerOf("ProxyBob"));

            // 1. Both players on lobby exchange chat
            long chatMark = bob.mark();
            alice.sendChat("Hello on lobby!");
            ChatMessage message = bob.expectChat()
                    .since(chatMark)
                    .fromSender("ProxyAlice")
                    .containsPlain("Hello on lobby!")
                    .within(Duration.ofSeconds(5));
            assertEquals("ProxyAlice", message.senderPlain());

            // 2. Switch ProxyAlice from lobby -> survival (Velocity 1.21.4 CONFIGURATION_START -> PLAY transition!)
            int joinsBeforeSwitch = alice.joinCount();
            Map<String, Object> switchResult = cluster.switchPlayerServer("ProxyAlice", "survival");
            assertEquals(Boolean.TRUE, switchResult.get("successful"));
            alice.awaitNextJoin(joinsBeforeSwitch, Duration.ofSeconds(10));
            assertEquals("survival", cluster.currentServerOf("ProxyAlice"));
            assertEquals("lobby", cluster.currentServerOf("ProxyBob"));

            // 3. Survival backend message reaches Alice (on survival) and NOT Bob (still on lobby)
            long aliceSurvivalMark = alice.mark();
            long bobLobbyMark = bob.mark();
            cluster.backend("survival").nativeBridge().executeConsoleCommand("say Welcome to Survival!");

            alice.expectChat().since(aliceSurvivalMark).containsPlain("Welcome to Survival!").within(Duration.ofSeconds(5));
            bob.expectChat().since(bobLobbyMark).containsPlain("Welcome to Survival!").assertAbsentFor(Duration.ofMillis(400));

            cluster.backend("lobby").logWatcher().assertNoErrors();
            cluster.backend("survival").logWatcher().assertNoErrors();
            cluster.proxy().logWatcher().assertNoErrors();
        }
    }

}
