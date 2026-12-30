package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Prompts;
import com.halcyon.repair.Repairs;
import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: how a repair that someone is looking at stands. What the numbers are is written at each kind, in com.halcyon.repair. */
public record RepairPayload(int id, Repairs.Game game, int hard, What what, int[] state) implements CustomPacketPayload {
    public enum What { OPEN, STATE, WRONG, DONE, CLOSE }

    public static final Type<RepairPayload> TYPE = new Type<>(Halcyon.id("repair"));
    private static final StreamCodec<ByteBuf, int[]> NUMBERS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.<ByteBuf, Integer>list(64)).map(l -> l.stream().mapToInt(i -> i).toArray(), a -> Arrays.stream(a).boxed().toList());
    public static final StreamCodec<ByteBuf, RepairPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, RepairPayload::id, Prompts.codec(Repairs.Game.values()), RepairPayload::game,
            ByteBufCodecs.VAR_INT, RepairPayload::hard, Prompts.codec(What.values()), RepairPayload::what, NUMBERS, RepairPayload::state, RepairPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
