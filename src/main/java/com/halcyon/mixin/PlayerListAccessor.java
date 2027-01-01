package com.halcyon.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Writes down one person. The game itself can only be asked for all of them. */
@Mixin(PlayerList.class)
public interface PlayerListAccessor {
    @Invoker("save")
    void halcyon$save(ServerPlayer player);
}
