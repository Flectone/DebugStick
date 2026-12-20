package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPluginMessage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import org.jspecify.annotations.NullMarked;

/**
 * Records custom plugin messages ({@code PLUGIN_MESSAGE}) received from the server or proxy.
 */
@NullMarked
public final class PluginMessageState {

    private final List<PluginPayload> messages = new CopyOnWriteArrayList<>();
    private final StateWaiter waiter = new StateWaiter();

    public void onPluginMessage(WrapperPlayServerPluginMessage packet) {
        byte[] data = packet.getData() != null ? packet.getData().clone() : new byte[0];
        messages.add(new PluginPayload(packet.getChannelName(), data));
        waiter.notifyUpdated();
    }

    public int mark() {
        return messages.size();
    }

    public List<PluginPayload> all() {
        return List.copyOf(messages);
    }

    public List<PluginPayload> since(int mark) {
        List<PluginPayload> snapshot = List.copyOf(messages);
        if (mark >= snapshot.size()) {
            return List.of();
        }

        return snapshot.subList(Math.max(0, mark), snapshot.size());
    }

    public PluginPayload awaitMessage(String channelName, Duration timeout) {
        return awaitMessageSince(0, payload -> payload.channel().equals(channelName), timeout);
    }

    public PluginPayload awaitMessageSince(int mark, Predicate<PluginPayload> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> since(mark).stream().filter(predicate).findFirst().orElse(null),
                timeout,
                "PLUGIN_MESSAGE matching predicate"
        );
    }

    @NullMarked
    public record PluginPayload(String channel, byte[] data) {

        public String dataAsUtf8() {
            return new String(data, StandardCharsets.UTF_8);
        }

    }

}
