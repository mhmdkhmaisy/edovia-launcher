package com.edovia.launcher;

import com.edovia.core.ClientInstaller;
import com.edovia.core.ClientManifest;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Keeps the launcher itself up to date. Edovia offers its launcher as a client with the reserved
 * ID {@link #CLIENT_ID}, so the same signed manifest, trusted key and hash checks as for games
 * apply. A new version is downloaded while the launcher runs, into its own folder in the player's
 * data folder, and used from the next start: {@link Main} hands over to it. The jar or app the
 * player installed is never changed, so it's always there to fall back on, no file is ever locked,
 * and the server's settings stay where they are.
 *
 * <p>Edovia decides the version. If it goes back to an older one, so does the launcher, but never
 * to one older than what the player installed. A version that fails to open
 * {@value #MAX_ATTEMPTS} times isn't tried again.
 */
final class SelfUpdate {

    /** The client ID Edovia serves its own launcher under. No real client has it. */
    static final String CLIENT_ID = "00000000000000000000000000";
    static final String JAR = "edovia-launcher.jar";
    static final int MAX_ATTEMPTS = 3;

    /** Set by the installed launcher when it hands over: its own version. */
    static final String INSTALLED_PROPERTY = "edovia.launcher.installed";

    private static final Pattern VERSION = Pattern.compile("(\\d{1,5})\\.(\\d{1,5})\\.(\\d{1,5})");
    private static final Comparator<String> NEWER = Comparator.comparing(SelfUpdate::number);

    private final Path dir;
    private final Path stateFile;
    private final String installed;
    private final String running;

    /**
     * @param dataFolder the server's data folder
     * @param installed the version the player installed
     * @param running the version running now
     */
    SelfUpdate(Path dataFolder, String installed, String running) {
        this.dir = dataFolder.resolve("launcher");
        this.stateFile = dir.resolve("update.properties");
        this.installed = installed;
        this.running = running;
    }

    static SelfUpdate of(LauncherConfig config) {
        return new SelfUpdate(config.dataFolder(), System.getProperty(INSTALLED_PROPERTY, Main.version()), Main.version());
    }

    /** Whether this already is an updated launcher that the installed one handed over to. */
    static boolean handedOver() {
        return System.getProperty(INSTALLED_PROPERTY) != null;
    }

    // ------------------------------------------------------------------ while running

    /** Downloads the version Edovia offers if it's not here yet. Never throws. Blocks. */
    void download(Supplier<ClientManifest> offer) {
        try {
            if (!isVersion(installed) || !isVersion(running)) {
                return; // A development build.
            }
            ClientManifest manifest = offer.get();
            String version = manifest.version();
            if (!isVersion(version) || !JAR.equals(manifest.mainFile()) || manifest.files().size() != 1) {
                return;
            }
            if (NEWER.compare(version, installed) > 0) {
                ClientInstaller installer = new ClientInstaller(dir.resolve(version));
                if (!installer.isUpToDate(manifest)) {
                    installer.install(manifest, null);
                }
            }
            Properties state = read();
            if (!version.equals(state.getProperty("version"))) {
                state.setProperty("version", version);
                state.setProperty("attempts", "0");
                write(state);
            }
            removeOthers(version);
        } catch (RuntimeException | IOException e) {
            // This launcher works as it is. The next start tries again.
        }
    }

    /** Tells the installed launcher that this version opens fine. */
    void opened() {
        if (!handedOver()) {
            return;
        }
        try {
            Properties state = read();
            if (running.equals(state.getProperty("version"))) {
                state.setProperty("attempts", "0");
                write(state);
            }
        } catch (IOException e) {
            // Counted as a failed try; three in a row are needed to matter.
        }
    }

    // ------------------------------------------------------------------ at start

    /** The downloaded jar to hand over to, or {@code null} to run the installed launcher. */
    Path next() {
        Properties state = read();
        String version = state.getProperty("version", "");
        if (!isVersion(version) || !isVersion(installed) || NEWER.compare(version, installed) <= 0
                || attempts(state) >= MAX_ATTEMPTS) {
            return null;
        }
        Path jar = dir.resolve(version).resolve(JAR);
        return Files.isRegularFile(jar) && new ClientInstaller(dir.resolve(version)).installedVersionId() != null ? jar : null;
    }

    /**
     * Runs a downloaded launcher in place of this one.
     *
     * @return {@code false} if it couldn't be started, so this one should run
     */
    boolean handOver(Path jar, String[] args) {
        ClassLoader before = Thread.currentThread().getContextClassLoader();
        try {
            Properties state = read();
            state.setProperty("attempts", String.valueOf(attempts(state) + 1));
            write(state); // Without this, a broken version would be tried forever.

            UpdatedLauncher loader = new UpdatedLauncher(jar.toUri().toURL());
            Class<?> main = Class.forName("com.edovia.launcher.Main", true, loader);
            System.setProperty(INSTALLED_PROPERTY, installed);
            Thread.currentThread().setContextClassLoader(loader);
            main.getMethod("main", String[].class).invoke(null, (Object) args);
            return true;
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.clearProperty(INSTALLED_PROPERTY);
            Thread.currentThread().setContextClassLoader(before);
            return false;
        }
    }

    /** Loads only the new jar, except for the server's settings, which stay in the installed one. */
    private static final class UpdatedLauncher extends URLClassLoader {

        UpdatedLauncher(URL jar) {
            super(new URL[] {jar}, ClassLoader.getPlatformClassLoader());
        }

        @Override
        public URL findResource(String name) {
            if (LauncherConfig.RESOURCE.equals(name)) {
                return SelfUpdate.class.getClassLoader().getResource(name);
            }
            return super.findResource(name);
        }
    }

    // ------------------------------------------------------------------ helpers

    static boolean isVersion(String version) {
        return version != null && VERSION.matcher(version).matches();
    }

    private static long number(String version) {
        Matcher m = VERSION.matcher(version);
        if (!m.matches()) {
            return -1;
        }
        return (Long.parseLong(m.group(1)) * 100_000 + Long.parseLong(m.group(2))) * 100_000 + Long.parseLong(m.group(3));
    }

    private static int attempts(Properties state) {
        try {
            return Integer.parseInt(state.getProperty("attempts", "0"));
        } catch (NumberFormatException e) {
            return MAX_ATTEMPTS;
        }
    }

    /** Removes versions no longer needed. The one running now may be locked; it goes next time. */
    private void removeOthers(String keep) throws IOException {
        List<Path> old;
        try (Stream<Path> entries = Files.list(dir)) {
            old = entries.filter(p -> isVersion(p.getFileName().toString()))
                    .filter(p -> !p.getFileName().toString().equals(keep) && !p.getFileName().toString().equals(running)).toList();
        }
        for (Path folder : old) {
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }

    private Properties read() {
        Properties state = new Properties();
        if (Files.isRegularFile(stateFile)) {
            try (InputStream in = Files.newInputStream(stateFile)) {
                state.load(in);
            } catch (IOException | IllegalArgumentException e) {
                return new Properties();
            }
        }
        return state;
    }

    private void write(Properties state) throws IOException {
        Files.createDirectories(dir);
        Path tmp = stateFile.resolveSibling("update.properties.tmp");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            state.store(out, "Edovia launcher updates");
        }
        Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING);
    }
}
