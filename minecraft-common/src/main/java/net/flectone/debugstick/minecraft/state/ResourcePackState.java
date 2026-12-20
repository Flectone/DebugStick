package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResourcePackSend;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.flectone.debugstick.common.ComponentAssertions;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors server-requested resource packs ({@code RESOURCE_PACK_SEND} / {@code RESOURCE_PACK_REMOVE}).
 */
@NullMarked
public final class ResourcePackState {

    private static final UUID LEGACY_PACK_ID = new UUID(0L, 0L);

    private final Map<UUID, ResourcePackEntry> packs = new ConcurrentHashMap<>();
    private final StateWaiter waiter = new StateWaiter();

    private volatile @Nullable ResourcePackEntry latestPack;

    public void onResourcePackSend(WrapperPlayServerResourcePackSend packet) {
        UUID packId = packet.getPackId() != null ? packet.getPackId() : LEGACY_PACK_ID;
        ResourcePackEntry entry = new ResourcePackEntry(
                packId,
                packet.getUrl(),
                packet.getHash(),
                packet.isRequired(),
                packet.getPrompt()
        );
        packs.put(packId, entry);
        latestPack = entry;
        waiter.notifyUpdated();
    }

    public void onResourcePackRemove(WrapperPlayServerResourcePackRemove packet) {
        UUID packId = packet.getPackId();
        if (packId == null) {
            packs.clear();
        } else {
            packs.remove(packId);
        }

        waiter.notifyUpdated();
    }

    public Collection<ResourcePackEntry> activePacks() {
        return List.copyOf(packs.values());
    }

    public @Nullable ResourcePackEntry latest() {
        return latestPack;
    }

    public ResourcePackEntry awaitPack(Predicate<ResourcePackEntry> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> packs.values().stream().filter(predicate).findFirst().orElse(null),
                timeout,
                "ResourcePack matching predicate"
        );
    }

    public void awaitRemoved(UUID packId, Duration timeout) {
        waiter.awaitNonNull(
                () -> packs.containsKey(packId) ? null : Boolean.TRUE,
                timeout,
                "ResourcePack " + packId + " to be removed"
        );
    }

    @NullMarked
    public record ResourcePackEntry(
            UUID packId,
            String url,
            String hash,
            boolean required,
            @Nullable Component prompt
    ) {

        public String promptPlain() {
            return prompt != null ? ComponentAssertions.plainText(prompt) : "";
        }

    }

}
