package com.edovia.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Which server this launcher is for. Edovia writes {@value #RESOURCE} into each server's copy of
 * the launcher jar. It holds only public values: the server's public ID, the Edovia address and
 * the public key manifests are signed with. Never a secret.
 *
 * <p>For development, {@code -Dedovia.config=path/to/file.properties} overrides it.
 *
 * @param serverId the server's public ID
 * @param apiUrl the Edovia site, such as {@code https://edovia.com}
 * @param trustedKey base64 of the Ed25519 public key that signs manifests
 * @param folderName the folder under the player's data folder, such as {@code shadow-realm}
 */
public record LauncherConfig(String serverId, String apiUrl, String trustedKey, String folderName) {

    /** Where Edovia puts the config inside the jar. */
    public static final String RESOURCE = "edovia-launcher.properties";

    private static final Pattern ULID = Pattern.compile("[0-9A-Za-z]{26}");
    private static final Pattern FOLDER = Pattern.compile("[a-z0-9][a-z0-9-]{0,62}");

    /**
     * Loads the config from {@code -Dedovia.config} or the jar.
     *
     * @return the config
     * @throws IllegalStateException if there is none or it's invalid
     */
    public static LauncherConfig load() {
        String override = System.getProperty("edovia.config");
        try {
            if (override != null) {
                try (InputStream in = Files.newInputStream(Path.of(override))) {
                    return from(in);
                }
            }
            try (InputStream in = LauncherConfig.class.getClassLoader().getResourceAsStream(RESOURCE)) {
                if (in == null) {
                    throw new IllegalStateException("This launcher wasn't set up for a server. Download it from your server's website.");
                }
                return from(in);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't read the launcher settings: " + e.getMessage(), e);
        }
    }

    static LauncherConfig from(InputStream in) throws IOException {
        Properties p = new Properties();
        p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        String serverId = p.getProperty("server_id", "").trim().toLowerCase(Locale.ROOT);
        String apiUrl = p.getProperty("api_url", "").trim();
        String key = p.getProperty("trusted_key", "").trim();
        String folder = p.getProperty("folder", "").trim().toLowerCase(Locale.ROOT);

        if (!ULID.matcher(serverId).matches()) {
            throw new IllegalStateException("The launcher settings have no valid server ID");
        }
        if (!apiUrl.startsWith("https://") && !apiUrl.startsWith("http://")) {
            throw new IllegalStateException("The launcher settings have no valid Edovia address");
        }
        if (key.isEmpty()) {
            throw new IllegalStateException("The launcher settings have no trusted key");
        }
        if (!FOLDER.matcher(folder).matches()) {
            folder = serverId;
        }
        return new LauncherConfig(serverId, apiUrl, key, folder);
    }

    /**
     * Where this server's clients are installed: under %APPDATA% on Windows, Application Support on
     * macOS, and ~/.local/share elsewhere.
     *
     * @return the folder
     */
    public Path dataFolder() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Path home = Path.of(System.getProperty("user.home"));
        Path base;
        if (os.contains("win") && System.getenv("APPDATA") != null) {
            base = Path.of(System.getenv("APPDATA"), "Edovia");
        } else if (os.contains("mac")) {
            base = home.resolve("Library").resolve("Application Support").resolve("Edovia");
        } else {
            String xdg = System.getenv("XDG_DATA_HOME");
            base = (xdg != null && !xdg.isBlank() ? Path.of(xdg) : home.resolve(".local").resolve("share")).resolve("edovia");
        }
        return base.resolve(folderName);
    }
}