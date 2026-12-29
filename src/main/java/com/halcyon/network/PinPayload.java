package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: the hound holding the player down, or -1 when it lets go. */
public record PinPayload(int hound) implements CustomPacketPayload {
    public static final Type<PinPayload> TYPE = new Type<>(Halcyon.id("pin"));
    public static final StreamCodec<ByteBuf, PinPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PinPayload::hound, PinPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
