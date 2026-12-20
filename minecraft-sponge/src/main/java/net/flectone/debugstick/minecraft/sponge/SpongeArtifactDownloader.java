package net.flectone.debugstick.minecraft.sponge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.inject.Singleton;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.stream.Stream;
import net.flectone.debugstick.common.process.ArtifactCacheFiles;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Downloads and caches official SpongeVanilla universal server JARs via the Sponge Downloads API v2.
 */
@Singleton
@NullMarked
public final class SpongeArtifactDownloader {

    private static final Logger LOGGER = LoggerFactory.getLogger(SpongeArtifactDownloader.class);
    private static final String SPONGE_API_BASE = "https://dl-api.spongepowered.org/v2/groups/org.spongepowered/artifacts/spongevanilla/versions";
    private static final String SPONGE_MAVEN_BASE = "https://repo.spongepowered.org/repository/maven-releases/org/spongepowered/spongevanilla/";
    private static final String USER_AGENT = "DebugStick/0.1 (https://github.com/Flectone)";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public Path resolveServerJar(String minecraftVersion, @Nullable Path customCacheDir) {
        Path cacheRoot = ArtifactCacheFiles.resolveCacheRoot(customCacheDir);
        Path versionDirectory = cacheRoot.resolve("sponge").resolve(minecraftVersion);

        try {
            return ArtifactCacheFiles.withDirectoryLock(versionDirectory, () -> {
                try (Stream<Path> files = Files.list(versionDirectory)) {
                    Path cached = files
                            .filter(path -> {
                                String name = path.getFileName().toString();
                                return name.startsWith("spongevanilla-") && name.endsWith("-universal.jar");
                            })
                            .findFirst()
                            .orElse(null);
                    if (cached != null) {
                        LOGGER.info("Using cached SpongeVanilla {} server jar: {}", minecraftVersion, cached);
                        return cached;
                    }
                }

                String spongeVersion = fetchLatestSpongeVersion(minecraftVersion);
                String fileName = "spongevanilla-" + spongeVersion + "-universal.jar";
                String downloadUrl = SPONGE_MAVEN_BASE + spongeVersion + "/" + fileName;
                Path targetFile = versionDirectory.resolve(fileName);
                if (Files.exists(targetFile)) {
                    return targetFile;
                }

                LOGGER.info("Downloading SpongeVanilla {} from {}", spongeVersion, downloadUrl);
                Path tempFile = Files.createTempFile(versionDirectory, "sponge-", ".tmp");
                try {
                    downloadWithRetry(downloadUrl, tempFile);
                    ArtifactCacheFiles.moveSafely(tempFile, targetFile);
                    return targetFile;
                } finally {
                    Files.deleteIfExists(tempFile);
                }
            });
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }

            throw new RuntimeException("Failed to provision SpongeVanilla " + minecraftVersion + " server JAR", exception);
        }
    }

    private void downloadWithRetry(String downloadUrl, Path tempFile) throws IOException, InterruptedException {
        IOException lastError = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(downloadUrl))
                        .header("User-Agent", USER_AGENT)
                        .timeout(Duration.ofMinutes(10))
                        .GET()
                        .build();
                HttpResponse<Path> response = httpClient.send(request, HttpResponse.BodyHandlers.ofFile(tempFile));
                if (response.statusCode() != 200) {
                    throw new IOException("Failed to download SpongeVanilla from " + downloadUrl + " (HTTP " + response.statusCode() + ")");
                }

                return;
            } catch (IOException exception) {
                lastError = exception;
                LOGGER.warn("SpongeVanilla download attempt {}/3 failed: {}", attempt, exception.getMessage());
            }
        }

        throw lastError;
    }

    private String fetchLatestSpongeVersion(String minecraftVersion) throws IOException, InterruptedException {
        URI uri = URI.create(SPONGE_API_BASE + "?tags=minecraft:" + minecraftVersion + "&limit=1");
        HttpRequest request = HttpRequest.newBuilder(uri).header("User-Agent", USER_AGENT).timeout(Duration.ofSeconds(30)).GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("Sponge Downloads API error HTTP " + response.statusCode() + " for " + uri);
        }

        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        JsonObject artifacts = root.getAsJsonObject("artifacts");
        if (artifacts == null || artifacts.isEmpty()) {
            throw new IOException("No SpongeVanilla builds available for Minecraft " + minecraftVersion);
        }

        return artifacts.keySet().iterator().next();
    }

}
