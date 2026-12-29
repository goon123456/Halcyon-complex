package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client, only near an Echo: how hard the player's heart beats, and how badly a screech has just hurt their ears. */
public record HearingPayload(float pulse, float ringing) implements CustomPacketPayload {
    public static final Type<HearingPayload> TYPE = new Type<>(Halcyon.id("hearing"));
    public static final StreamCodec<ByteBuf, HearingPayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, HearingPayload::pulse,
            ByteBufCodecs.FLOAT, HearingPayload::ringing, HearingPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
