package com.halcyon.network;

import com.halcyon.Halcyon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server to client: a hole in the building. It closes by itself. */
public record WoundPayload(Vec3 at, float size) implements CustomPacketPayload {
    public static final Type<WoundPayload> TYPE = new Type<>(Halcyon.id("wound"));
    public static final StreamCodec<FriendlyByteBuf, WoundPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeVec3(p.at);
        b.writeFloat(p.size);
    }, b -> new WoundPayload(b.readVec3(), b.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
