package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.entity.Seeper;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: one press of the jump key while inside a Seeper. */
public record StrugglePayload() implements CustomPacketPayload {
    public static final Type<StrugglePayload> TYPE = new Type<>(Halcyon.id("struggle"));
    public static final StreamCodec<ByteBuf, StrugglePayload> CODEC = StreamCodec.unit(new StrugglePayload());

    public static void handle(StrugglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.isAlive())
                for (Seeper s : player.serverLevel().getEntitiesOfClass(Seeper.class, player.getBoundingBox().inflate(3))) s.struggle(player);
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
