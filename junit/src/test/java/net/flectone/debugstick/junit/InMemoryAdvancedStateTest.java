package net.flectone.debugstick.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.advancements.Advancement;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementDisplay;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementHolder;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementType;
import com.github.retrooper.packetevents.protocol.chat.Node;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.particle.Particle;
import com.github.retrooper.packetevents.protocol.particle.type.ParticleTypes;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.protocol.potion.PotionTypes;
import com.github.retrooper.packetevents.protocol.sound.SoundCategory;
import com.github.retrooper.packetevents.protocol.sound.Sounds;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientNameItem;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientResourcePackStatus;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTabComplete;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientUpdateSign;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDeclareCommands;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerParticle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerRemoveEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackSend;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleSubtitle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleText;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleTimes;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTabComplete;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTimeUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateHealth;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.minecraft.MinecraftClient;
import net.flectone.debugstick.minecraft.inmemory.InMemoryMinecraftServer;
import net.flectone.debugstick.minecraft.state.CommandState;
import net.flectone.debugstick.minecraft.state.EntityTracker;
import net.flectone.debugstick.minecraft.state.ParticleState;
import net.flectone.debugstick.minecraft.state.PluginMessageState;
import net.flectone.debugstick.minecraft.state.ResourcePackState;
import net.flectone.debugstick.minecraft.state.SoundState;
import net.flectone.debugstick.minecraft.state.TitleState;
import net.flectone.debugstick.minecraft.state.ToastState;
import net.flectone.debugstick.minecraft.state.WorldState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

@DebugStickTest(platform = Platform.IN_MEMORY, version = ServerVersion.V_1_21_4)
class InMemoryAdvancedStateTest {

    @Test
    void verifiesRichChatActionBarTitlesSoundsAndParticles(InMemoryMinecraftServer server) {
        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");

        // Rich Adventure chat component + actionbar
        long chatMark = alice.mark();
        Component richMessage = Component.text("[PM] Alice", TextColor.fromHexString("#44CCFF"))
                .decorate(TextDecoration.BOLD)
                .hoverEvent(HoverEvent.showText(Component.text("Click to reply")))
                .clickEvent(ClickEvent.suggestCommand("/r "));
        server.sendPacket("Alice", new WrapperPlayServerSystemChatMessage(false, richMessage));
        server.sendPacket("Alice", new WrapperPlayServerSystemChatMessage(true, Component.text("HP: 20/20")));

        alice.expectChat()
                .since(chatMark)
                .containsPlain("[PM] Alice")
                .hasHexColor("#44CCFF")
                .hasDecoration(TextDecoration.BOLD)
                .hasHoverText("Click to reply")
                .hasClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/r ")
                .within(Duration.ofSeconds(2));

        alice.expectActionBar().since(chatMark).equalsPlain("HP: 20/20").within(Duration.ofSeconds(2));

        // Titles
        server.sendPacket("Alice", new WrapperPlayServerSetTitleTimes(5, 40, 10));
        server.sendPacket("Alice", new WrapperPlayServerSetTitleText(Component.text("Victory!")));
        server.sendPacket("Alice", new WrapperPlayServerSetTitleSubtitle(Component.text("Round 1")));

        TitleState.Snapshot title = alice.titles().awaitTitle(
                s -> s.titlePlain().equals("Victory!") && s.subtitlePlain().equals("Round 1") && s.stayTicks() == 40,
                Duration.ofSeconds(2)
        );
        assertEquals(5, title.fadeInTicks());

        // Sounds
        server.sendPacket("Alice", new WrapperPlayServerSoundEffect(
                Sounds.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.MASTER, new Vector3i(0, 64, 0), 1.0f, 1.2f
        ));
        SoundState.PlayedSound sound = alice.sounds().awaitSound("experience_orb.pickup", Duration.ofSeconds(2));
        assertEquals(1.2f, sound.pitch(), 0.01f);

        // Particles
        server.sendPacket("Alice", new WrapperPlayServerParticle(
                new Particle<>(ParticleTypes.HEART), true, new Vector3d(1, 65, 2), new Vector3f(0.2f, 0.2f, 0.2f), 0.1f, 5
        ));
        ParticleState.SpawnedParticle particle = alice.particles().awaitParticle("heart", Duration.ofSeconds(2));
        assertEquals(5, particle.count());
    }

    @Test
    void verifiesDeclareCommandsTabCompletePluginMessagesToastsAndResourcePacks(InMemoryMinecraftServer server) {
        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");

        // DECLARE_COMMANDS
        Node root = new Node(Node.TYPE_ROOT, List.of(1, 2), 0, null, (Integer) null, null, null);
        Node msgNode = new Node((byte) (Node.TYPE_LITERAL | Node.FLAG_EXECUTABLE), List.of(), 0, "msg", (Integer) null, null, null);
        Node helpNode = new Node((byte) (Node.TYPE_LITERAL | Node.FLAG_EXECUTABLE), List.of(), 0, "help", (Integer) null, null, null);
        server.sendPacket("Alice", new WrapperPlayServerDeclareCommands(List.of(root, msgNode, helpNode), 0));

        alice.commands().awaitCommand("msg", Duration.ofSeconds(2));
        assertTrue(alice.commands().hasCommand("help"));
        assertFalse(alice.commands().hasCommand("ban"));

        // TAB_COMPLETE round-trip
        server.onClientPacket(PacketType.Play.Client.TAB_COMPLETE, (player, frame) -> {
            WrapperPlayClientTabComplete request = player.decodePacket(frame, WrapperPlayClientTabComplete::new);
            int txId = request.getTransactionId().orElse(0);
            server.sendPacket(player, new WrapperPlayServerTabComplete(
                    txId,
                    new WrapperPlayServerTabComplete.CommandRange(5, 8),
                    List.of(
                            new WrapperPlayServerTabComplete.CommandMatch("Alice", Component.text("Online player")),
                            new WrapperPlayServerTabComplete.CommandMatch("Alex", null)
                    )
            ));
        });

        int completionMark = alice.commands().markCompletions();
        alice.requestTabComplete("/msg Al");
        CommandState.TabCompletionResponse completions = alice.commands().awaitCompletionSince(
                completionMark, response -> response.contains("Alice") && response.contains("Alex"), Duration.ofSeconds(2)
        );
        assertEquals(2, completions.suggestions().size());

        // PLUGIN_MESSAGE round-trip
        server.onClientPacket(PacketType.Play.Client.PLUGIN_MESSAGE, (player, frame) -> {
            WrapperPlayClientPluginMessage incoming = player.decodePacket(frame, WrapperPlayClientPluginMessage::new);
            server.sendPacket(player, new WrapperPlayServerPluginMessage(
                    incoming.getChannelName(),
                    ("echo:" + new String(incoming.getData(), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8)
            ));
        });

        alice.sendPluginMessage("debugstick:ping", "hello".getBytes(StandardCharsets.UTF_8));
        PluginMessageState.PluginPayload reply = alice.pluginMessages().awaitMessage("debugstick:ping", Duration.ofSeconds(2));
        assertEquals("echo:hello", reply.dataAsUtf8());

        // Advancements / Toasts
        AdvancementDisplay display = new AdvancementDisplay(
                Component.text("First Steps"),
                Component.text("Joined the server"),
                ItemStack.builder().type(ItemTypes.DIAMOND).build(),
                AdvancementType.GOAL,
                null,
                true,
                false
        );
        AdvancementHolder holder = new AdvancementHolder(
                new ResourceLocation("debugstick", "first_steps"),
                new Advancement(null, display, List.of(), false)
        );
        server.sendPacket("Alice", new WrapperPlayServerUpdateAdvancements(false, List.of(holder), Set.of(), Map.of(), true));

        ToastState.TrackedToast toast = alice.toasts().awaitToast("First Steps", Duration.ofSeconds(2));
        assertEquals(AdvancementType.GOAL, toast.type());

        // Resource Pack send -> client response -> remove
        UUID packId = UUID.randomUUID();
        AtomicReference<WrapperPlayClientResourcePackStatus.Result> packStatus = new AtomicReference<>();
        server.onClientPacket(PacketType.Play.Client.RESOURCE_PACK_STATUS, (player, frame) -> {
            WrapperPlayClientResourcePackStatus status = player.decodePacket(frame, WrapperPlayClientResourcePackStatus::new);
            packStatus.set(status.getResult());
        });

        server.sendPacket("Alice", new WrapperPlayServerResourcePackSend(packId, "https://example.invalid/pack.zip", "abc123", true, Component.text("Required pack")));
        ResourcePackState.ResourcePackEntry pack = alice.resourcePacks().awaitPack(p -> p.packId().equals(packId), Duration.ofSeconds(2));
        assertTrue(pack.required());

        alice.respondResourcePack(packId, WrapperPlayClientResourcePackStatus.Result.SUCCESSFULLY_LOADED);
        assertEquals(WrapperPlayClientResourcePackStatus.Result.SUCCESSFULLY_LOADED, packStatus.get());

        server.sendPacket("Alice", new WrapperPlayServerResourcePackRemove(packId));
        alice.resourcePacks().awaitRemoved(packId, Duration.ofSeconds(2));
    }

    @Test
    void verifiesWorldEntityMovementEquipmentEffectsAndClientInteractions(InMemoryMinecraftServer server) {
        MinecraftClient alice = (MinecraftClient) server.connectClient("Alice");

        // World block change, time, health
        server.sendPacket("Alice", new WrapperPlayServerBlockChange(
                new Vector3i(4, 65, -2), WrappedBlockState.getDefaultState(ClientVersion.V_1_21_4, StateTypes.DIAMOND_BLOCK)
        ));
        server.sendPacket("Alice", new WrapperPlayServerTimeUpdate(1000L, 6000L));
        server.sendPacket("Alice", new WrapperPlayServerUpdateHealth(14.5f, 18, 3.0f));

        WorldState.BlockSnapshot block = alice.world().awaitBlock(4, 65, -2, b -> b.blockTypeName().contains("diamond_block"), Duration.ofSeconds(2));
        assertNotNull(block);
        alice.world().awaitHealth(hp -> Math.abs(hp - 14.5f) < 0.01f, Duration.ofSeconds(2));
        assertEquals(6000L, alice.world().timeOfDay());

        // Entity spawn + move + equipment + effect + remove effect
        int npcId = 7777;
        server.sendPacket("Alice", new WrapperPlayServerSpawnEntity(
                npcId, Optional.of(UUID.randomUUID()), EntityTypes.ZOMBIE,
                new Vector3d(10, 64, 10), 0f, 0f, 0f, 0, Optional.empty()
        ));
        server.sendPacket("Alice", new WrapperPlayServerEntityRelativeMove(npcId, 1.5, 0.0, -2.0, true));
        server.sendPacket("Alice", new WrapperPlayServerEntityEquipment(
                npcId, List.of(new Equipment(EquipmentSlot.MAIN_HAND, ItemStack.builder().type(ItemTypes.IRON_SWORD).build()))
        ));
        server.sendPacket("Alice", new WrapperPlayServerEntityEffect(npcId, PotionTypes.INVISIBILITY, 0, 200, (byte) 0));

        EntityTracker.TrackedEntity npc = alice.entities().awaitEntity(
                e -> e.entityId() == npcId && Math.abs(e.x() - 11.5) < 0.05 && e.hasEffect("invisibility"),
                Duration.ofSeconds(2),
                "moved invisible NPC"
        );
        assertEquals(ItemTypes.IRON_SWORD, npc.equipmentIn(EquipmentSlot.MAIN_HAND).getType());

        server.sendPacket("Alice", new WrapperPlayServerRemoveEntityEffect(npcId, PotionTypes.INVISIBILITY));
        alice.entities().awaitEntity(e -> e.entityId() == npcId && !e.hasEffect("invisibility"), Duration.ofSeconds(2), "visible NPC");

        // Client interactions hotbar, anvil rename, sign update, swing arm
        AtomicInteger hotbarSlot = new AtomicInteger(-1);
        AtomicReference<String> anvilName = new AtomicReference<>();
        AtomicReference<String> signLine0 = new AtomicReference<>();

        server.onClientPacket(PacketType.Play.Client.HELD_ITEM_CHANGE, (player, frame) ->
                hotbarSlot.set(player.decodePacket(frame, WrapperPlayClientHeldItemChange::new).getSlot()));
        server.onClientPacket(PacketType.Play.Client.NAME_ITEM, (player, frame) ->
                anvilName.set(player.decodePacket(frame, WrapperPlayClientNameItem::new).getItemName()));
        server.onClientPacket(PacketType.Play.Client.UPDATE_SIGN, (player, frame) ->
                signLine0.set(player.decodePacket(frame, WrapperPlayClientUpdateSign::new).getTextLines()[0]));

        alice.selectHotbarSlot(4);
        alice.swingArm(InteractionHand.MAIN_HAND);
        alice.renameAnvilItem("Excalibur");
        alice.updateSign(new Vector3i(0, 64, 0), "Line 1", "Line 2");

        assertEquals(4, hotbarSlot.get());
        assertEquals("Excalibur", anvilName.get());
        assertEquals("Line 1", signLine0.get());
    }

}
