package com.edovia.launcher;

import com.edovia.core.ClientInstaller;
import com.edovia.core.ClientManifest;
import com.edovia.core.EdoviaClient;
import com.edovia.core.InstallProgress;
import com.edovia.core.InstallResult;
import com.edovia.core.LauncherClient;
import com.edovia.core.LauncherInfo;
import com.edovia.core.TrustedKey;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * Loads the server, keeps clients up to date and starts them. Every call runs in the background
 * and returns a future; callers hop back to the Swing thread themselves.
 */
final class Updater {

    private final LauncherConfig config;
    private final EdoviaClient edovia;
    private final TrustedKey trustedKey;
    private final LocalState state;
    private final Images images = new Images();
    private CompletableFuture<Void> selfUpdate;

    Updater(LauncherConfig config, LocalState state) {
        this.config = config;
        this.state = state;
        this.edovia = EdoviaClient.builder().baseUrl(config.apiUrl()).build();
        this.trustedKey = TrustedKey.of(config.trustedKey());
    }

    LocalState state() {
        return state;
    }

    String serverId() {
        return config.serverId();
    }

    Path dataFolder() {
        return config.dataFolder();
    }

    /** What {@link #load()} returns: the info, its images, and the note and news pictures, if any. */
    record Loaded(LauncherInfo info, java.awt.image.BufferedImage logo, java.awt.image.BufferedImage background,
                  java.awt.image.BufferedImage icon, Extras extras) {

        /** Remembered info, for when Edovia can't be reached. */
        static Loaded offline(LauncherInfo info) {
            return new Loaded(info, null, null, null, Extras.NONE);
        }
    }

    /** Looks for a newer launcher in the background, once per run. It's used from the next start. */
    private synchronized void updateLauncher() {
        if (selfUpdate == null) {
            selfUpdate = CompletableFuture.runAsync(() -> SelfUpdate.of(config)
                    .download(() -> edovia.launcher().manifest(config.serverId(), SelfUpdate.CLIENT_ID, trustedKey)));
        }
    }

    /** Ends the launcher, after giving a launcher update that's still downloading a moment to finish. */
    void exit() {
        CompletableFuture<Void> update;
        synchronized (this) {
            update = selfUpdate;
        }
        new Thread(() -> {
            try {
                if (update != null) {
                    update.get(20, TimeUnit.SECONDS);
                }
            } catch (InterruptedException | ExecutionException | TimeoutException e) {
                // The next start tries again.
            }
            System.exit(0);
        }, "exit").start();
    }

    /** Loads the server's launcher info and images, and remembers them for offline use. */
    CompletableFuture<Loaded> load() {
        updateLauncher();
        CompletableFuture<Extras> extras = Extras.fetch(config, Edition.windowsInstaller());
        return CompletableFuture.supplyAsync(() -> {
            LauncherInfo info = edovia.launcher().info(config.serverId());
            state.remember(info);
            return new Loaded(info, images.load(info.branding().logoUrl()), images.load(info.branding().backgroundUrl()),
                    images.load(info.branding().iconUrl()), extras.join());
        });
    }

    /** Loads a picture in the background; {@code null} when it can't be. */
    CompletableFuture<java.awt.image.BufferedImage> picture(String url) {
        return CompletableFuture.supplyAsync(() -> images.load(url));
    }

    Path folder(String clientId) {
        return config.dataFolder().resolve("clients").resolve(clientId);
    }

    /** The installed version ID of a client, or {@code null} if it isn't installed. */
    String installedVersionId(String clientId) {
        return new ClientInstaller(folder(clientId)).installedVersionId();
    }

    /** Fetches and checks a client's manifest, then downloads whatever changed. */
    CompletableFuture<ClientManifest> update(LauncherClient client, Consumer<InstallProgress> progress) {
        return CompletableFuture.supplyAsync(() -> {
            ClientInstaller installer = new ClientInstaller(folder(client.id()));
            ClientManifest manifest = edovia.launcher().manifest(config.serverId(), client.id(), trustedKey);
            if (!installer.isUpToDate(manifest)) {
                installer.install(manifest, progress);
            }
            state.remember(manifest);
            return manifest;
        });
    }

    /** Checks every file of a client and downloads any that are missing or damaged. */
    CompletableFuture<InstallResult> repair(LauncherClient client, Consumer<InstallProgress> progress) {
        return CompletableFuture.supplyAsync(() -> {
            ClientManifest manifest = edovia.launcher().manifest(config.serverId(), client.id(), trustedKey);
            InstallResult result = new ClientInstaller(folder(client.id())).verifyAll(true).install(manifest, progress);
            state.remember(manifest);
            return result;
        });
    }

    /** How to start an installed client without Edovia, or {@code null} if it was never installed. */
    ClientManifest offline(String clientId) {
        return installedVersionId(clientId) == null ? null : state.offlineManifest(config.serverId(), clientId);
    }

    /** Starts the game. */
    CompletableFuture<Void> launch(ClientManifest manifest) {
        return CompletableFuture.runAsync(() -> {
            try {
                new ClientInstaller(folder(manifest.clientId())).javaHome(config.clientJavaHome()).launch(manifest);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    static Throwable cause(Throwable error) {
        Throwable t = error;
        while ((t instanceof java.util.concurrent.CompletionException || t instanceof UncheckedIOException) && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }
}
