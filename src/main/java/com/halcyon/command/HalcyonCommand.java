package com.halcyon.command;

import com.halcyon.facility.Pieces;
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
import net.minecraft.world.level.block.Rotation;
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

    /** /halcyon piece NAME [open] [SEED]: a room or hallway of the facility, its north west corner a little ahead. Open ones have no ceiling. */
    private static LiteralArgumentBuilder<CommandSourceStack> pieces() {
        LiteralArgumentBuilder<CommandSourceStack> piece = Commands.literal("piece");
        for (String name : Pieces.ALL.keySet()) piece.then(Commands.literal(name).executes(c -> piece(c.getSource(), name, true, c.getSource().getLevel().random.nextLong()))
                .then(Commands.argument("seed", IntegerArgumentType.integer()).executes(c -> piece(c.getSource(), name, true, IntegerArgumentType.getInteger(c, "seed"))))
                .then(Commands.literal("open").executes(c -> piece(c.getSource(), name, false, c.getSource().getLevel().random.nextLong()))
                        .then(Commands.argument("seed", IntegerArgumentType.integer()).executes(c -> piece(c.getSource(), name, false, IntegerArgumentType.getInteger(c, "seed"))))));
        return piece;
    }

    private static int piece(CommandSourceStack source, String name, boolean lid, long seed) {
        Pieces.make(name, seed).place(source.getLevel(), BlockPos.containing(source.getPosition()).offset(2, 0, 2), Rotation.NONE, lid);
        source.sendSuccess(() -> Component.translatable("halcyon.piece.placed", name), false);
        return 1;
    }

    /** /halcyon ending overload [SECONDS], now, open (the lift goes down again), and free or infected: only the last scene. */
    private static LiteralArgumentBuilder<CommandSourceStack> ending() {
        return Commands.literal("ending")
                .then(Commands.literal("overload").executes(c -> overload(c.getSource(), 0)).then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600)).executes(c -> overload(c.getSource(), IntegerArgumentType.getInteger(c, "seconds")))))
                .then(Commands.literal("now").executes(c -> {
                    Lifts.get(c.getSource().getServer()).melts().forEach(com.halcyon.lift.Meltdown::hurry);
                    return 1;
                }))
                .then(Commands.literal("open").executes(c -> {
                    Lifts.get(c.getSource().getServer()).melts().forEach(com.halcyon.lift.Meltdown::open);
                    c.getSource().sendSuccess(() -> Component.translatable("commands.halcyon.ending.open"), false);
                    return 1;
                }))
                .then(Commands.literal("free").executes(c -> last(c.getSource(), false)))
                .then(Commands.literal("infected").executes(c -> last(c.getSource(), true)));
    }

    private static int last(CommandSourceStack source, boolean infected) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        com.halcyon.lift.Escape.begin(source.getPlayerOrException(), infected);
        return 1;
    }

    private static int overload(CommandSourceStack source, int seconds) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        int real = com.halcyon.facility.Ruin.begin(source.getPlayerOrException(), seconds);
        if (real <= 0) source.sendFailure(Component.translatable("commands.halcyon.ending.below"));
        else source.sendSuccess(() -> Component.translatable("commands.halcyon.ending.started", real), false);
        return real;
    }

    /** /halcyon repair GAME [0 to 3]: that machine, on the wall they look at or on one of its own. /halcyon repair test N: whether that many of each can be done. */
    private static LiteralArgumentBuilder<CommandSourceStack> repairs() {
        LiteralArgumentBuilder<CommandSourceStack> repair = Commands.literal("repair").then(Commands.literal("test").then(Commands.argument("many", IntegerArgumentType.integer(1, 100000)).executes(c -> com.halcyon.repair.Repairs.test(IntegerArgumentType.getInteger(c, "many")))));
        for (com.halcyon.repair.Repairs.Game game : com.halcyon.repair.Repairs.Game.values()) repair.then(Commands.literal(game.name().toLowerCase(Locale.ROOT)).executes(c -> repair(c.getSource(), game, 1))
                .then(Commands.argument("level", IntegerArgumentType.integer(0, 3)).executes(c -> repair(c.getSource(), game, IntegerArgumentType.getInteger(c, "level")))));
        return repair;
    }

    private static int repair(CommandSourceStack source, com.halcyon.repair.Repairs.Game game, int level) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        net.minecraft.core.Direction facing = player.getDirection().getOpposite();
        net.minecraft.core.BlockPos at = player.blockPosition().above().relative(facing.getOpposite(), 2);
        for (int i = 1; i <= 4; i++) if (!player.serverLevel().getBlockState(player.blockPosition().above().relative(facing.getOpposite(), i)).canBeReplaced()) { // in front of the wall, or in place of the one that hangs there
            boolean hangs = player.serverLevel().getBlockState(player.blockPosition().above().relative(facing.getOpposite(), i)).getBlock() instanceof com.halcyon.repair.RepairPanel;
            at = player.blockPosition().above().relative(facing.getOpposite(), hangs ? i : i - 1);
            break;
        }
        player.serverLevel().setBlock(at, com.halcyon.registry.ModBlocks.REPAIR_PANEL.get().defaultBlockState().setValue(com.halcyon.deco.Prop.FACING, facing), 3);
        com.halcyon.repair.Repairs.start(player.serverLevel(), at, game, level, com.halcyon.repair.Repairs.own(player.serverLevel(), at));
        return 1;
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
                .then(pieces())
                .then(repairs())
                .then(Commands.literal("annex") // checks for the layouts: walks through many of them, or writes one down to draw a map of
                        .then(Commands.literal("test").then(Commands.argument("layouts", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Walk.test(IntegerArgumentType.getInteger(c, "layouts")))))
                        .then(Commands.literal("race").then(Commands.argument("layouts", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Walk.race(IntegerArgumentType.getInteger(c, "layouts")))))
                        .then(Commands.literal("go").then(Commands.argument("room", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> com.halcyon.facility.Walk.visit(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "room"), 0))
                                .then(Commands.argument("which", IntegerArgumentType.integer(0)).executes(c -> com.halcyon.facility.Walk.visit(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "room"), IntegerArgumentType.getInteger(c, "which"))))))
                        .then(Commands.literal("send").executes(c -> com.halcyon.facility.Annex.send(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("power").executes(c -> com.halcyon.facility.Annex.restore(c.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.literal("new").executes(c -> {
                            Lifts.get(c.getSource().getServer()).renew();
                            c.getSource().sendSuccess(() -> Component.translatable("halcyon.annex.new"), false);
                            return 1;
                        }))
                        .then(Commands.literal("map").executes(c -> com.halcyon.facility.Walk.map(c.getSource()))))
                .then(ending())
                .then(Commands.literal("surface").executes(c -> { // the whole site, its gate a little ahead to the south
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    if (Lift.below(player.serverLevel())) return 0;
                    com.halcyon.facility.Surface.stand(player.serverLevel(), player.blockPosition().offset(-60, 0, 6));
                    return 1;
                }).then(Commands.literal("test").then(Commands.argument("many", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Surface.test(IntegerArgumentType.getInteger(c, "many")))))
                        .then(Commands.literal("to").executes(c -> com.halcyon.facility.Surface.to(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("near").then(Commands.argument("many", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Surface.near(c.getSource().getLevel(), IntegerArgumentType.getInteger(c, "many")))))
                        .then(Commands.literal("go").then(Commands.argument("where", com.mojang.brigadier.arguments.StringArgumentType.word()).then(Commands.argument("which", IntegerArgumentType.integer(0)).executes(c -> com.halcyon.facility.Surface.visit(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "where"), IntegerArgumentType.getInteger(c, "which")))))))
                .then(Commands.literal("lift").executes(c -> { // in front of whoever asks, with its door towards them
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            Direction ahead = player.getDirection();
                            BlockPos middle = player.blockPosition().relative(ahead, 17);
                            if (Lift.below(player.serverLevel()) || player.serverLevel().isOutsideBuildHeight(middle.above(6)) || player.serverLevel().isOutsideBuildHeight(middle.below(3))) {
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
