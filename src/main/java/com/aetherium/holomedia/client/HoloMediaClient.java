package com.aetherium.holomedia.client;

import com.aetherium.holomedia.client.display.DisplayRegistry;
import com.aetherium.holomedia.client.display.HoloMediaRenderer;
import com.aetherium.holomedia.client.media.MediaCache;
import com.aetherium.holomedia.client.media.VideoCache;
import com.aetherium.holomedia.client.network.DisplaySyncPayload;
import com.aetherium.holomedia.client.network.AudioEventPayload;
import com.aetherium.holomedia.client.network.MediaChunkPayload;
import com.aetherium.holomedia.client.network.MediaRequestPayload;
import com.aetherium.holomedia.client.network.MediaTransferClient;
import com.aetherium.holomedia.client.network.TransitionPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HoloMediaClient implements ClientModInitializer {
    public static final String MOD_ID = "aetherium_holomedia_client";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final MediaCache MEDIA_CACHE = new MediaCache();
    public static final VideoCache VIDEO_CACHE = new VideoCache();
    private static KeyBinding openMediaKey;
    private static KeyBinding toggleSakuraMusicKey;

    @Override
    public void onInitializeClient() {
        HoloMediaRenderer.register();
        TransitionOverlay.register();
        PayloadTypeRegistry.playS2C().register(DisplaySyncPayload.ID, DisplaySyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AudioEventPayload.ID, AudioEventPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TransitionPayload.ID, TransitionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(MediaRequestPayload.ID, MediaRequestPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MediaChunkPayload.ID, MediaChunkPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(MediaChunkPayload.ID,
                (payload, context) -> context.client().execute(() -> MediaTransferClient.accept(payload)));
        ClientPlayNetworking.registerGlobalReceiver(AudioEventPayload.ID,
                (payload, context) -> context.client().execute(() -> WorldAudioController.applyEvent(payload.json())));
        ClientPlayNetworking.registerGlobalReceiver(DisplaySyncPayload.ID,
                (payload, context) -> context.client().execute(() -> DisplayRegistry.applySnapshot(payload.json())));
        ClientPlayNetworking.registerGlobalReceiver(TransitionPayload.ID,
                (payload, context) -> context.client().execute(() -> TransitionOverlay.begin(payload.message())));

        openMediaKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aetherium_holomedia.open_link", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O,
                "category.aetherium_holomedia"));
        toggleSakuraMusicKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aetherium_holomedia.toggle_sakura_music", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K,
                "category.aetherium_holomedia"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            TransitionOverlay.tick(client);
            SakuraMusicController.tick(client.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen);
            WorldAudioController.tick(client);
            MediaTransferClient.tick();
            while (openMediaKey.wasPressed()) {
                if (client.player != null) MediaLinkOpener.openLookedAt(client);
            }
            while (toggleSakuraMusicKey.wasPressed()) {
                SakuraMusicController.toggle();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal(SakuraMusicController.isEnabled()
                            ? "§d[AETHERIUM] Música de Sakura Eternal activada."
                            : "§7[AETHERIUM] Música de Sakura Eternal desactivada."), false);
                }
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            DisplayRegistry.clear();
            MediaTransferClient.clear();
            WorldAudioController.clearSession();
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            DisplayRegistry.clear();
            MediaTransferClient.clear();
            SakuraMusicController.close();
            WorldAudioController.close();
            MEDIA_CACHE.close();
            VIDEO_CACHE.close();
        });
        LOGGER.info("Aetherium HoloMedia Client initialized. Sakura Eternal title music ready (K toggles it).");
    }
}
