package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: whoever has something sewn into them wants it to do what it does. */
public record GraftPayload() implements CustomPacketPayload {
    public static final Type<GraftPayload> TYPE = new Type<>(Halcyon.id("graft"));
    public static final StreamCodec<ByteBuf, GraftPayload> CODEC = StreamCodec.unit(new GraftPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
