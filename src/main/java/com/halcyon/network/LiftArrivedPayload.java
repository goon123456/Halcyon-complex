package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the other end of the lift is loaded, so the lamps can come back on. */
public record LiftArrivedPayload() implements CustomPacketPayload {
    public static final Type<LiftArrivedPayload> TYPE = new Type<>(Halcyon.id("lift_arrived"));
    public static final StreamCodec<ByteBuf, LiftArrivedPayload> CODEC = StreamCodec.unit(new LiftArrivedPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
