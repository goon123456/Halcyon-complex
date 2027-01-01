package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Both ways. To the client: take up the scalpel. To the server: what the hand with the scalpel has done. table: the id of the Surgery. */
public record SurgeryPayload(int table, Act act, float value) implements CustomPacketPayload {
    public enum Act {
        /** Begin, or go on. The server answers with the same. */
        TAKE_UP,
        /** value: how much of the line is open. */
        CUT,
        /** value: which one is in the dish. */
        EGG,
        /** value: which place is closed. */
        STAPLE,
        /** Something has been cut that should not have been. */
        SLIP,
        PUT_DOWN,
        /** value: which artery does not run any more. Only for somebody who is down. */
        CLAMP,
        /** value: where along the line the open part of it begins. They start wherever they like. */
        NICK
    }

    public static final Type<SurgeryPayload> TYPE = new Type<>(Halcyon.id("surgery"));
    public static final StreamCodec<ByteBuf, SurgeryPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SurgeryPayload::table,
            Prompts.codec(Act.values()), SurgeryPayload::act, ByteBufCodecs.FLOAT, SurgeryPayload::value, SurgeryPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
