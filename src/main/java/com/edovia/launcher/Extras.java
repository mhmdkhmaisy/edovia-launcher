package com.edovia.launcher;

import com.edovia.core.internal.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * What the launcher shows that edovia-java-core doesn't read: the note for the Windows edition and
 * the news posts' pictures. Everything works without it.
 *
 * @param notice a note to show before the game starts, or {@code null}
 * @param newsPictures the address of each news post's picture, by the post's own address
 */
record Extras(LaunchNotice notice, Map<String, String> newsPictures) {

    static final Extras NONE = new Extras(null, Map.of());
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long RETRY_MILLIS = 500;

    /**
     * Asks Edovia for them, once more if it doesn't answer or has an error.
     *
     * @param windows whether this is the launcher from a Windows installer, the only one that gets a note
     * @return a future with what there is; it never fails
     */
    static CompletableFuture<Extras> fetch(LauncherConfig config, boolean windows) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri(config, windows)).timeout(TIMEOUT)
                    .header("Accept", "application/json")
                    .header("User-Agent", "edovia-launcher/" + Main.version()).GET().build();
            HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build();
            return ask(http, request)
                    .thenCompose(found -> found != null ? CompletableFuture.completedFuture(found)
                            : CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(RETRY_MILLIS, TimeUnit.MILLISECONDS))
                                    .thenCompose(waited -> ask(http, request)))
                    .thenApply(found -> found != null ? found : NONE);
        } catch (IllegalArgumentException e) {
            return CompletableFuture.completedFuture(NONE);
        }
    }

    /** Completes with {@code null} when a second try may work: no answer, or a server error. */
    private static CompletableFuture<Extras> ask(HttpClient http, HttpRequest request) {
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(r -> r.statusCode() == 200 ? parse(r.body()) : r.statusCode() >= 500 ? null : NONE)
                .exceptionally(e -> null);
    }

    static URI uri(LauncherConfig config, boolean windows) {
        return URI.create(config.apiUrl().replaceAll("/+$", "") + "/api/v1/servers/" + config.serverId() + "/launcher"
                + (windows ? "?edition=windows" : ""));
    }

    static Extras parse(String json) {
        Object root;
        try {
            root = Json.parse(json);
        } catch (IllegalArgumentException e) {
            return NONE;
        }
        Map<String, String> pictures = new HashMap<>();
        if (root instanceof Map<?, ?> body && body.get("data") instanceof Map<?, ?> data && data.get("news") instanceof List<?> news) {
            for (Object post : news) {
                if (post instanceof Map<?, ?> p && p.get("url") instanceof String url && p.get("image_url") instanceof String image) {
                    pictures.put(url, image);
                }
            }
        }
        return new Extras(LaunchNotice.parse(root), Map.copyOf(pictures));
    }
}
