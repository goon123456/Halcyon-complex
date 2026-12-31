package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.entity.Callus;
import com.halcyon.hunt.Noise;
import com.halcyon.lift.Lifts;
import com.halcyon.registry.ModEntities;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What goes on in the maze. Two of the {@link Callus} walk it, each by its own way. Every machine that is put right makes them angrier. With all of them and the fuses the main
 * switch can be thrown, and then the run is on: they come for everybody at once, klaxons lead to the elevator down, and that stands open and waits.
 * The run is not kept when the server stops: whoever was in it finds the power on and the hunters as they were before.
 */
public final class Maze {
    /** The longest a run goes on, and after how long at the latest the hunter turns up on the floor. */
    private static final int LASTS = 4200;
    private static final int PERIOD = 26;
    /** So many of them there are. */
    static final int PAIR = 2;

    private static final class Run {
        final long from;
        /** The elevator has been, and has gone again. */
        boolean gone;
        final Map<UUID, List<Floor.Horn>> ways = new HashMap<>();
        Run(long from) { this.from = from; }
    }
    private static final Map<Annex.Place, Run> RUNS = new HashMap<>();

    private Maze() {}

    static void forget() {
        RUNS.clear();
    }

    @Nullable
    static Annex.Place at(Entity who) {
        Annex.Place place = Annex.place(who.level(), who.blockPosition());
        return place != null && Theme.of(place.floor()).maze() ? place : null;
    }

    /** How angry it is, 0 to 3. */
    public static int anger(Callus it) {
        Annex.Place place = at(it);
        return place == null ? 1 : place.powered() ? 3 : Integer.bitCount(place.done());
    }

    public static boolean raging(Entity who) {
        return !RUNS.isEmpty() && RUNS.containsKey(at(who));
    }

    public static boolean raging(ServerLevel level, BlockPos pos) {
        return !RUNS.isEmpty() && RUNS.containsKey(Annex.place(level, pos));
    }

    /** The other one on the floor. Should there be more than the two, those that nobody sees go. */
    @Nullable
    public static Callus other(Callus it) {
        Annex.Place place = at(it);
        if (place == null) return null;
        List<Callus> all = hunters(place);
        for (int i = PAIR; i < all.size(); i++) if (!seen(place.level(), all.get(i).position())) all.get(i).discard();
        for (Callus one : all) if (one != it && one.isAlive()) return one;
        return null;
    }

    /**
     * The way for the second of them: not the one the first takes, if there is another. On the run it never comes out in front of
     * whoever it is after: nothing gets past it, and the way to the elevator has to stay open.
     */
    public static List<BlockPos> around(Callus who, BlockPos to, Callus other, BlockPos otherTo) {
        Annex.Place place = at(who);
        if (place == null) return List.of();
        Floor floor = place.plan().floors.get(place.floor());
        BlockPos from = place.plan(who.blockPosition()), end = place.plan(to);
        List<BlockPos> straight = floor.route(from, end), taken = floor.route(place.plan(other.blockPosition()), place.plan(otherTo));
        List<BlockPos> best = straight;
        if (straight.size() > 2 && taken.size() > 1) {
            best = floor.route(from, end, taken.subList(0, taken.size() - 1));
            BlockPos way = RUNS.containsKey(place) ? floor.wayDown() : null;
            if (way != null && best.size() > straight.size() + 3) best = straight; // too far round to be of any use
            else if (way != null) {
                int out = floor.route(end, way).size();
                for (int i = 0; i < best.size() - 1; i++) if (floor.route(best.get(i), way).size() < out) {
                    best = straight;
                    break;
                }
            }
        }
        return best.stream().map(place::real).toList();
    }

    /** The hallways between it and somewhere, as places to walk to one after the other. Empty where there are none. */
    public static List<BlockPos> route(Entity who, BlockPos to) {
        Annex.Place place = at(who);
        if (place == null) return List.of();
        return place.plan().floors.get(place.floor()).route(place.plan(who.blockPosition()), place.plan(to)).stream().map(place::real).toList();
    }

    static List<ServerPlayer> players(Annex.Place place) {
        return place.level().getPlayers(p -> p.isAlive() && !p.isSpectator() && place.equals(Annex.place(p.level(), p.blockPosition())));
    }

    private static boolean seen(ServerLevel level, Vec3 at) {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.position().distanceToSqr(at) < 90 * 90)
            for (double up : new double[] {0.4, 1.4, 2.6}) if (level.clip(new ClipContext(p.getEyePosition(), at.add(0, up, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) return true;
        return false;
    }

    /** The two of them, the first always first. */
    private static List<Callus> hunters(Annex.Place place) {
        List<Callus> all = new ArrayList<>(place.level().getEntities(ModEntities.CALLUS.get(), o -> o.isAlive() && place.equals(at(o))));
        all.sort(Comparator.comparingInt(Entity::getId));
        return all;
    }

    /** One of the machines runs again, and can be heard to. */
    static void stir(Annex.Place place, BlockPos at) {
        if (!Theme.of(place.floor()).maze()) return;
        List<Callus> all = hunters(place);
        if (place.level().getDifficulty() != Difficulty.PEACEFUL) for (int i = all.size(); i < PAIR; i++) if (Residents.send(place, players(place)) instanceof Callus came) all.add(came);
        for (Callus it : all) it.stir(Vec3.atBottomCenterOf(at));
        Noise.emit(place.level(), Vec3.atCenterOf(at), 64, null);
        Halcyon.LOGGER.info("MAZE stirred at {}, done {}", at.toShortString(), Integer.bitCount(place.done()));
    }

    /** The main switch. */
    static void thrown(Annex.Place place, Player player) {
        if (!Theme.of(place.floor()).maze()) return;
        ServerLevel level = place.level();
        RUNS.put(place, new Run(level.getGameTime()));
        Floor floor = place.plan().floors.get(place.floor());
        BlockPos way = floor.wayDown();
        if (way != null) { // the way out stands open
            BlockPos at = place.real(way);
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-7, 0, -7), at.offset(7, 3, 7)))
                if (level.isLoaded(p) && level.getBlockEntity(p) instanceof SlidingDoorEntity door && !door.lift()) door.set(true);
        }
        Lifts.get(level.getServer()).summon(level.getServer(), place.id(), place.floor());
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        come(place, floor, way, player, true);
    }

    /** From two places behind them. Those that were there already are only told once. */
    private static void come(Annex.Place place, Floor floor, @Nullable BlockPos way, Player player, boolean first) {
        ServerLevel level = place.level();
        List<Callus> all = hunters(place);
        for (int i = 0; i < PAIR; i++) {
            Callus it = i < all.size() ? all.get(i) : null;
            if (it != null && !first) continue;
            Vec3 behind = way == null ? null : behind(place, floor, way, player, it, all);
            if (it == null) {
                it = ModEntities.CALLUS.get().create(level);
                if (it == null || behind == null) return; // the floor is still loading. It comes a moment later
                it.moveTo(behind.x, behind.y, behind.z, level.random.nextFloat() * 360, 0);
                level.addFreshEntity(it);
                all.add(it);
            } else if (behind != null && it.position().distanceToSqr(player.position()) > 12 * 12 && !seen(level, it.position())) it.teleportTo(behind.x, behind.y, behind.z); // not between them and the way out
            it.rage();
            Halcyon.LOGGER.info("MAZE the power is on, number {} is {} blocks away, and the elevator is {}", i + 1, Math.round(it.position().distanceTo(player.position())), way == null ? "?" : Math.round(Math.sqrt(place.real(way).distSqr(player.blockPosition()))));
        }
    }

    /** Somewhere it can come from that is further from the way out than they are, and not where another one is. */
    @Nullable
    private static Vec3 behind(Annex.Place place, Floor floor, BlockPos way, Player player, @Nullable Callus who, List<Callus> there) {
        BlockPos from = place.plan(player.blockPosition());
        int out = floor.route(from, way).size();
        List<BlockPos> all = new ArrayList<>(floor.crossings());
        all.removeIf(at -> {
            double d = Math.sqrt(at.distSqr(from));
            return d < 18 || d > 70 || !place.level().isPositionEntityTicking(place.real(at)) || seen(place.level(), Vec3.atBottomCenterOf(place.real(at)))
                    || there.stream().anyMatch(o -> o != who && o.position().distanceToSqr(Vec3.atBottomCenterOf(place.real(at))) < 14 * 14);
        });
        BlockPos best = all.stream().min(Comparator.comparingDouble(at -> {
            int to = floor.route(at, from).size(), past = floor.route(at, way).size();
            return Math.abs(to - 6) + (past <= out + 1 ? 40 : 0) + (to == 0 ? 400 : 0);
        })).orElse(null);
        return best == null ? null : Vec3.atBottomCenterOf(place.real(best));
    }

    /** The lift is gone with whoever was in it. Whoever still turns out to be alive goes after it. */
    public static void left(ServerLevel level, BlockPos car) {
        Annex.Place place = Annex.place(level, car);
        Run run = place == null ? null : RUNS.get(place);
        if (run != null) run.gone = true;
    }

    public static List<ServerPlayer> players(ServerLevel level, BlockPos car) {
        Annex.Place place = Annex.place(level, car);
        return place == null ? List.of() : players(place);
    }

    /** Who is on the floor of that lift, but not in it. */
    public static boolean waitsFor(ServerLevel level, BlockPos car, List<ServerPlayer> aboard) {
        Annex.Place place = Annex.place(level, car);
        return place != null && players(place).stream().anyMatch(p -> !aboard.contains(p));
    }

    /** Those on the floor of that lift, the nearest to it first. */
    public static List<Callus> hunters(ServerLevel level, BlockPos car) {
        Annex.Place place = Annex.place(level, car);
        List<Callus> all = place == null ? List.of() : hunters(place);
        if (all.size() > 1) all.sort(Comparator.comparingDouble(it -> it.distanceToSqr(Vec3.atCenterOf(car))));
        return all;
    }

    /** A way for it to the doors of the lift that nobody in the lift sees it take: just outside the room before it. */
    @Nullable
    public static Vec3 outside(ServerLevel level, BlockPos car) {
        Annex.Place place = Annex.place(level, car);
        BlockPos way = place == null ? null : place.plan().floors.get(place.floor()).wayDown();
        if (way == null) return null;
        Vec3 at = Vec3.atBottomCenterOf(place.real(way));
        return seen(level, at) ? null : at;
    }

    static void tick(MinecraftServer server) {
        if (RUNS.isEmpty()) return;
        RUNS.entrySet().removeIf(e -> server.getLevel(e.getKey().level().dimension()) != e.getKey().level() || e.getKey().level().getGameTime() - e.getValue().from > LASTS || e.getValue().gone && players(e.getKey()).isEmpty());
        RUNS.forEach((place, run) -> {
            long now = place.level().getGameTime();
            Floor floor = place.plan().floors.get(place.floor());
            BlockPos way = floor.wayDown();
            if (way == null) return;
            if (run.gone) {
                if (now % 20 == 0) for (ServerPlayer player : players(place)) if (!(player.getVehicle() instanceof Callus)) Lifts.get(server).follow(server, place.id(), player);
                return;
            }
            if (now % 40 == 0) Lifts.get(server).summon(server, place.id(), place.floor());
            List<ServerPlayer> here = players(place);
            if (now % 20 == 0 && !here.isEmpty() && place.level().getDifficulty() != Difficulty.PEACEFUL && hunters(place).size() < PAIR) come(place, floor, way, here.getFirst(), false);
            Set<BlockPos> done = new HashSet<>();
            for (ServerPlayer player : here) {
                if (now % 10 == 0 || !run.ways.containsKey(player.getUUID())) run.ways.put(player.getUUID(), floor.horns(place.plan(player.blockPosition()), way));
                Klaxons.lead(place, run.ways.get(player.getUUID()), now, PERIOD, done);
            }
        });
    }

    /** For checks: the corners between somebody and the seats of the elevator down, one after the other. */
    public static List<Vec3> wayOut(ServerPlayer player) {
        Annex.Place place = at(player);
        BlockPos way = place == null ? null : place.plan().floors.get(place.floor()).wayDown(), car = place == null ? null : place.plan().car(place.floor());
        if (way == null || car == null) return List.of();
        List<Vec3> all = new ArrayList<>();
        BlockPos middle = new BlockPos(Underground.middleX(place.id()) + car.getX(), Underground.LEVEL, Underground.middleZ(place.epoch()) + car.getZ());
        net.minecraft.core.Direction facing = place.plan().carFacing(place.floor());
        List<BlockPos> route = route(player, place.real(way));
        for (BlockPos p : route) all.add(Vec3.atBottomCenterOf(p));
        all.add(Vec3.atBottomCenterOf(middle.relative(facing, 6)));
        all.add(Vec3.atBottomCenterOf(middle));
        return all;
    }

    /** For commands: where it is, and what it is doing. */
    public static int report(ServerPlayer player) {
        Annex.Place place = at(player);
        if (place == null) return 0;
        BlockPos way = place.plan().floors.get(place.floor()).wayDown();
        Halcyon.LOGGER.info("MAZE done {} fuses {} of {} raging {} hunters {} way out {} route {}", Integer.bitCount(place.done()), place.have(), place.needed(), RUNS.containsKey(place),
                hunters(place).stream().map(it -> it.state() + " " + it.blockPosition().toShortString() + " " + Math.round(it.distanceTo(player)) + " away").toList(), way == null ? "-" : place.real(way).toShortString(), way == null ? 0 : route(player, place.real(way)).size());
        for (int i = 0; i < place.plan().things.jobs.size(); i++) if (place.plan().things.jobs.get(i).floor() == place.floor()) Halcyon.LOGGER.info("MAZE task {} is {}", i, place.plan().things.jobs.get(i).kind());
        return 1;
    }
}
