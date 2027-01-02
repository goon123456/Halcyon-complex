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

/** /halcyon infection 0..100, /halcyon fit, /halcyon turn, /halcyon lift and /halcyon lift roof, for testing. /testkit is the same as /halcyon testkit. */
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

    /** /halcyon arm take: puts the arm in a jar right there. /halcyon arm give: they have both again. */
    private static LiteralArgumentBuilder<CommandSourceStack> arm() {
        LiteralArgumentBuilder<CommandSourceStack> arm = Commands.literal("arm");
        for (boolean take : new boolean[] {true, false}) arm.then(Commands.literal(take ? "take" : "give")
                .executes(c -> arm(c.getSource(), List.of(c.getSource().getPlayerOrException()), take))
                .then(Commands.argument("players", EntityArgument.players()).executes(c -> arm(c.getSource(), EntityArgument.getPlayers(c, "players"), take))));
        return arm;
    }

    private static int tools(CommandSourceStack source, ServerPlayer to) {
        com.halcyon.surgeon.Tools.give(to);
        source.sendSuccess(() -> Component.translatable("commands.halcyon.tools", to.getDisplayName()), false);
        return 1;
    }

    /** Undoes everything that those tools do. */
    private static int mend(CommandSourceStack source, Collection<ServerPlayer> players) {
        players.forEach(com.halcyon.surgeon.Tools::mend);
        source.sendSuccess(() -> Component.translatable("commands.halcyon.mend", players.size()), false);
        return players.size();
    }

    private static int arm(CommandSourceStack source, Collection<ServerPlayer> players, boolean take) {
        int n = 0;
        for (ServerPlayer p : players) {
            if (com.halcyon.limb.Arms.lost(p) == take) continue;
            n++;
            if (take) com.halcyon.limb.ArmJar.put(p.serverLevel(), p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(1.6)), 180 - p.getYRot(), com.halcyon.limb.Arms.take(p));
            else com.halcyon.limb.Arms.give(p);
        }
        int done = n;
        source.sendSuccess(() -> Component.translatable(take ? "commands.halcyon.arm.taken" : "commands.halcyon.arm.given", done), false);
        return n;
    }

    /** /halcyon graft KIND: puts it in without a table, "none" takes it out. "use" does what its key does. */
    private static LiteralArgumentBuilder<CommandSourceStack> graft() {
        LiteralArgumentBuilder<CommandSourceStack> graft = Commands.literal("graft").then(Commands.literal("use").executes(c -> com.halcyon.graft.Grafts.act(c.getSource().getPlayerOrException()) ? 1 : 0));
        for (com.halcyon.graft.Graft kind : com.halcyon.graft.Graft.values()) graft.then(Commands.literal(kind.id()).executes(c -> {
            com.halcyon.graft.Grafts.set(c.getSource().getPlayerOrException(), kind);
            return 1;
        }));
        return graft;
    }

    /** /halcyon airdrop: a plane, now, and the crate where it might come down by itself. /halcyon airdrop here: some way ahead. /halcyon airdrop loot N: what that many of them hold. */
    private static LiteralArgumentBuilder<CommandSourceStack> airdrop() {
        return Commands.literal("airdrop").executes(c -> airdrop(c.getSource(), false))
                .then(Commands.literal("here").executes(c -> airdrop(c.getSource(), true)))
                .then(Commands.literal("loot").then(Commands.argument("many", IntegerArgumentType.integer(1, 10000)).executes(c -> {
                    int many = IntegerArgumentType.getInteger(c, "many");
                    java.util.Map<String, Integer> all = new java.util.TreeMap<>();
                    int things = 0, most = 0;
                    for (int i = 0; i < many; i++) {
                        List<net.minecraft.world.item.ItemStack> in = com.halcyon.facility.Airdrops.loot(c.getSource().getLevel(), c.getSource().getPosition(), c.getSource().getPlayer());
                        things += in.size();
                        most = Math.max(most, in.size());
                        for (var s : in) all.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
                    }
                    com.halcyon.Halcyon.LOGGER.info("AIRDROP loot of {}: {} things each, {} at most, {}", many, things / (float) many, most, all);
                    return things / many;
                })));
    }

    private static int airdrop(CommandSourceStack source, boolean here) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = source.getPlayerOrException();
        net.minecraft.world.phys.Vec3 ahead = p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(14));
        BlockPos at = here ? p.serverLevel().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, BlockPos.containing(ahead)) : com.halcyon.facility.Airdrops.spot(p.serverLevel(), p.blockPosition(), 44, 92, false);
        if (at == null) {
            source.sendFailure(Component.translatable("commands.halcyon.airdrop.nowhere"));
            return 0;
        }
        com.halcyon.facility.Airdrops.send(p.serverLevel(), at);
        source.sendSuccess(() -> Component.translatable("commands.halcyon.airdrop.sent", at.toShortString()), false);
        return 1;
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
        if (infected) com.halcyon.lift.Turning.begin(source.getPlayerOrException());
        else com.halcyon.lift.Escape.begin(source.getPlayerOrException().serverLevel().getPlayers(p -> p.isAlive() && !p.isSpectator()));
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
        event.getDispatcher().register(Commands.literal("reactor").then(Commands.literal("yes").executes(c -> com.halcyon.facility.Ruin.answer(c.getSource().getPlayerOrException(), true) ? 1 : 0)) // for everybody
                .then(Commands.literal("no").executes(c -> com.halcyon.facility.Ruin.answer(c.getSource().getPlayerOrException(), false) ? 1 : 0)));
        event.getDispatcher().register(testkit().requires(s -> s.hasPermission(2)));
        event.getDispatcher().register(Commands.literal("surgery").requires(s -> s.hasPermission(2)) // the floor of whoever plays the surgeon
                .then(Commands.literal("open").executes(c -> practice(c.getSource(), com.halcyon.lift.Practice::open)))
                .then(Commands.literal("close").executes(c -> practice(c.getSource(), com.halcyon.lift.Practice::close)))
                .then(Commands.literal("admit").executes(c -> practice(c.getSource(), com.halcyon.lift.Practice::admit)))
                .then(Commands.literal("go").executes(c -> practice(c.getSource(), com.halcyon.lift.Practice::go))));
        event.getDispatcher().register(Commands.literal("halcyon").requires(s -> s.hasPermission(2))
                .then(testkit())
                .then(Commands.literal("infection").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(c -> {
                            int percent = IntegerArgumentType.getInteger(c, "percent");
                            Infection.set(c.getSource().getPlayerOrException(), percent / 100f);
                            c.getSource().sendSuccess(() -> Component.translatable("commands.halcyon.infection", percent), false);
                            return percent;
                        })))
                .then(airdrop())
                .then(Commands.literal("outfit").executes(c -> outfit(c.getSource(), List.of(c.getSource().getPlayerOrException()))) // the mad surgeon's, see item/SurgeonOutfit.java
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> outfit(c.getSource(), EntityArgument.getPlayers(c, "players")))))
                .then(Commands.literal("turn").executes(c -> turn(c.getSource(), List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> turn(c.getSource(), EntityArgument.getPlayers(c, "players")))))
                .then(Commands.literal("nest").executes(c -> { // the Brood Mother and her prisoners, round whoever asks
                    var p = c.getSource().getPlayerOrException();
                    return com.halcyon.entity.BroodMother.nest(c.getSource().getLevel(), p.blockPosition(), p.getYRot()) == null ? 0 : 1;
                }))
                .then(Commands.literal("litter").executes(c -> { // the boss of the kennels
                    var p = c.getSource().getPlayerOrException();
                    return com.halcyon.entity.Litter.keep(c.getSource().getLevel(), net.minecraft.core.BlockPos.containing(p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(9))), p.getYRot() + 180) == null ? 0 : 1;
                }).then(Commands.literal("tear").executes(c -> {
                    int n = 0;
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Litter.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) if (m.tear()) n++;
                    return n;
                })).then(Commands.literal("man").executes(c -> { // without the one who tells them what to do
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Litter.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) m.silence();
                    return 1;
                })))
                .then(Commands.literal("molt").executes(c -> { // the boss of the containment floor
                    var p = c.getSource().getPlayerOrException();
                    return com.halcyon.entity.Molt.keep(c.getSource().getLevel(), net.minecraft.core.BlockPos.containing(p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(6))), p.getYRot() + 180) == null ? 0 : 1;
                }).then(Commands.literal("split").executes(c -> {
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Molt.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) m.split();
                    return 1;
                })).then(Commands.literal("show").executes(c -> { // as if somebody had just come in
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Molt.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) if (m.show()) return 1;
                    return 0;
                })).then(Commands.literal("hide").executes(c -> {
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Molt.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) if (m.goHide()) return 1;
                    return 0;
                })))
                .then(Commands.literal("ward").executes(c -> { // the boss of the infirmary, a little way off
                    var p = c.getSource().getPlayerOrException();
                    return com.halcyon.entity.Ward.keep(c.getSource().getLevel(), net.minecraft.core.BlockPos.containing(p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(7))), p.getYRot() + 180) == null ? 0 : 1;
                }).then(Commands.literal("tear").executes(c -> {
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Ward.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) if (m.tear()) return 1;
                    return 0;
                })))
                .then(Commands.literal("long_man").executes(c -> { // the boss of the coolant plant, in whatever main is nearest
                    var p = c.getSource().getPlayerOrException();
                    var level = c.getSource().getLevel();
                    var main = net.minecraft.core.BlockPos.findClosestMatch(p.blockPosition(), 24, 10, b -> level.getBlockState(b).getBlock() instanceof com.halcyon.deco.Mains.Length);
                    return main.isEmpty() || com.halcyon.entity.LongMan.keep(level, main.get()) == null ? 0 : 1;
                }).then(Commands.literal("flood").executes(c -> { // everything somebody would have to do, but not the shot
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.LongMan.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) if (m.drown(c.getSource().getPlayerOrException())) return 1;
                    return 0;
                })).then(Commands.literal("break").executes(c -> { // the next stretch of him
                    for (var m : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.LongMan.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(64))) if (m.snap()) return 1;
                    return 0;
                })))
                .then(Commands.literal("paunch").executes(c -> { // the boss of the Core, in front of whoever asks
                    var p = c.getSource().getPlayerOrException();
                    return com.halcyon.entity.Paunch.keep(c.getSource().getLevel(), p.blockPosition().relative(p.getDirection(), 10), p.getDirection().getOpposite().toYRot()) == null ? 0 : 1;
                }).then(Commands.literal("tear").executes(c -> { // the next of its sacs
                    for (var p : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Paunch.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(40), com.halcyon.entity.Paunch::isAlive))
                        for (int i = 0; i < com.halcyon.entity.Paunch.SACS.length; i++) if (!p.open(i)) { p.burst(i); return 1; }
                    return 0;
                })).then(Commands.literal("pit").executes(c -> { // six of the small ones, down where they have to climb out of
                    for (var p : c.getSource().getLevel().getEntitiesOfClass(com.halcyon.entity.Paunch.class, c.getSource().getPlayerOrException().getBoundingBox().inflate(40), com.halcyon.entity.Paunch::isAlive)) p.pit();
                    return 1;
                })))
                .then(Commands.literal("cast").executes(c -> { // the boss of the Foundry, in front of whoever asks
                    var p = c.getSource().getPlayerOrException();
                    return com.halcyon.entity.Cast.keep(c.getSource().getLevel(), p.blockPosition().relative(p.getDirection(), 8), p.getDirection().getOpposite().toYRot()) == null ? 0 : 1;
                }))
                .then(com.halcyon.facility.Trials.command())
                .then(Commands.literal("maze").executes(c -> com.halcyon.facility.Maze.report(c.getSource().getPlayerOrException())))
                .then(fits())
                .then(Commands.literal("down").executes(c -> down(List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> down(EntityArgument.getPlayers(c, "players")))))
                .then(Commands.literal("up").executes(c -> up(List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> up(EntityArgument.getPlayers(c, "players")))))
                .then(Commands.literal("eggs").then(Commands.argument("seconds", IntegerArgumentType.integer(0, 300)).executes(c -> { // lays them, or takes them out again
                    int seconds = IntegerArgumentType.getInteger(c, "seconds");
                    if (seconds == 0) com.halcyon.hunt.Clutch.end(c.getSource().getPlayerOrException());
                    else com.halcyon.hunt.Clutch.set(c.getSource().getPlayerOrException(), seconds * 20L);
                    return 1;
                })))
                .then(graft())
                .then(Commands.literal("webs").then(Commands.argument("room", com.mojang.brigadier.arguments.StringArgumentType.word()).then(Commands.argument("percent", IntegerArgumentType.integer(0, 100)).executes(c -> { // a room as the Weavers have it
                    CommandSourceStack source = c.getSource();
                    Pieces.webbed(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "room"), source.getLevel().random.nextLong(), IntegerArgumentType.getInteger(c, "percent") / 100f)
                            .place(source.getLevel(), BlockPos.containing(source.getPosition()).offset(2, 0, 2), Rotation.NONE, true);
                    return 1;
                }))))
                .then(arm())
                .then(Commands.literal("tools").executes(c -> tools(c.getSource(), c.getSource().getPlayerOrException())) // the mad surgeon's
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> tools(c.getSource(), EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("mend").executes(c -> mend(c.getSource(), List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> mend(c.getSource(), EntityArgument.getPlayers(c, "players")))))
                .then(pieces())
                .then(repairs())
                .then(Commands.literal("blood_type").then(Commands.argument("kind", IntegerArgumentType.integer(0, 7)).executes(c -> { com.halcyon.donor.BloodType.set(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "kind")); return 1; }))) // see donor/BloodType.java
                .then(Commands.literal("puzzle") // the puzzles as big as a room, see puzzle/PuzzleEntity.java
                        .then(Commands.literal("auto").then(Commands.argument("how", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> { String how = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "how"); com.halcyon.puzzle.PuzzleEntity.auto = how.equals("off") ? "" : how; return 1; })))
                        .then(Commands.literal("at").then(Commands.argument("where", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> com.halcyon.puzzle.PuzzleEntity.go(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "where")))))
                        .then(Commands.literal("rooms").then(Commands.argument("many", IntegerArgumentType.integer(1)).executes(c -> { com.halcyon.Halcyon.LOGGER.info("CHECK {}", com.halcyon.facility.PuzzleRooms.tryOut(IntegerArgumentType.getInteger(c, "many"))); return 1; }))))
                .then(Commands.literal("annex") // checks for the layouts: walks through many of them, or writes one down to draw a map of
                        .then(Commands.literal("test").then(Commands.argument("layouts", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Walk.test(IntegerArgumentType.getInteger(c, "layouts")))))
                        .then(Commands.literal("loot").then(Commands.argument("layouts", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Walk.loot(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "layouts")))))
                        .then(Commands.literal("race").then(Commands.argument("layouts", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Walk.race(IntegerArgumentType.getInteger(c, "layouts")))))
                        .then(Commands.literal("go").then(Commands.argument("room", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> com.halcyon.facility.Walk.visit(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "room"), 0))
                                .then(Commands.argument("which", IntegerArgumentType.integer(0)).executes(c -> com.halcyon.facility.Walk.visit(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "room"), IntegerArgumentType.getInteger(c, "which"))))))
                        .then(Commands.literal("bone").executes(c -> { // a doorway grown shut, two blocks ahead, facing whoever asks
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            com.halcyon.deco.BoneDoor.grow(player.level(), player.blockPosition().relative(player.getDirection(), 2), player.getDirection().getOpposite());
                            return 1;
                        }))
                        .then(Commands.literal("heal").executes(c -> com.halcyon.facility.Alive.force(c.getSource().getPlayerOrException(), 60)) // the hallway ahead closes
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 600)).executes(c -> com.halcyon.facility.Alive.force(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "seconds")))))
                        .then(Commands.literal("klaxons").then(Commands.argument("seconds", IntegerArgumentType.integer(0)).executes(c -> com.halcyon.facility.Klaxons.ring(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "seconds"))))
                                .then(Commands.literal("test").then(Commands.argument("layouts", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Klaxons.test(IntegerArgumentType.getInteger(c, "layouts"))))))
                        .then(Commands.literal("send").executes(c -> com.halcyon.facility.Annex.send(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("power").executes(c -> com.halcyon.facility.Annex.restore(c.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.literal("lamps").executes(c -> com.halcyon.facility.Lockdown.lamps(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("blackout").executes(c -> com.halcyon.facility.Lockdown.force(c.getSource().getPlayerOrException(), false)))
                        .then(Commands.literal("lockdown").executes(c -> com.halcyon.facility.Lockdown.force(c.getSource().getPlayerOrException(), true))
                                .then(Commands.literal("go").then(Commands.argument("shutter", IntegerArgumentType.integer(0)).executes(c -> com.halcyon.facility.Lockdown.go(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "shutter"), false))
                                        .then(Commands.literal("outside").executes(c -> com.halcyon.facility.Lockdown.go(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "shutter"), true)))))
                                .then(Commands.literal("test").then(Commands.argument("layouts", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Walk.seals(IntegerArgumentType.getInteger(c, "layouts"))))))
                        .then(Commands.literal("new").executes(c -> {
                            Lifts.get(c.getSource().getServer()).renew();
                            c.getSource().sendSuccess(() -> Component.translatable("halcyon.annex.new"), false);
                            return 1;
                        }))
                        .then(Commands.literal("days").then(Commands.argument("days", IntegerArgumentType.integer(1, 400)).executes(c -> { // puts the layouts' clock forward
                            Lifts.ahead(IntegerArgumentType.getInteger(c, "days"));
                            com.halcyon.Halcyon.LOGGER.info("CHECK week {}", Lifts.week(Lifts.now()));
                            return 1;
                        })))
                        .then(Commands.literal("crush").then(Commands.argument("seconds", IntegerArgumentType.integer(0, 1800)).executes(c -> { // the walls come this soon
                            for (int id = 0; Lifts.get(c.getSource().getServer()).purge(id) != null; id++) Lifts.get(c.getSource().getServer()).purge(id).hurry(IntegerArgumentType.getInteger(c, "seconds"));
                            return 1;
                        })))
                        .then(Commands.literal("clean").executes(c -> { // what the server does as it starts: old layouts off the disk
                            c.getSource().getServer().saveEverything(true, true, false);
                            int files = Lifts.clean(c.getSource().getServer());
                            com.halcyon.Halcyon.LOGGER.info("CHECK cleaned {} files", files);
                            return files;
                        }))
                        .then(Commands.literal("map").executes(c -> com.halcyon.facility.Walk.map(c.getSource()))))
                .then(Commands.literal("points").then(Commands.argument("points", IntegerArgumentType.integer(0)).executes(c -> { // for the Quartermaster
                    int points = IntegerArgumentType.getInteger(c, "points");
                    c.getSource().getPlayerOrException().setData(com.halcyon.registry.ModAttachments.POINTS, points);
                    c.getSource().sendSuccess(() -> Component.translatable("commands.halcyon.points", points), false);
                    return points;
                })))
                .then(Commands.literal("guns").executes(c -> com.halcyon.trade.Gear.list(c.getSource().registryAccess()))
                        .then(Commands.literal("burst").then(Commands.argument("hits", IntegerArgumentType.integer(1, 100000)).then(Commands.argument("damage", IntegerArgumentType.integer(1)).executes(c ->
                                com.halcyon.hunt.Firepower.burst(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "hits"), IntegerArgumentType.getInteger(c, "damage")))))))
                .then(Commands.literal("merchant").executes(c -> merchant(c.getSource(), 50)).then(Commands.argument("depth", IntegerArgumentType.integer(0, 100)).executes(c -> merchant(c.getSource(), IntegerArgumentType.getInteger(c, "depth")))))
                .then(ending())
                .then(Commands.literal("brain").executes(c -> com.halcyon.facility.Director.report(c.getSource().getPlayerOrException(), "")) // what the director makes of you, in the log
                        .then(Commands.literal("push").executes(c -> com.halcyon.facility.Director.report(c.getSource().getPlayerOrException(), "push")))
                        .then(Commands.literal("pass").executes(c -> com.halcyon.facility.Director.report(c.getSource().getPlayerOrException(), "pass"))))
                .then(Commands.literal("surface").executes(c -> { // the whole site, its gate a little ahead to the south
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    if (Lift.below(player.serverLevel())) return 0;
                    com.halcyon.facility.Surface.stand(player.serverLevel(), player.blockPosition().offset(-60, 0, 6));
                    return 1;
                }).then(Commands.literal("test").then(Commands.argument("many", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Surface.test(IntegerArgumentType.getInteger(c, "many")))))
                        .then(Commands.literal("to").executes(c -> com.halcyon.facility.Surface.to(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("count").then(Commands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.word()).then(Commands.argument("across", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Surface.count(c.getSource().getLevel(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name"), IntegerArgumentType.getInteger(c, "across"))))))
                        .then(Commands.literal("near").then(Commands.argument("many", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.Surface.near(c.getSource().getLevel(), IntegerArgumentType.getInteger(c, "many")))))
                        .then(Commands.literal("go").then(Commands.argument("where", com.mojang.brigadier.arguments.StringArgumentType.word()).then(Commands.argument("which", IntegerArgumentType.integer(0)).executes(c -> com.halcyon.facility.Surface.visit(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "where"), IntegerArgumentType.getInteger(c, "which")))))))
                .then(Commands.literal("ruin").then(Commands.literal("test").then(Commands.argument("many", IntegerArgumentType.integer(1)).executes(c -> 1 + com.halcyon.facility.Ruins.test(IntegerArgumentType.getInteger(c, "many")))))
                        .then(Commands.literal("near").then(Commands.argument("many", IntegerArgumentType.integer(1)).executes(c -> com.halcyon.facility.RuinStructure.near(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "many")))))
                        .then(Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word()).suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(java.util.List.of("truck", "hospital", "shaft", "roadblock", "pit"), b))
                                .executes(c -> com.halcyon.facility.RuinStructure.stand(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "kind")))))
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
                        })).then(Commands.literal("part").then(Commands.argument("how", com.mojang.brigadier.arguments.StringArgumentType.word()).suggests((c, b) -> {
                            for (var kind : com.halcyon.lift.Parting.Kind.values()) b.suggest(kind.name().toLowerCase(java.util.Locale.ROOT));
                            return b.buildFuture();
                        }).executes(c -> { // what happens at the doors the next time
                            try {
                                String[] how = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "how").split("_", 2); // "taken_weaver": by one of those
                                Lifts.get(c.getSource().getServer()).partNext(com.halcyon.lift.Parting.Kind.valueOf(how[0].toUpperCase(java.util.Locale.ROOT)), how.length > 1 ? how[1] : "");
                            } catch (IllegalArgumentException e) {
                                return 0;
                            }
                            return 1;
                        }))).then(Commands.literal("stray").executes(c -> { // the next ride stops where there is no stop
                            Lifts.get(c.getSource().getServer()).strayNext();
                            com.halcyon.Halcyon.LOGGER.info("CHECK the next ride strays");
                            return 1;
                        }))));
    }

    private static int practice(CommandSourceStack source, java.util.function.Function<ServerPlayer, com.halcyon.lift.Practice.Answer> what) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        com.halcyon.lift.Practice.Answer answer = what.apply(source.getPlayerOrException());
        if (answer.good()) source.sendSuccess(answer::text, false);
        else source.sendFailure(answer.text());
        return answer.good() ? 1 : 0;
    }

    /** testkit, and then who, if it is not whoever asks. */
    private static int outfit(CommandSourceStack source, Collection<ServerPlayer> players) {
        int done = 0;
        for (ServerPlayer player : players) {
            if (!player.isAlive()) {
                source.sendFailure(Component.translatable("commands.halcyon.dead", player.getDisplayName()));
                continue;
            }
            com.halcyon.item.SurgeonOutfit.wear(player);
            source.sendSuccess(() -> Component.translatable("commands.halcyon.outfit", player.getDisplayName()), true);
            done++;
        }
        return done;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> testkit() {
        return Commands.literal("testkit").executes(c -> testkit(c.getSource(), List.of(c.getSource().getPlayerOrException())))
                .then(Commands.argument("players", EntityArgument.players()).executes(c -> testkit(c.getSource(), EntityArgument.getPlayers(c, "players"))));
    }

    private static int testkit(CommandSourceStack source, Collection<ServerPlayer> players) {
        int done = 0;
        for (ServerPlayer player : players) {
            if (!player.isAlive()) {
                source.sendFailure(Component.translatable("commands.halcyon.dead", player.getDisplayName()));
                continue;
            }
            List<String> missing = TestKit.give(player);
            source.sendSuccess(() -> Component.translatable("commands.halcyon.testkit", player.getDisplayName()), true);
            if (!missing.isEmpty()) source.sendSuccess(() -> Component.translatable("commands.halcyon.testkit.missing", String.join(", ", missing)), false);
            done++;
        }
        return done;
    }

    /** /halcyon merchant [DEPTH]: three blocks ahead, looking back at whoever asks. The depth is in percent, 0 for the top floor. */
    private static int merchant(CommandSourceStack source, int depth) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        for (var dead : player.serverLevel().getEntitiesOfClass(com.halcyon.entity.Quartermaster.class, player.getBoundingBox().inflate(8), q -> !q.isAlive())) dead.discard(); // no other command reaches what is left of one
        com.halcyon.entity.Quartermaster.keep(player.serverLevel(), player.blockPosition().relative(player.getDirection(), 3), player.getDirection().getOpposite(), depth / 100f);
        return 1;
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

    /** As if something had left them for dead, whether anybody is near or not. */
    private static int down(java.util.Collection<net.minecraft.server.level.ServerPlayer> who) {
        who.forEach(com.halcyon.hunt.Down::go);
        return who.size();
    }

    private static int up(java.util.Collection<net.minecraft.server.level.ServerPlayer> who) {
        who.stream().filter(com.halcyon.hunt.Down::is).forEach(p -> com.halcyon.hunt.Down.end(p, 20));
        return who.size();
    }
}
