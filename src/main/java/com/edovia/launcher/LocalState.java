package com.edovia.launcher;

import com.edovia.core.ClientManifest;
import com.edovia.core.LauncherBranding;
import com.edovia.core.LauncherClient;
import com.edovia.core.LauncherInfo;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/**
 * What the launcher remembers between runs, in {@code launcher.properties} in the server's data
 * folder: the server's look and the installed clients (so it can start them offline), plus the
 * player's settings. Only what the launcher already verified is saved.
 */
final class LocalState {

    private final Path file;
    private final Properties props = new Properties();

    LocalState(Path dataFolder) {
        this.file = dataFolder.resolve("launcher.properties");
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException | IllegalArgumentException e) {
                props.clear();
            }
        }
    }

    /** Whether to start the game by itself once it's up to date. Off by default. */
    boolean autoLaunch() {
        return Boolean.parseBoolean(props.getProperty("auto_launch", "false"));
    }

    void setAutoLaunch(boolean value) {
        props.setProperty("auto_launch", String.valueOf(value));
        save();
    }

    /** Whether to close the launcher once the game has started. On by default. */
    boolean autoClose() {
        String legacy = props.getProperty("after_launch");
        return Boolean.parseBoolean(props.getProperty("auto_close", legacy == null ? "true" : String.valueOf("CLOSE".equals(legacy))));
    }

    void setAutoClose(boolean value) {
        props.setProperty("auto_close", String.valueOf(value));
        props.remove("after_launch");
        save();
    }

    /** Remembers the look and the list of clients. */
    void remember(LauncherInfo info) {
        LauncherBranding b = info.branding();
        put("branding.template", b.template());
        put("branding.theme", b.theme());
        put("branding.title", b.title());
        put("branding.tagline", b.tagline());
        put("branding.accent", b.accent());
        List<String> ids = new ArrayList<>();
        for (LauncherClient c : info.clients()) {
            ids.add(c.id());
            put("client." + c.id() + ".name", c.name());
            put("client." + c.id() + ".default", String.valueOf(c.isDefault()));
        }
        props.setProperty("clients", String.join(",", ids));
        save();
    }

    /** Remembers how to start a verified client version. */
    void remember(ClientManifest manifest) {
        String key = "client." + manifest.clientId() + ".";
        put(key + "name", manifest.name());
        put(key + "version", manifest.version());
        put(key + "version_id", manifest.versionId());
        put(key + "main_file", manifest.mainFile());
        put(key + "java_args", String.join(" ", manifest.javaArgs()));
        save();
    }

    /**
     * The launcher as it was last seen, for when Edovia can't be reached. Only clients that were
     * installed through a verified manifest are listed.
     *
     * @return the info, or {@code null} if nothing was ever installed
     */
    LauncherInfo offlineInfo(String serverId) {
        List<LauncherClient> clients = new ArrayList<>();
        for (String id : props.getProperty("clients", "").split(",")) {
            if (id.isBlank() || props.getProperty("client." + id + ".main_file") == null) {
                continue;
            }
            String key = "client." + id + ".";
            clients.add(new LauncherClient(id, props.getProperty(key + "name", "Client"), null,
                    Boolean.parseBoolean(props.getProperty(key + "default")), props.getProperty(key + "version", ""),
                    props.getProperty(key + "version_id", ""), null, null, 0));
        }
        if (clients.isEmpty()) {
            return null;
        }
        LauncherBranding branding = cachedBranding();
        return new LauncherInfo(serverId, branding.title(), null, null, null, branding, clients, List.of());
    }

    /**
     * The look last seen, so the launcher can open in the server's style before Edovia answers.
     *
     * @return the branding, or {@code null} on the first run
     */
    LauncherBranding cachedBranding() {
        if (props.getProperty("branding.title") == null) {
            return null;
        }
        return new LauncherBranding(props.getProperty("branding.template", "full"), props.getProperty("branding.theme", "nightfall"),
                props.getProperty("branding.title"), props.getProperty("branding.tagline"), props.getProperty("branding.accent"),
                null, null, null, false, false);
    }

    /**
     * A manifest to start an installed client without Edovia: no files, only how to start it.
     *
     * @return the manifest, or {@code null} if this client was never installed
     */
    ClientManifest offlineManifest(String serverId, String clientId) {
        String key = "client." + clientId + ".";
        String mainFile = props.getProperty(key + "main_file");
        if (mainFile == null) {
            return null;
        }
        String args = props.getProperty(key + "java_args", "").trim();
        return new ClientManifest(serverId, clientId, props.getProperty(key + "name", "Client"),
                props.getProperty(key + "version", ""), props.getProperty(key + "version_id", ""), null, mainFile,
                args.isEmpty() ? List.of() : Arrays.asList(args.split(" ")), List.of(), null, null);
    }

    private void put(String key, String value) {
        if (value == null) {
            props.remove(key);
        } else {
            props.setProperty(key, value);
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                props.store(new OutputStreamWriter(out, StandardCharsets.UTF_8), "Edovia launcher");
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // Not fatal: the launcher works without its memory, it just can't start offline.
        }
    }
}