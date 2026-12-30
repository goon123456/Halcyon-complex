package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: one key pressed while a prompt is up, and how many ticks the prompt had been on the screen. */
public record PressPayload(int id, Prompts.Action action, float age) implements CustomPacketPayload {
    public static final Type<PressPayload> TYPE = new Type<>(Halcyon.id("press"));
    public static final StreamCodec<ByteBuf, PressPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PressPayload::id,
            Prompts.codec(Prompts.Action.values()), PressPayload::action, ByteBufCodecs.FLOAT, PressPayload::age, PressPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
