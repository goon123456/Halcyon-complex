package com.halcyon.network;

import com.halcyon.Halcyon;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Server to client: these run into the lift, see {@link com.halcyon.lift.Rush}.
 *
 * @param who  the numbers of their entities, whoever is first in front
 * @param from where each of them starts, as {@link com.halcyon.lift.Parting} measures it
 */
public record RushPayload(BlockPos middle, Direction facing, List<Integer> who, List<Vec3> from) implements CustomPacketPayload {
    public static final Type<RushPayload> TYPE = new Type<>(Halcyon.id("rush"));
    public static final StreamCodec<FriendlyByteBuf, RushPayload> CODEC = StreamCodec.ofMember(RushPayload::write, RushPayload::read);

    private void write(FriendlyByteBuf to) {
        to.writeBlockPos(middle);
        to.writeEnum(facing);
        to.writeCollection(who, FriendlyByteBuf::writeVarInt);
        to.writeCollection(from, (b, v) -> b.writeVec3(v));
    }

    private static RushPayload read(FriendlyByteBuf from) {
        return new RushPayload(from.readBlockPos(), from.readEnum(Direction.class), from.readList(FriendlyByteBuf::readVarInt), from.readList(b -> b.readVec3()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
