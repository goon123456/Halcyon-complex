package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: which part of a repair they touched, and what they did with it. */
public record RepairTouchPayload(int id, int part, int value) implements CustomPacketPayload {
    /** Not a part: they stepped away. */
    public static final int LEAVE = 255;
    public static final Type<RepairTouchPayload> TYPE = new Type<>(Halcyon.id("repair_touch"));
    public static final StreamCodec<ByteBuf, RepairTouchPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, RepairTouchPayload::id, ByteBufCodecs.VAR_INT, RepairTouchPayload::part, ByteBufCodecs.VAR_INT, RepairTouchPayload::value, RepairTouchPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
