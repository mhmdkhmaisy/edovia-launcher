package com.edovia.launcher;

import com.edovia.core.LauncherBranding;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One of the launcher's styles. They are the website's themes (Nightfall, Arena and Daybreak), so a
 * server's launcher and website look like one product. Tinted by the server's accent.
 *
 * @param key the theme's key: {@code nightfall}, {@code arena} or {@code daybreak}
 * @param light whether it's a light theme
 * @param background the window background
 * @param surface panels and cards
 * @param raised hovered and selected rows
 * @param border card edges
 * @param text main text
 * @param muted secondary text
 * @param accent the server's accent
 * @param onAccent text on the accent colour
 * @param radius corner radius of cards, in pixels
 * @param button the shape of the main button
 * @param uppercase whether headings and buttons are uppercase
 */
public record Theme(String key, boolean light, Color background, Color surface, Color raised, Color border, Color text,
                    Color muted, Color accent, Color onAccent, int radius, ButtonShape button, boolean uppercase) {

    /** How the main button is drawn, as on the website. */
    public enum ButtonShape {
        /** Rounded rectangle (Nightfall). */
        ROUNDED,
        /** Slanted ends (Arena). */
        SLANTED,
        /** Fully round ends (Daybreak). */
        PILL
    }

    /** The default accent, used when the server's isn't a valid {@code #rrggbb}. */
    public static final Color DEFAULT_ACCENT = new Color(0x8b5cf6);

    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static Set<String> families;

    /**
     * Builds the theme for a server's branding: its website theme, tinted by its accent.
     *
     * @param branding the branding from Edovia
     * @return the theme
     */
    public static Theme of(LauncherBranding branding) {
        Color accent = parseAccent(branding.accent());
        Color onAccent = luminance(accent) > 0.6 ? new Color(0x18181b) : Color.WHITE;
        switch (normalize(branding.theme() != null ? branding.theme() : branding.template())) {
            case "arena":
                return new Theme("arena", false, new Color(0x0e1014), new Color(0x15171c), new Color(0x1d2026),
                        new Color(0x2a2d34), Color.WHITE, new Color(0xa1a1aa), accent, onAccent, 3, ButtonShape.SLANTED, true);
            case "daybreak":
                return new Theme("daybreak", true, new Color(0xf6f6f8), Color.WHITE, mix(accent, Color.WHITE, 0.9),
                        new Color(0xe4e4e7), new Color(0x18181b), new Color(0x52525b), accent, onAccent, 16, ButtonShape.PILL, false);
            default:
                return new Theme("nightfall", false, new Color(0x09090b), new Color(0x121215), new Color(0x1c1c21),
                        new Color(0x232329), Color.WHITE, new Color(0xa1a1aa), accent, onAccent, 16, ButtonShape.ROUNDED, false);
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
     * The heading font: bold, and uppercase-friendly for Arena.
     *
     * @param size the size in points
     * @return the font
     */
    public Font display(float size) {
        String family = "arena".equals(key)
                ? firstInstalled("Bahnschrift", "DIN Alternate", "Segoe UI Semibold", "Helvetica Neue")
                : firstInstalled("Segoe UI Variable Display", "Segoe UI Semibold", "SF Pro Display", "Helvetica Neue", "Inter");
        int style = family.endsWith("Semibold") ? Font.PLAIN : Font.BOLD;
        return new Font(family, style, Math.round(size)).deriveFont(size);
    }

    /**
     * The body font.
     *
     * @param size the size in points
     * @param style {@link Font#PLAIN} or {@link Font#BOLD}
     * @return the font
     */
    public Font body(float size, int style) {
        String family = firstInstalled("Segoe UI", "SF Pro Text", "Helvetica Neue", "Inter", "Ubuntu", "Cantarell");
        return new Font(family, style, Math.round(size)).deriveFont(style, size);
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

    private static synchronized String firstInstalled(String... names) {
        if (families == null) {
            families = GraphicsEnvironment.isHeadless() ? new HashSet<>()
                    : new HashSet<>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        }
        for (String name : names) {
            if (families.contains(name)) {
                return name;
            }
        }
        return Font.SANS_SERIF;
    }

    static Color parseAccent(String hex) {
        if (hex == null || !HEX.matcher(hex.trim()).matches()) {
            return DEFAULT_ACCENT;
        }
        return new Color(Integer.parseInt(hex.trim().substring(1), 16));
    }

    static double luminance(Color c) {
        return (0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue()) / 255.0;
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