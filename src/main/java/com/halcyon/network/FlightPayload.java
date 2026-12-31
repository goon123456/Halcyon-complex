package com.halcyon.network;

import com.halcyon.Halcyon;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server to client: a plane is on its way over that place, from that way, since that tick. There is no plane in the world, only in the picture: client/AirdropRenderer. */
public record FlightPayload(Vec3 over, float yaw, long since) implements CustomPacketPayload {
    public static final Type<FlightPayload> TYPE = new Type<>(Halcyon.id("flight"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FlightPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeVec3(p.over);
        buf.writeFloat(p.yaw);
        buf.writeLong(p.since);
    }, buf -> new FlightPayload(buf.readVec3(), buf.readFloat(), buf.readLong()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
