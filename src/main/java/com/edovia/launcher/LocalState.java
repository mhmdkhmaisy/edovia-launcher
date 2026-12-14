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

    /** What to do once the game has started. */
    enum AfterLaunch {
        CLOSE("Close the launcher"),
        MINIMIZE("Minimize the launcher"),
        KEEP("Keep the launcher open");

        final String label;

        AfterLaunch(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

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

    AfterLaunch afterLaunch() {
        try {
            return AfterLaunch.valueOf(props.getProperty("after_launch", "CLOSE"));
        } catch (IllegalArgumentException e) {
            return AfterLaunch.CLOSE;
        }
    }

    void setAfterLaunch(AfterLaunch value) {
        props.setProperty("after_launch", value.name());
        save();
    }

    /** Remembers the look and the list of clients. */
    void remember(LauncherInfo info) {
        LauncherBranding b = info.branding();
        put("branding.template", b.template());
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
        String title = props.getProperty("branding.title", "Launcher");
        LauncherBranding branding = new LauncherBranding(props.getProperty("branding.template", "modern_dark"), title,
                props.getProperty("branding.tagline"), props.getProperty("branding.accent"), null, null, null, false, false);
        return new LauncherInfo(serverId, title, null, null, null, branding, clients, List.of());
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