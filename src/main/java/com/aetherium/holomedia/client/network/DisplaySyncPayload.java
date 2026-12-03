package com.aetherium.holomedia.client.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Versioned server-to-client display snapshot. The JSON is bounded by the codec string limit. */
public record DisplaySyncPayload(String json) implements CustomPayload {
    public static final Id<DisplaySyncPayload> ID =
            new Id<>(Identifier.of("aetherium", "holomedia_sync"));
    public static final PacketCodec<RegistryByteBuf, DisplaySyncPayload> CODEC =
            PacketCodec.of((value, buf) -> buf.writeString(value.json(), 32767),
                    buf -> new DisplaySyncPayload(buf.readString(32767)));

    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
