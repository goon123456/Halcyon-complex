package com.halcyon.network;

import com.halcyon.Halcyon;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: how much running is left, 0 to 1, and whether the player is too out of breath to run at all. */
public record StaminaPayload(float left, boolean winded) implements CustomPacketPayload {
    public static final Type<StaminaPayload> TYPE = new Type<>(Halcyon.id("stamina"));
    public static final StreamCodec<ByteBuf, StaminaPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, StaminaPayload::left, ByteBufCodecs.BOOL, StaminaPayload::winded, StaminaPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
