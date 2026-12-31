package com.messthings.messcollection;

import static org.junit.Assert.*;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.gradle.api.GradleException;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class ManifestStoreTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final AtomicInteger hits = new AtomicInteger();
    private HttpServer server;
    private volatile int status = 200;
    private volatile String reply = """
            {"schema_version":2,"version":"2.9.0","mods":{"gt5-unofficial":{"version_tag":"5.09.54.265"}}}
            """;
    private ManifestStore online, offline;
    private Path lock, cache;

    @Before public void setup() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/2.9.0.json", exchange -> {
            hits.incrementAndGet();
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            try (var stream = exchange.getResponseBody()) { stream.write(body); }
        });
        server.start();
        Path root = temp.getRoot().toPath();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        online = new ManifestStore(root, "2.9.0", url, false);
        offline = new ManifestStore(root, "2.9.0", url, true);
        lock = root.resolve("build/messcollection/2.9.0.properties");
        cache = root.resolve("build/messcollection/2.9.0.json");
    }

    @After public void stop() { server.stop(0); }

    @Test public void refreshAfterCleanIgnoresLegacyPaths() throws IOException {
        Path root = temp.getRoot().toPath();
        Path oldLock = root.resolve("gradle/gtnh/2.9.0.properties");
        Path oldCache = root.resolve(".gradle/messcollection/2.9.0.json");
        Files.createDirectories(oldLock.getParent());
        Files.createDirectories(oldCache.getParent());
        Files.writeString(oldLock, "gt5-unofficial=old\n");
        Files.writeString(oldCache, reply.replace("5.09.54.265", "old"));
        online.updateLock();
        Files.delete(lock);
        Files.delete(cache);
        Files.delete(cache.getParent());
        assertThrows(GradleException.class, () -> offline.resolve(false));
        assertEquals("5.09.54.265", online.resolve(false).require("GT5-Unofficial", "2.9.0"));
        assertEquals(2, hits.get());
        assertTrue(Files.exists(cache));
        assertFalse(Files.exists(lock));
        assertEquals("gt5-unofficial=old\n", Files.readString(oldLock));
        assertEquals(reply.replace("5.09.54.265", "old"), Files.readString(oldCache));
    }

    @Test public void fetchOnceAndPinOffline() throws IOException {
        assertEquals("5.09.54.265", online.resolve(false).require("GT5-Unofficial", "2.9.0"));
        online.resolve(false);
        offline.resolve(true);
        assertEquals(lock, offline.updateLock());
        assertEquals("gt5-unofficial=5.09.54.265\n", Files.readString(lock));
        Files.writeString(lock, "gt5-unofficial=custom");
        assertEquals("custom", online.resolve(true).require("GT5-Unofficial", "2.9.0"));
        assertEquals(1, hits.get());
    }

    @Test public void failedRefreshPreservesBothFiles() throws IOException {
        online.updateLock();
        String json = Files.readString(cache);
        String table = Files.readString(lock);
        status = 503;
        assertThrows(GradleException.class, online::updateLock);
        status = 200;
        reply = "{\"version\":\"2.9.0\"}";
        assertThrows(GradleException.class, online::updateLock);
        assertEquals(json, Files.readString(cache));
        assertEquals(table, Files.readString(lock));
        assertEquals(3, hits.get());
    }

    @Test public void corruptCacheCanBeRecoveredOnline() throws IOException {
        Files.createDirectories(cache.getParent());
        Files.writeString(cache, "incomplete");
        assertThrows(GradleException.class, () -> offline.resolve(false));
        assertEquals(0, hits.get());
        online.resolve(false);
        assertEquals(reply, Files.readString(cache));
    }

    @Test public void offlineCacheMissMakesNoRequest() {
        assertThrows(GradleException.class, offline::updateLock);
        assertThrows(GradleException.class, () -> offline.resolve(false));
        assertEquals(0, hits.get());
    }

    @Test public void badLockDoesNotSilentlyChangeDependencies() throws IOException {
        Files.createDirectories(lock.getParent());
        Files.writeString(lock, "gt5-unofficial=");
        assertThrows(GradleException.class, () -> online.resolve(false));
        assertEquals(0, hits.get());
    }
}
