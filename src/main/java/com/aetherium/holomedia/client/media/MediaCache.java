package com.aetherium.holomedia.client.media;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Bounded asynchronous HTTPS image cache. Network I/O never runs on Minecraft's render thread.
 * PNG and JPEG are supported by the current static-panel renderer. GIF animation is a later phase.
 */
public final class MediaCache implements AutoCloseable {
    public static final long MAX_BYTES = 12L * 1024 * 1024;
    public static final int MAX_DIMENSION = 4096;
    public static final long MAX_PIXELS = 12_000_000L;
    private static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg");
    private final ExecutorService io = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Aetherium-HoloMedia-IO");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final Path cacheDir = FabricLoader.getInstance().getConfigDir()
            .resolve("aetherium").resolve("holomedia").resolve("cache");

    public CompletableFuture<Path> fetchImage(String rawUrl) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                URI uri = validateUri(rawUrl);
                Files.createDirectories(cacheDir);
                String key = sha256(uri.toASCIIString());
                Path target = cacheDir.resolve(key + ".img");
                if (Files.isRegularFile(target) && Files.size(target) > 0 && Files.size(target) <= MAX_BYTES) {
                    validateImage(target);
                    return target;
                }

                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(20))
                        .header("Accept", "image/png,image/jpeg")
                        .header("User-Agent", "Aetherium-HoloMedia-Client/0.1")
                        .GET().build();
                HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    if (response.statusCode() != 200) throw new IOException("Media server returned HTTP " + response.statusCode());
                    String type = response.headers().firstValue("Content-Type").orElse("")
                            .split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                    if (!IMAGE_TYPES.contains(type)) throw new IOException("Unsupported image content type: " + type);
                    long declared = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                    if (declared > MAX_BYTES) throw new IOException("Image exceeds the 12 MiB limit");
                    Path temp = Files.createTempFile(cacheDir, "download-", ".part");
                    try {
                        long copied = 0;
                        try (var out = Files.newOutputStream(temp)) {
                            byte[] buffer = new byte[8192];
                            int n;
                            while ((n = body.read(buffer)) != -1) {
                                copied += n;
                                if (copied > MAX_BYTES) throw new IOException("Image exceeds the 12 MiB limit");
                                out.write(buffer, 0, n);
                            }
                        }
                        validateImage(temp);
                        try {
                            Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                        } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                            Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                    } finally {
                        Files.deleteIfExists(temp);
                    }
                }
                return target;
            } catch (Exception ex) {
                throw new java.util.concurrent.CompletionException(ex);
            }
        }, io);
    }

    private static URI validateUri(String raw) {
        URI uri = URI.create(raw);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getPort() != -1 && uri.getPort() != 443) {
            throw new IllegalArgumentException("Only public HTTPS URLs on the standard port are accepted");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home")
                || host.endsWith(".arpa")) {
            throw new IllegalArgumentException("Local network media sources are not allowed");
        }

        // Check resolved addresses as well as host spelling: private IPs can be supplied as
        // literals or hidden behind DNS names. Redirects remain disabled to prevent redirect-based bypasses.
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                        || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    throw new IllegalArgumentException("Local or private network media sources are not allowed");
                }
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not resolve the public media host", ex);
        }
        return uri;
    }

    private static void validateImage(Path file) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(file.toFile())) {
            if (input == null) throw new IOException("Invalid image file");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported or invalid image");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION
                        || (long) width * height > MAX_PIXELS) {
                    throw new IOException("Image dimensions exceed the safe limit");
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Override public void close() { io.shutdownNow(); }
}
