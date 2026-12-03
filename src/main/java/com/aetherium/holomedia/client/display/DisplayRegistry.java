package com.aetherium.holomedia.client.display;

import com.aetherium.holomedia.client.HoloMediaClient;
import com.aetherium.holomedia.client.media.MediaCache;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.aetherium.holomedia.client.media.MediaCache.MediaAsset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side snapshot of server-authoritative HoloMedia displays. */
public final class DisplayRegistry {
    public record Display(String id, String world, double x, double y, double z,
                          String type, String source, double width, double height, double yOffset, double yaw, double pitch, boolean billboard, MediaAsset cachedMedia) {
        public Display withCachedImage(Path path) {
            return new Display(id, world, x, y, z, type, source, width, height, yOffset, yaw, pitch, billboard, path);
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
                next.put(id, new Display(id, o.get("world").getAsString(),
                        o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(),
                        type, source, o.has("width") ? o.get("width").getAsDouble() : 3.0,
                        o.has("height") ? o.get("height").getAsDouble() : 2.0,
                        o.has("yOffset") ? o.get("yOffset").getAsDouble() : 0.0,
                        o.has("yaw") ? o.get("yaw").getAsDouble() : 0.0,
                        o.has("pitch") ? o.get("pitch").getAsDouble() : 0.0,
                        !o.has("billboard") || o.get("billboard").getAsBoolean(),
                        old != null && old.source().equals(source) ? old.cachedMedia() : null));
            }

            // Publish the complete snapshot before starting asynchronous callbacks.
            DISPLAYS.clear();
            DISPLAYS.putAll(next);
            for (Display display : next.values()) {
                if ("image".equals(display.type()) && display.cachedMedia() == null && !display.source().isBlank()) {
                    MediaCache cache = HoloMediaClient.MEDIA_CACHE;
                    cache.fetchImage(display.source()).whenComplete((media, error) -> {
                        if (error != null) {
                            HoloMediaClient.LOGGER.warn("Could not cache HoloMedia image '{}': {}", display.id(), error.getMessage());
                            return;
                        }
                        DISPLAYS.computeIfPresent(display.id(), (key, current) ->
                                current.source().equals(display.source()) ? current.withCachedMedia(media) : current);
                    });
                }
            }
            HoloMediaClient.LOGGER.info("Received {} HoloMedia display definitions.", DISPLAYS.size());
        } catch (RuntimeException ex) {
            HoloMediaClient.LOGGER.warn("Rejected invalid HoloMedia display snapshot.", ex);
        }
    }

    public static Map<String, Display> snapshot() { return Map.copyOf(DISPLAYS); }
    public static void clear() { DISPLAYS.clear(); }
}