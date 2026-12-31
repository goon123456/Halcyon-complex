package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: which way the gun in the hand points, seen from the eye. Straight ahead is 0, 0, -1. */
public record BarrelPayload(float right, float up, float back) implements CustomPacketPayload {
    public static final Type<BarrelPayload> TYPE = new Type<>(Halcyon.id("barrel"));
    public static final StreamCodec<ByteBuf, BarrelPayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, BarrelPayload::right, ByteBufCodecs.FLOAT, BarrelPayload::up,
            ByteBufCodecs.FLOAT, BarrelPayload::back, BarrelPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
