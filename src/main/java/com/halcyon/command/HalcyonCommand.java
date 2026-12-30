package com.halcyon.command;

import com.halcyon.infection.Fits;
import com.halcyon.infection.Infection;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Lifts;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /halcyon infection 0..100, /halcyon fit, /halcyon turn, /halcyon lift and /halcyon lift roof, for testing. */
public final class HalcyonCommand {
    private HalcyonCommand() {}

    /** /halcyon fit cough, cough_blood, vomit or vomit_blood, and then who, if it is not whoever asks. */
    private static LiteralArgumentBuilder<CommandSourceStack> fits() {
        LiteralArgumentBuilder<CommandSourceStack> fit = Commands.literal("fit");
        for (Fits.Fit kind : Fits.Fit.values()) if (kind != Fits.Fit.NONE) fit.then(Commands.literal(kind.name().toLowerCase(Locale.ROOT))
                .executes(c -> fit(c.getSource(), List.of(c.getSource().getPlayerOrException()), kind))
                .then(Commands.argument("players", EntityArgument.players()).executes(c -> fit(c.getSource(), EntityArgument.getPlayers(c, "players"), kind))));
        return fit;
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("halcyon").requires(s -> s.hasPermission(2))
                .then(Commands.literal("infection").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(c -> {
                            int percent = IntegerArgumentType.getInteger(c, "percent");
                            Infection.set(c.getSource().getPlayerOrException(), percent / 100f);
                            c.getSource().sendSuccess(() -> Component.translatable("commands.halcyon.infection", percent), false);
                            return percent;
                        })))
                .then(Commands.literal("turn").executes(c -> turn(c.getSource(), List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> turn(c.getSource(), EntityArgument.getPlayers(c, "players")))))
                .then(fits())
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

    private static int fit(CommandSourceStack source, Collection<ServerPlayer> players, Fits.Fit kind) {
        int done = 0;
        for (ServerPlayer player : players) {
            if (!player.isAlive()) {
                source.sendFailure(Component.translatable("commands.halcyon.dead", player.getDisplayName()));
                continue;
            }
            Fits.begin(player, kind);
            source.sendSuccess(() -> Component.translatable("commands.halcyon.fit." + kind.name().toLowerCase(Locale.ROOT), player.getDisplayName()), true);
            done++;
        }
        return done;
    }

    private static int turn(CommandSourceStack source, Collection<ServerPlayer> players) {
        int done = 0;
        for (ServerPlayer player : players) {
            if (!player.isAlive()) {
                source.sendFailure(Component.translatable("commands.halcyon.dead", player.getDisplayName()));
                continue;
            }
            Infection.turn(player);
            if (player.isAlive()) source.sendFailure(Component.translatable("commands.halcyon.turn.lived", player.getDisplayName())); // a totem, or creative
            else {
                source.sendSuccess(() -> Component.translatable("commands.halcyon.turn", player.getDisplayName()), true);
                done++;
            }
        }
        return done;
    }
}
