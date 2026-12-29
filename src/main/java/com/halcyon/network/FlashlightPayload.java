package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the flashlight key was pressed. */
public record FlashlightPayload() implements CustomPacketPayload {
    public static final Type<FlashlightPayload> TYPE = new Type<>(Halcyon.id("flashlight"));
    public static final StreamCodec<ByteBuf, FlashlightPayload> CODEC = StreamCodec.unit(new FlashlightPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
