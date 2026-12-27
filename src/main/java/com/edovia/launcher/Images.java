package com.edovia.launcher;

import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * Loads the server's images (logo, background, icon, news pictures), with size caps and a small
 * memory cache. PNG, JPG, GIF and WebP work, the types Edovia accepts.
 */
final class Images {

    private static final long MAX_BYTES = 8L * 1024 * 1024;

    /** Larger pictures are left out: Edovia accepts at most 4096 x 4096. */
    private static final long MAX_PIXELS = 4096L * 4096;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final Map<String, BufferedImage> cache = new ConcurrentHashMap<>();

    /** Returns the image, or {@code null} if there is none or it can't be loaded. Blocks. */
    BufferedImage load(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            return null;
        }
        BufferedImage cached = cache.get(url);
        if (cached != null) {
            return cached;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build();
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                if (response.statusCode() != 200) {
                    return null;
                }
                byte[] bytes = in.readNBytes((int) MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) {
                    return null;
                }
                BufferedImage image = decode(bytes);
                if (image != null) {
                    cache.put(url, image);
                }
                return image;
            }
        } catch (IOException | RuntimeException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** Reads a picture, or returns {@code null} if it's of another type or too large. Its size is checked before it's decoded. */
    static BufferedImage decode(byte[] bytes) throws IOException {
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                return (long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS ? null : reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private static final int[] EDOVIA_ICON_SIZES = {16, 20, 24, 32, 48, 64, 128, 256};
    private static List<Image> edoviaIcons;

    /**
     * The Edovia crest in several sizes, for the window and taskbar until the server's own icon or
     * logo has loaded, or when it has none.
     */
    static synchronized List<Image> edoviaIcons() {
        if (edoviaIcons == null) {
            List<Image> icons = new ArrayList<>();
            for (int size : EDOVIA_ICON_SIZES) {
                try (InputStream in = Images.class.getResourceAsStream("icons/edovia-" + size + ".png")) {
                    if (in != null) {
                        BufferedImage image = ImageIO.read(in);
                        if (image != null) {
                            icons.add(image);
                        }
                    }
                } catch (IOException e) {
                    // A missing size only means Java scales another one.
                }
            }
            edoviaIcons = List.copyOf(icons);
        }
        return edoviaIcons;
    }

    /** Scales to fit inside the box, keeping the aspect ratio. */
    static Image fit(BufferedImage image, int maxWidth, int maxHeight) {
        double scale = Math.min((double) maxWidth / image.getWidth(), (double) maxHeight / image.getHeight());
        scale = Math.min(scale, 1.0);
        int w = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(image.getHeight() * scale));
        return image.getScaledInstance(w, h, Image.SCALE_SMOOTH);
    }
}