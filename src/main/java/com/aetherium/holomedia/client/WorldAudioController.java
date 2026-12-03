package com.aetherium.holomedia.client;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.HashMap;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.FloatControl;
import net.minecraft.client.MinecraftClient;
import org.slf4j.Logger;

/** Spatial playback for server-owned audio holograms. */
public final class WorldAudioController {
    private static final Logger LOGGER = HoloMediaClient.LOGGER;
    private static final long MAX_PCM_BYTES = 96L * 1024 * 1024;
    private static final double MAX_DISTANCE = 40.0;
    private static final ExecutorService DECODER = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "Aetherium-HoloMedia-Audio");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, Target> TARGETS = new ConcurrentHashMap<>();
    private static final Map<String, Target> DISC_TARGETS = new ConcurrentHashMap<>();
    private static final Map<String, Playback> PLAYBACKS = new ConcurrentHashMap<>();
    private static final Map<String, Path> CACHED_FILES = new ConcurrentHashMap<>();
    private static final java.util.Set<String> LOADING = ConcurrentHashMap.newKeySet();

    private record Target(String assetId, String world, double x, double y, double z, long elapsedMs, long receivedNanos) {}
    private record Playback(String assetId, Clip clip) {}

    private WorldAudioController() {}

    public static void sync(Collection<com.aetherium.holomedia.client.display.DisplayRegistry.Display> displays) {
        Map<String, Target> next = new ConcurrentHashMap<>();
        for (var display : displays) {
            if (!"audio".equals(display.type())) continue;
            String prefix = "aetherium://asset/";
            if (!display.source().startsWith(prefix)) continue;
            String assetId = display.source().substring(prefix.length());
            if (!assetId.matches("[A-Za-z0-9_-]{1,40}")) continue;
            next.put(display.id(), new Target(assetId, display.world(), display.x(), display.y(), display.z(), display.audioElapsedMs(), System.nanoTime()));
        }
        for (String id : TARGETS.keySet()) if (!next.containsKey(id)) stop(id);
        TARGETS.clear();
        TARGETS.putAll(next);
        for (Map.Entry<String, Target> entry : next.entrySet()) {
            String displayId = entry.getKey();
            Target target = entry.getValue();
            if (PLAYBACKS.containsKey(displayId) || LOADING.contains(displayId)) continue;
            Path cached = CACHED_FILES.get(target.assetId());
            if (cached != null && Files.isRegularFile(cached)) queueLoad(displayId, target.assetId(), cached);
            else com.aetherium.holomedia.client.network.MediaTransferClient.request(target.assetId());
        }
    }

    public static void applyEvent(String json) {
        try {
            JsonObject event = JsonParser.parseString(json).getAsJsonObject();
            String action = event.get("action").getAsString();
            String eventId = event.get("eventId").getAsString();
            if (!eventId.matches("[A-Za-z0-9_-]{1,64}")) return;
            if ("stop".equals(action)) {
                DISC_TARGETS.remove(eventId);
                stop(eventId);
                return;
            }
            if (!"start".equals(action)) return;
            String assetId = event.get("assetId").getAsString();
            String world = event.get("world").getAsString();
            if (!assetId.matches("[A-Za-z0-9_-]{1,40}") || world.length() > 128) return;
            long startedAt = event.get("startedAt").getAsLong();
            long elapsed = Math.max(0L, System.currentTimeMillis() - startedAt);
            Target target = new Target(assetId, world, event.get("x").getAsDouble(),
                    event.get("y").getAsDouble(), event.get("z").getAsDouble(), elapsed, System.nanoTime());
            DISC_TARGETS.put(eventId, target);
            if (!PLAYBACKS.containsKey(eventId)) {
                Path cached = CACHED_FILES.get(assetId);
                if (cached != null && Files.isRegularFile(cached)) queueLoad(eventId, assetId, cached);
                else com.aetherium.holomedia.client.network.MediaTransferClient.request(assetId);
            }
        } catch (RuntimeException ex) {
            LOGGER.warn("Rejected invalid HoloMedia audio event: {}", ex.getMessage());
        }
    }

    private static Map<String, Target> allTargets() {
        Map<String, Target> all = new HashMap<>(TARGETS);
        all.putAll(DISC_TARGETS);
        return all;
    }

    public static void assetReady(String assetId, Path file) {
        CACHED_FILES.put(assetId, file);
        for (Map.Entry<String, Target> entry : allTargets().entrySet()) {
            if (entry.getValue().assetId().equals(assetId)) queueLoad(entry.getKey(), assetId, file);
        }
    }

    private static void queueLoad(String displayId, String assetId, Path file) {
        if (!PLAYBACKS.containsKey(displayId) && LOADING.add(displayId)) {
            DECODER.execute(() -> load(displayId, assetId, file));
        }
    }

    private static void load(String displayId, String assetId, Path file) {
        Clip clip = null;
        try {
            if (!Files.isRegularFile(file) || Files.size(file) <= 0 || Files.size(file) > 32L * 1024 * 1024) {
                throw new IOException("Audio file is missing or exceeds the 32 MiB limit");
            }
            try (AudioInputStream compressed = AudioSystem.getAudioInputStream(
                    new BufferedInputStream(Files.newInputStream(file)))) {
                AudioFormat source = compressed.getFormat();
                AudioFormat pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,
                        source.getSampleRate(), 16, source.getChannels(),
                        source.getChannels() * 2, source.getSampleRate(), false);
                DataLine.Info info = new DataLine.Info(Clip.class, pcm);
                if (!AudioSystem.isLineSupported(info)) throw new IOException("No compatible Java Sound audio output");
                byte[] bytes;
                try (AudioInputStream decoded = AudioSystem.getAudioInputStream(pcm, compressed);
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[16 * 1024];
                    int count;
                    while ((count = decoded.read(buffer)) != -1) {
                        if ((long) output.size() + count > MAX_PCM_BYTES) {
                            throw new IOException("Decoded audio exceeds the 96 MiB safety limit");
                        }
                        output.write(buffer, 0, count);
                    }
                    bytes = output.toByteArray();
                }
                clip = (Clip) AudioSystem.getLine(info);
                clip.open(pcm, bytes, 0, bytes.length);
                Target target = TARGETS.getOrDefault(displayId, DISC_TARGETS.get(displayId));
                if (target != null && clip.getMicrosecondLength() > 0) {
                    long elapsed = target.elapsedMs() + Math.max(0L, (System.nanoTime() - target.receivedNanos()) / 1_000_000L);
                    clip.setMicrosecondPosition((elapsed * 1000L) % clip.getMicrosecondLength());
                }
            }
            Playback previous = PLAYBACKS.putIfAbsent(displayId, new Playback(assetId, clip));
            if (previous != null) clip.close();
            else LOGGER.info("Loaded HoloMedia audio '{}' for display '{}'.", assetId, displayId);
        } catch (Exception ex) {
            if (clip != null) clip.close();
            LOGGER.warn("Could not load HoloMedia audio '{}' for '{}': {}", assetId, displayId, ex.getMessage());
        } finally {
            LOADING.remove(displayId);
        }
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            PLAYBACKS.values().forEach(p -> { if (p.clip().isRunning()) p.clip().stop(); });
            return;
        }
        for (Map.Entry<String, Playback> entry : PLAYBACKS.entrySet()) {
            Target target = TARGETS.getOrDefault(entry.getKey(), DISC_TARGETS.get(entry.getKey()));
            Clip clip = entry.getValue().clip();
            if (target == null) { stop(entry.getKey()); continue; }
            if (!client.world.getRegistryKey().getValue().toString().equals(target.world())) {
                if (clip.isRunning()) clip.stop();
                continue;
            }
            double distanceSquared = client.player.squaredDistanceTo(target.x(), target.y(), target.z());
            if (distanceSquared > MAX_DISTANCE * MAX_DISTANCE) {
                if (clip.isRunning()) clip.stop();
                continue;
            }
            double distance = Math.sqrt(distanceSquared);
            double linear = Math.max(0.015, 1.0 - distance / MAX_DISTANCE);
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                gain.setValue((float) Math.max(gain.getMinimum(), Math.min(0.0, 20.0 * Math.log10(linear))));
            }
            if (!clip.isRunning()) {
                long elapsed = target.elapsedMs() + Math.max(0L, (System.nanoTime() - target.receivedNanos()) / 1_000_000L);
                if (clip.getMicrosecondLength() > 0) {
                    clip.setMicrosecondPosition((elapsed * 1000L) % clip.getMicrosecondLength());
                }
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
        }
    }

    private static void stop(String displayId) {
        Playback playback = PLAYBACKS.remove(displayId);
        if (playback != null) {
            playback.clip().stop();
            playback.clip().close();
        }
    }

    /** Clears server-owned playback state when leaving a multiplayer session, but keeps the decoder alive. */
    public static void clearSession() {
        PLAYBACKS.keySet().forEach(WorldAudioController::stop);
        TARGETS.clear();
        DISC_TARGETS.clear();
        CACHED_FILES.clear();
        LOADING.clear();
    }

    public static void close() {
        clearSession();
        DECODER.shutdownNow();
    }
}
