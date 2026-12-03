package com.aetherium.holomedia.client;

import com.aetherium.holomedia.client.display.DisplayRegistry;
import com.aetherium.holomedia.client.display.HoloMediaRenderer;
import com.aetherium.holomedia.client.media.MediaCache;
import com.aetherium.holomedia.client.network.DisplaySyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HoloMediaClient implements ClientModInitializer {
    public static final String MOD_ID = "aetherium_holomedia_client";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final MediaCache MEDIA_CACHE = new MediaCache();

    @Override
    public void onInitializeClient() {
        HoloMediaRenderer.register();
        PayloadTypeRegistry.playS2C().register(DisplaySyncPayload.ID, DisplaySyncPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(DisplaySyncPayload.ID,
                (payload, context) -> context.client().execute(() -> DisplayRegistry.applySnapshot(payload.json())));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            DisplayRegistry.clear();
            MEDIA_CACHE.close();
        });
        LOGGER.info("Aetherium HoloMedia Client initialized. Sync channel and safe media cache ready.");
    }
}
