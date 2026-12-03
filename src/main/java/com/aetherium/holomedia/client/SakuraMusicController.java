package com.aetherium.holomedia.client;

import java.io.BufferedInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;
import org.slf4j.Logger;

/**
 * Title-screen soundtrack player. Audio is decoded with the bundled MP3 SPI and
 * played through Java Sound on a daemon thread, never on Minecraft's render thread.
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

    private static volatile boolean enabled = true;
    private static volatile boolean titleScreenActive;
    private static volatile boolean loading;
    private static volatile Clip clip;
    private static volatile boolean failed;

    private SakuraMusicController() {}

    public static boolean isEnabled() {
        return enabled;
    }

    public static void toggle() {
        enabled = !enabled;
        LOGGER.info("Sakura Eternal soundtrack {}", enabled ? "enabled" : "disabled");
        if (!enabled) stopPlayback();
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
        if (loading || failed) return;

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
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "AETHERIUM-HoloMedia-Client/0.1");
            try (AudioInputStream compressed = AudioSystem.getAudioInputStream(
                    new BufferedInputStream(connection.getInputStream()))) {
                AudioFormat source = compressed.getFormat();
                AudioFormat pcm = new AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        source.getSampleRate(),
                        16,
                        source.getChannels(),
                        source.getChannels() * 2,
                        source.getSampleRate(),
                        false);
                DataLine.Info info = new DataLine.Info(Clip.class, pcm);
                if (!AudioSystem.isLineSupported(info)) {
                    throw new LineUnavailableException("No Java Sound Clip line supports the decoded MP3 format");
                }
                try (AudioInputStream decoded = AudioSystem.getAudioInputStream(pcm, compressed)) {
                    loadedClip = (Clip) AudioSystem.getLine(info);
                    loadedClip.open(decoded);
                }
            }

            clip = loadedClip;
            loadedClip = null;
            LOGGER.info("Sakura Eternal MP3 loaded ({} seconds)",
                    clip.getMicrosecondLength() / 1_000_000.0);
            if (titleScreenActive && enabled) clip.loop(Clip.LOOP_CONTINUOUSLY);
        } catch (Exception ex) {
            failed = true;
            LOGGER.warn("Could not load the Sakura Eternal soundtrack. Check network access and audio-device support.", ex);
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
        if (current != null) {
            current.stop();
            current.close();
        }
    }
}
