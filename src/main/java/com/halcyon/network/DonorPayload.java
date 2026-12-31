package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: they put an arm into the machine there, or take it out again. */
public record DonorPayload(BlockPos at, boolean in) implements CustomPacketPayload {
    public static final Type<DonorPayload> TYPE = new Type<>(Halcyon.id("donor"));
    public static final StreamCodec<ByteBuf, DonorPayload> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, DonorPayload::at, ByteBufCodecs.BOOL, DonorPayload::in, DonorPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
