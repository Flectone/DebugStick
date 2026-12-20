package net.flectone.debugstick.common.process;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Shared filesystem utilities for artifact cache directories: per-directory in-JVM and OS file locking,
 * cross-filesystem safe moves, and recursive cleanup of partial installations.
 */
@NullMarked
public final class ArtifactCacheFiles {

    private static final ConcurrentHashMap<Path, Object> IN_JVM_LOCKS = new ConcurrentHashMap<>();

    private ArtifactCacheFiles() {
    }

    public static Path resolveCacheRoot(@Nullable Path customCacheDir) {
        return customCacheDir != null
                ? customCacheDir
                : Path.of(System.getProperty("user.home"), ".debugstick-cache", "servers");
    }

    public static <T extends @Nullable Object> T withDirectoryLock(Path directory, LockedAction<T> action) throws IOException, InterruptedException {
        Files.createDirectories(directory);

        Path lockFile = directory.resolve(".download.lock").toAbsolutePath().normalize();
        synchronized (IN_JVM_LOCKS.computeIfAbsent(lockFile, ignored -> new Object())) {
            try (FileChannel lockChannel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignoredLock = lockChannel.lock()) {
                return action.execute();
            }
        }
    }

    public static void moveSafely(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void deleteDirectoryQuietly(Path root) {
        if (!Files.exists(root)) {
            return;
        }

        try (Stream<Path> stream = Files.walk(root)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    @FunctionalInterface
    public interface LockedAction<T extends @Nullable Object> {

        T execute() throws IOException, InterruptedException;

    }

}
