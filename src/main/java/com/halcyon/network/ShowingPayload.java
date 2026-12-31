package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.entity.Showing.Kind;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Server to client: a boss shows itself, or is finished off, see {@link com.halcyon.entity.Showing}. Without a kind, that it was broken off.
 *
 * @param boss  by the number of its entity
 * @param lead  whoever does it, the same way, or -1
 * @param base  where the boss stands in it, and yaw which way it faces
 * @param age   how far it is already
 * @param watch whether this player sees it, or only what it does to those who are in it
 */
public record ShowingPayload(Optional<Kind> kind, int boss, int lead, Vec3 base, float yaw, int age, boolean watch) implements CustomPacketPayload {
    public static final Type<ShowingPayload> TYPE = new Type<>(Halcyon.id("showing"));
    public static final StreamCodec<FriendlyByteBuf, ShowingPayload> CODEC = StreamCodec.ofMember(ShowingPayload::write, ShowingPayload::read);

    public static ShowingPayload over(int boss) {
        return new ShowingPayload(Optional.empty(), boss, -1, Vec3.ZERO, 0, 0, false);
    }

    private void write(FriendlyByteBuf to) {
        to.writeOptional(kind, FriendlyByteBuf::writeEnum);
        to.writeVarInt(boss).writeVarInt(lead);
        to.writeVec3(base);
        to.writeFloat(yaw);
        to.writeVarInt(age);
        to.writeBoolean(watch);
    }

    private static ShowingPayload read(FriendlyByteBuf from) {
        return new ShowingPayload(from.readOptional(b -> b.readEnum(Kind.class)), from.readVarInt(), from.readVarInt(), from.readVec3(), from.readFloat(), from.readVarInt(), from.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
