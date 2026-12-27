package com.edovia.launcher;

import com.edovia.core.LauncherBranding;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.TextAttribute;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * One of the launcher's styles. They are the website's themes (Nightfall, Arena and Daybreak), so a
 * server's launcher and website look like one product: the same colours, fonts, frames and
 * pictures, tinted by the server's accent.
 *
 * @param key the theme's key: {@code nightfall}, {@code arena} or {@code daybreak}
 * @param light whether it's a light theme
 * @param background the window background
 * @param chrome the title bar, the games list and the footer
 * @param surface panels and cards
 * @param raised hovered and selected rows
 * @param border card edges
 * @param text headings and main text
 * @param muted secondary text
 * @param accent the server's accent, for edges, marks and progress
 * @param fill the accent behind text, such as on buttons; dark enough to read white text on
 * @param onAccent text on {@code fill}
 * @param radius corner radius of cards, in pixels
 * @param button the shape of the main button
 * @param uppercase whether headings and buttons are uppercase
 */
public record Theme(String key, boolean light, Color background, Color chrome, Color surface, Color raised, Color border,
                    Color text, Color muted, Color accent, Color fill, Color onAccent, int radius, ButtonShape button,
                    boolean uppercase) {

    /** How the main button is drawn, as on the website. */
    public enum ButtonShape {
        /** Square with a fine light edge (Nightfall). */
        FRAMED,
        /** Slanted ends (Arena). */
        SLANTED,
        /** Rounded, standing on a darker edge (Daybreak). */
        RAISED
    }

    /** The default accent, used when the server's isn't a valid {@code #rrggbb}. */
    public static final Color DEFAULT_ACCENT = new Color(0x8b5cf6);

    /** The contrast small text needs, from the Web Content Accessibility Guidelines. */
    static final double READABLE = 4.5;

    /** The system's own font, which has every letter the system can draw. */
    static final Font FALLBACK = new Font(Font.DIALOG, Font.PLAIN, 13);

    private static final Color INK = new Color(0x0b0a12);
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Map<String, Font> FONTS = new ConcurrentHashMap<>();

    /**
     * Builds the theme for a server's branding: its website theme, tinted by its accent.
     *
     * @param branding the branding from Edovia
     * @return the theme
     */
    public static Theme of(LauncherBranding branding) {
        Color accent = parseAccent(branding.accent());
        Color onAccent = contrast(accent, Color.WHITE) >= 3 ? Color.WHITE : INK;
        Color fill = onAccent == INK ? accent : darkenForWhite(accent);
        switch (normalize(branding.theme() != null ? branding.theme() : branding.template())) {
            case "arena":
                return new Theme("arena", false, new Color(0x0c0d10), new Color(0x08090b), new Color(0x16181d), new Color(0x20232a),
                        new Color(0x272a31), Color.WHITE, new Color(0xa1a1aa), accent, fill, onAccent, 0, ButtonShape.SLANTED, true);
            case "daybreak":
                return new Theme("daybreak", true, new Color(0xfdf8ee), new Color(0xfffdf8), Color.WHITE, mix(accent, Color.WHITE, 0.92),
                        new Color(0xefe4d0), new Color(0x33291f), new Color(0x665a4c), accent, fill, onAccent, 18, ButtonShape.RAISED, false);
            default:
                return new Theme("nightfall", false, new Color(0x09080f), new Color(0x0b0a12), new Color(0x0e0d16), new Color(0x191725),
                        new Color(0x26252d), Color.WHITE, new Color(0xa1a1aa), accent, fill, onAccent, 1, ButtonShape.FRAMED, false);
        }
    }

    /**
     * Maps a template key, including the launcher's older ones, to a theme key.
     *
     * @param template the key from Edovia
     * @return {@code nightfall}, {@code arena} or {@code daybreak}
     */
    static String normalize(String template) {
        String t = template == null ? "" : template.toLowerCase(Locale.ROOT);
        switch (t) {
            case "arena":
            case "gaming":
                return "arena";
            case "daybreak":
                return "daybreak";
            default:
                return "nightfall";
        }
    }

    /**
     * The heading font, the same as on the website.
     *
     * @param size the size in points
     * @return the font
     */
    public Font display(float size) {
        switch (key) {
            case "arena":
                return tracked(bundled("BarlowCondensed-ExtraBold", Font.BOLD).deriveFont(size * 1.12f), 0.02);
            case "daybreak":
                return bundled("Baloo2-Bold", Font.BOLD).deriveFont(size * 1.05f);
            default:
                return tracked(bundled("Cinzel-Bold", Font.BOLD).deriveFont(size * 0.95f), 0.02);
        }
    }

    /**
     * The body font, the same as on the website.
     *
     * @param size the size in points
     * @param style {@link Font#PLAIN} or {@link Font#BOLD}
     * @return the font
     */
    public Font body(float size, int style) {
        boolean bold = (style & Font.BOLD) != 0;
        return light ? bundled(bold ? "Nunito-Bold" : "Nunito-Medium", style).deriveFont(size)
                : bundled(bold ? "InstrumentSans-SemiBold" : "InstrumentSans-Regular", style).deriveFont(size);
    }

    /**
     * The font to draw a text with: the given one, or the system's when it lacks a letter of the
     * text, such as Greek, Arabic or Chinese ones.
     *
     * @param font the theme's font
     * @param text the text to draw
     * @return a font that can draw the text
     */
    static Font covering(Font font, String text) {
        if (text == null || font.canDisplayUpTo(text) == -1) {
            return font;
        }
        int style = font.getFontName().matches(".*(Bold|SemiBold).*") ? Font.BOLD : Font.PLAIN;
        return new Font(Font.DIALOG, style, 1).deriveFont(font.getSize2D() * 0.95f);
    }

    /**
     * Applies the theme's text case to a heading or button label.
     *
     * @param text the text
     * @return the text, uppercase for Arena
     */
    public String heading(String text) {
        return uppercase && text != null ? text.toUpperCase(Locale.ROOT) : text;
    }

    /**
     * The accent at a given opacity.
     *
     * @param alpha 0 to 255
     * @return the colour
     */
    public Color accent(int alpha) {
        return new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), alpha);
    }

    private static Font tracked(Font font, double tracking) {
        return font.deriveFont(Map.of(TextAttribute.TRACKING, tracking));
    }

    /** A font shipped in the jar, or the system's when it can't be read. */
    private static Font bundled(String name, int style) {
        return FONTS.computeIfAbsent(name, n -> {
            try (InputStream in = Theme.class.getResourceAsStream("fonts/" + n + ".ttf")) {
                if (in != null) {
                    return Font.createFont(Font.TRUETYPE_FONT, in);
                }
            } catch (IOException | FontFormatException e) {
                // The system font below still shows everything.
            }
            return new Font(Font.DIALOG, style, 1);
        });
    }

    static Color parseAccent(String hex) {
        if (hex == null || !HEX.matcher(hex.trim()).matches()) {
            return DEFAULT_ACCENT;
        }
        return new Color(Integer.parseInt(hex.trim().substring(1), 16));
    }

    /** Darkens a colour just enough to read white text on it, as the website does. */
    private static Color darkenForWhite(Color c) {
        while (contrast(c, Color.WHITE) < READABLE) {
            c = new Color((int) (c.getRed() * 0.98), (int) (c.getGreen() * 0.98), (int) (c.getBlue() * 0.98));
        }
        return c;
    }

    /**
     * The accent as text, moved towards the theme's text colour until it reads well on a background.
     *
     * @param on the background
     * @return the colour
     */
    public Color accentText(Color on) {
        return readable(accent, on);
    }

    /** A colour moved towards the theme's text colour until it reads well on a background. */
    Color readable(Color c, Color on) {
        for (double k = 0; k <= 1; k += 0.05) {
            Color mixed = mix(c, text, k);
            if (contrast(mixed, on) >= READABLE) {
                return mixed;
            }
        }
        return text;
    }

    /** The contrast between two colours, from 1 to 21, as the web guidelines define it. */
    static double contrast(Color a, Color b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(Color c) {
        return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /**
     * Mixes two colours.
     *
     * @param a the first colour
     * @param b the second colour
     * @param amountOfB how much of {@code b}, from 0 to 1
     * @return the mix
     */
    public static Color mix(Color a, Color b, double amountOfB) {
        double k = Math.max(0, Math.min(1, amountOfB));
        return new Color(
                (int) Math.round(a.getRed() * (1 - k) + b.getRed() * k),
                (int) Math.round(a.getGreen() * (1 - k) + b.getGreen() * k),
                (int) Math.round(a.getBlue() * (1 - k) + b.getBlue() * k));
    }
}