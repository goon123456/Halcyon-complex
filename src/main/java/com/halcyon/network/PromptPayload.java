package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: press this, now, and stand still for it if freeze says so. From and to are the part of the time that counts, and only matter for a timed press. */
public record PromptPayload(int id, Look look, int ticks, float from, float to, boolean freeze) implements CustomPacketPayload {
    public static final Type<PromptPayload> TYPE = new Type<>(Halcyon.id("prompt"));
    public static final StreamCodec<ByteBuf, PromptPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PromptPayload::id, Look.CODEC, PromptPayload::look,
            ByteBufCodecs.VAR_INT, PromptPayload::ticks, ByteBufCodecs.FLOAT, PromptPayload::from, ByteBufCodecs.FLOAT, PromptPayload::to, ByteBufCodecs.BOOL, PromptPayload::freeze, PromptPayload::new);

    /** What is asked for. The caption is the end of a translation key. */
    public record Look(Prompts.Kind kind, Prompts.Action action, String caption) {
        static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(Prompts.codec(Prompts.Kind.values()), Look::kind,
                Prompts.codec(Prompts.Action.values()), Look::action, ByteBufCodecs.stringUtf8(32), Look::caption, Look::new);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
