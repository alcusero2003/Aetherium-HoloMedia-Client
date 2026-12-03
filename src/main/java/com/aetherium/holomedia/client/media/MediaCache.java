package com.aetherium.holomedia.client.media;

import java.awt.image.BufferedImage;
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
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;

/** Bounded asynchronous PNG/JPEG/GIF cache. All network and image decoding runs off-thread. */
public final class MediaCache implements AutoCloseable {
    public static final long MAX_BYTES = 12L * 1024 * 1024;
    public static final int MAX_DIMENSION = 4096;
    public static final long MAX_PIXELS = 12_000_000L;
    public static final int MAX_GIF_FRAMES = 60;
    private static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/gif");

    public record Frame(Path file, int delayMillis) {}
    public record MediaAsset(List<Frame> frames, int totalDurationMillis) {
        public MediaAsset { frames = List.copyOf(frames); }
        public boolean animated() { return frames.size() > 1; }
        public Frame frameAt(long elapsedMillis) {
            if (frames.size() == 1) return frames.get(0);
            int time = (int) Math.floorMod(elapsedMillis, Math.max(1, totalDurationMillis));
            for (Frame frame : frames) {
                if (time < frame.delayMillis()) return frame;
                time -= frame.delayMillis();
            }
            return frames.get(frames.size() - 1);
        }
    }

    private final ExecutorService io = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Aetherium-HoloMedia-IO");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final Path cacheDir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
            .resolve("aetherium").resolve("holomedia").resolve("cache");

    public CompletableFuture<MediaAsset> fetchImage(String rawUrl) {
        return CompletableFuture.supplyAsync(() -> {
            Path source = null;
            try {
                URI uri = validateUri(rawUrl);
                Files.createDirectories(cacheDir);
                String key = sha256(uri.toASCIIString());
                source = cacheDir.resolve(key + ".source");
                if (!Files.isRegularFile(source) || Files.size(source) == 0 || Files.size(source) > MAX_BYTES) {
                    HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                            .header("Accept", "image/png,image/jpeg,image/gif")
                            .header("User-Agent", "Aetherium-HoloMedia-Client/0.1").GET().build();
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
                            Files.move(temp, source, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        } finally { Files.deleteIfExists(temp); }
                    }
                }
                return decodeAsset(source, key);
            } catch (Exception ex) {
                throw new java.util.concurrent.CompletionException(ex);
            }
        }, io);
    }

    private MediaAsset decodeAsset(Path source, String key) throws IOException {
        List<Frame> frames = new ArrayList<>();
        int total = 0;
        try (ImageInputStream input = ImageIO.createImageInputStream(source.toFile())) {
            if (input == null) throw new IOException("Invalid image file");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported or invalid image");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, false, false);
                int count;
                try { count = reader.getNumImages(true); } catch (IOException ex) { count = 1; }
                if (count < 1) throw new IOException("Image contains no frames");
                if (count > MAX_GIF_FRAMES) throw new IOException("GIF exceeds the 60-frame limit");
                for (int i = 0; i < count; i++) {
                    BufferedImage image = reader.read(i);
                    int width = image.getWidth(), height = image.getHeight();
                    if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION
                            || (long) width * height > MAX_PIXELS) {
                        throw new IOException("Image dimensions exceed the safe limit");
                    }
                    Path frameFile = cacheDir.resolve(key + "-frame-" + i + ".png");
                    if (!Files.isRegularFile(frameFile)) ImageIO.write(image, "png", frameFile.toFile());
                    int delay = count == 1 ? 1000 : readGifDelay(reader.getImageMetadata(i));
                    frames.add(new Frame(frameFile, delay));
                    total += delay;
                }
            } finally { reader.dispose(); }
        }
        return new MediaAsset(frames, total);
    }

    private static int readGifDelay(javax.imageio.metadata.IIOMetadata metadata) {
        try {
            Node root = metadata.getAsTree("javax_imageio_gif_image_1.0");
            Node control = find(root, "GraphicControlExtension");
            if (control != null && control.getAttributes() != null) {
                Node delay = control.getAttributes().getNamedItem("delayTime");
                if (delay != null) return Math.max(50, Math.min(10000, Integer.parseInt(delay.getNodeValue()) * 10));
            }
        } catch (Exception ignored) { }
        return 100;
    }

    private static Node find(Node node, String name) {
        if (node == null) return null;
        if (name.equals(node.getNodeName())) return node;
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            Node found = find(child, name);
            if (found != null) return found;
        }
        return null;
    }

    private static URI validateUri(String raw) throws IOException {
        URI uri = URI.create(raw);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getPort() != -1 && uri.getPort() != 443) {
            throw new IllegalArgumentException("Only public HTTPS URLs on the standard port are accepted");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home")
                || host.endsWith(".arpa")) throw new IllegalArgumentException("Local network media sources are not allowed");
        for (InetAddress address : InetAddress.getAllByName(host)) {
            if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress() || address.isMulticastAddress()) {
                throw new IllegalArgumentException("Local or private network media sources are not allowed");
            }
        }
        return uri;
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Override public void close() { io.shutdownNow(); }
}
