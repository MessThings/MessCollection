package com.messthings.messcollection;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import org.gradle.api.GradleException;
import org.gradle.api.logging.Logging;

final class ManifestStore {
    static final String DEFAULT_URL =
            "https://raw.githubusercontent.com/GTNewHorizons/DreamAssemblerXXL/master/releases/manifests";
    private final String version;
    private final String baseUrl;
    private final boolean offline;
    private final Path lock;
    private final Path cache;

    ManifestStore(Path root, String version, String baseUrl, boolean offline) {
        if (version == null || !version.matches("[A-Za-z0-9][A-Za-z0-9._+-]*")) {
            throw new GradleException("Set messCollection.gtnhVersion to a GTNH release such as 2.9.0");
        }
        this.version = version;
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
        this.offline = offline;
        Path directory = root.resolve("build/messcollection");
        this.lock = directory.resolve(version + ".properties");
        this.cache = directory.resolve(version + ".json");
    }

    Versions resolve(boolean refresh) {
        if (Files.exists(lock)) {
            try {
                return Versions.fromLock(Files.readString(lock));
            } catch (IOException | GradleException ex) {
                throw new GradleException("Invalid GTNH lock " + lock + ": " + ex.getMessage(), ex);
            }
        }
        return fromSource(refresh || Versions.rolling(version));
    }

    private Versions fromSource(boolean refresh) {
        if (offline || !refresh) {
            if (Files.exists(cache)) {
                try {
                    return Versions.parse(Files.readString(cache), version);
                } catch (IOException | GradleException ex) {
                    if (offline) throw new GradleException("Corrupt offline cache " + cache + ": " + ex.getMessage(), ex);
                    Logging.getLogger(ManifestStore.class).warn("Ignoring invalid GTNH cache {}: {}", cache, ex.getMessage());
                }
            }
            if (offline) {
                throw new GradleException("Offline: no GTNH " + version + " manifest. Run an online build to populate "
                        + cache + " or supply " + lock + ".");
            }
        }

        URI uri = URI.create(baseUrl + "/" + version + ".json");
        String body;
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NORMAL).build();
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new GradleException("HTTP " + response.statusCode() + " fetching " + uri);
            }
            body = response.body();
        } catch (IOException ex) {
            throw new GradleException("Cannot fetch " + uri + ": " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GradleException("Interrupted while fetching " + uri, ex);
        }
        Versions parsed = Versions.parse(body, version);
        write(cache, body);
        return parsed;
    }

    Path updateLock() {
        Versions versions = fromSource(true);
        write(lock, versions.lockText());
        return lock;
    }

    private static void write(Path target, String contents) {
        try {
            Files.createDirectories(target.getParent());
            Path tmp = Files.createTempFile(target.getParent(), ".manifest-", ".tmp");
            try {
                Files.writeString(tmp, contents);
                try {
                    Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException ex) {
            throw new GradleException("Cannot write " + target, ex);
        }
    }
}
