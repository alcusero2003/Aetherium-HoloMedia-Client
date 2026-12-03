package com.aetherium.holomedia.client.media;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.jcodec.common.io.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import org.jcodec.api.FrameGrab;
import org.jcodec.scale.AWTUtil;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.model.Picture;

/**
 * Bounded, pure-Java MP4/H.264 video path. Decodes on daemon workers and exposes
 * one atomically replaced frame to the render thread; it never performs network
 * or codec work during world rendering.
 */
public final class VideoCache implements AutoCloseable {
    public static final long MAX_VIDEO_BYTES = 128L * 1024 * 1024;
    private static final int MAX_WIDTH = 1280;
    private static final int MAX_HEIGHT = 720;
    private static final int OUTPUT_FPS = 10;
    private static final Set<String> VIDEO_TYPES = Set.of("video/mp4", "application/mp4", "application/octet-stream");

    private final ExecutorService downloads = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Aetherium-HoloMedia-Video-Download");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final Path cacheDir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
            .resolve("aetherium").resolve("holomedia").resolve("video-cache");
    private final Map<String, VideoPlayback> active = new ConcurrentHashMap<>();

    public CompletableFuture<VideoPlayback> fetchVideo(String displayId, String rawUrl) {
        if (active.size() >= 2 && !active.containsKey(displayId)) {
            return CompletableFuture.failedFuture(new IOException("At most two in-world videos can decode at once"));
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                URI uri = validateUri(rawUrl);
                Files.createDirectories(cacheDir);
                String key = sha256(uri.toASCIIString());
                Path source = cacheDir.resolve(key + ".mp4");
                if (!Files.isRegularFile(source) || Files.size(source) == 0 || Files.size(source) > MAX_VIDEO_BYTES) {
                    HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(3))
                            .header("Accept", "video/mp4,application/mp4,application/octet-stream").GET().build();
                    HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                    try (InputStream body = response.body()) {
                        if (response.statusCode() != 200) throw new IOException("Video server returned HTTP " + response.statusCode());
                        String type = response.headers().firstValue("Content-Type").orElse("")
                                .split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                        if (!VIDEO_TYPES.contains(type)) throw new IOException("Unsupported video content type: " + type);
                        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
                        if ("application/octet-stream".equals(type) && !path.endsWith(".mp4")) {
                            throw new IOException("Binary video sources must use an .mp4 URL");
                        }
                        long declared = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                        if (declared > MAX_VIDEO_BYTES) throw new IOException("MP4 exceeds the 128 MiB limit");
                        Path temp = Files.createTempFile(cacheDir, "video-download-", ".part");
                        try {
                            long copied = 0;
                            try (var out = Files.newOutputStream(temp)) {
                                byte[] buffer = new byte[16384];
                                int n;
                                while ((n = body.read(buffer)) != -1) {
                                    copied += n;
                                    if (copied > MAX_VIDEO_BYTES) throw new IOException("MP4 exceeds the 128 MiB limit");
                                    out.write(buffer, 0, n);
                                }
                            }
                            Files.move(temp, source, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        } finally { Files.deleteIfExists(temp); }
                    }
                }
                return new Downloaded(key, source);
            } catch (Exception ex) {
                throw new java.util.concurrent.CompletionException(ex);
            }
        }, downloads).thenApply(downloaded -> startPlayback(displayId, downloaded.source()));
    }

    public CompletableFuture<VideoPlayback> loadLocalVideo(String displayId, Path source) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (!Files.isRegularFile(source) || Files.size(source) <= 0 || Files.size(source) > MAX_VIDEO_BYTES) {
                    throw new IOException("Server MP4 is missing or exceeds the 128 MiB limit");
                }
                Files.createDirectories(cacheDir);
                return startPlayback(displayId, source);
            } catch (Exception ex) {
                throw new java.util.concurrent.CompletionException(ex);
            }
        }, downloads);
    }

    private VideoPlayback startPlayback(String displayId, Path source) {
        String key = source.getFileName().toString().replaceAll("[^A-Za-z0-9_-]", "_");
        java.util.concurrent.atomic.AtomicReference<VideoPlayback> self = new java.util.concurrent.atomic.AtomicReference<>();
        VideoPlayback playback = new VideoPlayback(displayId, source,
                cacheDir.resolve(key + "-live-frame.png"), () -> active.remove(displayId, self.get()));
        self.set(playback);
        VideoPlayback old = active.put(displayId, playback);
        if (old != null) old.close();
        playback.start();
        return playback;
    }

    private record Downloaded(String key, Path source) {}

    private static URI validateUri(String raw) throws Exception {
        URI uri = URI.create(raw);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            throw new IllegalArgumentException("Only public HTTPS URLs on the standard port are accepted");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home")
                || host.endsWith(".arpa")) throw new IllegalArgumentException("Local media sources are not allowed");
        for (InetAddress address : InetAddress.getAllByName(host)) {
            if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress() || address.isMulticastAddress()) {
                throw new IllegalArgumentException("Private network media sources are not allowed");
            }
        }
        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        if (!path.endsWith(".mp4")) throw new IllegalArgumentException("In-world video currently requires a direct .mp4 URL");
        return uri;
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Override public void close() {
        active.values().forEach(VideoPlayback::close);
        active.clear();
        downloads.shutdownNow();
    }

    public static final class VideoPlayback implements AutoCloseable {
        private final String id;
        private final Path source;
        private final Path liveFrame;
        private final Runnable onClose;
        private final AtomicBoolean running = new AtomicBoolean(true);
        private volatile long frameSequence;
        private volatile boolean ready;
        private volatile String failure;

        private VideoPlayback(String id, Path source, Path liveFrame, Runnable onClose) {
            this.id = id;
            this.source = source;
            this.liveFrame = liveFrame;
            this.onClose = onClose;
        }

        private void start() {
            Thread worker = new Thread(this::decodeLoop, "Aetherium-HoloMedia-Decoder-" + id);
            worker.setDaemon(true);
            worker.start();
        }

        private void decodeLoop() {
            try {
                while (running.get()) {
                    int decoded = 0;
                    boolean produced = false;
                    try (SeekableByteChannel channel = NIOUtils.readableChannel(source.toFile())) {
                        FrameGrab grab = FrameGrab.createFrameGrab(channel);
                        Picture picture;
                        while (running.get() && (picture = grab.getNativeFrame()) != null) {
                            // Decode all reference frames, publish about 10 frames per second.
                            if (picture.getWidth() < 1 || picture.getHeight() < 1 || picture.getWidth() > 4096
                                    || picture.getHeight() > 4096 || (long) picture.getWidth() * picture.getHeight() > 12_000_000L) {
                                throw new IOException("Decoded video frame exceeds the safe 4096px / 12 MP limit");
                            }
                            if ((decoded++ % 3) != 0) continue;
                            BufferedImage image = AWTUtil.toBufferedImage(picture);
                            BufferedImage bounded = scale(image);
                            Path temp = Files.createTempFile(liveFrame.getParent(), "video-frame-", ".png");
                            try {
                                if (!ImageIO.write(bounded, "png", temp.toFile())) {
                                    throw new IOException("No PNG writer is available for decoded video frames");
                                }
                                Files.move(temp, liveFrame, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                            } finally { Files.deleteIfExists(temp); }
                            frameSequence++;
                            ready = true;
                            produced = true;
                            Thread.sleep(1000L / OUTPUT_FPS);
                        }
                    }
                    if (!running.get()) break;
                    if (!produced) throw new IOException("The MP4 contains no decodable H.264 video frames");
                    // Reopen the file to loop the panel video.
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (Exception ex) {
                failure = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                running.set(false);
            } finally {
                onClose.run();
            }
        }

        private static BufferedImage scale(BufferedImage source) {
            int width = source.getWidth(), height = source.getHeight();
            double factor = Math.min(1.0, Math.min((double) MAX_WIDTH / width, (double) MAX_HEIGHT / height));
            int targetWidth = Math.max(1, (int) Math.round(width * factor));
            int targetHeight = Math.max(1, (int) Math.round(height * factor));
            if (targetWidth == width && targetHeight == height) return source;
            BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = target.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
            graphics.dispose();
            return target;
        }

        public Path currentFrame() { return ready ? liveFrame : null; }
        public long frameSequence() { return frameSequence; }
        public String failure() { return failure; }
        public boolean isRunning() { return running.get(); }

        @Override public void close() {
            if (running.getAndSet(false)) onClose.run();
        }
    }
}
