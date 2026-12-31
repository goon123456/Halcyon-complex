package com.halcyon.network;

import com.halcyon.Halcyon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Server to client: somebody steps into a lift, see {@link com.halcyon.lift.Boarding}.
 *
 * @param who  the number of their entity
 * @param from where they stood, as {@link com.halcyon.lift.Parting} measures it, and to where they will stand
 * @param pass ticks until they can get through the doors, or -1 if it is over before its time
 * @param push whether they press the button first
 */
public record BoardingPayload(int who, BlockPos middle, Direction facing, Vec3 from, Vec3 to, int pass, boolean push) implements CustomPacketPayload {
    public static final Type<BoardingPayload> TYPE = new Type<>(Halcyon.id("boarding"));
    public static final StreamCodec<FriendlyByteBuf, BoardingPayload> CODEC = StreamCodec.ofMember(BoardingPayload::write, BoardingPayload::read);

    private void write(FriendlyByteBuf to) {
        to.writeVarInt(who);
        to.writeBlockPos(middle);
        to.writeEnum(facing);
        to.writeVec3(from);
        to.writeVec3(this.to);
        to.writeVarInt(pass);
        to.writeBoolean(push);
    }

    private static BoardingPayload read(FriendlyByteBuf from) {
        return new BoardingPayload(from.readVarInt(), from.readBlockPos(), from.readEnum(Direction.class), from.readVec3(), from.readVec3(), from.readVarInt(), from.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
