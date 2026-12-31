package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: the end of an Annex, and of those who were in it. value: ticks left, or how hard it shakes in hundredths. */
public record AnnexEndPayload(Step step, int value) implements CustomPacketPayload {
    /** COUNT comes every second to those below. FREE and CARRIER are the two last scenes: value is who coughs, and which way they stand. */
    public enum Step { COUNT, QUAKE, BLAST, OVER, FREE, CARRIER, /** The walls have them, at the end of the week. */ PRESS, /** Somebody in there with them, value is the number of their entity. */ TURNS }

    public static final Type<AnnexEndPayload> TYPE = new Type<>(Halcyon.id("annex_end"));
    public static final StreamCodec<ByteBuf, AnnexEndPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Step.values()[Math.floorMod(i, Step.values().length)], Step::ordinal), AnnexEndPayload::step,
            ByteBufCodecs.VAR_INT, AnnexEndPayload::value, AnnexEndPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
