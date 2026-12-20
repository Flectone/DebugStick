package net.flectone.debugstick.minecraft.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.inject.Singleton;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.stream.Stream;
import net.flectone.debugstick.common.process.ArtifactCacheFiles;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Downloads and caches official Fabric Server Launcher JARs (via Fabric Meta API) and Fabric API
 * mod JARs (via Modrinth API).
 */
@Singleton
@NullMarked
public final class FabricArtifactDownloader {

    private static final Logger LOGGER = LoggerFactory.getLogger(FabricArtifactDownloader.class);
    private static final String FABRIC_META_BASE = "https://meta.fabricmc.net/v2/versions/";
    private static final String MODRINTH_FABRIC_API_VERSIONS = "https://api.modrinth.com/v2/project/P7dR8mSH/version";
    private static final String USER_AGENT = "DebugStick/0.1 (https://github.com/Flectone)";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public Path resolveServerJar(String minecraftVersion, @Nullable Path customCacheDir) {
        Path cacheRoot = ArtifactCacheFiles.resolveCacheRoot(customCacheDir);
        Path versionDirectory = cacheRoot.resolve("fabric").resolve(minecraftVersion);

        try {
            return ArtifactCacheFiles.withDirectoryLock(versionDirectory, () -> {
                try (Stream<Path> files = Files.list(versionDirectory)) {
                    Path cached = files
                            .filter(path -> {
                                String name = path.getFileName().toString();
                                return name.startsWith("fabric-server-") && name.endsWith(".jar");
                            })
                            .findFirst()
                            .orElse(null);
                    if (cached != null) {
                        LOGGER.info("Using cached Fabric {} server jar: {}", minecraftVersion, cached);
                        return cached;
                    }
                }

                String loaderVersion = fetchLatestStableVersion("loader");
                String installerVersion = fetchLatestStableVersion("installer");
                String fileName = "fabric-server-mc." + minecraftVersion + "-loader." + loaderVersion + "-launcher." + installerVersion + ".jar";
                Path targetFile = versionDirectory.resolve(fileName);
                if (Files.exists(targetFile)) {
                    return targetFile;
                }

                String downloadUrl = FABRIC_META_BASE + "loader/" + minecraftVersion + "/" + loaderVersion + "/" + installerVersion + "/server/jar";
                LOGGER.info("Downloading Fabric {} server launcher from {}", minecraftVersion, downloadUrl);

                Path tempFile = Files.createTempFile(versionDirectory, "fabric-", ".tmp");
                try {
                    HttpRequest request = HttpRequest.newBuilder(URI.create(downloadUrl))
                            .header("User-Agent", USER_AGENT)
                            .timeout(Duration.ofMinutes(3))
                            .GET()
                            .build();
                    HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
                    if (response.statusCode() != 200) {
                        throw new IOException("Failed to download Fabric server from " + downloadUrl + " (HTTP " + response.statusCode() + ")");
                    }

                    try (InputStream body = response.body()) {
                        Files.copy(body, tempFile, StandardCopyOption.REPLACE_EXISTING);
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

            throw new RuntimeException("Failed to provision Fabric " + minecraftVersion + " server JAR", exception);
        }
    }

    /**
     * Resolves and caches the latest Fabric API mod JAR matching {@code minecraftVersion} from Modrinth.
     */
    public @Nullable Path resolveFabricApiJar(String minecraftVersion, @Nullable Path customCacheDir) {
        Path cacheRoot = ArtifactCacheFiles.resolveCacheRoot(customCacheDir);
        Path modsCacheDir = cacheRoot.resolve("fabric").resolve(minecraftVersion).resolve("mods");

        try {
            return ArtifactCacheFiles.withDirectoryLock(modsCacheDir, () -> {
                try (Stream<Path> files = Files.list(modsCacheDir)) {
                    Path cached = files
                            .filter(path -> {
                                String name = path.getFileName().toString();
                                return name.startsWith("fabric-api-") && name.endsWith(".jar");
                            })
                            .findFirst()
                            .orElse(null);
                    if (cached != null) {
                        LOGGER.info("Using cached Fabric API for {}: {}", minecraftVersion, cached);
                        return cached;
                    }
                }

                String gameVersions = URLEncoder.encode("[\"" + minecraftVersion + "\"]", StandardCharsets.UTF_8);
                String loaders = URLEncoder.encode("[\"fabric\"]", StandardCharsets.UTF_8);
                URI uri = URI.create(MODRINTH_FABRIC_API_VERSIONS + "?game_versions=" + gameVersions + "&loaders=" + loaders);

                HttpRequest request = HttpRequest.newBuilder(uri)
                        .header("User-Agent", USER_AGENT)
                        .timeout(Duration.ofSeconds(20))
                        .GET()
                        .build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    LOGGER.warn("Could not query Modrinth for Fabric API {} (HTTP {})", minecraftVersion, response.statusCode());
                    return null;
                }

                JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
                if (versions.isEmpty()) {
                    LOGGER.warn("No Fabric API build published on Modrinth for Minecraft {}", minecraftVersion);
                    return null;
                }

                JsonObject latest = versions.get(0).getAsJsonObject();
                JsonArray files = latest.getAsJsonArray("files");
                if (files == null || files.isEmpty()) {
                    return null;
                }

                JsonObject primaryFile = files.get(0).getAsJsonObject();
                String fileName = primaryFile.get("filename").getAsString();
                String downloadUrl = primaryFile.get("url").getAsString();
                Path targetFile = modsCacheDir.resolve(fileName);
                if (Files.exists(targetFile)) {
                    return targetFile;
                }

                LOGGER.info("Downloading Fabric API {} from {}", fileName, downloadUrl);
                Path tempFile = Files.createTempFile(modsCacheDir, "fabric-api-", ".tmp");
                try {
                    HttpRequest downloadRequest = HttpRequest.newBuilder(URI.create(downloadUrl))
                            .header("User-Agent", USER_AGENT)
                            .timeout(Duration.ofMinutes(3))
                            .GET()
                            .build();
                    HttpResponse<InputStream> downloadResponse = httpClient.send(downloadRequest, HttpResponse.BodyHandlers.ofInputStream());
                    if (downloadResponse.statusCode() != 200) {
                        throw new IOException("Failed to download Fabric API from " + downloadUrl + " (HTTP " + downloadResponse.statusCode() + ")");
                    }

                    try (InputStream body = downloadResponse.body()) {
                        Files.copy(body, tempFile, StandardCopyOption.REPLACE_EXISTING);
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

            LOGGER.warn("Failed to auto-provision Fabric API for {}: {}", minecraftVersion, exception.getMessage());
            return null;
        }
    }

    private String fetchLatestStableVersion(String endpoint) throws IOException, InterruptedException {
        URI uri = URI.create(FABRIC_META_BASE + endpoint);
        HttpRequest request = HttpRequest.newBuilder(uri).header("User-Agent", USER_AGENT).timeout(Duration.ofSeconds(20)).GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("Fabric Meta API error HTTP " + response.statusCode() + " for " + uri);
        }

        JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
        for (JsonElement element : versions) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("stable") && object.get("stable").getAsBoolean()) {
                return object.get("version").getAsString();
            }
        }

        return versions.get(0).getAsJsonObject().get("version").getAsString();
    }

}
