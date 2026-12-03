package com.aetherium.holomedia.client.display;

import com.aetherium.holomedia.client.HoloMediaClient;
import com.aetherium.holomedia.client.media.MediaCache;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side snapshot of server-authoritative HoloMedia displays. */
public final class DisplayRegistry {
    public record Display(String id, String world, double x, double y, double z,
                          String type, String source, Path cachedImage) {
        public Display withCachedImage(Path path) {
            return new Display(id, world, x, y, z, type, source, path);
        }
    }

    private static final Map<String, Display> DISPLAYS = new ConcurrentHashMap<>();
    private DisplayRegistry() {}

    public static void applySnapshot(String json) {
        try {
            JsonArray array = JsonParser.parseString(json).getAsJsonArray();
            Map<String, Display> previousSnapshot = new ConcurrentHashMap<>(DISPLAYS);
            DISPLAYS.clear();
            Map<String, Display> next = new ConcurrentHashMap<>();
            for (JsonElement element : array) {
                JsonObject o = element.getAsJsonObject();
                String id = o.get("id").getAsString();
                String type = o.get("type").getAsString();
                String source = o.get("source").getAsString();
                Display previous = previousSnapshot.get(id);
                Display display = new Display(id, o.get("world").getAsString(),
                        o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(),
                        type, source, previous != null && previous.source().equals(source) ? previous.cachedImage() : null);
                next.put(id, display);
                if ("image".equals(type) && display.cachedImage() == null && !source.isBlank()) {
                    MediaCache cache = HoloMediaClient.MEDIA_CACHE;
                    cache.fetchImage(source).whenComplete((path, error) -> {
                        if (error != null) {
                            HoloMediaClient.LOGGER.warn("Could not cache HoloMedia image '{}': {}", id, error.getMessage());
                            return;
                        }
                        DISPLAYS.computeIfPresent(id, (key, current) ->
                                current.source().equals(source) ? current.withCachedImage(path) : current);
                    });
                }
            }
            DISPLAYS.putAll(next);
            HoloMediaClient.LOGGER.info("Received {} HoloMedia display definitions.", DISPLAYS.size());
        } catch (RuntimeException ex) {
            HoloMediaClient.LOGGER.warn("Rejected invalid HoloMedia display snapshot.", ex);
        }
    }

    public static Map<String, Display> snapshot() { return Map.copyOf(DISPLAYS); }
    public static void clear() { DISPLAYS.clear(); }
}
