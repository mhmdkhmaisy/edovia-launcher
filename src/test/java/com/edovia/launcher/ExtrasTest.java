package com.edovia.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Font;
import java.awt.image.BufferedImage;
import java.awt.FontMetrics;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExtrasTest {

    @Test
    void readsTheNewsPictures() {
        Extras extras = Extras.parse("{\"data\":{\"notice\":null,\"news\":["
                + "{\"title\":\"a\",\"url\":\"https://r.example/news/a\",\"image_url\":\"https://r.example/a.webp\"},"
                + "{\"title\":\"b\",\"url\":\"https://r.example/news/b\",\"image_url\":null},"
                + "{\"title\":\"c\",\"url\":\"https://r.example/news/c\"}]}}");

        assertEquals(Map.of("https://r.example/news/a", "https://r.example/a.webp"), extras.newsPictures());
    }

    @Test
    void anOlderEdoviaOrAnErrorPageHasNone() {
        assertEquals(Extras.NONE, Extras.parse("{\"data\":{\"server\":{}}}"));
        assertEquals(Extras.NONE, Extras.parse("{\"data\":{\"news\":\"none\"}}"));
        assertEquals(Extras.NONE, Extras.parse("<html>502</html>"));
    }

    @Test
    void newsTextIsCutToItsLines() {
        FontMetrics fm = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics().getFontMetrics(new Font(Font.DIALOG, Font.PLAIN, 12));
        String text = "The winter event starts on Friday and runs for two weeks with snowballs and gifts for everyone.";
        int width = 120;

        List<String> all = Ui.wrap(text, fm, width, 50);
        assertEquals(text, String.join(" ", all));

        List<String> cut = Ui.wrap(text, fm, width, 2);
        assertEquals(2, cut.size());
        assertEquals("…", cut.get(1).substring(cut.get(1).length() - 1));
        for (String line : Ui.wrap("https://example.com/" + "x".repeat(80), fm, width, 50)) {
            assertEquals(true, fm.stringWidth(line) <= width, line);
        }
    }
}
