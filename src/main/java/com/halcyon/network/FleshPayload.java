package com.halcyon.network;

import com.halcyon.Halcyon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Server to client: the floor someone has come to is alive, and these are the rooms where it is not. A floor of -1 is none of them. */
public record FleshPayload(int floor, List<BoundingBox> calm) implements CustomPacketPayload {
    public static final Type<FleshPayload> TYPE = new Type<>(Halcyon.id("flesh"));
    public static final StreamCodec<FriendlyByteBuf, FleshPayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.floor + 1);
        b.writeVarInt(p.calm.size());
        for (BoundingBox box : p.calm) b.writeInt(box.minX()).writeInt(box.minZ()).writeInt(box.maxX()).writeInt(box.maxZ());
    }, b -> {
        int floor = b.readVarInt() - 1, many = Math.min(b.readVarInt(), 64);
        List<BoundingBox> calm = new ArrayList<>();
        for (int i = 0; i < many; i++) { int x = b.readInt(), z = b.readInt(); calm.add(new BoundingBox(x, 0, z, b.readInt(), 0, b.readInt())); }
        return new FleshPayload(floor, calm);
    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
