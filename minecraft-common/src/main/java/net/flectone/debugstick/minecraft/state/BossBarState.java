package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBossBar;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors client-visible boss bars ({@code BOSS_BAR}).
 */
@NullMarked
public final class BossBarState {

    private final Map<UUID, MutableBossBar> bossBars = new ConcurrentHashMap<>();
    private final StateWaiter waiter = new StateWaiter();

    public void onBossBar(WrapperPlayServerBossBar packet) {
        UUID uuid = packet.getUUID();
        switch (packet.getAction()) {
            case ADD -> {
                MutableBossBar bar = new MutableBossBar(uuid);
                bar.title = packet.getTitle();
                bar.health = packet.getHealth();
                bossBars.put(uuid, bar);
            }
            case REMOVE -> bossBars.remove(uuid);
            case UPDATE_TITLE -> {
                MutableBossBar bar = bossBars.get(uuid);
                if (bar != null) {
                    bar.title = packet.getTitle();
                }
            }
            case UPDATE_HEALTH -> {
                MutableBossBar bar = bossBars.get(uuid);
                if (bar != null) {
                    bar.health = packet.getHealth();
                }
            }
            default -> {
            }
        }

        waiter.notifyUpdated();
    }

    public Collection<TrackedBossBar> all() {
        return bossBars.values().stream().map(MutableBossBar::snapshot).toList();
    }

    public @Nullable TrackedBossBar byId(UUID uuid) {
        MutableBossBar bar = bossBars.get(uuid);
        return bar != null ? bar.snapshot() : null;
    }

    public TrackedBossBar awaitBossBar(Predicate<TrackedBossBar> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> bossBars.values().stream().map(MutableBossBar::snapshot).filter(predicate).findFirst().orElse(null),
                timeout,
                "boss bar matching predicate"
        );
    }

    @NullMarked
    public record TrackedBossBar(UUID uniqueId, Component title, float health) {

        public String titlePlain() {
            return PlainTextComponentSerializer.plainText().serialize(title);
        }

    }

    private static final class MutableBossBar {

        private final UUID uniqueId;
        private volatile Component title = Component.empty();
        private volatile float health = 1.0f;

        private MutableBossBar(UUID uniqueId) {
            this.uniqueId = uniqueId;
        }

        private TrackedBossBar snapshot() {
            return new TrackedBossBar(uniqueId, title, health);
        }

    }

}
