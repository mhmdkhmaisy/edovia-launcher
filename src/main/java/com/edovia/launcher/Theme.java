package com.edovia.launcher;

import com.edovia.core.LauncherBranding;

import java.awt.Color;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Colours for one of the three templates, tinted by the server's accent. Matches the preview on
 * the Edovia Look page.
 *
 * @param template the template's key
 * @param background the window background
 * @param surface panels and list rows
 * @param border panel edges
 * @param text main text
 * @param muted secondary text
 * @param accent the server's accent
 * @param onAccent text on the accent colour
 */
public record Theme(String template, Color background, Color surface, Color border, Color text, Color muted,
                    Color accent, Color onAccent) {

    /** The default accent, used when the server's isn't a valid {@code #rrggbb}. */
    public static final Color DEFAULT_ACCENT = new Color(0x8b5cf6);

    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

    /**
     * Builds the theme for a server's branding.
     *
     * @param branding the branding from Edovia
     * @return the theme
     */
    public static Theme of(LauncherBranding branding) {
        Color accent = parseAccent(branding.accent());
        Color onAccent = luminance(accent) > 0.55 ? new Color(0x111111) : Color.WHITE;
        String template = branding.template() == null ? "modern_dark" : branding.template().toLowerCase(Locale.ROOT);
        switch (template) {
            case "minimal":
                return new Theme("minimal", new Color(0x18181b), new Color(0x27272a), new Color(0x3f3f46),
                        new Color(0xfafafa), new Color(0xa1a1aa), accent, onAccent);
            case "gaming":
                return new Theme("gaming", new Color(0x0a0a0f), new Color(20, 20, 28, 220), mix(accent, new Color(0x0a0a0f), 0.55),
                        Color.WHITE, new Color(0xb4b4c0), accent, onAccent);
            default:
                return new Theme("modern_dark", new Color(0x111114), new Color(0x1c1c21), new Color(0x2c2c33),
                        new Color(0xf4f4f5), new Color(0x9b9ba5), accent, onAccent);
        }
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