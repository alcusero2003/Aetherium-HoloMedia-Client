package com.aetherium.holomedia.client.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server-authoritative start/stop events for collectible music discs. */
public record AudioEventPayload(String json) implements CustomPayload {
    public static final Id<AudioEventPayload> ID =
            new Id<>(Identifier.of("aetherium", "holomedia_audio"));
    public static final PacketCodec<RegistryByteBuf, AudioEventPayload> CODEC =
            PacketCodec.of((value, buf) -> buf.writeString(value.json(), 8192),
                    buf -> new AudioEventPayload(buf.readString(8192)));

    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
