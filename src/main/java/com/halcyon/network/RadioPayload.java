package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the key to talk on the radio went down or up. */
public record RadioPayload(boolean down) implements CustomPacketPayload {
    public static final Type<RadioPayload> TYPE = new Type<>(Halcyon.id("radio"));
    public static final StreamCodec<ByteBuf, RadioPayload> CODEC = ByteBufCodecs.BOOL.map(RadioPayload::new, RadioPayload::down);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
