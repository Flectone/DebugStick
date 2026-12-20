package net.flectone.debugstick.minecraft.state;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Event-driven condition waiter used by client state mirrors to avoid {@code Thread.sleep} polling.
 */
@NullMarked
final class StateWaiter {

    private final List<PendingCondition<?>> waiters = new CopyOnWriteArrayList<>();

    void notifyUpdated() {
        for (PendingCondition<?> waiter : waiters) {
            if (waiter.tryComplete()) {
                waiters.remove(waiter);
            }
        }
    }

    <T> T awaitNonNull(Supplier<@Nullable T> probe, Duration timeout, String description) {
        T immediate = probe.get();
        if (immediate != null) {
            return immediate;
        }

        PendingCondition<T> condition = new PendingCondition<>(probe);
        waiters.add(condition);

        if (condition.tryComplete()) {
            waiters.remove(condition);
        }

        try {
            return condition.future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            waiters.remove(condition);
            throw new AssertionError("Timed out after " + timeout.toMillis() + "ms waiting for state: " + description);
        } catch (InterruptedException exception) {
            waiters.remove(condition);
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for state: " + description, exception);
        } catch (ExecutionException exception) {
            waiters.remove(condition);
            throw new AssertionError("Error while waiting for state: " + description, exception.getCause());
        }
    }

    private static final class PendingCondition<T> {

        private final Supplier<@Nullable T> probe;
        private final CompletableFuture<T> future = new CompletableFuture<>();

        private PendingCondition(Supplier<@Nullable T> probe) {
            this.probe = probe;
        }

        private boolean tryComplete() {
            T value = probe.get();
            if (value != null) {
                return future.complete(value);
            }

            return false;
        }

    }

}
