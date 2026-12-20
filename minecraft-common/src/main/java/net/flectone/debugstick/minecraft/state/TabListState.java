package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerListHeaderAndFooter;
import java.time.Duration;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors the client's Tab list entries ({@code PLAYER_INFO_UPDATE} / {@code PLAYER_INFO_REMOVE})
 * and header/footer ({@code PLAYER_LIST_HEADER_AND_FOOTER}).
 */
@NullMarked
public final class TabListState {

    private final Map<UUID, MutableTabEntry> entries = new ConcurrentHashMap<>();
    private final StateWaiter waiter = new StateWaiter();

    private volatile Component header = Component.empty();
    private volatile Component footer = Component.empty();

    public void onPlayerInfoUpdate(WrapperPlayServerPlayerInfoUpdate packet) {
        EnumSet<WrapperPlayServerPlayerInfoUpdate.Action> actions = packet.getActions();
        for (WrapperPlayServerPlayerInfoUpdate.PlayerInfo info : packet.getEntries()) {
            UUID uuid = info.getProfileId();
            if (uuid == null) {
                continue;
            }

            MutableTabEntry entry = entries.computeIfAbsent(uuid, MutableTabEntry::new);
            if (actions.contains(WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER) && info.getGameProfile() != null) {
                entry.username = info.getGameProfile().getName();
            }

            if (actions.contains(WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_DISPLAY_NAME)) {
                entry.displayName = info.getDisplayName();
            }

            if (actions.contains(WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED)) {
                entry.listed = info.isListed();
            }

            if (actions.contains(WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LATENCY)) {
                entry.latency = info.getLatency();
            }

            if (actions.contains(WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_GAME_MODE)) {
                entry.gameMode = info.getGameMode();
            }
        }

        waiter.notifyUpdated();
    }

    public void onLegacyPlayerInfo(WrapperPlayServerPlayerInfo packet) {
        WrapperPlayServerPlayerInfo.Action action = packet.getAction();
        if (action == null) {
            return;
        }

        for (WrapperPlayServerPlayerInfo.PlayerData data : packet.getPlayerDataList()) {
            UserProfile profile = data.getUserProfile();
            if (profile == null || profile.getUUID() == null) {
                continue;
            }

            UUID uuid = profile.getUUID();
            if (action == WrapperPlayServerPlayerInfo.Action.REMOVE_PLAYER) {
                entries.remove(uuid);
                continue;
            }

            MutableTabEntry entry = entries.computeIfAbsent(uuid, MutableTabEntry::new);
            switch (action) {
                case ADD_PLAYER -> {
                    entry.username = profile.getName();
                    entry.gameMode = data.getGameMode();
                    entry.latency = data.getPing();
                    entry.displayName = data.getDisplayName();
                    entry.listed = true;
                }
                case UPDATE_GAME_MODE -> entry.gameMode = data.getGameMode();
                case UPDATE_LATENCY -> entry.latency = data.getPing();
                case UPDATE_DISPLAY_NAME -> entry.displayName = data.getDisplayName();
                default -> {
                }
            }
        }

        waiter.notifyUpdated();
    }

    public void onPlayerInfoRemove(WrapperPlayServerPlayerInfoRemove packet) {
        for (UUID uuid : packet.getProfileIds()) {
            entries.remove(uuid);
        }

        waiter.notifyUpdated();
    }

    public void onHeaderFooter(WrapperPlayServerPlayerListHeaderAndFooter packet) {
        this.header = packet.getHeader();
        this.footer = packet.getFooter();
        waiter.notifyUpdated();
    }

    public Component header() {
        return header;
    }

    public String headerPlain() {
        return PlainTextComponentSerializer.plainText().serialize(header);
    }

    public Component footer() {
        return footer;
    }

    public String footerPlain() {
        return PlainTextComponentSerializer.plainText().serialize(footer);
    }

    public void clear() {
        entries.clear();
        header = Component.empty();
        footer = Component.empty();
        waiter.notifyUpdated();
    }

    public Collection<TabEntry> entries() {
        return entries.values().stream().map(MutableTabEntry::snapshot).toList();
    }

    public List<TabEntry> entries(String username) {
        return entries.values().stream()
                .filter(entry -> username.equalsIgnoreCase(entry.username))
                .map(MutableTabEntry::snapshot)
                .toList();
    }

    public @Nullable TabEntry entry(String username) {
        return entries.values().stream()
                .filter(entry -> username.equalsIgnoreCase(entry.username))
                .findFirst()
                .map(MutableTabEntry::snapshot)
                .orElse(null);
    }

    public TabEntry awaitEntry(String username, Predicate<TabEntry> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    TabEntry entry = entry(username);
                    return entry != null && predicate.test(entry) ? entry : null;
                },
                timeout,
                "TabEntry for '" + username + "'"
        );
    }

    public void awaitRemoved(String username, Duration timeout) {
        waiter.awaitNonNull(
                () -> entries(username).isEmpty() ? Boolean.TRUE : null,
                timeout,
                "TabEntry removal for '" + username + "'"
        );
    }

    public void awaitHeaderFooter(Predicate<String> headerPredicate, Predicate<String> footerPredicate, Duration timeout) {
        waiter.awaitNonNull(
                () -> headerPredicate.test(headerPlain()) && footerPredicate.test(footerPlain()) ? Boolean.TRUE : null,
                timeout,
                "Tab header/footer match"
        );
    }

    @NullMarked
    public record TabEntry(
            UUID uniqueId,
            @Nullable String username,
            @Nullable Component displayName,
            boolean listed,
            int latency,
            @Nullable GameMode gameMode
    ) {

        public String displayNamePlain() {
            if (displayName == null) {
                return username != null ? username : "";
            }

            return PlainTextComponentSerializer.plainText().serialize(displayName);
        }

    }

    private static final class MutableTabEntry {

        private final UUID uniqueId;
        private volatile @Nullable String username;
        private volatile @Nullable Component displayName;
        private volatile boolean listed = true;
        private volatile int latency;
        private volatile @Nullable GameMode gameMode;

        private MutableTabEntry(UUID uniqueId) {
            this.uniqueId = uniqueId;
        }

        private TabEntry snapshot() {
            return new TabEntry(uniqueId, username, displayName, listed, latency, gameMode);
        }

    }

}
