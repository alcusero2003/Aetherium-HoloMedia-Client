package com.aetherium.holomedia.client.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server-authored transition message shown by the AETHERIUM client overlay. */
public record TransitionPayload(String message) implements CustomPayload {
    public static final Id<TransitionPayload> ID =
            new Id<>(Identifier.of("aetherium", "holomedia_transition"));
    public static final PacketCodec<RegistryByteBuf, TransitionPayload> CODEC =
            PacketCodec.of((value, buf) -> buf.writeString(value.message(), 256),
                    buf -> new TransitionPayload(buf.readString(256)));
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
