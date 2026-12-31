package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: the end of an Annex, and of those who were in it. value: ticks left, or how hard it shakes in hundredths. */
public record AnnexEndPayload(Step step, int value, BlockPos way) implements CustomPacketPayload {
    /** COUNT comes every second to those below. FREE and CARRIER are the two last scenes. */
    public enum Step { COUNT, QUAKE, BLAST, OVER, FREE, CARRIER, /** The walls have them, at the end of the week. */ PRESS }

    public AnnexEndPayload(Step step, int value) {
        this(step, value, BlockPos.ZERO);
    }

    public static final Type<AnnexEndPayload> TYPE = new Type<>(Halcyon.id("annex_end"));
    public static final StreamCodec<ByteBuf, AnnexEndPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Step.values()[Math.floorMod(i, Step.values().length)], Step::ordinal), AnnexEndPayload::step,
            ByteBufCodecs.VAR_INT, AnnexEndPayload::value, BlockPos.STREAM_CODEC, AnnexEndPayload::way, AnnexEndPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
