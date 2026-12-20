package net.flectone.debugstick.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBossBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisplayScoreboard;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerListHeaderAndFooter;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerScoreboardObjective;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateScore;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.minecraft.MinecraftClient;
import net.flectone.debugstick.minecraft.inmemory.InMemoryMinecraftServer;
import net.flectone.debugstick.minecraft.state.BossBarState;
import net.flectone.debugstick.minecraft.state.EntityTracker;
import net.flectone.debugstick.minecraft.state.InventoryState;
import net.flectone.debugstick.minecraft.state.ScoreboardState;
import net.flectone.debugstick.minecraft.state.TabListState;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DebugStickTest(platform = Platform.IN_MEMORY, version = ServerVersion.V_1_21_4)
class InMemoryGameplayTest {

    @Test
    void verifiesTabListPlayerListNameAndHeaderFooter(InMemoryMinecraftServer server) {
        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");
        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");

        // Update Alice's tab list display name as seen by Bob
        WrapperPlayServerPlayerInfoUpdate.PlayerInfo vipAlice = new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                new UserProfile(alice.uniqueId(), "Alice"),
                true, 15, GameMode.SURVIVAL, Component.text("[VIP] Alice", NamedTextColor.GOLD), null
        );
        server.sendPacket("Bob", new WrapperPlayServerPlayerInfoUpdate(
                EnumSet.of(WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_DISPLAY_NAME, WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LATENCY),
                List.of(vipAlice)
        ));
        server.sendPacket("Bob", new WrapperPlayServerPlayerListHeaderAndFooter(
                Component.text("Welcome Header"),
                Component.text("Online: 2")
        ));

        TabListState.TabEntry entry = bob.tabList().awaitEntry(
                "Alice",
                candidate -> candidate.displayNamePlain().contains("[VIP] Alice") && candidate.latency() == 15,
                Duration.ofSeconds(2)
        );
        assertEquals("[VIP] Alice", entry.displayNamePlain());
        bob.tabList().awaitHeaderFooter(h -> h.contains("Welcome Header"), f -> f.contains("Online: 2"), Duration.ofSeconds(2));
    }

    @Test
    void verifiesScoreboardTeamPacketsAndSidebar(InMemoryMinecraftServer server) {
        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");

        WrapperPlayServerTeams.ScoreBoardTeamInfo teamInfo = new WrapperPlayServerTeams.ScoreBoardTeamInfo(
                Component.text("Admins"),
                Component.text("[Admin] ", NamedTextColor.RED),
                Component.text(" *"),
                WrapperPlayServerTeams.NameTagVisibility.HIDE_FOR_OTHER_TEAMS,
                WrapperPlayServerTeams.CollisionRule.NEVER,
                NamedTextColor.RED,
                WrapperPlayServerTeams.OptionData.NONE
        );
        server.sendPacket("Bob", new WrapperPlayServerTeams("001_admin", WrapperPlayServerTeams.TeamMode.CREATE, teamInfo, "Alice"));

        ScoreboardState.TeamState team = bob.scoreboard().awaitTeamOf(
                "Alice",
                state -> state.prefixPlain().contains("[Admin]")
                        && state.tagVisibility() == WrapperPlayServerTeams.NameTagVisibility.HIDE_FOR_OTHER_TEAMS,
                Duration.ofSeconds(2)
        );
        assertEquals("001_admin", team.name());
        assertEquals(NamedTextColor.RED, team.color());

        server.sendPacket("Bob", new WrapperPlayServerScoreboardObjective(
                "main_sidebar",
                WrapperPlayServerScoreboardObjective.ObjectiveMode.CREATE,
                Component.text("My Server"),
                WrapperPlayServerScoreboardObjective.RenderType.INTEGER
        ));
        server.sendPacket("Bob", new WrapperPlayServerDisplayScoreboard(1, "main_sidebar"));
        server.sendPacket("Bob", new WrapperPlayServerUpdateScore(
                "line_1", WrapperPlayServerUpdateScore.Action.CREATE_OR_UPDATE_ITEM,
                "main_sidebar", 10, Component.text("Balance: 500$"), null
        ));

        ScoreboardState.SidebarState sidebar = bob.scoreboard().awaitSidebar(
                state -> state.titlePlain().equals("My Server") && state.containsLine("Balance: 500$"),
                Duration.ofSeconds(2)
        );
        assertEquals("main_sidebar", sidebar.objectiveName());
    }

    @Test
    void verifiesChatBubbleEntityMetadataPassengerAndDestroy(InMemoryMinecraftServer server) {
        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");
        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");

        int bubbleEntityId = 9001;
        server.sendPacket("Bob", new WrapperPlayServerSpawnEntity(
                bubbleEntityId, Optional.of(UUID.randomUUID()), EntityTypes.TEXT_DISPLAY,
                new Vector3d(0, 66, 0), 0f, 0f, 0f, 0, Optional.empty()
        ));
        server.sendPacket("Bob", new WrapperPlayServerEntityMetadata(
                bubbleEntityId,
                List.of(new EntityData<>(23, EntityDataTypes.ADV_COMPONENT, Component.text("Привет баббл!")))
        ));
        server.sendPacket("Bob", new WrapperPlayServerSetPassengers(alice.entityId(), new int[]{bubbleEntityId}));

        EntityTracker.TrackedEntity bubble = bob.entities().awaitPassengerOf(
                alice.entityId(),
                entity -> entity.type().equals(EntityTypes.TEXT_DISPLAY) && entity.containsMetadataText("Привет баббл!"),
                Duration.ofSeconds(2),
                "TextDisplay bubble mounted on Alice"
        );
        assertEquals(bubbleEntityId, bubble.entityId());

        server.sendPacket("Bob", new WrapperPlayServerDestroyEntities(bubbleEntityId));
        bob.entities().awaitDestroyed(bubbleEntityId, Duration.ofSeconds(2));
    }

    @Test
    void verifiesDistanceFilteringAndPacketGuiRoundTrip(InMemoryMinecraftServer server) {
        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");
        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");

        // Nearby (10 blocks) receives local broadcast; far (250 blocks) does not
        server.nativeBridge().teleportPlayer("Alice", "world", 0, 64, 0);
        server.nativeBridge().teleportPlayer("Bob", "world", 10, 64, 0);

        long nearMark = bob.mark();
        server.sendPacketInRange("Alice", 50.0, new WrapperPlayServerSystemChatMessage(false, Component.text("NearMessage")));
        bob.expectChat().since(nearMark).containsPlain("NearMessage").within(Duration.ofSeconds(2));

        server.nativeBridge().teleportPlayer("Bob", "world", 250, 64, 0);
        long farMark = bob.mark();
        server.sendPacketInRange("Alice", 50.0, new WrapperPlayServerSystemChatMessage(false, Component.text("TooFarMessage")));
        bob.expectChat().since(farMark).containsPlain("TooFarMessage").assertAbsentFor(Duration.ofMillis(150));

        // Packet GUI open -> slot -> click -> server receives click -> close
        AtomicInteger clickedSlot = new AtomicInteger(-1);
        server.onClientPacket(PacketType.Play.Client.CLICK_WINDOW, (player, frame) -> {
            WrapperPlayClientClickWindow click = player.decodePacket(frame, WrapperPlayClientClickWindow::new);
            clickedSlot.set(click.getSlot());
            server.sendPacket(player, new WrapperPlayServerCloseWindow(click.getWindowId()));
        });

        server.sendPacket("Alice", new WrapperPlayServerOpenWindow(7, 2, Component.text("Chat Settings")));
        server.sendPacket("Alice", new WrapperPlayServerSetSlot(7, 0, 13, ItemStack.builder().type(ItemTypes.DIAMOND).build()));

        InventoryState.OpenInventory menu = alice.inventory().awaitOpen(inv -> inv.titlePlain().equals("Chat Settings"), Duration.ofSeconds(2));
        ItemStack slot13 = alice.inventory().awaitSlot(13, item -> item.getType().equals(ItemTypes.DIAMOND), Duration.ofSeconds(2));
        assertNotNull(slot13);

        alice.clickWindowSlot(menu.containerId(), 13, 0);
        alice.inventory().awaitClosed(Duration.ofSeconds(2));
        assertEquals(13, clickedSlot.get());
    }

    @Test
    void verifiesBossBarAndLoginBanRejection(InMemoryMinecraftServer server) {
        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");

        UUID bossBarId = UUID.randomUUID();
        WrapperPlayServerBossBar addBar = new WrapperPlayServerBossBar(bossBarId, WrapperPlayServerBossBar.Action.ADD);
        addBar.setTitle(Component.text("Event Starting!"));
        addBar.setHealth(0.75f);
        addBar.setColor(BossBar.Color.BLUE);
        addBar.setOverlay(BossBar.Overlay.PROGRESS);
        addBar.setFlags(EnumSet.noneOf(BossBar.Flag.class));
        server.sendPacket("Alice", addBar);

        BossBarState.TrackedBossBar bar = alice.bossBars().awaitBossBar(
                b -> b.titlePlain().equals("Event Starting!") && Math.abs(b.health() - 0.75f) < 0.01f,
                Duration.ofSeconds(2)
        );
        assertEquals(bossBarId, bar.uniqueId());

        server.banPlayer("BannedUser", Component.text("Maintenance mode"));
        Component disconnect = server.connectExpectingDisconnect("BannedUser");
        assertTrue(PlainTextComponentSerializer.plainText().serialize(disconnect).contains("Maintenance mode"));
        server.pardonPlayer("BannedUser");
    }

    @ParameterizedTest
    @EnumSource(
            value = ServerVersion.class,
            names = {"V_1_8_8", "V_1_12_2", "V_1_16_5", "V_1_20_4", "V_1_21_4", "V_1_21_11", "V_26_4_1"}
    )
    void worksAcrossMinecraftProtocolErasInMilliseconds(ServerVersion version) {
        try (DebugStick debugStick = DebugStick.create();
             InMemoryMinecraftServer server = debugStick.startInMemory(version)) {

            MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");
            MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");

            // Verify join tab-list mirror works across both legacy PLAYER_INFO (1.8.8-1.19.2) and PLAYER_INFO_UPDATE (1.19.3+)
            bob.tabList().awaitEntry("Alice", entry -> entry.username() != null, Duration.ofSeconds(2));

            // Verify teleport works across both 1.8.8 (no TELEPORT_CONFIRM) and 1.9+ (with TELEPORT_CONFIRM)
            server.nativeBridge().teleportPlayer("Bob", "world", 12, 70, -8);

            long mark = bob.mark();
            alice.sendChat("Cross-version " + version.getReleaseName());

            bob.expectChat()
                    .since(mark)
                    .containsPlain("Cross-version " + version.getReleaseName())
                    .within(Duration.ofSeconds(2));
        }
    }

    @Test
    void verifiesLegacy188TabDisplayNameAndChat() {
        try (DebugStick debugStick = DebugStick.create();
             InMemoryMinecraftServer server = debugStick.startInMemory(ServerVersion.V_1_8_8)) {

            MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");
            MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");

            WrapperPlayServerPlayerInfo.PlayerData renamedAlice = new WrapperPlayServerPlayerInfo.PlayerData(
                    Component.text("[MVP] Alice", NamedTextColor.AQUA),
                    new UserProfile(alice.uniqueId(), "Alice"),
                    GameMode.SURVIVAL,
                    22
            );
            server.sendPacket("Bob", new WrapperPlayServerPlayerInfo(
                    WrapperPlayServerPlayerInfo.Action.UPDATE_DISPLAY_NAME, renamedAlice
            ));

            TabListState.TabEntry entry = bob.tabList().awaitEntry(
                    "Alice",
                    candidate -> candidate.displayNamePlain().contains("[MVP] Alice"),
                    Duration.ofSeconds(2)
            );
            assertEquals("[MVP] Alice", entry.displayNamePlain());
        }
    }

}
