package com.halcyon.blood;

import com.halcyon.Halcyon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server to client: something has just been opened up. Everything after that is worked out by each client. */
public record BloodPayload(int entity, Vec3 at, Vec3 dir, float amount, Blood.Kind kind, Blood.Style style) implements CustomPacketPayload {
    public static final Type<BloodPayload> TYPE = new Type<>(Halcyon.id("blood"));
    public static final StreamCodec<FriendlyByteBuf, BloodPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.entity);
        b.writeVec3(p.at);
        b.writeFloat((float) p.dir.x).writeFloat((float) p.dir.y).writeFloat((float) p.dir.z).writeFloat(p.amount);
        b.writeEnum(p.kind);
        b.writeEnum(p.style);
    }, b -> new BloodPayload(b.readVarInt(), b.readVec3(), new Vec3(b.readFloat(), b.readFloat(), b.readFloat()), b.readFloat(),
            b.readEnum(Blood.Kind.class), b.readEnum(Blood.Style.class)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
