package net.flectone.debugstick.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ServerLogWatcherTest {

    @Test
    void awaitLogSinceIgnoresHistoricalLinesAndMatchesNewLinesPastCursor() {
        ServerLogWatcher watcher = new ServerLogWatcher();
        watcher.append("[INFO] FlectonePulse v1.15.0 enabled");
        watcher.append("[INFO] FlectonePulse v1.15.0 reloaded");

        long cursor = watcher.markLogs();
        CompletableFuture<String> waiter = CompletableFuture.supplyAsync(() ->
                watcher.awaitLogSince(cursor, Pattern.compile("FlectonePulse .* reloaded"), Duration.ofSeconds(5))
        );

        watcher.append("[INFO] FlectonePulse Reloading...");
        watcher.append("[INFO] FlectonePulse v1.15.0 reloaded #2");

        assertEquals("[INFO] FlectonePulse v1.15.0 reloaded #2", waiter.join());
    }

    @Test
    void markProcessExitedFailsPendingAndSubsequentWaitersImmediately() {
        ServerLogWatcher watcher = new ServerLogWatcher();
        watcher.append("[ERROR] Address already in use");

        long startNanos = System.nanoTime();
        CompletableFuture<AssertionError> asyncFailure = CompletableFuture.supplyAsync(() ->
                assertThrows(AssertionError.class, () ->
                        watcher.awaitLog(Pattern.compile("Done \\("), Duration.ofSeconds(30))
                )
        );

        // Give the waiter a brief moment to register, then simulate premature process exit
        try {
            Thread.sleep(60);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }

        watcher.markProcessExited(1);

        AssertionError pendingError = asyncFailure.join();
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        assertTrue(elapsedMs < 3000L, "Expected fail-fast exit far below 30s timeout, took " + elapsedMs + "ms");
        assertTrue(pendingError.getMessage().contains("exit code 1"));

        // Subsequent awaitLog on an already-exited process also fails immediately
        AssertionError subsequentError = assertThrows(AssertionError.class, () ->
                watcher.awaitLog(Pattern.compile("Done \\("), Duration.ofSeconds(30))
        );
        assertTrue(subsequentError.getMessage().contains("exited with code 1"));
    }

    @Test
    void maintainsMonotonicCursorsAcrossMaxLineBufferEviction() {
        ServerLogWatcher watcher = new ServerLogWatcher();
        for (int i = 0; i < 2500; i++) {
            watcher.append("line-" + i);
        }

        long cursor = watcher.markLogs();
        assertEquals(2500L, cursor);
        watcher.append("after-eviction-match");

        String matched = watcher.awaitLogSince(cursor, line -> line.equals("after-eviction-match"), Duration.ofSeconds(2), "post-eviction");
        assertEquals("after-eviction-match", matched);
        assertEquals(2000, watcher.recentLines(5000).size());
    }

}
