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

    /**
     * Asks Edovia for them.
     *
     * @param windows whether this is the launcher from a Windows installer, the only one that gets a note
     * @return a future with what there is; it never fails
     */
    static CompletableFuture<Extras> fetch(LauncherConfig config, boolean windows) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri(config, windows)).timeout(TIMEOUT)
                    .header("Accept", "application/json")
                    .header("User-Agent", "edovia-launcher/" + Main.version()).GET().build();
            return HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build()
                    .sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(r -> r.statusCode() == 200 ? parse(r.body()) : NONE)
                    .exceptionally(e -> NONE);
        } catch (IllegalArgumentException e) {
            return CompletableFuture.completedFuture(NONE);
        }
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
