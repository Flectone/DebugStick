package net.flectone.debugstick.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import net.flectone.debugstick.common.ChatMessage;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ServerStatus;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.minecraft.MinecraftClient;
import net.flectone.debugstick.minecraft.state.SoundState;
import net.flectone.debugstick.minecraft.state.TabListState;
import net.flectone.debugstick.minecraft.state.TitleState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("live")
@DebugStickTest(platform = Platform.PAPER, version = ServerVersion.V_1_21_4, assertNoServerErrors = true)
class PaperLiveEndToEndTest {

    @Test
    void statusPingRichChatCommandsSoundsAndEmbeddedAgentWorkOnLivePaper(TestServer server) {
        ServerStatus status = server.pingStatus();
        assertEquals(ServerVersion.V_1_21_4.getProtocolVersion(), status.protocolVersion());
        assertTrue(status.descriptionPlain().contains("DebugStick Test Server"));

        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice", options -> options.locale("ru_RU"));
        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob", options -> options.locale("en_US"));

        // Verify ClientState TabList mirror automatically sees Alice on real Paper
        TabListState.TabEntry aliceTab = bob.tabList().awaitEntry(
                "Alice", entry -> "Alice".equals(entry.username()), Duration.ofSeconds(5)
        );
        assertEquals(alice.uniqueId(), aliceTab.uniqueId());

        // Verify DECLARE_COMMANDS tree on real Paper (public command visible, admin command hidden)
        alice.commands().awaitCommandsLoaded(Duration.ofSeconds(5));
        assertTrue(alice.commands().hasCommand("msg") || alice.commands().hasCommand("help"));
        assertFalse(alice.commands().hasCommand("ban"));

        // Verify real wire chat
        long chatMark = bob.mark();
        alice.sendChat("Hello live Paper!");
        ChatMessage chat = bob.expectChat()
                .since(chatMark)
                .fromSender("Alice")
                .containsPlain("Hello live Paper!")
                .within(Duration.ofSeconds(5));
        assertFalse(chat.overlay());

        // Verify rich Adventure hover + click + hex color from real Paper /tellraw
        long tellrawMark = bob.mark();
        server.nativeBridge().executeConsoleCommand(
                "tellraw Bob {\"text\":\"ClickMe\",\"color\":\"#55FFAA\","
                        + "\"hoverEvent\":{\"action\":\"show_text\",\"contents\":\"HoverDetails\"},"
                        + "\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/help\"}}"
        );
        bob.expectChat()
                .since(tellrawMark)
                .containsPlain("ClickMe")
                .hasHexColor("#55FFAA")
                .hasHoverText("HoverDetails")
                .hasClickEvent(ClickEvent.Action.RUN_COMMAND, "/help")
                .within(Duration.ofSeconds(5));

        // Verify zero-config embedded BukkitBridgePlugin
        assertTrue(server.nativeBridge().isAvailable());
        Map<String, Object> serverInfo = server.nativeBridge().queryServerInfo();
        assertTrue(serverInfo.get("plugins").toString().contains("DebugStickBridge"));

        server.nativeBridge().grantPermission("Alice", "debugstick.live.perm");
        assertTrue(server.nativeBridge().hasPermission("Alice", "debugstick.live.perm"));

        long teleportMark = alice.mark();
        server.nativeBridge().teleportPlayer("Alice", null, 12.5, 65.0, -7.5);
        WrapperPlayServerPlayerPositionAndLook teleportPacket = alice.expectTeleport()
                .since(teleportMark)
                .matching(p -> Math.abs(p.getX() - 12.5) < 0.01 && Math.abs(p.getZ() + 7.5) < 0.01)
                .within(Duration.ofSeconds(5));
        assertEquals(65.0, teleportPacket.getY(), 0.01);

        // Verify TitleState + SoundState on real Paper
        server.nativeBridge().executeConsoleCommand("title Bob title {\"text\":\"LiveTitle\"}");
        TitleState.Snapshot title = bob.titles().awaitTitleContaining("LiveTitle", Duration.ofSeconds(5));
        assertEquals("LiveTitle", title.titlePlain());

        int soundMark = bob.sounds().mark();
        server.nativeBridge().executeConsoleCommand("playsound minecraft:entity.experience_orb.pickup master Bob");
        SoundState.PlayedSound playedSound = bob.sounds().awaitSoundSince(
                soundMark, sound -> sound.soundName().contains("experience_orb.pickup"), Duration.ofSeconds(5), "orb sound"
        );
        assertTrue(playedSound.soundName().contains("experience_orb.pickup"));

        server.nativeBridge().triggerSignChange("Alice", List.of("A", "B", "C", "D"));
        Path trace = server.dumpTrace("PaperLiveEndToEndTest.smoke", null);
        assertTrue(Files.exists(trace));
    }

    @Test
    void bannedClientIsRejectedOnLivePaper(TestServer server) {
        server.nativeBridge().executeConsoleCommand("ban LiveBanned TestBanReason");

        Component reason = server.connectExpectingDisconnect("LiveBanned");
        String json = GsonComponentSerializer.gson().serialize(reason);
        assertTrue(json.contains("multiplayer.disconnect.banned") && json.contains("TestBanReason"));

        server.nativeBridge().executeConsoleCommand("pardon LiveBanned");
    }

}
