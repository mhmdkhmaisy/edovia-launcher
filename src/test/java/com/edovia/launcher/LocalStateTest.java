package com.edovia.launcher;

import com.edovia.core.ClientManifest;
import com.edovia.core.LauncherBranding;
import com.edovia.core.LauncherClient;
import com.edovia.core.LauncherInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalStateTest {

    @TempDir
    Path dir;

    private static final String SERVER = "01m9tn7kdztthj0zpnt5z3af5g";

    @Test
    void remembersEnoughToPlayOffline() {
        LocalState state = new LocalState(dir);
        assertNull(state.offlineInfo(SERVER));

        state.remember(new LauncherInfo(SERVER, "Realm", null, null, null,
                new LauncherBranding("gaming", "Realm", "Tagline", "#ff0055", null, null, null, true, true),
                List.of(new LauncherClient("a", "Main", null, true, "1.0", "v1", "notes", Instant.now(), 10),
                        new LauncherClient("b", "Beta", null, false, "2.0", "v2", null, Instant.now(), 10)),
                List.of()));
        // Nothing installed yet, so nothing to play offline.
        assertNull(state.offlineInfo(SERVER));

        state.remember(new ClientManifest(SERVER, "a", "Main", "1.0", "v1", null, "client.jar",
                List.of("-Xmx1G", "-Dx=y"), List.of(), null, null));

        LocalState reloaded = new LocalState(dir);
        LauncherInfo offline = reloaded.offlineInfo(SERVER);
        assertEquals("gaming", offline.branding().template());
        assertEquals("Realm", offline.branding().title());
        assertEquals(1, offline.clients().size());
        assertEquals("a", offline.defaultClient().id());
        assertTrue(offline.news().isEmpty());

        ClientManifest manifest = reloaded.offlineManifest(SERVER, "a");
        assertEquals("client.jar", manifest.mainFile());
        assertEquals(List.of("-Xmx1G", "-Dx=y"), manifest.javaArgs());
        assertNull(reloaded.offlineManifest(SERVER, "b"));
    }

    @Test
    void afterLaunchDefaultsToCloseAndIsSaved() {
        LocalState state = new LocalState(dir);
        assertEquals(LocalState.AfterLaunch.CLOSE, state.afterLaunch());

        state.setAfterLaunch(LocalState.AfterLaunch.MINIMIZE);

        assertEquals(LocalState.AfterLaunch.MINIMIZE, new LocalState(dir).afterLaunch());
    }
}