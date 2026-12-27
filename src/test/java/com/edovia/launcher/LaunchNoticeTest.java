package com.edovia.launcher;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchNoticeTest {

    private static final String SERVER = "01m9tn7kdztthj0zpnt5z3af5g";

    private static String body(String notice) {
        return "{\"data\":{\"server\":{\"id\":\"x\"},\"notice\":" + notice + "}}";
    }

    private static LaunchNotice note(String json) {
        return Extras.parse(json).notice();
    }

    @Test
    void readsTheNote() {
        LaunchNotice n = note(body("{\"text\":\" Starts more slowly. \",\"delay_seconds\":10}"));

        assertEquals("Starts more slowly.", n.text());
        assertEquals(10, n.delaySeconds());
    }

    @Test
    void noNoteOrAnOlderEdoviaMeansNoWait() {
        assertNull(note(body("null")));
        assertNull(note("{\"data\":{\"server\":{}}}"));
        assertNull(note(body("{\"text\":\"  \",\"delay_seconds\":10}")));
        assertNull(note(body("\"hello\"")));
        assertNull(note("<html>502</html>"));
        assertNull(note(""));
    }

    @Test
    void theWaitStaysBetweenZeroAndAMinute() {
        assertEquals(60, note(body("{\"text\":\"a\",\"delay_seconds\":99999999999}")).delaySeconds());
        assertEquals(0, note(body("{\"text\":\"a\",\"delay_seconds\":-5}")).delaySeconds());
        assertEquals(0, note(body("{\"text\":\"a\",\"delay_seconds\":\"10\"}")).delaySeconds());
        assertEquals(0, note(body("{\"text\":\"a\"}")).delaySeconds());
        assertEquals(300, new LaunchNotice("x".repeat(1000), 1).text().length());
    }

    @Test
    void asksForTheWindowsEditionAndNeverFails() throws IOException {
        AtomicReference<String> asked = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            asked.set(exchange.getRequestURI().toString());
            byte[] out = body("{\"text\":\"Hi\",\"delay_seconds\":3}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
        LauncherConfig config = new LauncherConfig(SERVER, "http://127.0.0.1:" + server.getAddress().getPort() + "/", "k", "f", null);
        try {
            assertEquals(new LaunchNotice("Hi", 3), Extras.fetch(config, true).join().notice());
            assertEquals("/api/v1/servers/" + SERVER + "/launcher?edition=windows", asked.get());

            Extras.fetch(config, false).join();
            assertEquals("/api/v1/servers/" + SERVER + "/launcher", asked.get());
        } finally {
            server.stop(0);
        }
        assertEquals(Extras.NONE, Extras.fetch(config, true).join());
    }

    @Test
    void countsDownThenStartsOnce() throws Exception {
        List<String> seen = new ArrayList<>();
        CountDownLatch started = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> LaunchNotice.countDown(new LaunchNotice("a", 2), left -> seen.add(String.valueOf(left)), () -> {
            seen.add("start");
            started.countDown();
        }));
        assertTrue(started.await(10, TimeUnit.SECONDS));
        assertEquals(List.of("2", "1", "start"), seen);

        List<String> now = new ArrayList<>();
        LaunchNotice.countDown(null, left -> now.add("tick"), () -> now.add("start"));
        assertEquals(List.of("start"), now);
    }

    @Test
    void onlyTheInstalledWindowsLauncherIsTheWindowsEdition() {
        Properties jar = new Properties();
        jar.setProperty("os.name", "Windows 11");
        assertFalse(Edition.windowsInstaller(jar));

        Properties installed = new Properties();
        installed.setProperty("edovia.edition", "windows");
        assertTrue(Edition.windowsInstaller(installed));

        Properties olderInstaller = new Properties();
        olderInstaller.setProperty("os.name", "Windows 11");
        olderInstaller.setProperty("jpackage.app-path", "C:\\Realm\\Realm.exe");
        assertTrue(Edition.windowsInstaller(olderInstaller));

        olderInstaller.setProperty("os.name", "Mac OS X");
        assertFalse(Edition.windowsInstaller(olderInstaller));
    }
}
