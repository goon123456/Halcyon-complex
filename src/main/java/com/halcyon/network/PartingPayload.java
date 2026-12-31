package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.lift.Parting.Kind;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Server to client: what goes on between the leaves of a lift's doors, see {@link com.halcyon.lift.Parting}. Without a kind, that it is over.
 *
 * @param in    whoever is in the car, by the number of their entity, or -1
 * @param out   whoever is not, or -1
 * @param inAt  where the one in the car was, as {@link com.halcyon.lift.Parting} measures it, and outAt the other
 * @param run   ticks until the one outside is at the doors
 * @param back  how far there is room behind them
 * @param limb  whose limbs come through the doors, or out of the dark. Empty for nobody's
 */
public record PartingPayload(Optional<Kind> kind, int in, int out, BlockPos middle, Direction facing, Vec3 inAt, Vec3 outAt, int run, float back, String limb, boolean deadly) implements CustomPacketPayload {
    public static final Type<PartingPayload> TYPE = new Type<>(Halcyon.id("parting"));
    public static final StreamCodec<FriendlyByteBuf, PartingPayload> CODEC = StreamCodec.ofMember(PartingPayload::write, PartingPayload::read);

    public static PartingPayload over(BlockPos middle) {
        return new PartingPayload(Optional.empty(), -1, -1, middle, Direction.NORTH, Vec3.ZERO, Vec3.ZERO, 0, 0, "", false);
    }

    private void write(FriendlyByteBuf to) {
        to.writeOptional(kind, FriendlyByteBuf::writeEnum);
        to.writeVarInt(in).writeVarInt(out);
        to.writeBlockPos(middle);
        to.writeEnum(facing);
        to.writeVec3(inAt);
        to.writeVec3(outAt);
        to.writeVarInt(run).writeFloat(back);
        to.writeUtf(limb);
        to.writeBoolean(deadly);
    }

    private static PartingPayload read(FriendlyByteBuf from) {
        return new PartingPayload(from.readOptional(b -> b.readEnum(Kind.class)), from.readVarInt(), from.readVarInt(), from.readBlockPos(), from.readEnum(Direction.class),
                from.readVec3(), from.readVec3(), from.readVarInt(), from.readFloat(), from.readUtf(), from.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
