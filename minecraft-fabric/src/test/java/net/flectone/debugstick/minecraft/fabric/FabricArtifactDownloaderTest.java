package net.flectone.debugstick.minecraft.fabric;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("FabricArtifactDownloader")
class FabricArtifactDownloaderTest {

    @Test
    @DisplayName("should return cached Fabric server launcher jar and ignore unrelated jars")
    void shouldReturnCachedServerJarWithoutNetworkCall(@TempDir Path tempDir) throws IOException {
        // given
        Path versionDir = tempDir.resolve("fabric").resolve("1.21.4");
        Files.createDirectories(versionDir);
        Files.writeString(versionDir.resolve("unrelated.jar"), "ignore", StandardCharsets.UTF_8);
        Path expectedJar = versionDir.resolve("fabric-server-mc.1.21.4-loader.0.16.10-launcher.1.0.1.jar");
        Files.writeString(expectedJar, "cached-server", StandardCharsets.UTF_8);
        FabricArtifactDownloader downloader = new FabricArtifactDownloader();

        // when
        Path resolved = downloader.resolveServerJar("1.21.4", tempDir);

        // then
        assertEquals(expectedJar, resolved);
    }

    @Test
    @DisplayName("should return cached Fabric API mod jar without querying Modrinth")
    void shouldReturnCachedFabricApiJarWithoutNetworkCall(@TempDir Path tempDir) throws IOException {
        // given
        Path modsDir = tempDir.resolve("fabric").resolve("1.21.4").resolve("mods");
        Files.createDirectories(modsDir);
        Files.writeString(modsDir.resolve("other-mod.jar"), "ignore", StandardCharsets.UTF_8);
        Path expectedApiJar = modsDir.resolve("fabric-api-0.119.2+1.21.4.jar");
        Files.writeString(expectedApiJar, "cached-api", StandardCharsets.UTF_8);
        FabricArtifactDownloader downloader = new FabricArtifactDownloader();

        // when
        Path resolved = downloader.resolveFabricApiJar("1.21.4", tempDir);

        // then
        assertEquals(expectedApiJar, resolved);
    }

}
