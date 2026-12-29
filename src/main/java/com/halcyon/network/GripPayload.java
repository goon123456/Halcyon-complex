package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: how far the player has fought loose, 0 to 1. */
public record GripPayload(float loose) implements CustomPacketPayload {
    public static final Type<GripPayload> TYPE = new Type<>(Halcyon.id("grip"));
    public static final StreamCodec<ByteBuf, GripPayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, GripPayload::loose, GripPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
