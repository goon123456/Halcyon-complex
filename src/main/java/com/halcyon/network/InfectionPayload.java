package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: how far the lacquer has spread, 0 to 1. */
public record InfectionPayload(float level) implements CustomPacketPayload {
    public static final Type<InfectionPayload> TYPE = new Type<>(Halcyon.id("infection"));
    public static final StreamCodec<ByteBuf, InfectionPayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, InfectionPayload::level, InfectionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
