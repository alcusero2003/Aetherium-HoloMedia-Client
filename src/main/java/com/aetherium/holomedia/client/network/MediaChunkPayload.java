package com.aetherium.holomedia.client.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** One bounded chunk of a server-owned media asset. */
public record MediaChunkPayload(String assetId, String sha256, int index, int total,
                                long totalBytes, byte[] data) implements CustomPayload {
    public static final int MAX_CHUNK_BYTES = 24 * 1024;
    public static final Id<MediaChunkPayload> ID =
            new Id<>(Identifier.of("aetherium", "holomedia_transfer"));
    public static final PacketCodec<RegistryByteBuf, MediaChunkPayload> CODEC =
            PacketCodec.of((value, buf) -> {
                buf.writeString(value.assetId(), 64);
                buf.writeString(value.sha256(), 64);
                buf.writeVarInt(value.index());
                buf.writeVarInt(value.total());
                buf.writeLong(value.totalBytes());
                buf.writeByteArray(value.data());
            }, buf -> new MediaChunkPayload(buf.readString(64), buf.readString(64),
                    buf.readVarInt(), buf.readVarInt(), buf.readLong(),
                    buf.readByteArray(MAX_CHUNK_BYTES)));
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
