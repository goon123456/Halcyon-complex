package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: buy the offer with that number, or sell the scrap in that slot, or all of it with slot -1. */
public record DealPayload(int merchant, boolean buy, int stock, int which) implements CustomPacketPayload {
    public static final Type<DealPayload> TYPE = new Type<>(Halcyon.id("deal"));
    public static final StreamCodec<ByteBuf, DealPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, DealPayload::merchant, ByteBufCodecs.BOOL, DealPayload::buy,
            ByteBufCodecs.VAR_INT, DealPayload::stock, ByteBufCodecs.VAR_INT, DealPayload::which, DealPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
