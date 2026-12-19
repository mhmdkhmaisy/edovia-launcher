package com.edovia.launcher;

import com.edovia.core.ClientManifest;
import com.edovia.core.EdoviaManifestException;
import com.edovia.core.ManifestFile;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SelfUpdateTest {

    private static final byte[] JAR = "not really a jar".getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path data;

    private HttpServer server;

    @BeforeEach
    void serve() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, JAR.length);
            exchange.getResponseBody().write(JAR);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
        System.clearProperty(SelfUpdate.INSTALLED_PROPERTY);
    }

    private ClientManifest offer(String version, String mainFile, String sha256) {
        return new ClientManifest("s", SelfUpdate.CLIENT_ID, "Launcher", version, "id-" + version, null, mainFile, List.of(),
                List.of(new ManifestFile(mainFile, JAR.length, sha256, "http://127.0.0.1:" + server.getAddress().getPort() + "/x.jar")), null, null);
    }

    private ClientManifest offer(String version) {
        try {
            return offer(version, SelfUpdate.JAR, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(JAR)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private SelfUpdate installed(String version) {
        return new SelfUpdate(data, version, version);
    }

    private Path jar(String version) {
        return data.resolve("launcher").resolve(version).resolve(SelfUpdate.JAR);
    }

    @Test
    void aNewerVersionIsUsedFromTheNextStart() {
        assertNull(installed("0.6.0").next());

        installed("0.6.0").download(() -> offer("0.10.0"));

        assertEquals(jar("0.10.0"), installed("0.6.0").next());
        // Installing a launcher at least as new makes the download pointless.
        assertNull(installed("0.10.0").next());
        assertNull(installed("1.0.0").next());
    }

    @Test
    void theSameOrAnOlderVersionIsNotDownloaded() {
        installed("0.6.0").download(() -> offer("0.6.0"));
        installed("0.6.0").download(() -> offer("0.5.9"));

        assertFalse(Files.exists(jar("0.6.0")));
        assertFalse(Files.exists(jar("0.5.9")));
        assertNull(installed("0.6.0").next());
    }

    @Test
    void aDownloadThatFailsItsCheckIsNeverUsed() {
        installed("0.6.0").download(() -> offer("0.7.0", SelfUpdate.JAR, "0".repeat(64)));
        assertFalse(Files.exists(jar("0.7.0")));
        assertNull(installed("0.6.0").next());

        installed("0.6.0").download(() -> {
            throw new EdoviaManifestException("The manifest's signature doesn't match the trusted key");
        });
        installed("0.6.0").download(() -> offer("0.7.0", "other.jar", "0".repeat(64)));
        installed("0.6.0").download(() -> offer("../0.7.0"));
        assertNull(installed("0.6.0").next());
    }

    @Test
    void edoviaCanGoBackToAnOlderUpdate() {
        installed("0.6.0").download(() -> offer("0.8.0"));
        new SelfUpdate(data, "0.6.0", "0.8.0").download(() -> offer("0.7.0"));
        assertEquals(jar("0.7.0"), installed("0.6.0").next());

        // The version that was running is removed once something else runs.
        new SelfUpdate(data, "0.6.0", "0.7.0").download(() -> offer("0.7.0"));
        assertFalse(Files.exists(jar("0.8.0")));

        // Back to what the player installed: no update is used.
        new SelfUpdate(data, "0.6.0", "0.7.0").download(() -> offer("0.6.0"));
        assertNull(installed("0.6.0").next());
    }

    @Test
    void aVersionThatDoesNotOpenIsSkippedAfterThreeTries() {
        SelfUpdate update = installed("0.6.0");
        update.download(() -> offer("0.7.0"));

        for (int i = 0; i < SelfUpdate.MAX_ATTEMPTS; i++) {
            Path jar = update.next();
            assertEquals(jar("0.7.0"), jar);
            assertFalse(update.handOver(jar, new String[0]), "not a real jar, so the installed launcher runs");
            assertFalse(SelfUpdate.handedOver());
        }
        assertNull(update.next());

        // Offered again, it stays skipped; a later version is tried.
        update.download(() -> offer("0.7.0"));
        assertNull(update.next());
        update.download(() -> offer("0.7.1"));
        assertEquals(jar("0.7.1"), update.next());
    }

    @Test
    void openingFineResetsTheCount() {
        SelfUpdate update = installed("0.6.0");
        update.download(() -> offer("0.7.0"));
        for (int i = 0; i < 5; i++) {
            update.handOver(update.next(), new String[0]);
            System.setProperty(SelfUpdate.INSTALLED_PROPERTY, "0.6.0");
            new SelfUpdate(data, "0.6.0", "0.7.0").opened();
            System.clearProperty(SelfUpdate.INSTALLED_PROPERTY);
        }
        assertTrue(Files.exists(update.next()));
    }

    @Test
    void developmentBuildsLeaveItAlone() {
        installed("dev").download(() -> offer("9.0.0"));
        assertFalse(Files.exists(jar("9.0.0")));
        assertNull(installed("dev").next());
    }
}
