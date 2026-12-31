package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: what somebody does with a locker to hide in. The place only counts for getting in. */
public record HidePayload(What what, BlockPos at) implements CustomPacketPayload {
    public enum What { IN, OUT, KNOCK, HOLD, BREATHE }

    public static final Type<HidePayload> TYPE = new Type<>(Halcyon.id("hide"));
    public static final StreamCodec<ByteBuf, HidePayload> CODEC = StreamCodec.composite(Prompts.codec(What.values()), HidePayload::what, BlockPos.STREAM_CODEC, HidePayload::at, HidePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
