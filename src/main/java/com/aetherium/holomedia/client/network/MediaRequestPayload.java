package com.aetherium.holomedia.client.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Client request for a server-owned media-library asset. */
public record MediaRequestPayload(String assetId) implements CustomPayload {
    public static final Id<MediaRequestPayload> ID =
            new Id<>(Identifier.of("aetherium", "holomedia_transfer"));
    public static final PacketCodec<RegistryByteBuf, MediaRequestPayload> CODEC =
            PacketCodec.of((value, buf) -> buf.writeString(value.assetId(), 64),
                    buf -> new MediaRequestPayload(buf.readString(64)));
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
