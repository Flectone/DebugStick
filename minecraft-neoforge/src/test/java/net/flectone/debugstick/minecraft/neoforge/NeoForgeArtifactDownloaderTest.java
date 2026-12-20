package net.flectone.debugstick.minecraft.neoforge;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("NeoForgeArtifactDownloader")
class NeoForgeArtifactDownloaderTest {

    @Test
    @DisplayName("should map legacy 1.x and modern 26.x Minecraft versions to expected NeoForge prefixes")
    void shouldMapMinecraftVersionsToExpectedNeoForgePrefixes() {
        // given / when / then
        assertEquals("21.4.", NeoForgeArtifactDownloader.neoForgePrefixForMinecraft("1.21.4"));
        assertEquals("21.0.", NeoForgeArtifactDownloader.neoForgePrefixForMinecraft("1.21"));
        assertEquals("20.4.", NeoForgeArtifactDownloader.neoForgePrefixForMinecraft("1.20.4"));
        assertEquals("26.4.", NeoForgeArtifactDownloader.neoForgePrefixForMinecraft("26.4"));
        assertEquals("26.4.1.", NeoForgeArtifactDownloader.neoForgePrefixForMinecraft("26.4.1"));
    }

    @Test
    @DisplayName("should prefer latest stable NeoForge release over newer beta and alpha builds")
    void shouldPreferLatestStableReleaseOverNewerBetaAndAlpha() {
        // given
        String metadataXml = """
                <metadata>
                  <versioning>
                    <versions>
                      <version>21.4.100-beta</version>
                      <version>21.4.115</version>
                      <version>21.4.120</version>
                      <version>21.4.121-beta</version>
                      <version>21.4.122-alpha</version>
                      <version>21.5.1</version>
                    </versions>
                  </versioning>
                </metadata>
                """;

        // when
        String selected = NeoForgeArtifactDownloader.selectLatestNeoForgeVersion(metadataXml, "1.21.4");

        // then
        assertEquals("21.4.120", selected);
    }

    @Test
    @DisplayName("should fall back to latest beta release when no stable release exists for version")
    void shouldFallbackToLatestBetaWhenNoStableReleaseExists() {
        // given
        String metadataXml = """
                <metadata>
                  <versioning>
                    <versions>
                      <version>26.4.0.1-beta</version>
                      <version>26.4.0.2-beta</version>
                    </versions>
                  </versioning>
                </metadata>
                """;

        // when
        String selected = NeoForgeArtifactDownloader.selectLatestNeoForgeVersion(metadataXml, "26.4");

        // then
        assertEquals("26.4.0.2-beta", selected);
    }

    @Test
    @DisplayName("should throw when metadata contains no releases matching Minecraft version")
    void shouldThrowWhenNoReleaseMatchesMinecraftVersion() {
        // given
        String metadataXml = "<metadata><versioning><versions><version>21.1.90</version></versions></versioning></metadata>";

        // when / then
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> NeoForgeArtifactDownloader.selectLatestNeoForgeVersion(metadataXml, "1.21.4")
        );
        assertTrue(exception.getMessage().contains("1.21.4"));
    }

    @Test
    @DisplayName("should return cached installation without hitting network when args file exists")
    void shouldReturnCachedInstallationWithoutNetworkCall(@TempDir Path tempDir) throws IOException {
        // given
        Path libVersionDir = tempDir.resolve("neoforge")
                .resolve("1.21.4")
                .resolve("installed")
                .resolve("libraries")
                .resolve("net")
                .resolve("neoforged")
                .resolve("neoforge")
                .resolve("21.4.120");
        Files.createDirectories(libVersionDir);
        Files.writeString(libVersionDir.resolve("win_args.txt"), "-Dtest=true", StandardCharsets.UTF_8);
        Files.writeString(libVersionDir.resolve("unix_args.txt"), "-Dtest=true", StandardCharsets.UTF_8);
        NeoForgeArtifactDownloader downloader = new NeoForgeArtifactDownloader();

        // when
        NeoForgeArtifactDownloader.InstalledNeoForge installed = downloader.resolveInstallation("1.21.4", tempDir, null);

        // then
        assertNotNull(installed);
        assertEquals(tempDir.resolve("neoforge").resolve("1.21.4").resolve("installed"), installed.installDirectory());
        assertTrue(Files.exists(installed.argsFile()));
    }

    @Test
    @DisplayName("should forcibly terminate hung installer process even while stdout stays open")
    void shouldForceTerminateHungInstallerProcessOnTimeout() throws IOException {
        // given
        PipedOutputStream pipeWriter = new PipedOutputStream();
        PipedInputStream pipeReader = new PipedInputStream(pipeWriter);
        pipeWriter.write("Downloading mojang assets...\n".getBytes(StandardCharsets.UTF_8));
        pipeWriter.flush();

        AtomicBoolean destroyedForcibly = new AtomicBoolean(false);
        Process hungProcess = new StubHangingProcess(pipeReader, pipeWriter, destroyedForcibly);

        // when / then
        IOException exception = assertThrows(
                IOException.class,
                () -> NeoForgeArtifactDownloader.awaitProcessWithTimeout(hungProcess, Duration.ofMillis(120))
        );
        assertTrue(destroyedForcibly.get());
        assertTrue(exception.getMessage().contains("timed out"));
        assertTrue(exception.getMessage().contains("Downloading mojang assets..."));
    }

    private static final class StubHangingProcess extends Process {

        private final PipedInputStream stdout;
        private final PipedOutputStream stdoutWriter;
        private final AtomicBoolean destroyedForcibly;
        private final CountDownLatch destroyedLatch = new CountDownLatch(1);

        private StubHangingProcess(
                PipedInputStream stdout,
                PipedOutputStream stdoutWriter,
                AtomicBoolean destroyedForcibly
        ) {
            this.stdout = stdout;
            this.stdoutWriter = stdoutWriter;
            this.destroyedForcibly = destroyedForcibly;
        }

        @Override
        public OutputStream getOutputStream() {
            return new ByteArrayOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return stdout;
        }

        @Override
        public InputStream getErrorStream() {
            return new ByteArrayInputStream(new byte[0]);
        }

        @Override
        public int waitFor() throws InterruptedException {
            destroyedLatch.await();
            return 1;
        }

        @Override
        public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
            return destroyedLatch.await(timeout, unit);
        }

        @Override
        public int exitValue() {
            return 1;
        }

        @Override
        public void destroy() {
            destroyForcibly();
        }

        @Override
        public Process destroyForcibly() {
            destroyedForcibly.set(true);
            destroyedLatch.countDown();
            try {
                stdoutWriter.close();
            } catch (IOException ignored) {
            }

            return this;
        }

    }

}
