package net.flectone.debugstick.common.process;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ArtifactCacheFiles")
class ArtifactCacheFilesTest {

    @Test
    @DisplayName("should serialize concurrent threads locking the same directory without OverlappingFileLockException")
    void shouldSerializeConcurrentThreadsOnSameDirectoryLock(@TempDir Path tempDir) throws Exception {
        // given
        Path cacheDir = tempDir.resolve("paper").resolve("1.21.4");
        AtomicInteger activeInsideLock = new AtomicInteger(0);
        AtomicInteger maxConcurrentInsideLock = new AtomicInteger(0);
        AtomicInteger totalExecutions = new AtomicInteger(0);

        // when
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                tasks.add(() -> ArtifactCacheFiles.withDirectoryLock(cacheDir, () -> {
                    int current = activeInsideLock.incrementAndGet();
                    maxConcurrentInsideLock.accumulateAndGet(current, Math::max);
                    try {
                        Thread.sleep(15);
                        return totalExecutions.incrementAndGet();
                    } finally {
                        activeInsideLock.decrementAndGet();
                    }
                }));
            }

            List<Future<Integer>> futures = executor.invokeAll(tasks);
            for (Future<Integer> future : futures) {
                future.get();
            }
        }

        // then
        assertEquals(8, totalExecutions.get());
        assertEquals(1, maxConcurrentInsideLock.get());
        assertTrue(Files.exists(cacheDir.resolve(".download.lock")));
    }

    @Test
    @DisplayName("should move file safely replacing an existing destination file")
    void shouldMoveFileSafelyReplacingExistingTarget(@TempDir Path tempDir) throws IOException {
        // given
        Path source = tempDir.resolve("artifact.tmp");
        Path target = tempDir.resolve("artifact.jar");
        Files.writeString(target, "stale", StandardCharsets.UTF_8);
        Files.writeString(source, "fresh-bytes", StandardCharsets.UTF_8);

        // when
        ArtifactCacheFiles.moveSafely(source, target);

        // then
        assertFalse(Files.exists(source));
        assertEquals("fresh-bytes", Files.readString(target, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("should delete nested directories recursively and ignore missing roots")
    void shouldDeleteNestedDirectoryRecursively(@TempDir Path tempDir) throws IOException {
        // given
        Path nestedDir = tempDir.resolve("installed").resolve("libraries").resolve("net");
        Files.createDirectories(nestedDir);
        Files.writeString(nestedDir.resolve("args.txt"), "partial", StandardCharsets.UTF_8);

        // when
        ArtifactCacheFiles.deleteDirectoryQuietly(tempDir.resolve("installed"));
        ArtifactCacheFiles.deleteDirectoryQuietly(tempDir.resolve("non-existent"));

        // then
        assertFalse(Files.exists(tempDir.resolve("installed")));
    }

}
