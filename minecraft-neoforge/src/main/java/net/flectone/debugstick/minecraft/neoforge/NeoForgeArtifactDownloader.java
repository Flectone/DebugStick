package net.flectone.debugstick.minecraft.neoforge;

import com.google.inject.Singleton;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.flectone.debugstick.common.process.ArtifactCacheFiles;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Downloads, installs once into the local DebugStick cache, and resolves official NeoForge dedicated servers.
 */
@Singleton
@NullMarked
public final class NeoForgeArtifactDownloader {

    private static final Logger LOGGER = LoggerFactory.getLogger(NeoForgeArtifactDownloader.class);
    private static final String NEOFORGE_MAVEN_BASE = "https://maven.neoforged.net/releases/net/neoforged/neoforge/";
    private static final String USER_AGENT = "DebugStick/0.1 (https://github.com/Flectone)";
    private static final Duration INSTALLER_TIMEOUT = Duration.ofMinutes(5);
    private static final Pattern VERSION_TAG_PATTERN = Pattern.compile("<version>([^<]+)</version>");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public InstalledNeoForge resolveInstallation(
            String minecraftVersion,
            @Nullable Path customCacheDir,
            @Nullable Path javaExecutable
    ) {
        Path cacheRoot = ArtifactCacheFiles.resolveCacheRoot(customCacheDir);
        Path versionDirectory = cacheRoot.resolve("neoforge").resolve(minecraftVersion);
        Path installDirectory = versionDirectory.resolve("installed");

        try {
            return ArtifactCacheFiles.withDirectoryLock(versionDirectory, () -> {
                Path existingArgs = findArgsFile(installDirectory);
                if (existingArgs != null) {
                    LOGGER.info("Using cached NeoForge {} installation: {}", minecraftVersion, installDirectory);
                    return new InstalledNeoForge(installDirectory, existingArgs);
                }

                String neoForgeVersion = resolveLatestNeoForgeVersion(minecraftVersion);
                String installerFileName = "neoforge-" + neoForgeVersion + "-installer.jar";
                Path installerFile = versionDirectory.resolve(installerFileName);

                if (!Files.exists(installerFile)) {
                    String downloadUrl = NEOFORGE_MAVEN_BASE + neoForgeVersion + "/" + installerFileName;
                    LOGGER.info("Downloading NeoForge {} installer from {}", neoForgeVersion, downloadUrl);
                    downloadFile(downloadUrl, installerFile);
                }

                ArtifactCacheFiles.deleteDirectoryQuietly(installDirectory);
                Files.createDirectories(installDirectory);
                try {
                    runInstaller(installerFile, installDirectory, javaExecutable);

                    Path installedArgs = findArgsFile(installDirectory);
                    if (installedArgs == null) {
                        throw new IllegalStateException("NeoForge installer completed but no args file was found in " + installDirectory);
                    }

                    return new InstalledNeoForge(installDirectory, installedArgs);
                } catch (Throwable throwable) {
                    ArtifactCacheFiles.deleteDirectoryQuietly(installDirectory);
                    throw throwable;
                }
            });
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }

            throw new RuntimeException("Failed to provision NeoForge " + minecraftVersion + " server", exception);
        }
    }

    static String neoForgePrefixForMinecraft(String minecraftVersion) {
        String[] parts = minecraftVersion.split("\\.");
        if (parts.length >= 2 && "1".equals(parts[0])) {
            String minor = parts[1];
            String patch = parts.length >= 3 ? parts[2] : "0";
            return minor + "." + patch + ".";
        }

        return minecraftVersion + ".";
    }

    private String resolveLatestNeoForgeVersion(String minecraftVersion) throws IOException, InterruptedException {
        URI metadataUri = URI.create(NEOFORGE_MAVEN_BASE + "maven-metadata.xml");
        HttpRequest request = HttpRequest.newBuilder(metadataUri)
                .header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("NeoForge Maven metadata error HTTP " + response.statusCode());
        }

        return selectLatestNeoForgeVersion(response.body(), minecraftVersion);
    }

    static String selectLatestNeoForgeVersion(String metadataXml, String minecraftVersion) {
        String prefix = neoForgePrefixForMinecraft(minecraftVersion);
        List<String> matching = new ArrayList<>();
        Matcher matcher = VERSION_TAG_PATTERN.matcher(metadataXml);
        while (matcher.find()) {
            String version = matcher.group(1).trim();
            if (version.startsWith(prefix)) {
                matching.add(version);
            }
        }

        if (matching.isEmpty()) {
            throw new IllegalStateException("No NeoForge releases found matching Minecraft " + minecraftVersion + " (prefix " + prefix + ")");
        }

        for (int i = matching.size() - 1; i >= 0; i--) {
            String candidate = matching.get(i);
            if (!candidate.contains("beta") && !candidate.contains("alpha")) {
                return candidate;
            }
        }

        return matching.getLast();
    }

    private void downloadFile(String url, Path target) throws IOException, InterruptedException {
        Path tempFile = Files.createTempFile(target.getParent(), "neoforge-", ".tmp");
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", USER_AGENT)
                    .timeout(Duration.ofMinutes(3))
                    .GET()
                    .build();
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new IOException("Failed to download NeoForge installer from " + url + " (HTTP " + response.statusCode() + ")");
            }

            try (InputStream body = response.body()) {
                Files.copy(body, tempFile, StandardCopyOption.REPLACE_EXISTING);
            }

            ArtifactCacheFiles.moveSafely(tempFile, target);
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    private void runInstaller(Path installerJar, Path installDir, @Nullable Path javaExecutable) throws IOException, InterruptedException {
        Path javaBin = javaExecutable != null
                ? javaExecutable
                : Path.of(System.getProperty("java.home"), "bin", "java");
        LOGGER.info("Installing NeoForge server into {} (cached for future runs)", installDir);

        Process process = new ProcessBuilder(
                javaBin.toString(),
                "-jar", installerJar.toAbsolutePath().toString(),
                "--installServer", installDir.toAbsolutePath().toString()
        )
                .directory(installDir.toFile())
                .redirectErrorStream(true)
                .start();

        awaitProcessWithTimeout(process, INSTALLER_TIMEOUT);
    }

    static void awaitProcessWithTimeout(Process process, Duration timeout) throws IOException, InterruptedException {
        StringBuffer output = new StringBuffer();
        Thread readerThread = Thread.ofVirtual().name("debugstick-neoforge-installer-log").start(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                }
            } catch (IOException ignored) {
            }
        });

        boolean finished;
        try {
            finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            process.destroyForcibly();
            throw interrupted;
        }

        if (!finished) {
            process.destroyForcibly();
            process.waitFor(10, TimeUnit.SECONDS);
            readerThread.join(2_000);
            throw new IOException("NeoForge installer timed out after " + timeout + ":\n" + output);
        }

        readerThread.join(2_000);
        int exitCode = process.exitValue();
        if (exitCode != 0) {
            throw new IOException("NeoForge installer exited with code " + exitCode + ":\n" + output);
        }
    }

    static @Nullable Path findArgsFile(Path installDirectory) throws IOException {
        Path neoforgeLibDir = installDirectory.resolve("libraries").resolve("net").resolve("neoforged").resolve("neoforge");
        if (!Files.exists(neoforgeLibDir)) {
            return null;
        }

        boolean isWindows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String targetFileName = isWindows ? "win_args.txt" : "unix_args.txt";

        try (Stream<Path> stream = Files.walk(neoforgeLibDir, 3)) {
            return stream
                    .filter(path -> path.getFileName().toString().equals(targetFileName))
                    .findFirst()
                    .orElse(null);
        }
    }

    @NullMarked
    public record InstalledNeoForge(Path installDirectory, Path argsFile) {
    }

}
