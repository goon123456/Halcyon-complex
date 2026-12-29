package com.halcyon.network;

import com.halcyon.Halcyon;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Seeper;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: one press of the jump key while a Seeper, a Moth or an Echo has you. */
public record StrugglePayload() implements CustomPacketPayload {
    public static final Type<StrugglePayload> TYPE = new Type<>(Halcyon.id("struggle"));
    public static final StreamCodec<ByteBuf, StrugglePayload> CODEC = StreamCodec.unit(new StrugglePayload());

    public static void handle(StrugglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isAlive()) return;
            if (player.getVehicle() instanceof Echo echo) echo.struggle(player);
            for (Seeper s : player.serverLevel().getEntitiesOfClass(Seeper.class, player.getBoundingBox().inflate(3))) s.struggle(player);
            for (Moth m : player.serverLevel().getEntitiesOfClass(Moth.class, player.getBoundingBox().inflate(3))) m.struggle(player);
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
