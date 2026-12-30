package com.halcyon.command;

import com.halcyon.infection.Infection;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Lifts;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /halcyon infection 0..100, /halcyon lift and /halcyon lift roof, for testing. */
public final class HalcyonCommand {
    private HalcyonCommand() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("halcyon").requires(s -> s.hasPermission(2))
                .then(Commands.literal("infection").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(c -> {
                            int percent = IntegerArgumentType.getInteger(c, "percent");
                            Infection.set(c.getSource().getPlayerOrException(), percent / 100f);
                            c.getSource().sendSuccess(() -> Component.translatable("commands.halcyon.infection", percent), false);
                            return percent;
                        })))
                .then(Commands.literal("lift").executes(c -> { // in front of whoever asks, with its door towards them
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            Direction ahead = player.getDirection();
                            BlockPos middle = player.blockPosition().relative(ahead, 17);
                            if (player.serverLevel().dimension() == Lift.ANNEX || player.serverLevel().isOutsideBuildHeight(middle.above(6)) || player.serverLevel().isOutsideBuildHeight(middle.below(3))) {
                                c.getSource().sendFailure(Component.translatable("halcyon.lift.room"));
                                return 0;
                            }
                            Lifts.get(c.getSource().getServer()).place(player.serverLevel(), middle, ahead.getOpposite());
                            c.getSource().sendSuccess(() -> Component.translatable("halcyon.lift.placed"), false);
                            return 1;
                        }).then(Commands.literal("roof").executes(c -> {
                            Lifts.get(c.getSource().getServer()).hitNext();
                            c.getSource().sendSuccess(() -> Component.translatable("halcyon.lift.roof"), false);
                            return 1;
                        }))));
    }
}
