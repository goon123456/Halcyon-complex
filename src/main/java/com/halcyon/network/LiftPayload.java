package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: what the lift this player stands in is doing now. CLOSE, RELIEF, SLAM and POUND are the end of the run through the maze. */
public record LiftPayload(Step step) implements CustomPacketPayload {
    public enum Step { RIDE, DARK, LIGHT, HIT, STOP, CLOSE, RELIEF, SLAM, POUND }

    public static final Type<LiftPayload> TYPE = new Type<>(Halcyon.id("lift"));
    public static final StreamCodec<ByteBuf, LiftPayload> CODEC = ByteBufCodecs.VAR_INT.map(i -> new LiftPayload(Step.values()[Math.floorMod(i, Step.values().length)]), p -> p.step.ordinal());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
