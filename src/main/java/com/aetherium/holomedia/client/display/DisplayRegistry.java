package com.aetherium.holomedia.client.display;

import com.aetherium.holomedia.client.HoloMediaClient;
import com.aetherium.holomedia.client.WorldAudioController;
import com.aetherium.holomedia.client.media.MediaCache;
import com.aetherium.holomedia.client.media.MediaCache.MediaAsset;
import com.aetherium.holomedia.client.media.VideoCache.VideoPlayback;
import com.aetherium.holomedia.client.network.MediaTransferClient;
import java.nio.file.Path;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side snapshot of server-authoritative HoloMedia displays. */
public final class DisplayRegistry {
    public record Display(String id, String world, double x, double y, double z,
                          String type, String source, double width, double height, double yOffset,
                          double yaw, double pitch, boolean billboard, long audioElapsedMs, MediaAsset cachedMedia,
                          VideoPlayback cachedVideo) {
        public Display withCachedMedia(MediaAsset media) {
            return new Display(id, world, x, y, z, type, source, width, height, yOffset, yaw, pitch,
                    billboard, audioElapsedMs, media, cachedVideo);
        }
        public Display withCachedVideo(VideoPlayback video) {
            return new Display(id, world, x, y, z, type, source, width, height, yOffset, yaw, pitch,
                    billboard, audioElapsedMs, cachedMedia, video);
        }
    }

    private static final Map<String, Display> DISPLAYS = new ConcurrentHashMap<>();
    private DisplayRegistry() {}

    public static void applySnapshot(String json) {
        try {
            JsonArray array = JsonParser.parseString(json).getAsJsonArray();
            Map<String, Display> previous = new ConcurrentHashMap<>(DISPLAYS);
            Map<String, Display> next = new ConcurrentHashMap<>();
            for (JsonElement element : array) {
                JsonObject o = element.getAsJsonObject();
                String id = o.get("id").getAsString();
                String type = o.get("type").getAsString();
                String source = o.get("source").getAsString();
                Display old = previous.get(id);
                boolean unchanged = old != null && old.source().equals(source) && old.type().equals(type);
                next.put(id, new Display(id, o.get("world").getAsString(),
                        o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(),
                        type, source, o.has("width") ? o.get("width").getAsDouble() : 3.0,
                        o.has("height") ? o.get("height").getAsDouble() : 2.0,
                        o.has("yOffset") ? o.get("yOffset").getAsDouble() : 0.0,
                        o.has("yaw") ? o.get("yaw").getAsDouble() : 0.0,
                        o.has("pitch") ? o.get("pitch").getAsDouble() : 0.0,
                        !o.has("billboard") || o.get("billboard").getAsBoolean(),
                        o.has("audioElapsedMs") ? o.get("audioElapsedMs").getAsLong() : 0L,
                        unchanged ? old.cachedMedia() : null,
                        unchanged ? old.cachedVideo() : null));
            }

            for (Display old : previous.values()) {
                Display replacement = next.get(old.id());
                if (old.cachedVideo() != null && (replacement == null
                        || !replacement.source().equals(old.source()) || !replacement.type().equals(old.type()))) {
                    old.cachedVideo().close();
                }
            }

            DISPLAYS.clear();
            DISPLAYS.putAll(next);
            WorldAudioController.sync(next.values());
            for (Display display : next.values()) {
                if ("image".equals(display.type()) && display.cachedMedia() == null && !display.source().isBlank()) {
                    String serverAsset = serverAssetId(display.source());
                    if (serverAsset != null) {
                        MediaTransferClient.request(serverAsset);
                        continue;
                    }
                    HoloMediaClient.MEDIA_CACHE.fetchImage(display.source()).whenComplete((media, error) -> {
                        if (error != null) {
                            HoloMediaClient.LOGGER.warn("Could not cache HoloMedia image '{}': {}", display.id(), error.getMessage());
                            return;
                        }
                        DISPLAYS.computeIfPresent(display.id(), (key, current) ->
                                current.source().equals(display.source()) && "image".equals(current.type())
                                        ? current.withCachedMedia(media) : current);
                    });
                } else if ("video".equals(display.type()) && display.cachedVideo() == null && !display.source().isBlank()) {
                    if (!isDirectMp4(display.source())) continue;
                    String serverAsset = serverAssetId(display.source());
                    if (serverAsset != null) {
                        MediaTransferClient.request(serverAsset);
                        continue;
                    }
                    HoloMediaClient.VIDEO_CACHE.fetchVideo(display.id(), display.source()).whenComplete((video, error) -> {
                        if (error != null) {
                            HoloMediaClient.LOGGER.warn("Could not start HoloMedia video '{}': {}", display.id(), error.getMessage());
                            return;
                        }
                        boolean attached = DISPLAYS.computeIfPresent(display.id(), (key, current) ->
                                current.source().equals(display.source()) && "video".equals(current.type())
                                        ? current.withCachedVideo(video) : current) != null;
                        if (!attached) video.close();
                    });
                }
            }
            HoloMediaClient.LOGGER.info("Received {} HoloMedia display definitions.", DISPLAYS.size());
        } catch (RuntimeException ex) {
            HoloMediaClient.LOGGER.warn("Rejected invalid HoloMedia display snapshot.", ex);
        }
    }


    private static boolean isDirectMp4(String source) {
        try {
            String path = java.net.URI.create(source).getPath();
            return path != null && path.toLowerCase(java.util.Locale.ROOT).endsWith(".mp4");
        } catch (IllegalArgumentException ex) { return false; }
    }

    private static String serverAssetId(String source) {
        if (source == null || !source.startsWith("aetherium://asset/")) return null;
        String id = source.substring("aetherium://asset/".length());
        return id.matches("[A-Za-z0-9_-]{1,40}") ? id : null;
    }

    /** Called after a complete asset has been hash-verified and written to the local cache. */
    public static void assetReady(String assetId, Path file) {
        for (Display display : DISPLAYS.values()) {
            if (!("aetherium://asset/" + assetId).equals(display.source())) continue;
            if ("image".equals(display.type())) {
                HoloMediaClient.MEDIA_CACHE.loadLocal(assetId, file).whenComplete((media, error) -> {
                    if (error != null) {
                        HoloMediaClient.LOGGER.warn("Could not decode server image/GIF '{}': {}", assetId, error.getMessage());
                        return;
                    }
                    DISPLAYS.computeIfPresent(display.id(), (key, current) ->
                            current.source().equals(display.source()) ? current.withCachedMedia(media) : current);
                });
            } else if ("audio".equals(display.type())) {
                WorldAudioController.assetReady(assetId, file);
            } else if ("video".equals(display.type())) {
                HoloMediaClient.VIDEO_CACHE.loadLocalVideo(display.id(), file).whenComplete((video, error) -> {
                    if (error != null) {
                        HoloMediaClient.LOGGER.warn("Could not decode server MP4 '{}': {}", assetId, error.getMessage());
                        return;
                    }
                    boolean attached = DISPLAYS.computeIfPresent(display.id(), (key, current) ->
                            current.source().equals(display.source()) ? current.withCachedVideo(video) : current) != null;
                    if (!attached) video.close();
                });
            }
        }
    }

    public static Map<String, Display> snapshot() { return Map.copyOf(DISPLAYS); }
    public static void clear() {
        DISPLAYS.values().forEach(display -> {
            if (display.cachedVideo() != null) display.cachedVideo().close();
        });
        DISPLAYS.clear();
        WorldAudioController.close();
    }
}
