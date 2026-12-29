package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: blood in the player's eyes. */
public record GorePayload(float amount) implements CustomPacketPayload {
    public static final Type<GorePayload> TYPE = new Type<>(Halcyon.id("gore"));
    public static final StreamCodec<ByteBuf, GorePayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, GorePayload::amount, GorePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
