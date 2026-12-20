package net.flectone.debugstick.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import net.flectone.debugstick.common.ComponentAssertions;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.minecraft.MinecraftClient;
import net.flectone.debugstick.minecraft.inmemory.InMemoryMinecraftServer;
import net.flectone.debugstick.minecraft.inmemory.InMemoryPlayer;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@DebugStickTest(platform = Platform.IN_MEMORY, version = ServerVersion.V_1_21_4)
class InMemoryPacketEventsBridgeTest {

    @AfterEach
    void cleanupListeners(InMemoryMinecraftServer server) {
        server.unregisterAllPacketListeners();
    }

    @Test
    void interceptsReEncodesCancelsAndBypassesSilentlyWithRealPacketEventsListeners(InMemoryMinecraftServer server) {
        List<String> order = new ArrayList<>();

        server.registerPacketListener(new PacketListenerAbstract(PacketListenerPriority.LOWEST) {
            @Override
            public void onPacketSend(PacketSendEvent event) {
                if (event.getPacketType() == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                    order.add("LOWEST");
                }
            }
        });

        server.registerPacketListener(new PacketListenerAbstract(PacketListenerPriority.NORMAL) {
            @Override
            public void onPacketReceive(PacketReceiveEvent event) {
                if (event.getPacketType() != PacketType.Play.Client.CHAT_MESSAGE) {
                    return;
                }

                WrapperPlayClientChatMessage incoming = new WrapperPlayClientChatMessage(event);
                if (incoming.getMessage().contains("badword")) {
                    event.setCancelled(true);
                    InMemoryPlayer sender = event.getPlayer();
                    server.sendPacketSilently(sender, new WrapperPlayServerSystemChatMessage(false, Component.text("Blocked profanity")));
                }
            }

            @Override
            public void onPacketSend(PacketSendEvent event) {
                if (event.getPacketType() != PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                    return;
                }

                order.add("NORMAL");
                WrapperPlayServerSystemChatMessage packet = new WrapperPlayServerSystemChatMessage(event);
                String plain = ComponentAssertions.plainText(packet.getMessage());

                if (plain.contains("SECRET")) {
                    event.setCancelled(true);
                    return;
                }

                packet.setMessage(packet.getMessage().append(Component.text(" [Filtered]")));
                event.markForReEncode(true);
            }
        });

        server.registerPacketListener(new PacketListenerAbstract(PacketListenerPriority.MONITOR) {
            @Override
            public void onPacketSend(PacketSendEvent event) {
                if (event.getPacketType() == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                    order.add("MONITOR");
                }
            }
        });

        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");
        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");

        // 1. Outbound packet is modified + re-encoded in exact priority order
        long mark1 = bob.mark();
        server.sendPacket("Bob", new WrapperPlayServerSystemChatMessage(false, Component.text("Hello")));
        bob.expectChat().since(mark1).equalsPlain("Hello [Filtered]").within(Duration.ofSeconds(2));
        assertEquals(List.of("LOWEST", "NORMAL", "MONITOR"), order);

        // 2. Outbound packet matching SECRET is cancelled by the listener
        long mark2 = bob.mark();
        server.sendPacket("Bob", new WrapperPlayServerSystemChatMessage(false, Component.text("Top SECRET")));
        bob.expectChat().since(mark2).containsPlain("SECRET").assertAbsentFor(Duration.ofMillis(120));

        // 3. sendPacketSilently bypasses the cancelling listener (just like PacketEvents user.sendPacketSilently)
        long mark3 = bob.mark();
        server.sendPacketSilently("Bob", new WrapperPlayServerSystemChatMessage(false, Component.text("Silent SECRET")));
        bob.expectChat().since(mark3).equalsPlain("Silent SECRET").within(Duration.ofSeconds(2));

        // 4. Inbound chat containing badword is cancelled; Bob never sees it, Alice gets warning
        long aliceMark = alice.mark();
        long bobMark = bob.mark();
        alice.sendChat("this has badword inside");
        alice.expectChat().since(aliceMark).equalsPlain("Blocked profanity").within(Duration.ofSeconds(2));
        bob.expectChat().since(bobMark).containsPlain("badword").assertAbsentFor(Duration.ofMillis(120));
    }

}
