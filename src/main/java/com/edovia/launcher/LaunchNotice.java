package com.edovia.launcher;

import com.edovia.core.internal.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;
import javax.swing.Timer;

/**
 * A note Edovia asks the installed Windows launcher to show before it starts the game, and how
 * long to show it. It never holds up downloads or updates, and a launcher that can't read it
 * starts the game as usual.
 *
 * @param text what to tell the player
 * @param delaySeconds how long to wait before the game starts, 0 to {@value #MAX_DELAY}
 */
record LaunchNotice(String text, int delaySeconds) {

    static final int MAX_DELAY = 60;
    private static final int MAX_TEXT = 300;
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    LaunchNotice {
        text = text.strip();
        if (text.length() > MAX_TEXT) {
            text = text.substring(0, MAX_TEXT - 1).stripTrailing() + "…";
        }
        delaySeconds = Math.max(0, Math.min(MAX_DELAY, delaySeconds));
    }

    /**
     * Asks Edovia for the note for the Windows edition.
     *
     * @return a future with the note, or {@code null} if there is none or it couldn't be read;
     *     it never fails
     */
    static CompletableFuture<LaunchNotice> fetch(LauncherConfig config) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri(config)).timeout(TIMEOUT)
                    .header("Accept", "application/json")
                    .header("User-Agent", "edovia-launcher/" + Main.version()).GET().build();
            return HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build()
                    .sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(r -> r.statusCode() == 200 ? parse(r.body()) : null)
                    .exceptionally(e -> null);
        } catch (IllegalArgumentException e) {
            return CompletableFuture.completedFuture(null);
        }
    }

    static URI uri(LauncherConfig config) {
        return URI.create(config.apiUrl().replaceAll("/+$", "") + "/api/v1/servers/" + config.serverId() + "/launcher?edition=windows");
    }

    /** Reads {@code data.notice}, or {@code null} when it's missing, empty or not what we expect. */
    static LaunchNotice parse(String json) {
        Object root;
        try {
            root = Json.parse(json);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (root instanceof Map<?, ?> body && body.get("data") instanceof Map<?, ?> data
                && data.get("notice") instanceof Map<?, ?> notice
                && notice.get("text") instanceof String text && !text.isBlank()) {
            int delay = notice.get("delay_seconds") instanceof Number n ? (int) Math.max(0, Math.min(MAX_DELAY, n.longValue())) : 0;
            return new LaunchNotice(text, delay);
        }
        return null;
    }

    /**
     * Counts down on the Swing thread, then runs {@code start}. Without a note it starts at once.
     *
     * @param notice the note, or {@code null}
     * @param tick called with the seconds left, first with the full wait
     * @param start starts the game
     */
    static void countDown(LaunchNotice notice, IntConsumer tick, Runnable start) {
        if (notice == null || notice.delaySeconds() == 0) {
            start.run();
            return;
        }
        int[] left = {notice.delaySeconds()};
        tick.accept(left[0]);
        Timer timer = new Timer(1000, null);
        timer.addActionListener(e -> {
            left[0]--;
            if (left[0] > 0) {
                tick.accept(left[0]);
            } else {
                timer.stop();
                start.run();
            }
        });
        timer.start();
    }
}
