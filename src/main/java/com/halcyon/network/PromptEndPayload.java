package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: a prompt is over, and for this many ticks more they still cannot move. */
public record PromptEndPayload(int id, Prompts.Outcome outcome, int stuck) implements CustomPacketPayload {
    public static final Type<PromptEndPayload> TYPE = new Type<>(Halcyon.id("prompt_end"));
    public static final StreamCodec<ByteBuf, PromptEndPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PromptEndPayload::id,
            Prompts.codec(Prompts.Outcome.values()), PromptEndPayload::outcome, ByteBufCodecs.VAR_INT, PromptEndPayload::stuck, PromptEndPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
