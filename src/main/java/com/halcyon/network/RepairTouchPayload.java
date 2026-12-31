package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: which part of a machine they touched, and what they did with it. */
public record RepairTouchPayload(BlockPos at, int part, int value) implements CustomPacketPayload {
    public static final Type<RepairTouchPayload> TYPE = new Type<>(Halcyon.id("repair_touch"));
    public static final StreamCodec<ByteBuf, RepairTouchPayload> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, RepairTouchPayload::at, ByteBufCodecs.VAR_INT, RepairTouchPayload::part, ByteBufCodecs.VAR_INT, RepairTouchPayload::value, RepairTouchPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
