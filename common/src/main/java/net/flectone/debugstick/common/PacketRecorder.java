package net.flectone.debugstick.common;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Thread-safe packet timeline recorder with event-driven asynchronous waiters.
 */
@NullMarked
public final class PacketRecorder {

    private static final int DEFAULT_MAX_HISTORY = 4096;

    private final String clientName;
    private final int maxHistory;
    private final AtomicLong sequenceGenerator = new AtomicLong(0);
    private final List<RecordedPacket> history = new ArrayList<>();
    private final List<PendingWaiter> waiters = new CopyOnWriteArrayList<>();

    public PacketRecorder(String clientName) {
        this(clientName, DEFAULT_MAX_HISTORY);
    }

    public PacketRecorder(String clientName, int maxHistory) {
        this.clientName = clientName;
        this.maxHistory = maxHistory;
    }

    public long mark() {
        return sequenceGenerator.get();
    }

    public RecordedPacket recordPacket(
            PacketDirection direction,
            String stateName,
            int packetId,
            String packetName,
            int payloadBytes,
            @Nullable String summary,
            @Nullable Object payload
    ) {
        return recordPacket(direction, stateName, packetId, packetName, payloadBytes, summary, payload, payload);
    }

    public RecordedPacket recordPacket(
            PacketDirection direction,
            String stateName,
            int packetId,
            String packetName,
            int payloadBytes,
            @Nullable String summary,
            @Nullable Object payload,
            @Nullable Object rawFrame
    ) {
        RecordedPacket packet;
        synchronized (history) {
            long sequence = sequenceGenerator.incrementAndGet();
            packet = new RecordedPacket(
                    sequence, Instant.now(), clientName, direction, stateName,
                    packetId, packetName, payloadBytes, summary, payload, rawFrame
            );
            history.add(packet);

            if (history.size() > maxHistory) {
                history.removeFirst();
            }
        }

        for (PendingWaiter waiter : waiters) {
            if (packet.sequence() > waiter.afterSequence && waiter.predicate.test(packet)) {
                if (waiter.future.complete(packet)) {
                    waiters.remove(waiter);
                }
            }
        }

        return packet;
    }

    public RecordedPacket awaitPacket(
            long afterSequence,
            Predicate<RecordedPacket> predicate,
            Duration timeout,
            String description
    ) {
        PendingWaiter waiter = new PendingWaiter(afterSequence, predicate);
        waiters.add(waiter);

        synchronized (history) {
            for (RecordedPacket existing : history) {
                if (existing.sequence() > afterSequence && predicate.test(existing)) {
                    waiters.remove(waiter);
                    return existing;
                }
            }
        }

        try {
            return waiter.future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            waiters.remove(waiter);
            throw new AssertionError(buildTimeoutMessage(description, timeout, afterSequence));
        } catch (InterruptedException exception) {
            waiters.remove(waiter);
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for: " + description, exception);
        } catch (ExecutionException exception) {
            waiters.remove(waiter);
            throw new AssertionError("Error while waiting for: " + description, exception.getCause());
        }
    }

    public void awaitNoPacket(
            long afterSequence,
            Predicate<RecordedPacket> predicate,
            Duration duration,
            String description
    ) {
        PendingWaiter waiter = new PendingWaiter(afterSequence, predicate);
        waiters.add(waiter);

        synchronized (history) {
            for (RecordedPacket existing : history) {
                if (existing.sequence() > afterSequence && predicate.test(existing)) {
                    waiters.remove(waiter);
                    throw new AssertionError("Unexpected packet matched (" + description + "): " + existing.formatLine());
                }
            }
        }

        try {
            RecordedPacket unexpected = waiter.future.get(duration.toMillis(), TimeUnit.MILLISECONDS);
            throw new AssertionError("Unexpected packet matched (" + description + "): " + unexpected.formatLine());
        } catch (TimeoutException expected) {
            waiters.remove(waiter);
        } catch (InterruptedException exception) {
            waiters.remove(waiter);
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while asserting absence of: " + description, exception);
        } catch (ExecutionException exception) {
            waiters.remove(waiter);
            throw new AssertionError("Error while asserting absence of: " + description, exception.getCause());
        }
    }

    public List<RecordedPacket> snapshot() {
        synchronized (history) {
            return List.copyOf(history);
        }
    }

    public List<RecordedPacket> snapshotAfter(long afterSequence) {
        synchronized (history) {
            List<RecordedPacket> result = new ArrayList<>();
            for (RecordedPacket packet : history) {
                if (packet.sequence() > afterSequence) {
                    result.add(packet);
                }
            }

            return List.copyOf(result);
        }
    }

    private String buildTimeoutMessage(String description, Duration timeout, long afterSequence) {
        List<RecordedPacket> recent = snapshotAfter(afterSequence);
        int start = Math.max(0, recent.size() - 25);

        StringBuilder builder = new StringBuilder();
        builder.append("Timed out after ").append(timeout.toMillis())
                .append("ms waiting for [").append(clientName).append("]: ").append(description)
                .append("\nRecent packets after seq #").append(afterSequence)
                .append(" (showing ").append(recent.size() - start).append(" of ").append(recent.size()).append("):\n");

        for (int index = start; index < recent.size(); index++) {
            builder.append("  ").append(recent.get(index).formatLine()).append('\n');
        }

        return builder.toString();
    }

    private static final class PendingWaiter {

        private final long afterSequence;
        private final Predicate<RecordedPacket> predicate;
        private final CompletableFuture<RecordedPacket> future = new CompletableFuture<>();

        private PendingWaiter(long afterSequence, Predicate<RecordedPacket> predicate) {
            this.afterSequence = afterSequence;
            this.predicate = predicate;
        }

    }

}
