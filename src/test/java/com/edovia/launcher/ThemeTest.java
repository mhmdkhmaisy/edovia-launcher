package com.edovia.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.edovia.core.LauncherBranding;
import java.awt.Color;
import java.awt.Font;
import java.util.List;
import org.junit.jupiter.api.Test;

class ThemeTest {

    private static final List<String> THEMES = List.of("nightfall", "arena", "daybreak");

    private static Theme theme(String key, String accent) {
        return Theme.of(new LauncherBranding("full", key, "Realm", null, accent, null, null, null, true, true));
    }

    @Test
    void textIsReadableWithAnyAccent() {
        for (String key : THEMES) {
            for (String accent : List.of("#8b5cf6", "#facc15", "#ffffff", "#000000", "#10b981", "#ef4444", "#f97316", "#38bdf8", "#1e1b4b", "#808080")) {
                Theme t = theme(key, accent);
                String which = key + " " + accent;
                assertTrue(Theme.contrast(t.onAccent(), t.fill()) >= Theme.READABLE, which + ": button");
                for (Color on : List.of(t.surface(), t.raised(), t.background(), t.chrome())) {
                    assertTrue(Theme.contrast(t.accentText(on), on) >= Theme.READABLE, which + ": accent text");
                    assertTrue(Theme.contrast(t.muted(), on) >= Theme.READABLE, which + ": muted text");
                    assertTrue(Theme.contrast(t.text(), on) >= Theme.READABLE, which + ": text");
                }
            }
        }
    }

    @Test
    void theAccentKeepsItsColourUnlessWhiteTextNeedsItDarker() {
        assertEquals(new Color(0x6d28d9), theme("nightfall", "#6d28d9").fill());
        assertNotEquals(new Color(0x8b5cf6), theme("nightfall", "#8b5cf6").fill());
        assertEquals(new Color(0xfacc15), theme("arena", "#facc15").fill());
        assertEquals(Theme.DEFAULT_ACCENT, theme("arena", "purple").accent());
    }

    @Test
    void unknownAndOlderThemesStillDraw() {
        assertEquals("nightfall", theme("aurora", "#8b5cf6").key());
        assertEquals("nightfall", Theme.normalize(null));
        assertEquals("arena", Theme.normalize("gaming"));
    }

    @Test
    void everyThemeBringsItsFonts() {
        for (String key : THEMES) {
            Theme t = theme(key, "#8b5cf6");
            for (Font font : List.of(t.display(20f), t.body(14f, Font.PLAIN), t.body(14f, Font.BOLD))) {
                assertTrue(font.getFontName().startsWith("Edovia "), key + ": " + font.getFontName());
                assertEquals(-1, font.canDisplayUpTo("Čeština, Türkçe, Português: 100% … · “é”"), key);
            }
        }
        assertEquals("Edovia Cinzel Bold", theme("nightfall", null).display(20f).getFontName());
    }

    @Test
    void textInAnotherScriptUsesTheSystemsFont() {
        Font font = theme("nightfall", null).display(20f);
        assertEquals(font, Theme.covering(font, "Aldoria"));
        assertEquals(Font.DIALOG, Theme.covering(font, "서버").getName());
        assertEquals(Font.BOLD, Theme.covering(font, "서버").getStyle());
    }

    @Test
    void everyThemeBringsItsPictureInTheAccent() {
        for (String key : THEMES) {
            assertNotNull(Backdrop.art(theme(key, "#8b5cf6")), key);
        }
        Color red = new Color(Backdrop.art(theme("arena", "#ef4444")).getRGB(1200, 450));
        assertTrue(red.getRed() >= red.getBlue() && red.getRed() >= red.getGreen(), red.toString());
    }
}
