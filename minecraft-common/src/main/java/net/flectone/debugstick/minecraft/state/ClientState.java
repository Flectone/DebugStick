package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerAttachEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBossBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerClearTitles;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDeclareCommands;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisplayScoreboard;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntitySoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerParticle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerListHeaderAndFooter;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerRemoveEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResetScore;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackSend;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerScoreboardObjective;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerServerLinks;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleSubtitle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleText;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleTimes;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerShowDialog;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnLivingEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnPlayer;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTabComplete;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTimeUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTitle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateHealth;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateScore;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import net.flectone.debugstick.minecraft.RawPacketFrame;
import org.jspecify.annotations.NullMarked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Aggregated client-side world and UI state mirror updated automatically from inbound packets.
 */
@NullMarked
public final class ClientState {

    private static final Logger LOGGER = LoggerFactory.getLogger(ClientState.class);

    private final EntityTracker entities = new EntityTracker();
    private final TabListState tabList = new TabListState();
    private final ScoreboardState scoreboard = new ScoreboardState();
    private final InventoryState inventory = new InventoryState();
    private final BossBarState bossBars = new BossBarState();
    private final TitleState titles = new TitleState();
    private final SoundState sounds = new SoundState();
    private final ParticleState particles = new ParticleState();
    private final CommandState commands = new CommandState();
    private final PluginMessageState pluginMessages = new PluginMessageState();
    private final ToastState toasts = new ToastState();
    private final ResourcePackState resourcePacks = new ResourcePackState();
    private final DialogState dialogs = new DialogState();
    private final ServerLinksState serverLinks = new ServerLinksState();
    private final WorldState world = new WorldState();

    public EntityTracker entities() {
        return entities;
    }

    public TabListState tabList() {
        return tabList;
    }

    public ScoreboardState scoreboard() {
        return scoreboard;
    }

    public InventoryState inventory() {
        return inventory;
    }

    public BossBarState bossBars() {
        return bossBars;
    }

    public TitleState titles() {
        return titles;
    }

    public SoundState sounds() {
        return sounds;
    }

    public ParticleState particles() {
        return particles;
    }

    public CommandState commands() {
        return commands;
    }

    public PluginMessageState pluginMessages() {
        return pluginMessages;
    }

    public ToastState toasts() {
        return toasts;
    }

    public ResourcePackState resourcePacks() {
        return resourcePacks;
    }

    public DialogState dialogs() {
        return dialogs;
    }

    public ServerLinksState serverLinks() {
        return serverLinks;
    }

    public WorldState world() {
        return world;
    }

    /**
     * Resets per-server world/tab state when re-entering CONFIGURATION during a proxy server switch,
     * matching vanilla Minecraft's client-side state lifecycle.
     */
    public void resetOnServerSwitch() {
        entities.clear();
        tabList.clear();
        serverLinks.clear();
    }

    public void onPlayPacket(User user, Object channel, RawPacketFrame frame) {
        PacketTypeCommon type = frame.packetType();
        if (type == null) {
            return;
        }

        try {
            if (type == PacketType.Play.Server.SPAWN_ENTITY) {
                entities.onSpawnEntity(frame.decode(user, channel, WrapperPlayServerSpawnEntity::new));
            } else if (type == PacketType.Play.Server.SPAWN_LIVING_ENTITY) {
                entities.onSpawnLivingEntity(frame.decode(user, channel, WrapperPlayServerSpawnLivingEntity::new));
            } else if (type == PacketType.Play.Server.SPAWN_PLAYER) {
                entities.onSpawnPlayer(frame.decode(user, channel, WrapperPlayServerSpawnPlayer::new));
            } else if (type == PacketType.Play.Server.ENTITY_METADATA) {
                entities.onEntityMetadata(frame.decode(user, channel, WrapperPlayServerEntityMetadata::new));
            } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE) {
                entities.onEntityRelativeMove(frame.decode(user, channel, WrapperPlayServerEntityRelativeMove::new));
            } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
                entities.onEntityRelativeMoveAndRotation(frame.decode(user, channel, WrapperPlayServerEntityRelativeMoveAndRotation::new));
            } else if (type == PacketType.Play.Server.ENTITY_TELEPORT) {
                entities.onEntityTeleport(frame.decode(user, channel, WrapperPlayServerEntityTeleport::new));
            } else if (type == PacketType.Play.Server.ENTITY_EQUIPMENT) {
                entities.onEntityEquipment(frame.decode(user, channel, WrapperPlayServerEntityEquipment::new));
            } else if (type == PacketType.Play.Server.ENTITY_EFFECT) {
                entities.onEntityEffect(frame.decode(user, channel, WrapperPlayServerEntityEffect::new));
            } else if (type == PacketType.Play.Server.REMOVE_ENTITY_EFFECT) {
                entities.onRemoveEntityEffect(frame.decode(user, channel, WrapperPlayServerRemoveEntityEffect::new));
            } else if (type == PacketType.Play.Server.SET_PASSENGERS) {
                entities.onSetPassengers(frame.decode(user, channel, WrapperPlayServerSetPassengers::new));
            } else if (type == PacketType.Play.Server.ATTACH_ENTITY) {
                entities.onAttachEntity(frame.decode(user, channel, WrapperPlayServerAttachEntity::new));
            } else if (type == PacketType.Play.Server.DESTROY_ENTITIES) {
                entities.onDestroyEntities(frame.decode(user, channel, WrapperPlayServerDestroyEntities::new));
            } else if (type == PacketType.Play.Server.PLAYER_INFO_UPDATE) {
                tabList.onPlayerInfoUpdate(frame.decode(user, channel, WrapperPlayServerPlayerInfoUpdate::new));
            } else if (type == PacketType.Play.Server.PLAYER_INFO) {
                tabList.onLegacyPlayerInfo(frame.decode(user, channel, WrapperPlayServerPlayerInfo::new));
            } else if (type == PacketType.Play.Server.PLAYER_INFO_REMOVE) {
                tabList.onPlayerInfoRemove(frame.decode(user, channel, WrapperPlayServerPlayerInfoRemove::new));
            } else if (type == PacketType.Play.Server.PLAYER_LIST_HEADER_AND_FOOTER) {
                tabList.onHeaderFooter(frame.decode(user, channel, WrapperPlayServerPlayerListHeaderAndFooter::new));
            } else if (type == PacketType.Play.Server.TEAMS) {
                scoreboard.onTeamPacket(frame.decode(user, channel, WrapperPlayServerTeams::new));
            } else if (type == PacketType.Play.Server.SCOREBOARD_OBJECTIVE) {
                scoreboard.onObjectivePacket(frame.decode(user, channel, WrapperPlayServerScoreboardObjective::new));
            } else if (type == PacketType.Play.Server.DISPLAY_SCOREBOARD) {
                scoreboard.onDisplayScoreboard(frame.decode(user, channel, WrapperPlayServerDisplayScoreboard::new));
            } else if (type == PacketType.Play.Server.UPDATE_SCORE) {
                scoreboard.onUpdateScore(frame.decode(user, channel, WrapperPlayServerUpdateScore::new));
            } else if (type == PacketType.Play.Server.RESET_SCORE) {
                scoreboard.onResetScore(frame.decode(user, channel, WrapperPlayServerResetScore::new));
            } else if (type == PacketType.Play.Server.OPEN_WINDOW) {
                inventory.onOpenWindow(frame.decode(user, channel, WrapperPlayServerOpenWindow::new));
            } else if (type == PacketType.Play.Server.WINDOW_ITEMS) {
                inventory.onWindowItems(frame.decode(user, channel, WrapperPlayServerWindowItems::new));
            } else if (type == PacketType.Play.Server.SET_SLOT) {
                inventory.onSetSlot(frame.decode(user, channel, WrapperPlayServerSetSlot::new));
            } else if (type == PacketType.Play.Server.CLOSE_WINDOW) {
                inventory.onCloseWindow(frame.decode(user, channel, WrapperPlayServerCloseWindow::new));
            } else if (type == PacketType.Play.Server.BOSS_BAR) {
                bossBars.onBossBar(frame.decode(user, channel, WrapperPlayServerBossBar::new));
            } else if (type == PacketType.Play.Server.SET_TITLE_TEXT) {
                titles.onTitleText(frame.decode(user, channel, WrapperPlayServerSetTitleText::new));
            } else if (type == PacketType.Play.Server.SET_TITLE_SUBTITLE) {
                titles.onSubtitle(frame.decode(user, channel, WrapperPlayServerSetTitleSubtitle::new));
            } else if (type == PacketType.Play.Server.SET_TITLE_TIMES) {
                titles.onTitleTimes(frame.decode(user, channel, WrapperPlayServerSetTitleTimes::new));
            } else if (type == PacketType.Play.Server.CLEAR_TITLES) {
                titles.onClearTitles(frame.decode(user, channel, WrapperPlayServerClearTitles::new));
            } else if (type == PacketType.Play.Server.TITLE) {
                titles.onLegacyTitle(frame.decode(user, channel, WrapperPlayServerTitle::new));
            } else if (type == PacketType.Play.Server.SOUND_EFFECT) {
                sounds.onSoundEffect(frame.decode(user, channel, WrapperPlayServerSoundEffect::new));
            } else if (type == PacketType.Play.Server.ENTITY_SOUND_EFFECT) {
                sounds.onEntitySoundEffect(frame.decode(user, channel, WrapperPlayServerEntitySoundEffect::new));
            } else if (type == PacketType.Play.Server.PARTICLE) {
                particles.onParticle(frame.decode(user, channel, WrapperPlayServerParticle::new));
            } else if (type == PacketType.Play.Server.DECLARE_COMMANDS) {
                commands.onDeclareCommands(frame.decode(user, channel, WrapperPlayServerDeclareCommands::new));
            } else if (type == PacketType.Play.Server.TAB_COMPLETE) {
                commands.onTabComplete(frame.decode(user, channel, WrapperPlayServerTabComplete::new));
            } else if (type == PacketType.Play.Server.PLUGIN_MESSAGE) {
                pluginMessages.onPluginMessage(frame.decode(user, channel, WrapperPlayServerPluginMessage::new));
            } else if (type == PacketType.Play.Server.UPDATE_ADVANCEMENTS) {
                toasts.onUpdateAdvancements(frame.decode(user, channel, WrapperPlayServerUpdateAdvancements::new));
            } else if (type == PacketType.Play.Server.RESOURCE_PACK_SEND) {
                resourcePacks.onResourcePackSend(frame.decode(user, channel, WrapperPlayServerResourcePackSend::new));
            } else if (type == PacketType.Play.Server.RESOURCE_PACK_REMOVE) {
                resourcePacks.onResourcePackRemove(frame.decode(user, channel, WrapperPlayServerResourcePackRemove::new));
            } else if (type == PacketType.Play.Server.SHOW_DIALOG) {
                dialogs.onShowDialog(frame.decode(user, channel, WrapperPlayServerShowDialog::new));
            } else if (type == PacketType.Play.Server.CLEAR_DIALOG) {
                dialogs.onClearDialog();
            } else if (type == PacketType.Play.Server.SERVER_LINKS) {
                serverLinks.onServerLinks(frame.decode(user, channel, WrapperPlayServerServerLinks::new));
            } else if (type == PacketType.Play.Server.BLOCK_CHANGE) {
                world.onBlockChange(frame.decode(user, channel, WrapperPlayServerBlockChange::new));
            } else if (type == PacketType.Play.Server.TIME_UPDATE) {
                world.onTimeUpdate(frame.decode(user, channel, WrapperPlayServerTimeUpdate::new));
            } else if (type == PacketType.Play.Server.UPDATE_HEALTH) {
                world.onUpdateHealth(frame.decode(user, channel, WrapperPlayServerUpdateHealth::new));
            }
        } catch (Exception exception) {
            LOGGER.debug("Skipping ClientState update for {} ({}): {}", type.getName(), frame.clientVersion(), exception.getMessage());
        }
    }

}
