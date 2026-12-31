package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: this block is part of the facility and will not come loose, so its game need not pretend it does. */
public record HeldPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<HeldPayload> TYPE = new Type<>(Halcyon.id("held"));
    public static final StreamCodec<ByteBuf, HeldPayload> CODEC = BlockPos.STREAM_CODEC.map(HeldPayload::new, HeldPayload::pos);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
