package com.aetherium.holomedia.client;

import com.aetherium.holomedia.client.media.MediaCache;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HoloMediaClient implements ClientModInitializer {
    public static final String MOD_ID = "aetherium_holomedia_client";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final MediaCache MEDIA_CACHE = new MediaCache();

    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MEDIA_CACHE.close());
        LOGGER.info("Aetherium HoloMedia Client initialized. Safe asynchronous media cache ready.");
    }
}
