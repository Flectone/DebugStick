package net.flectone.debugstick.minecraft.sponge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("SpongeArtifactDownloader")
class SpongeArtifactDownloaderTest {

    @Test
    @DisplayName("should return cached SpongeVanilla universal jar and ignore non-universal jars")
    void shouldReturnCachedSpongeUniversalJarWithoutNetworkCall(@TempDir Path tempDir) throws IOException {
        // given
        Path versionDir = tempDir.resolve("sponge").resolve("1.21.4");
        Files.createDirectories(versionDir);
        Files.writeString(versionDir.resolve("spongevanilla-1.21.4-14.0.0.jar"), "ignore", StandardCharsets.UTF_8);
        Path expectedJar = versionDir.resolve("spongevanilla-1.21.4-14.0.0-RC2000-universal.jar");
        Files.writeString(expectedJar, "cached-sponge", StandardCharsets.UTF_8);
        SpongeArtifactDownloader downloader = new SpongeArtifactDownloader();

        // when
        Path resolved = downloader.resolveServerJar("1.21.4", tempDir);

        // then
        assertEquals(expectedJar, resolved);
    }

}
