package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.wrapper.common.server.WrapperCommonServerServerLinks;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerServerLinks;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors Minecraft 1.21+ server links ({@code SERVER_LINKS}) displayed in the pause menu.
 */
@NullMarked
public final class ServerLinksState {

    private final StateWaiter waiter = new StateWaiter();

    private volatile List<ServerLinkEntry> links = List.of();

    public void onServerLinks(WrapperPlayServerServerLinks packet) {
        this.links = packet.getLinks().stream()
                .map(link -> new ServerLinkEntry(
                        link.getKnownType(),
                        link.getCustomType(),
                        link.getUrl()
                ))
                .toList();
        waiter.notifyUpdated();
    }

    public void clear() {
        this.links = List.of();
        waiter.notifyUpdated();
    }

    public List<ServerLinkEntry> links() {
        return links;
    }

    public List<ServerLinkEntry> awaitLinks(Predicate<List<ServerLinkEntry>> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    List<ServerLinkEntry> snapshot = links;
                    return predicate.test(snapshot) ? snapshot : null;
                },
                timeout,
                "ServerLinks matching predicate"
        );
    }

    @NullMarked
    public record ServerLinkEntry(
            WrapperCommonServerServerLinks.@Nullable KnownType knownType,
            @Nullable Component displayName,
            String url
    ) {

        public String labelPlain() {
            if (displayName != null) {
                return PlainTextComponentSerializer.plainText().serialize(displayName);
            }

            return knownType != null ? knownType.name() : "";
        }

    }

}
