package com.edovia.launcher;

import com.edovia.core.LauncherBranding;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LauncherConfigTest {

    private static LauncherConfig parse(String text) throws IOException {
        return LauncherConfig.from(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), null);
    }

    @Test
    void readsTheStampedConfig() throws IOException {
        LauncherConfig c = parse("server_id=01M9TN7KDZTTHJ0ZPNT5Z3AF5G\napi_url=https://edovia.com\ntrusted_key=abc=\nfolder=shadow-realm\n");

        assertEquals("01m9tn7kdztthj0zpnt5z3af5g", c.serverId());
        assertEquals("https://edovia.com", c.apiUrl());
        assertEquals("shadow-realm", c.folderName());
        assertEquals("shadow-realm", c.dataFolder().getFileName().toString());
    }

    @Test
    void anUnsafeFolderFallsBackToTheServerId() throws IOException {
        LauncherConfig c = parse("server_id=01m9tn7kdztthj0zpnt5z3af5g\napi_url=https://edovia.com\ntrusted_key=abc=\nfolder=../../evil\n");

        assertEquals("01m9tn7kdztthj0zpnt5z3af5g", c.folderName());
    }

    @Test
    void refusesIncompleteConfigs() {
        assertThrows(IllegalStateException.class, () -> parse("api_url=https://edovia.com\ntrusted_key=abc=\n"));
        assertThrows(IllegalStateException.class, () -> parse("server_id=01m9tn7kdztthj0zpnt5z3af5g\napi_url=ftp://x\ntrusted_key=abc=\n"));
        assertThrows(IllegalStateException.class, () -> parse("server_id=01m9tn7kdztthj0zpnt5z3af5g\napi_url=https://edovia.com\n"));
    }

    @Test
    void aBundledGameJavaIsFoundBesideTheSettings(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve("java").resolve("bin"));
        Files.createDirectories(dir.resolve("app"));
        String text = "server_id=01m9tn7kdztthj0zpnt5z3af5g\napi_url=https://edovia.com\ntrusted_key=abc=\nclient_java=../java\n";

        LauncherConfig found = LauncherConfig.from(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), dir.resolve("app"));
        LauncherConfig missing = LauncherConfig.from(new ByteArrayInputStream(text.replace("../java", "../nope").getBytes(StandardCharsets.UTF_8)), dir.resolve("app"));

        assertEquals(dir.resolve("java"), found.clientJavaHome());
        assertNull(missing.clientJavaHome());
        assertNull(parse(text).clientJavaHome());
    }

    @Test
    void themesFollowTheWebsiteThemeAndAccent() {
        Theme arena = Theme.of(new LauncherBranding("full", "arena", "T", null, "#f59e0b", null, null, null, true, true));
        Theme daybreak = Theme.of(new LauncherBranding("compact", "daybreak", "T", null, "#2563eb", null, null, null, true, true));
        Theme unknown = Theme.of(new LauncherBranding("full", "neon", "T", null, "red", null, null, null, true, true));
        Theme older = Theme.of(new LauncherBranding("gaming", null, "T", null, null, null, null, null, true, true));

        assertEquals("arena", arena.key());
        assertEquals(Theme.ButtonShape.SLANTED, arena.button());
        assertEquals(new Color(0xf59e0b), arena.accent());
        assertEquals(new Color(0x18181b), arena.onAccent());
        assertEquals("daybreak", daybreak.key());
        assertTrue(daybreak.light());
        assertEquals("nightfall", unknown.key());
        assertEquals(Theme.DEFAULT_ACCENT, unknown.accent());
        assertEquals(Color.WHITE, unknown.onAccent());
        assertEquals("arena", older.key());
    }

    @Test
    void sizesReadNicely() {
        assertEquals("1 KB", LauncherWindow.size(10));
        assertEquals("2.0 MB", LauncherWindow.size(2L * 1024 * 1024));
    }
}