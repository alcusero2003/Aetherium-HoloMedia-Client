package com.aetherium.holomedia.client;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HoloMediaClient implements ClientModInitializer {
    public static final String MOD_ID = "aetherium_holomedia_client";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        LOGGER.info("Aetherium HoloMedia Client initialized. Multimedia renderer is being prepared.");
    }
}
