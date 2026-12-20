package net.flectone.debugstick.minecraft;

import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import net.flectone.debugstick.common.PacketDirection;
import net.flectone.debugstick.common.PacketRecorder;
import net.flectone.debugstick.common.RecordedPacket;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Fluent asynchronous expectation for any typed PacketEventsModern serverbound-to-client wrapper.
 */
@NullMarked
public final class PacketExpectation<T extends PacketWrapper<?>> {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);

    private final PacketRecorder recorder;
    private final User user;
    private final Object channel;
    private final PacketTypeCommon expectedType;
    private final Function<PacketSendEvent, T> wrapperFactory;

    private long afterSequence = 0;
    private final List<Predicate<T>> predicates = new ArrayList<>();
    private final List<String> descriptions = new ArrayList<>();

    public PacketExpectation(
            PacketRecorder recorder,
            User user,
            Object channel,
            PacketTypeCommon expectedType,
            Function<PacketSendEvent, T> wrapperFactory
    ) {
        this.recorder = Objects.requireNonNull(recorder, "recorder");
        this.user = Objects.requireNonNull(user, "user");
        this.channel = Objects.requireNonNull(channel, "channel");
        this.expectedType = Objects.requireNonNull(expectedType, "expectedType");
        this.wrapperFactory = Objects.requireNonNull(wrapperFactory, "wrapperFactory");
    }

    public PacketExpectation<T> since(long sequence) {
        this.afterSequence = sequence;
        return this;
    }

    public PacketExpectation<T> matching(Predicate<T> predicate, String description) {
        predicates.add(predicate);
        descriptions.add(description);
        return this;
    }

    public PacketExpectation<T> matching(Predicate<T> predicate) {
        return matching(predicate, "custom predicate");
    }

    public T within(Duration timeout) {
        AtomicReference<@Nullable T> matchedWrapper = new AtomicReference<>();
        recorder.awaitPacket(
                afterSequence,
                packet -> {
                    T decoded = tryDecodeAndMatch(packet);
                    if (decoded != null) {
                        matchedWrapper.set(decoded);
                        return true;
                    }

                    return false;
                },
                timeout,
                buildDescription()
        );

        return Objects.requireNonNull(matchedWrapper.get());
    }

    public T await() {
        return within(DEFAULT_TIMEOUT);
    }

    public void assertAbsentFor(Duration duration) {
        recorder.awaitNoPacket(afterSequence, packet -> tryDecodeAndMatch(packet) != null, duration, buildDescription());
    }

    private @Nullable T tryDecodeAndMatch(RecordedPacket packet) {
        if (packet.direction() != PacketDirection.INBOUND) {
            return null;
        }

        Object candidate = packet.rawFrame() instanceof RawPacketFrame ? packet.rawFrame() : packet.payload();
        if (!(candidate instanceof RawPacketFrame frame) || frame.packetType() != expectedType) {
            return null;
        }

        T decoded = frame.decode(user, channel, wrapperFactory);
        for (Predicate<T> predicate : predicates) {
            if (!predicate.test(decoded)) {
                return null;
            }
        }

        return decoded;
    }

    private String buildDescription() {
        if (descriptions.isEmpty()) {
            return "packet " + expectedType.getName();
        }

        return "packet " + expectedType.getName() + " where " + String.join(" AND ", descriptions);
    }

}
