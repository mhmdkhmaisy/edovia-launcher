package com.edovia.launcher;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/**
 * The large picture behind the launcher: the server's own background, or the one its theme ships
 * with, in the server's accent. It fades into the theme's background colour, so that text on it is
 * easy to read. It's drawn once per window size.
 */
final class Backdrop {

    private static final Map<String, BufferedImage> ART = new ConcurrentHashMap<>();

    private final Theme theme;
    private final BufferedImage picture;
    private final boolean own;
    private final boolean splash;
    private BufferedImage drawn;

    /**
     * Creates it for a window.
     *
     * @param theme the theme
     * @param background the server's own background, or {@code null} for the theme's
     * @param splash whether it's for the small window, where text sits in the middle of the picture
     */
    Backdrop(Theme theme, BufferedImage background, boolean splash) {
        this.theme = theme;
        this.picture = background != null ? background : art(theme);
        this.own = background != null;
        this.splash = splash;
    }

    void paint(Graphics2D g2, int w, int h) {
        // At the screen's own resolution, so it's as sharp on a 200% display.
        double scale = Math.max(1, g2.getTransform().getScaleX());
        int dw = (int) Math.ceil(w * scale);
        int dh = (int) Math.ceil(h * scale);
        if (drawn == null || drawn.getWidth() != dw || drawn.getHeight() != dh) {
            drawn = new BufferedImage(dw, dh, BufferedImage.TYPE_INT_RGB);
            Graphics2D d = drawn.createGraphics();
            d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            d.scale(scale, scale);
            draw(d, w, h);
            d.dispose();
        }
        g2.drawImage(drawn, 0, 0, w, h, null);
    }

    private void draw(Graphics2D g, int w, int h) {
        g.setColor(theme.background());
        g.fillRect(0, 0, w, h);
        boolean arena = "arena".equals(theme.key());
        if (!own && picture != null && "nightfall".equals(theme.key())) {
            // Larger and further right, so that its moon and castle stand beside the title, not behind it.
            int left = splash ? 0 : LauncherWindow.SIDEBAR;
            Ui.cover(g, picture, left, 0, (w - left) * 17 / 10, h, 0, splash ? 0.44 : 0.8);
            // A shade behind the title and the line under it.
            float reach = (w - left) * 0.36f;
            Color c = theme.background();
            g.setPaint(new RadialGradientPaint(left + (w - left) / 2f, splash ? h * 0.4f : 175, reach, new float[] {0f, 0.5f, 1f}, new Color[] {
                    new Color(c.getRed(), c.getGreen(), c.getBlue(), 120), new Color(c.getRed(), c.getGreen(), c.getBlue(), 90),
                    new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
            g.fillRect(left, 0, w - left, h);
        } else if (picture != null) {
            Ui.cover(g, picture, 0, 0, w, h, arena || theme.light() ? 0.7 : 0.5, theme.light() ? 0.6 : arena ? 0.5 : 0.3);
        }
        if (splash) {
            fade(g, 0, h, new float[] {0f, 0.5f, 1f}, theme.light() ? new int[] {150, 205, 245} : own ? new int[] {110, 150, 235} : new int[] {50, 100, 230}, w, h);
            return;
        }
        if (arena) {
            fade(g, w, 0, new float[] {0f, 0.35f, 1f}, new int[] {245, 190, 20}, w, h);
        } else if (theme.light()) {
            fade(g, w, 0, new float[] {0f, 0.35f, 0.62f, 1f}, new int[] {245, 235, 90, 20}, w, h);
        }
        fade(g, 0, h, new float[] {0f, 0.2f, 0.42f, 0.7f, 1f}, theme.light() ? new int[] {0, 20, 130, 225, 250} : own ? new int[] {110, 110, 170, 225, 245} : new int[] {50, 60, 150, 225, 245}, w, h);
    }

    /** Lays the background colour over the picture, from the top left to (dx, dy). */
    private void fade(Graphics2D g, int dx, int dy, float[] stops, int[] alphas, int w, int h) {
        Color[] colors = new Color[alphas.length];
        Color c = theme.background();
        for (int i = 0; i < alphas.length; i++) {
            colors[i] = new Color(c.getRed(), c.getGreen(), c.getBlue(), alphas[i]);
        }
        g.setPaint(new LinearGradientPaint(0, 0, Math.max(dx, 0), Math.max(dy, dx == 0 ? 1 : 0), stops, colors));
        g.fillRect(0, 0, w, h);
    }

    /** The picture a theme ships with, in the server's accent, or {@code null} if it can't be read. */
    static BufferedImage art(Theme theme) {
        String key = theme.light() ? theme.key() : theme.key() + theme.accent().getRGB();
        BufferedImage known = ART.get(key);
        if (known != null) {
            return known;
        }
        try (InputStream in = Backdrop.class.getResourceAsStream("art/" + theme.key() + ".jpg")) {
            BufferedImage image = in == null ? null : ImageIO.read(in);
            if (image == null) {
                return null;
            }
            BufferedImage result = theme.light() ? image : tint(image, theme.accent());
            ART.put(key, result);
            return result;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Gives a grey picture the hue of a colour and keeps its light and dark, as the website does
     * with {@code mix-blend-mode: luminosity}.
     */
    static BufferedImage tint(BufferedImage grey, Color accent) {
        int[] table = new int[256];
        for (int i = 0; i < 256; i++) {
            table[i] = withLight(accent, i / 255.0);
        }
        Raster in = grey.getRaster();
        int w = grey.getWidth();
        int h = grey.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            in.getSamples(0, y, w, 1, 0, row);
            for (int x = 0; x < w; x++) {
                row[x] = table[row[x]];
            }
            out.setRGB(0, y, w, 1, row, 0, w);
        }
        return out;
    }

    /** The colour at another lightness, from the W3C's compositing rules (SetLum and ClipColor). */
    private static int withLight(Color c, double light) {
        double[] rgb = {c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0};
        double shift = light - (0.3 * rgb[0] + 0.59 * rgb[1] + 0.11 * rgb[2]);
        double min = Math.min(rgb[0], Math.min(rgb[1], rgb[2])) + shift;
        double max = Math.max(rgb[0], Math.max(rgb[1], rgb[2])) + shift;
        int out = 0;
        for (double v : rgb) {
            v += shift;
            if (min < 0) {
                v = light + (v - light) * light / (light - min);
            }
            if (max > 1) {
                v = light + (v - light) * (1 - light) / (max - light);
            }
            out = out << 8 | (int) Math.round(255 * Math.max(0, Math.min(1, v)));
        }
        return out;
    }
}
