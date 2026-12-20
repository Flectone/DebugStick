package net.flectone.debugstick.minecraft.bukkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.inject.Singleton;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.process.ArtifactCacheFiles;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Downloads and caches PaperMC project JARs (Paper, Folia, Velocity) via PaperMC Fill v3 API.
 */
@Singleton
@NullMarked
public final class PaperArtifactDownloader {

    private static final Logger LOGGER = LoggerFactory.getLogger(PaperArtifactDownloader.class);
    private static final String FILL_V3_BASE = "https://fill.papermc.io/v3/projects/";
    private static final String USER_AGENT = "DebugStick/0.1 (https://github.com/Flectone)";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public Path resolveServerJar(Platform platform, String releaseVersion, @Nullable Path customCacheDir) {
        String project = switch (platform) {
            case PAPER -> "paper";
            case FOLIA -> "folia";
            case VELOCITY -> "velocity";
            default -> throw new IllegalArgumentException("Unsupported PaperMC project for platform: " + platform);
        };

        String effectiveVersion = platform == Platform.VELOCITY ? resolveVelocityVersion(releaseVersion) : releaseVersion;
        Path cacheRoot = ArtifactCacheFiles.resolveCacheRoot(customCacheDir);
        Path versionDirectory = cacheRoot.resolve(project).resolve(effectiveVersion.toLowerCase(Locale.ROOT));

        try {
            return ArtifactCacheFiles.withDirectoryLock(versionDirectory, () -> {
                try (Stream<Path> files = Files.list(versionDirectory)) {
                    Path cached = files.filter(path -> path.getFileName().toString().endsWith(".jar")).findFirst().orElse(null);
                    if (cached != null) {
                        LOGGER.info("Using cached {} {} jar: {}", project, effectiveVersion, cached);
                        return cached;
                    }
                }

                DownloadInfo download = fetchLatestDownload(project, effectiveVersion);
                Path targetFile = versionDirectory.resolve(download.fileName());
                if (Files.exists(targetFile)) {
                    return targetFile;
                }

                LOGGER.info("Downloading {} {} build #{} from {}", project, effectiveVersion, download.buildId(), download.url());

                Path tempFile = Files.createTempFile(versionDirectory, "download-", ".tmp");
                try {
                    HttpRequest request = HttpRequest.newBuilder(URI.create(download.url()))
                            .header("User-Agent", USER_AGENT)
                            .timeout(Duration.ofMinutes(3))
                            .GET()
                            .build();
                    HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
                    if (response.statusCode() != 200) {
                        throw new IOException("Failed to download " + download.url() + " (HTTP " + response.statusCode() + ")");
                    }

                    MessageDigest sha256 = newSha256();
                    try (InputStream body = new DigestInputStream(response.body(), sha256);
                         OutputStream out = Files.newOutputStream(tempFile, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                        body.transferTo(out);
                    }

                    if (download.sha256() != null && !download.sha256().isBlank()) {
                        String actualSha256 = HexFormat.of().formatHex(sha256.digest());
                        if (!download.sha256().equalsIgnoreCase(actualSha256)) {
                            throw new IOException(
                                    "SHA-256 mismatch for " + download.fileName()
                                            + ": expected " + download.sha256() + ", got " + actualSha256
                            );
                        }
                    }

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

            throw new RuntimeException("Failed to provision " + project + " " + effectiveVersion + " JAR", exception);
        }
    }

    private String resolveVelocityVersion(String requested) {
        if (requested.startsWith("3.") || requested.startsWith("4.")) {
            return requested;
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(FILL_V3_BASE + "velocity"))
                    .header("User-Agent", USER_AGENT)
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                JsonObject versions = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("versions");
                for (Map.Entry<String, JsonElement> entry : versions.entrySet()) {
                    if (entry.getValue().isJsonArray() && !entry.getValue().getAsJsonArray().isEmpty()) {
                        return entry.getValue().getAsJsonArray().get(0).getAsString();
                    }
                }
            }
        } catch (Exception ignored) {
        }

        return "3.4.0-SNAPSHOT";
    }

    private DownloadInfo fetchLatestDownload(String project, String version) throws IOException, InterruptedException {
        URI uri = URI.create(FILL_V3_BASE + project + "/versions/" + version + "/builds/latest");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("PaperMC Fill v3 API error HTTP " + response.statusCode() + " for " + uri);
        }

        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        int buildId = root.get("id").getAsInt();
        JsonObject downloads = root.getAsJsonObject("downloads");
        JsonObject artifact = downloads.has("server:default")
                ? downloads.getAsJsonObject("server:default")
                : firstArtifact(downloads);

        String sha256 = null;
        if (artifact.has("checksums") && artifact.get("checksums").isJsonObject()) {
            JsonObject checksums = artifact.getAsJsonObject("checksums");
            if (checksums.has("sha256") && checksums.get("sha256").isJsonPrimitive()) {
                sha256 = checksums.get("sha256").getAsString();
            }
        }

        return new DownloadInfo(buildId, artifact.get("name").getAsString(), artifact.get("url").getAsString(), sha256);
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 digest not available", exception);
        }
    }

    private static JsonObject firstArtifact(JsonObject downloads) {
        for (Map.Entry<String, JsonElement> entry : downloads.entrySet()) {
            if (entry.getValue().isJsonObject()) {
                return entry.getValue().getAsJsonObject();
            }
        }

        throw new IllegalStateException("No downloadable artifact found in PaperMC Fill v3 response");
    }

    private record DownloadInfo(int buildId, String fileName, String url, @Nullable String sha256) {
    }

}
