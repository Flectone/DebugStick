package net.flectone.debugstick.common;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Captures server console output, supports cursor-based log-line waiting, fail-fast process exit
 * detection, and unexpected error tracking.
 */
@NullMarked
public final class ServerLogWatcher {

    private static final int MAX_LINES = 2000;
    private static final Pattern DEFAULT_ERROR_PATTERN = Pattern.compile("(?i)(\\[ERROR]|\\bERROR\\b:|Exception:|java\\.lang\\.[A-Za-z]*Exception|java\\.lang\\.[A-Za-z]*Error|Caused by:)");

    private final Deque<IndexedLine> lines = new ArrayDeque<>(256);
    private final List<String> errors = new CopyOnWriteArrayList<>();
    private final List<Predicate<String>> errorIgnoreFilters = new CopyOnWriteArrayList<>();
    private final List<LogWaiter> waiters = new CopyOnWriteArrayList<>();

    private long nextSequence = 0L;
    private volatile @Nullable Integer processExitCode;

    public void append(String line) {
        long sequence;
        synchronized (lines) {
            sequence = nextSequence++;
            lines.addLast(new IndexedLine(sequence, line));
            if (lines.size() > MAX_LINES) {
                lines.removeFirst();
            }
        }

        if (DEFAULT_ERROR_PATTERN.matcher(line).find() && errorIgnoreFilters.stream().noneMatch(filter -> filter.test(line))) {
            errors.add(line);
        }

        for (LogWaiter waiter : waiters) {
            if (sequence >= waiter.minSequence && waiter.predicate.test(line) && waiter.future.complete(line)) {
                waiters.remove(waiter);
            }
        }
    }

    /**
     * Marks that the underlying server process has exited, immediately failing all pending log waiters
     * so tests fail fast instead of waiting for the full startup/operation timeout.
     */
    public void markProcessExited(int exitCode) {
        this.processExitCode = exitCode;
        IllegalStateException failure = new IllegalStateException(
                "Server process exited prematurely with exit code " + exitCode
                        + "\nRecent logs:\n" + String.join("\n", recentLines(40))
        );

        for (LogWaiter waiter : waiters) {
            if (waiter.future.completeExceptionally(failure)) {
                waiters.remove(waiter);
            }
        }
    }

    public long markLogs() {
        synchronized (lines) {
            return nextSequence;
        }
    }

    public void ignoreErrorMatching(Predicate<String> filter) {
        errorIgnoreFilters.add(filter);
    }

    public void clearErrors() {
        errors.clear();
    }

    public int markErrors() {
        return errors.size();
    }

    public List<String> errors() {
        return List.copyOf(errors);
    }

    public List<String> errorsSince(int mark) {
        List<String> snapshot = List.copyOf(errors);
        if (mark >= snapshot.size()) {
            return List.of();
        }

        return snapshot.subList(Math.max(0, mark), snapshot.size());
    }

    public void assertNoErrors() {
        assertNoErrorsSince(0);
    }

    public void assertNoErrorsSince(int mark) {
        List<String> recent = errorsSince(mark);
        if (recent.isEmpty()) {
            return;
        }

        StringBuilder builder = new StringBuilder("Server logged ").append(recent.size()).append(" unexpected error(s):\n");
        for (String error : recent) {
            builder.append("  ").append(error).append('\n');
        }

        throw new AssertionError(builder.toString());
    }

    public String awaitLog(Pattern pattern, Duration timeout) {
        return awaitLogSince(0L, pattern, timeout);
    }

    public String awaitLog(Predicate<String> predicate, Duration timeout, String description) {
        return awaitLogSince(0L, predicate, timeout, description);
    }

    public String awaitLogSince(long mark, Pattern pattern, Duration timeout) {
        return awaitLogSince(mark, line -> pattern.matcher(line).find(), timeout, "pattern /" + pattern + "/");
    }

    public String awaitLogSince(long mark, Predicate<String> predicate, Duration timeout, String description) {
        LogWaiter waiter = new LogWaiter(mark, predicate);
        waiters.add(waiter);

        synchronized (lines) {
            for (IndexedLine entry : lines) {
                if (entry.sequence >= mark && predicate.test(entry.line)) {
                    waiters.remove(waiter);
                    return entry.line;
                }
            }
        }

        Integer exited = this.processExitCode;
        if (exited != null && !waiter.future.isDone()) {
            waiters.remove(waiter);
            throw new AssertionError(
                    "Server process exited with code " + exited + " while waiting for server log " + description
                            + "\nRecent logs:\n" + String.join("\n", recentLines(40))
            );
        }

        try {
            return waiter.future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            waiters.remove(waiter);
            throw new AssertionError(
                    "Timed out after " + timeout.toMillis() + "ms waiting for server log " + description
                            + "\nRecent logs:\n" + String.join("\n", recentLines(40))
            );
        } catch (InterruptedException exception) {
            waiters.remove(waiter);
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for server log " + description, exception);
        } catch (ExecutionException exception) {
            waiters.remove(waiter);
            throw new AssertionError("Error while waiting for server log " + description + ": " + exception.getCause().getMessage(), exception.getCause());
        }
    }

    public List<String> recentLines(int limit) {
        synchronized (lines) {
            int size = lines.size();
            int skip = Math.max(0, size - limit);
            List<String> result = new ArrayList<>(size - skip);
            int index = 0;
            for (IndexedLine entry : lines) {
                if (index++ >= skip) {
                    result.add(entry.line);
                }
            }

            return List.copyOf(result);
        }
    }

    private record IndexedLine(long sequence, String line) {
    }

    private static final class LogWaiter {

        private final long minSequence;
        private final Predicate<String> predicate;
        private final CompletableFuture<String> future = new CompletableFuture<>();

        private LogWaiter(long minSequence, Predicate<String> predicate) {
            this.minSequence = minSequence;
            this.predicate = predicate;
        }

    }

}
