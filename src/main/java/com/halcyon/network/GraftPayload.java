package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: whoever has something sewn into them wants it to do what it does. rude: or only to say what they think. */
public record GraftPayload(boolean rude) implements CustomPacketPayload {
    public static final Type<GraftPayload> TYPE = new Type<>(Halcyon.id("graft"));
    public static final StreamCodec<ByteBuf, GraftPayload> CODEC = net.minecraft.network.codec.ByteBufCodecs.BOOL.map(GraftPayload::new, GraftPayload::rude);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
