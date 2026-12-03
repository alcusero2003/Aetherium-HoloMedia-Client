package com.aetherium.holomedia.client;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import org.slf4j.Logger;

/**
 * Title-screen soundtrack player. Network and MP3 decoding run on a daemon
 * thread. The decoded PCM is also sampled to drive the title-screen visualizer.
 */
public final class SakuraMusicController {
    private static final Logger LOGGER = HoloMediaClient.LOGGER;
    private static final String TRACK_URL =
            "https://raw.githubusercontent.com/alcusero2003/AETHERIUM-MUSIC-ASSETS/main/"
            + "%E3%80%90Minecraft%E3%80%91%E5%8D%83%E6%9C%AC%E6%A1%9C%E3%82%92"
            + "%E3%83%9E%E3%82%A4%E3%82%AF%E3%83%A9%E6%96%B0%E9%9D%92%E6%96%B9"
            + "%E5%BC%8F%E3%81%A7%E5%86%8D%E7%8F%BE%E3%81%97%E3%81%A6%E3%81%BF"
            + "%E3%81%9F%EF%BC%81%EF%BC%81%E3%80%90MV%E5%86%8D%E7%8F%BE%E3%80%91"
            + "%20-%20K2Z%20_%20%E8%A7%92%E8%A7%92%E7%A0%82%E7%B3%96.mp3";
    private static final int MAX_PCM_BYTES = 64 * 1024 * 1024;
    private static final int ANALYSIS_FRAMES = 1024;

    private static volatile boolean enabled = true;
    private static volatile boolean titleScreenActive;
    private static volatile boolean loading;
    private static volatile Clip clip;
    private static volatile byte[] analysisPcm;
    private static volatile AudioFormat analysisFormat;
    private static volatile long retryAfterNanos;
    private static volatile int failures;

    private SakuraMusicController() {}

    public static boolean isEnabled() { return enabled; }

    public static void toggle() {
        enabled = !enabled;
        LOGGER.info("Sakura Eternal soundtrack {}", enabled ? "enabled" : "disabled");
        if (!enabled) stopPlayback();
    }

    /** Returns current decoded-audio RMS energy (0..1), not a synthetic beat. */
    public static float getAudioEnergy() {
        Clip current = clip;
        byte[] pcm = analysisPcm;
        AudioFormat format = analysisFormat;
        if (current == null || pcm == null || format == null || !current.isRunning()) return 0.0f;

        int frameSize = format.getFrameSize();
        int sampleRate = (int) format.getSampleRate();
        if (frameSize < 2 || sampleRate <= 0) return 0.0f;
        long frame = current.getLongFramePosition();
        int start = (int) Math.min(Math.max(0L, frame * frameSize), Math.max(0, pcm.length - frameSize));
        int frames = Math.min(ANALYSIS_FRAMES, (pcm.length - start) / frameSize);
        if (frames <= 0) return 0.0f;

        double sum = 0.0;
        int channels = Math.max(1, format.getChannels());
        int samples = 0;
        for (int i = 0; i < frames; i += 4) {
            int offset = start + i * frameSize;
            for (int channel = 0; channel < channels; channel++) {
                int sampleOffset = offset + channel * 2;
                if (sampleOffset + 1 >= pcm.length) break;
                int sample = (short) ((pcm[sampleOffset] & 0xFF) | (pcm[sampleOffset + 1] << 8));
                double normalized = sample / 32768.0;
                sum += normalized * normalized;
                samples++;
            }
        }
        if (samples == 0) return 0.0f;
        return (float) Math.min(1.0, Math.sqrt(sum / samples) * 3.2);
    }

    /** Called from the client tick; all network and decode work runs off-thread. */
    public static void tick(boolean isTitleScreen) {
        titleScreenActive = isTitleScreen && enabled;
        Clip current = clip;
        if (!titleScreenActive) {
            if (current != null && current.isRunning()) current.stop();
            return;
        }
        if (current != null) {
            if (!current.isRunning()) current.loop(Clip.LOOP_CONTINUOUSLY);
            return;
        }
        if (loading || System.nanoTime() < retryAfterNanos) return;

        loading = true;
        Thread loader = new Thread(SakuraMusicController::loadTrack, "Aetherium-Sakura-Music");
        loader.setDaemon(true);
        loader.start();
    }

    private static void loadTrack() {
        Clip loadedClip = null;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(TRACK_URL).openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(30_000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "AETHERIUM-HoloMedia-Client/0.2");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("Soundtrack server returned HTTP " + status);
            }
            try (AudioInputStream compressed = AudioSystem.getAudioInputStream(
                    new BufferedInputStream(connection.getInputStream()))) {
                AudioFormat source = compressed.getFormat();
                AudioFormat pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,
                        source.getSampleRate(), 16, source.getChannels(),
                        source.getChannels() * 2, source.getSampleRate(), false);
                DataLine.Info info = new DataLine.Info(Clip.class, pcm);
                if (!AudioSystem.isLineSupported(info)) {
                    throw new LineUnavailableException("No Java Sound Clip line supports the decoded MP3 format");
                }
                byte[] pcmBytes;
                try (AudioInputStream decoded = AudioSystem.getAudioInputStream(pcm, compressed);
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[16 * 1024];
                    int read;
                    while ((read = decoded.read(buffer)) != -1) {
                        if (output.size() + read > MAX_PCM_BYTES) {
                            throw new IllegalStateException("Decoded soundtrack exceeds 64 MiB safety limit");
                        }
                        output.write(buffer, 0, read);
                    }
                    pcmBytes = output.toByteArray();
                }
                loadedClip = (Clip) AudioSystem.getLine(info);
                loadedClip.open(pcm, pcmBytes, 0, pcmBytes.length);
                analysisFormat = pcm;
                analysisPcm = pcmBytes;
            }

            clip = loadedClip;
            loadedClip = null;
            failures = 0;
            retryAfterNanos = 0L;
            LOGGER.info("Sakura Eternal MP3 loaded ({} seconds)",
                    clip.getMicrosecondLength() / 1_000_000.0);
            if (titleScreenActive && enabled) clip.loop(Clip.LOOP_CONTINUOUSLY);
        } catch (Exception ex) {
            failures = Math.min(failures + 1, 6);
            long retrySeconds = Math.min(60L, 2L << (failures - 1));
            retryAfterNanos = System.nanoTime() + retrySeconds * 1_000_000_000L;
            LOGGER.warn("Could not load Sakura Eternal soundtrack; retrying in {} seconds.", retrySeconds, ex);
        } finally {
            loading = false;
            if (loadedClip != null) loadedClip.close();
            if (connection != null) connection.disconnect();
        }
    }

    private static void stopPlayback() {
        Clip current = clip;
        if (current != null && current.isRunning()) current.stop();
    }

    public static void close() {
        titleScreenActive = false;
        Clip current = clip;
        clip = null;
        analysisPcm = null;
        analysisFormat = null;
        if (current != null) {
            current.stop();
            current.close();
        }
    }
}
