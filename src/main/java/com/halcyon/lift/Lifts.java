package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.facility.Maze;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.facility.Underground;
import com.halcyon.network.LiftPayload;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Every lift of the world, and the rides under way. A lift has two cars that look the same, one at each end. Half way through a ride
 * the lamps fail, and while nobody can see, everyone is put into the other car. The ride only goes on once all of their games have loaded it.
 */
public final class Lifts extends SavedData {
    /** Goes up when the undergrounds are drawn in another way, so that old worlds get a new one and not half of each. */
    private static final int FORM = 10;
    /** The weeks of the real world begin here: Sunday, 0:00, in New York. With each one the way down leads to a new layout, once nobody is left in the old one. */
    private static final java.time.ZoneId ZONE = java.time.ZoneId.of("America/New_York");
    /** Only for trying it out: how far the clock is put forward, in milliseconds. */
    private static long ahead;

    /** The time of the real world, as the layouts count it. */
    public static long now() { return System.currentTimeMillis() + ahead; }

    /** Which week of the real world a time is in. It goes up by one each Sunday at midnight in New York, whatever the clocks there do. */
    public static long week(long millis) {
        java.time.LocalDate day = java.time.Instant.ofEpochMilli(millis).atZone(ZONE).toLocalDate();
        return Math.floorDiv(day.toEpochDay() + 4, 7L); // day 0 was a Thursday
    }

    /** Puts the layouts' clock forward, for trying out what a Sunday does. */
    public static void ahead(int days) { ahead += days * 86_400_000L; }

    /** How the layout under a lift is emptied at the end of the week. Null if there is no such lift. */
    @Nullable
    public Purge purge(int id) { return id >= 0 && id < shafts.size() ? shafts.get(id).purge : null; }

    /** Which of its layouts a lift goes to now. It goes up whenever a new one takes the old one's place, so what was learned about the old one can be dropped. -1 if there is no such lift. */
    public int epoch(int id) { return id >= 0 && id < shafts.size() ? shafts.get(id).epoch : -1; }

    /** When the layout a lift goes to now was first come to, by {@link #now()}. 0 if nobody has been down yet. */
    public long since(int id) { return id >= 0 && id < shafts.size() && shafts.get(id).built ? shafts.get(id).born : 0; }
    private static final int LEG = 100, FADE = 18, LAST_LEG = 90, HIT_AT = 34, HIT_LASTS = 86, GIVE_UP = 700;
    /** How long those whose games are ready sit in the dark for somebody whose game is not, in ticks. */
    private static final int PATIENCE = 160;
    /** However its doors get on, the ride is over this long after it has arrived. */
    private static final int OPENS = 200;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("halcyon_lift", Comparator.comparingLong(ChunkPos::toLong));

    /** How long the doors stand open after somebody has opened them, and after the last one has stepped out. */
    private static final int OPEN = 200, LINGERS = 70;

    static final int TOP = -1, DOWN = 100, NONE = -99;

    enum Phase { IDLE, CLOSING, SHUT, RIDING, DARK, WAITING, ARRIVING, OPENING }

    static final class Shaft {
        final int id;
        final ResourceKey<Level> world;
        final BlockPos top;
        final Direction facing;
        /** Where the car is: {@link #TOP}, the floor it arrived on, or {@link #DOWN} more for the car that leaves that floor. */
        int at = TOP, to = TOP, left = TOP;
        /** The lowest floor anyone has come to in this layout, -1 for none. The car goes straight to any of them. */
        int deepest = -1;
        /** Where the next ride goes, if someone chose. */
        int want = NONE;
        boolean built;
        /** Whether it stands in a building of its own that has to have power first. */
        boolean site;
        /** Which of its undergrounds it goes to, and since when, by the clock of the real world. */
        int epoch;
        long born;
        final List<BlockPos> dents = new ArrayList<>(); // right, 0, forward
        /** How the underground at its other end comes to its end. */
        final Meltdown melt = new Meltdown(this);
        /** And how it is emptied when the week is over. */
        final Purge purge = new Purge(this);
        /** And where it stops now and then although there is no stop. */
        final Stray stray = new Stray(this);
        /** And the one stop that is only there while an operator keeps it. */
        final Practice practice = new Practice(this);

        // only while it moves. A ride that is cut short by the server stopping ends where the car then was
        Phase phase = Phase.IDLE;
        int time, hit; // hit: 0 none, 1 before the lamps fail, 2 after
        boolean ready, dark;
        /** Something was right behind them. The doors shut, they breathe out, and then it is at the doors. */
        boolean chase, fled, both;
        /** How long somebody has been in the car that is to leave by itself. */
        int aboard;
        /** For how long somebody has been in it while it stood still. */
        int sat;
        final Set<UUID> waiting = new HashSet<>();
        /** For how long some have been ready while others were not. */
        int patience;
        /** Who has been told of the ride, and has to be told that it is over for them if they are suddenly somewhere else. */
        final Set<UUID> riders = new HashSet<>();
        /** What goes on at its doors as they shut. Null for nothing. */
        @Nullable Parting parting;
        /** And in it, on the last way up. */
        @Nullable Turning turning;
        boolean turned;
        /** How much longer its doors stand open with nobody in there, in ticks. They are shut while it waits. */
        int open;
        /** Those who step in, and whoever called it and gets in once it is there. */
        final List<Boarding> boarding = new ArrayList<>();
        @Nullable UUID caller;

        Shaft(int id, ResourceKey<Level> world, BlockPos top, Direction facing) {
            this.id = id; this.world = world; this.top = top; this.facing = facing;
        }

        boolean below() { return at != TOP; }

        /** The car at one of its stops. Null if there is no such place. */
        @Nullable
        Lift end(MinecraftServer server, int stop) {
            if (stop == TOP) {
                ServerLevel level = server.getLevel(world);
                return level == null ? null : new Lift(level, top, facing);
            }
            if (stop == Practice.STOP) return practice.car(server);
            int floor = Stray.is(stop) ? Stray.floor(stop) : stop >= DOWN ? stop - DOWN : stop;
            ServerLevel level = floor < Underground.FLOORS ? server.getLevel(Lift.floor(floor)) : null;
            if (level == null) return null;
            if (Stray.is(stop)) return new Lift(level, Stray.middle(id, epoch), facing);
            Underground plan = Underground.of(server.getWorldData().worldGenOptions().seed(), id, epoch);
            if (stop < DOWN) return new Lift(level, new BlockPos(Underground.middleX(id), Underground.LEVEL, Underground.middleZ(epoch)), plan.arrives(floor) == null ? facing : plan.arrives(floor));
            BlockPos car = plan.car(floor);
            return car == null ? null : new Lift(level, new BlockPos(Underground.middleX(id) + car.getX(), Underground.LEVEL, Underground.middleZ(epoch) + car.getZ()), plan.carFacing(floor));
        }

        /** Everybody who is in this lift's underground, on whatever floor. */
        List<ServerPlayer> under(MinecraftServer server, java.util.function.Predicate<ServerPlayer> which) {
            List<ServerPlayer> all = new ArrayList<>();
            for (int floor = 0; floor < Underground.FLOORS; floor++) {
                ServerLevel level = server.getLevel(Lift.floor(floor));
                if (level != null) all.addAll(level.getPlayers(p -> Underground.id(p.getX()) == id && which.test(p)));
            }
            return all;
        }

        void go(Phase next) {
            phase = next;
            time = 0;
        }
    }

    final List<Shaft> shafts = new ArrayList<>();
    private boolean hitNext, strayNext;

    public static Lifts get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Lifts::new, Lifts::load), "halcyon_lifts");
    }

    /** Puts a lift into the world, with a room in front of its doors. The far end is built on its first ride. */
    public void place(ServerLevel level, BlockPos middle, Direction facing) {
        place(level, middle, facing, false);
    }

    /** @param housed whether there is a building round it already, so that it needs no room of its own */
    public void place(ServerLevel level, BlockPos middle, Direction facing, boolean housed) {
        Shaft shaft = new Shaft(shafts.size(), level.dimension(), middle, facing);
        shafts.add(shaft);
        setDirty();
        Lift top = shaft.end(level.getServer(), TOP);
        top.room(shaft.id, housed);
        top.lamps(true, false);
        show(level.getServer(), shaft);
    }

    /** The next way down leads to a new layout, however long the old one has been there. */
    public void renew() {
        for (Shaft shaft : shafts) shaft.born = 0;
        setDirty();
    }

    // ---- those that come with a building the world made
    private record Found(ServerLevel level, BlockPos panel) {}
    private static final java.util.concurrent.ConcurrentLinkedQueue<Found> FOUND = new java.util.concurrent.ConcurrentLinkedQueue<>();

    static void found(ServerLevel level, BlockPos panel) {
        FOUND.add(new Found(level, panel.immutable()));
    }

    /** Puts the lift in as soon as all of its surroundings are there. */
    private boolean settle(MinecraftServer server, Found f) {
        if (server.getLevel(f.level.dimension()) != f.level) return true;
        var chunk = f.level.getChunkSource().getChunkNow(f.panel.getX() >> 4, f.panel.getZ() >> 4);
        if (chunk == null) return !f.level.hasChunk(f.panel.getX() >> 4, f.panel.getZ() >> 4); // it says so again when it comes back
        if (!(chunk.getBlockEntity(f.panel) instanceof LiftPanelEntity panel) || !panel.site()) return true;
        Direction facing = panel.getBlockState().getValue(com.halcyon.deco.Fixture.FACING);
        BlockPos middle = f.panel.relative(facing.getClockWise(), -3).below().relative(facing, -4);
        if (!new Lift(f.level, middle, facing).loaded()) return false;
        site(f.level, middle, facing);
        return true;
    }

    /** A lift in a building that is there already, and that has to be given power before it runs. */
    public void site(ServerLevel level, BlockPos middle, Direction facing) {
        place(level, middle, facing, true);
        shafts.getLast().site = true;
        Halcyon.LOGGER.info("Lift {} is that of the site at {}", shafts.size() - 1, middle.toShortString());
    }

    /** What is above ground at some place, by the number of its lift. */
    public interface Near { void site(int id, BlockPos lift); }

    public void sites(Level level, Near near) {
        for (Shaft shaft : shafts) if (shaft.site && shaft.world == level.dimension()) near.site(shaft.id, shaft.top);
    }

    /** Whether a place above ground is in a lift's car or in the room before it. */
    public boolean around(Level level, BlockPos pos) {
        for (Shaft shaft : shafts) if (shaft.world == level.dimension()) {
            BlockPos d = pos.subtract(shaft.top);
            Direction right = shaft.facing.getClockWise();
            int r = d.getX() * right.getStepX() + d.getZ() * right.getStepZ(), f = d.getX() * shaft.facing.getStepX() + d.getZ() * shaft.facing.getStepZ();
            if (Math.abs(r) <= 5 && d.getY() >= -2 && d.getY() <= 5 && f >= -3 && f <= Lift.REACH) return true;
        }
        return false;
    }

    boolean unpowered(LiftPanelEntity panel) {
        Shaft shaft = shaft(panel.id());
        return shaft != null && panel.getLevel() != null && panel.getLevel().dimension() == shaft.world && !on(shaft, panel.getLevel().getServer());
    }

    private static boolean on(Shaft shaft, MinecraftServer server) {
        return !shaft.melt.choked(server) && !shaft.purge.running() && (!shaft.site || server.getLevel(shaft.world) instanceof ServerLevel level && com.halcyon.facility.Annex.powered(level, shaft.top));
    }

    public static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        FOUND.clear();
        Underground.forget();
        Rush.forget();
        Turning.forget();
    }

    /** Whether the lift would run, if only what is left of the Annex had come to rest. */
    boolean choked(LiftPanelEntity panel) {
        Shaft shaft = shaft(panel.id());
        return shaft != null && panel.getLevel() != null && panel.getLevel().getServer() != null && shaft.melt.choked(panel.getLevel().getServer());
    }

    public List<Meltdown> melts() {
        return shafts.stream().map(s -> s.melt).toList();
    }

    /** The end of the underground some lift goes to. Null if there is no such lift. */
    @Nullable
    public Meltdown melt(int id) {
        Shaft shaft = shaft(id);
        return shaft == null ? null : shaft.melt;
    }

    /** What is over the doors of the car on a floor, from outside. */
    public record Doorway(BlockPos over, Direction facing) {}

    @Nullable
    public Doorway arrival(MinecraftServer server, int id, int floor) {
        Shaft shaft = shaft(id);
        Lift end = shaft == null ? null : shaft.end(server, floor);
        return end == null ? null : new Doorway(end.at(0, 4, 4), end.facing());
    }

    public void hitNext() {
        hitNext = true;
    }

    /** For commands: what happens at the doors the next time somebody is on either side of them. */
    public void partNext(Parting.Kind kind, String limb) {
        Parting.next = kind;
        Parting.nextLimb = limb;
    }

    /** For commands: the next ride with somebody in it stops where there is no stop. */
    public void strayNext() {
        strayNext = true;
    }

    @Nullable
    private Shaft shaft(int id) {
        return id >= 0 && id < shafts.size() ? shafts.get(id) : null;
    }

    /** Which of a lift's stops a panel belongs to, or {@link #NONE}. */
    private static int stop(MinecraftServer server, Shaft shaft, LiftPanelEntity panel) {
        Level level = panel.getLevel();
        int floor = Lift.index(level);
        for (int stop : level.dimension() == shaft.world ? new int[] {TOP} : floor == Practice.FLOOR ? new int[] {Practice.STOP} : floor < 0 ? new int[0] : new int[] {floor, DOWN + floor, Stray.stop(floor)}) {
            Lift end = shaft.end(server, stop);
            if (end != null && end.level() == level && (end.panel(true).equals(panel.getBlockPos()) || end.panel(false).equals(panel.getBlockPos()))) return stop;
        }
        return NONE;
    }

    /** Where the car can be sent from one of its stops, the first being where it goes unless told otherwise. */
    private static List<Integer> ways(Shaft shaft, int here) {
        List<Integer> all = new ArrayList<>();
        if (here == Practice.STOP && shaft.practice.next != NONE) all.add(shaft.practice.next);
        if (Stray.is(here)) { all.add(shaft.stray.next); return all; }
        if (here >= DOWN) { all.add(here - DOWN + 1); return all; }
        if (here != TOP && !all.contains(TOP)) all.add(TOP);
        for (int floor = Math.max(shaft.deepest, 0); floor >= 0; floor--) if (floor != here && !all.contains(floor)) all.add(floor);
        if (here != Practice.STOP && shaft.practice.open()) all.add(Practice.STOP);
        return all;
    }

    private static net.minecraft.network.chat.Component name(int stop) {
        return stop == TOP ? net.minecraft.network.chat.Component.translatable("halcyon.lift.surface") : net.minecraft.network.chat.Component.translatable("halcyon.lift.floor", stop + 1, Underground.name(stop));
    }

    /** As long as this nobody can call the car away from people in it, in ticks. After that they only keep it from the others. */
    private static final int SITS = 1200;

    /** Someone pushed a button. Inside it sends the lift off, outside it calls it. Pushed while sneaking, the one inside chooses where to. */
    boolean press(LiftPanelEntity panel, @Nullable net.minecraft.world.entity.player.Player player) {
        Shaft shaft = shaft(panel.id());
        if (shaft == null || shaft.phase != Phase.IDLE || !(panel.getLevel() instanceof ServerLevel level)) return false;
        MinecraftServer server = level.getServer();
        int stop = stop(server, shaft, panel);
        Lift here = stop == NONE ? null : shaft.end(server, stop);
        if (here == null || stop == TOP && !on(shaft, server)) return false; // moved by some other mod, or no power
        boolean inside = here.panel(true).equals(panel.getBlockPos());
        if (!inside || shaft.at != stop && !Stray.is(stop)) { // whoever came back into the game in a car that has left calls it from in there
            if (stop == Practice.STOP && !shaft.practice.open()) return false;
            if (shaft.at == stop) {
                board(server, shaft, here, player instanceof ServerPlayer p ? p : null, true);
                return true;
            }
            if (Stray.is(stop)) return false; // it was never there
            if (shaft.at == Practice.STOP && shaft.sat > 0 && !shaft.practice.leaves(null)) return false; // nobody is called out of there
            if (shaft.sat > 0 && shaft.sat < SITS && com.halcyon.Config.SHARED_ANNEX.get()) return false; // not from under those who are in it
            shaft.want = NONE;
            send(server, shaft, stop); // called
            shaft.caller = inside || player == null || player.isSecondaryUseActive() ? null : player.getUUID();
            return true;
        }
        if (stop == Practice.STOP && (shaft.practice.clearing() || !shaft.practice.leaves(player))) return false;
        if (Stray.is(stop) && shaft.at != stop || waits(shaft, here) || !shaft.boarding.isEmpty()) return false; // somebody is on their way in
        List<Integer> ways = ways(shaft, stop);
        if (player != null && player.isSecondaryUseActive()) {
            shaft.want = ways.get((ways.indexOf(shaft.want) + 1) % ways.size());
            show(server, shaft);
            return true;
        }
        int to = ways.contains(shaft.want) ? shaft.want : ways.getFirst();
        shaft.want = NONE;
        if (shaft.end(server, to) == null) return false;
        if (stop == TOP) {
            long now = now();
            if (shaft.built && !shaft.melt.running() && week(now) != week(shaft.born) && shaft.under(server, p -> true).isEmpty() && shaft.practice.people(server).isEmpty()) {
                shaft.epoch++;
                shaft.built = false;
                shaft.deepest = -1;
                to = 0;
                Halcyon.LOGGER.info("Lift {} leads to a new layout, number {}: a new week", shaft.id, shaft.epoch);
            }
            if (!shaft.built) shaft.born = now;
            setDirty();
        }
        send(server, shaft, to);
        return true;
    }

    /** The doors are opened from outside, and whoever did it steps in. */
    private static void board(MinecraftServer server, Shaft shaft, Lift here, @Nullable ServerPlayer player, boolean push) {
        if (here.door() == null) return;
        shaft.open = OPEN;
        int opens = here.door().passable();
        here.door().hold(true);
        if (player == null || hurried(shaft, here) || !Boarding.can(player, here) || shaft.boarding.stream().anyMatch(b -> b.is(player))) return;
        shaft.boarding.add(Boarding.begin(player, here, opens, push, shaft.boarding));
    }

    /** Whether there is something to run from at that place, so that nobody should be made to stand and look at anything. */
    public static boolean hurried(ServerLevel level, BlockPos at) {
        if (!Lift.below(level)) return false;
        Lifts all = get(level.getServer());
        int id = Underground.id(at.getX());
        return id >= 0 && id < all.shafts.size() && (all.shafts.get(id).melt.running() || all.shafts.get(id).purge.running());
    }

    /** When there is something to run from, the doors stand open and nobody is walked anywhere. */
    private static boolean hurried(Shaft shaft, Lift here) {
        return shaft.melt.running() || shaft.purge.running() || shaft.at >= DOWN && Maze.raging(here.level(), here.middle());
    }

    /** Off it goes, from the end it is at. */
    void send(MinecraftServer server, Shaft shaft, int to) {
        ServerLevel level = shaft.end(server, shaft.at).level();
        boolean anyone = !players(shaft.end(server, shaft.at)).isEmpty();
        boolean hunted = shaft.at >= DOWN && Maze.raging(level, shaft.end(server, shaft.at).middle());
        shaft.to = hunted ? to : shaft.practice.turn(server, to);
        if (!hunted && shaft.to != Practice.STOP) shaft.to = shaft.stray.turn(server, to, anyone, strayNext);
        shaft.left = shaft.at;
        shaft.caller = null;
        shaft.boarding.forEach(Boarding::stop);
        shaft.boarding.clear();
        if (Stray.is(shaft.to)) strayNext = false;
        shaft.hit = !anyone || Stray.is(shaft.to) || shaft.melt.running() ? 0 : hitNext ? 2 : level.random.nextInt(3) == 0 ? 1 + level.random.nextInt(2) : 0;
        if (hitNext && anyone) hitNext = false;
        shaft.ready = shaft.dark = shaft.turned = false;
        shaft.turning = null;
        shaft.aboard = 0;
        Lift car = shaft.end(server, shaft.at);
        shaft.chase = anyone && shaft.at >= DOWN && Maze.raging(car.level(), car.middle()) && !Maze.hunters(car.level(), car.middle()).isEmpty();
        shaft.fled = shaft.chase;
        boolean lost = shaft.melt.running() && shaft.melt.over(), crushed = shaft.purge.closing();
        if (shaft.parting == null && (anyone || lost || crushed || Stray.is(shaft.at))) shaft.parting = Parting.begin(car, lost ? Meltdown.LOST : crushed ? Purge.CRUSHED : null, lost || crushed || Stray.is(shaft.at), shaft.chase);
        if (shaft.parting != null) shaft.hit = 0;
        if (shaft.chase) shaft.hit = 0;
        shaft.waiting.clear();
        shaft.go(Phase.CLOSING);
        seat(shaft.end(server, shaft.at));
        for (int stop : new int[] {shaft.left, shaft.to}) {
            Lift end = shaft.end(server, stop);
            ChunkPos at = new ChunkPos(end.middle());
            end.level().getChunkSource().addRegionTicket(TICKET, at, 5, at);
        }
    }

    /**
     * Throws away what is left on the disk of layouts that no lift leads to any more, so that a world does not grow by one underground a week.
     * Only in the dimensions of the floors, only whole region files that lie in an older layout of a lift there is, and only as the server
     * starts, before any of them is open. Whoever went to sleep in one is still brought up: the place is made again under them for that moment.
     */
    public static void onStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        clean(event.getServer());
        for (ServerLevel level : event.getServer().getAllLevels()) if (Lift.below(level)) { // the floors take less than they are given, see ServerChunkCacheMixin
            level.getChunkSource().setViewDistance(event.getServer().getPlayerList().getViewDistance());
            level.getChunkSource().setSimulationDistance(event.getServer().getPlayerList().getSimulationDistance());
        }
        long seed = event.getServer().getWorldData().worldGenOptions().seed();
        get(event.getServer()).shafts.stream().filter(s -> s.built).limit(3).forEach(s -> Underground.ready(seed, s.id, s.epoch));
    }

    /** @return how many files went */
    public static int clean(MinecraftServer server) {
        Lifts lifts = get(server);
        java.nio.file.Path root = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        long freed = 0;
        int files = 0;
        for (int floor = 0; floor < 32; floor++) {
            if (floor == Practice.FLOOR) continue; // that one is no part of any layout
            java.nio.file.Path world = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(Lift.floor(floor), root);
            for (String kind : new String[] {"region", "entities", "poi"}) {
                java.nio.file.Path dir = world.resolve(kind);
                if (!java.nio.file.Files.isDirectory(dir)) continue;
                try (var all = java.nio.file.Files.newDirectoryStream(dir, "r.*.*.mca")) {
                    for (java.nio.file.Path file : all) {
                        String[] parts = file.getFileName().toString().split("\\.");
                        if (parts.length != 4) continue;
                        int id, epoch;
                        try {
                            id = Underground.id(Integer.parseInt(parts[1]) * 512 + 256); // a region lies in one layout: both are spaced by whole regions
                            epoch = Underground.epoch(Integer.parseInt(parts[2]) * 512 + 256);
                        } catch (NumberFormatException e) {
                            continue;
                        }
                        int now = lifts.epoch(id);
                        if (now < 0 || epoch >= now) continue; // nobody's, or the one that stands
                        try {
                            long size = java.nio.file.Files.size(file);
                            java.nio.file.Files.delete(file);
                            freed += size;
                            files++;
                        } catch (java.io.IOException e) { // in use: the next start takes it
                        }
                    }
                } catch (java.io.IOException e) {
                    Halcyon.LOGGER.warn("Could not clear old layouts out of {}", dir, e);
                }
            }
        }
        com.halcyon.facility.Annex.prune(server, lifts::epoch);
        if (files > 0) Halcyon.LOGGER.info("Cleared {} files of old layouts, {} MB", files, freed / 1_000_000);
        return files;
    }

    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        Lifts lifts = get(server);
        for (int i = FOUND.size(); i > 0; i--) {
            Found f = FOUND.poll();
            if (f != null && !lifts.settle(server, f)) FOUND.add(f);
        }
        Turning.tickLoose();
        for (Shaft shaft : lifts.shafts) {
            shaft.melt.tick(server, lifts);
            shaft.purge.tick(server, lifts);
            lifts.tick(server, shaft);
            shaft.stray.tick(server, lifts);
            shaft.practice.tick(server, lifts);
        }
    }

    /** Whoever comes near a lift may go down with it: what is below is drawn before they do, beside the game. */
    private static void plan(MinecraftServer server, Shaft shaft) {
        Vec3 top = Vec3.atCenterOf(shaft.top);
        boolean near = false;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) near |= player.level().dimension() == shaft.world && player.position().distanceToSqr(top) < 64 * 64;
        if (!near) return;
        long seed = server.getWorldData().worldGenOptions().seed();
        Underground.ready(seed, shaft.id, shaft.epoch + (shaft.built && !shaft.melt.running() && week(now()) != week(shaft.born) ? 1 : 0));
    }

    private void tick(MinecraftServer server, Shaft shaft) {
        if ((server.getTickCount() + shaft.id) % 100 == 0) fetch(server, shaft);
        if ((server.getTickCount() + shaft.id) % 20 == 0) plan(server, shaft);
        shaft.boarding.removeIf(b -> !b.tick());
        if (shaft.parting != null && !shaft.parting.tick()) {
            shaft.parting = null;
            Lift car = shaft.end(server, shaft.at);
            if (shaft.phase != Phase.IDLE && shaft.phase != Phase.OPENING && car != null) seat(car);
        }
        Lift from = shaft.end(server, shaft.at);
        if (from == null) return;
        if (shaft.phase == Phase.IDLE && Stray.is(shaft.at)) {
            from.level().resetEmptyTime();
            if ((server.getTickCount() + shaft.id) % 40 == 0) show(server, shaft);
            shaft.stray.stand(server, this, from);
            return;
        }
        shaft.sat = shaft.phase == Phase.IDLE && players(from).stream().anyMatch(p -> p.isAlive() && !p.isSpectator()) ? shaft.sat + 1 : 0;
        if (shaft.phase == Phase.IDLE) {
            if ((server.getTickCount() + shaft.id) % 5 == 0 && shaft.at >= DOWN && flee(server, shaft, from)) return;
            if ((server.getTickCount() + shaft.id) % 10 == 0) rest(server, shaft, from);
            if ((server.getTickCount() + shaft.id) % 40 == 0) cars(server, shaft);
            return;
        }
        Lift to = shaft.end(server, shaft.to);
        if (to == null) { stop(server, shaft); return; }
        keep(server, shaft, from);
        int t = ++shaft.time;
        from.level().resetEmptyTime(); // a world with nobody in it stops, doors and all
        to.level().resetEmptyTime();
        if (!shaft.ready && to.loaded()) {
            if (Stray.is(shaft.to)) shaft.stray.build(to);
            if (shaft.to != TOP) to.room(shaft.id, true);
            else to.car(shaft.id, shaft.dents);
            if (shaft.to != TOP && shaft.to != Practice.STOP) shaft.built = true;
            shaft.ready = true;
            setDirty();
        }
        SlidingDoorEntity door = from.door();
        switch (shaft.phase) {
            case CLOSING -> {
                if (!from.loaded() && t < 400) {
                    shaft.time = 0;
                    return;
                }
                if (shaft.chase && t == 1) {
                    if (shaft.parting == null || shaft.parting.doors() == 0) rush(from);
                    tell(players(from), LiftPayload.Step.CLOSE);
                }
                if (t % 5 == 0) putOut(from);
                if (shaft.parting != null && shaft.parting.time() < shaft.parting.doors()) return; // somebody is waited for
                if (door != null && (t % 40 == 1 || shaft.parting != null)) door.hold(false); // and again, if somebody stood in it
                from.lamps(true, true);
                if (door != null && (door.opening() || door.moving())) {
                    if (t > 900) { // somebody will not get out of the way
                        stop(server, shaft);
                        shaft.stray.stuck();
                    }
                    return;
                }
                putOut(from);
                if (shaft.parting != null && shaft.parting.time() < shaft.parting.stays()) return;
                if (shaft.chase) shaft.go(Phase.SHUT);
                else off(shaft, from);
            }
            case SHUT -> {
                if (t == 1) pull(from);
                if (t == 4) {
                    for (ServerPlayer player : players(from)) player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModSounds.LIFT_RELIEF.get(), SoundSource.PLAYERS, 0.9f, 0.94f + player.getRandom().nextFloat() * 0.12f);
                    tell(players(from), LiftPayload.Step.RELIEF);
                }
                slam(shaft, from, t - SLAMS_AT);
                if (t >= SLAMS_AT + SLAMS_FOR) off(shaft, from);
            }
            case RIDING -> {
                hit(shaft, from, 1);
                if (shaft.turning != null) {
                    if (shaft.turning.tick()) {
                        shaft.time--;
                        return;
                    }
                    shaft.turning = null;
                    seat(from);
                } else if (shaft.melt.running() && shaft.to == TOP && shaft.parting == null) {
                    guest(from, t);
                    if (t >= TURNS_AT && !shaft.turned) {
                        shaft.turned = true;
                        shaft.turning = Turning.begin(from);
                    }
                }
                if (shaft.chase) slam(shaft, from, SLAMS_FOR + t);
                if (t >= (shaft.hit == 1 ? HIT_AT + HIT_LASTS : LEG) && shaft.ready || t > GIVE_UP * 2) {
                    if (!shaft.ready) { // the far end will not load
                        stop(server, shaft);
                        return;
                    }
                    tell(players(from), LiftPayload.Step.DARK);
                    shaft.go(Phase.DARK);
                }
            }
            case DARK -> {
                if (t == 1) Turning.hold(from, true);
                if (t == 3) from.lamps(false, false);
                if (t < FADE) return;
                Halcyon.LOGGER.info("Lift {} goes from stop {} to stop {} with {} aboard", shaft.id, shaft.at, shaft.to, players(from).size());
                if (shaft.fled) pull(from);
                move(from, to, shaft);
                if (shaft.parting != null) shaft.parting.carry(to);
                if (shaft.fled) Maze.left(from.level(), from.middle());
                if (shaft.at == TOP) players(to).forEach(Escape::forget); // back down again
                if (shaft.to == Practice.STOP || shaft.at == Practice.STOP) shaft.practice.moved(server, players(to));
                shaft.at = shaft.to;
                if (Stray.is(shaft.at)) shaft.stray.arrived();
                if (shaft.at >= 0 && shaft.at < DOWN) shaft.deepest = Math.max(shaft.deepest, shaft.at);
                setDirty();
                shaft.patience = 0;
                shaft.go(Phase.WAITING);
            }
            case WAITING -> { // from here on "from" is the car they are now in
                shaft.waiting.removeIf(id -> { // nobody waits in the dark for the dead, or for somebody who is somewhere else by now
                    ServerPlayer who = server.getPlayerList().getPlayer(id);
                    return who == null || !who.isAlive() || who.level() != from.level();
                });
                shaft.patience = shaft.waiting.size() < players(from).size() ? shaft.patience + 1 : 0;
                if (t < 8 || !shaft.waiting.isEmpty() && t < GIVE_UP && shaft.patience < PATIENCE) return;
                if (!shaft.waiting.isEmpty()) Halcyon.LOGGER.info("Lift {} goes on after {} without waiting for {}, whose game is still loading", shaft.id, t, shaft.waiting.size());
                tell(players(from), LiftPayload.Step.LIGHT);
                Turning.hold(from, false);
                shaft.go(Phase.ARRIVING);
            }
            case ARRIVING -> {
                boolean lit = t > 14 || t > 3 && t < 6 || t == 10; // they catch, fail, and catch again
                if (t <= 15) from.lamps(lit, true);
                hit(shaft, from, 2);
                if (shaft.chase) slam(shaft, from, SLAMS_FOR + LEG + FADE + 4 + t);
                if (t < (shaft.hit == 2 ? HIT_AT + HIT_LASTS : LAST_LEG)) return;
                sound(from, ModSounds.LIFT_STOP.get(), 1.4f, 1);
                tell(players(from), LiftPayload.Step.STOP);
                shaft.go(Phase.OPENING);
            }
            case OPENING -> {
                if (t == 1) shaft.practice.lured = false;
                if (t == 26) sound(from, ModSounds.LIFT_DING.get(), 1, Stray.is(shaft.at) ? 0.7f : 1);
                if (t == 32 && door != null) {
                    UUID who = shaft.caller;
                    shaft.caller = null;
                    board(server, shaft, from, who == null || !players(from).isEmpty() ? null : server.getPlayerList().getPlayer(who), false);
                }
                if (t == 32 && shaft.at == TOP) shaft.melt.out(server, players(from));
                if (t > 32 && (door == null || !door.moving()) || t > OPENS) stop(server, shaft);
            }
            default -> {}
        }
        if (t % 3 == 0) show(server, shaft);
    }

    /** Those in the car stay in their seats for another moment, and for whoever is not in it any more, by whatever way, the ride is over: no dark, no hum. */
    private static void keep(MinecraftServer server, Shaft shaft, Lift car) {
        Set<UUID> now = new HashSet<>();
        for (ServerPlayer player : players(car)) {
            now.add(player.getUUID());
            Seat seat = Seat.of(player);
            if (seat != null && seat.locked()) seat.lock(true);
        }
        for (UUID id : shaft.riders) {
            ServerPlayer gone = now.contains(id) ? null : server.getPlayerList().getPlayer(id);
            if (gone == null) continue;
            tell(List.of(gone), LiftPayload.Step.STOP);
            Halcyon.LOGGER.info("Lift {} is left by {} on its way", shaft.id, gone.getScoreboardName());
        }
        shaft.riders.clear();
        shaft.riders.addAll(now);
    }

    /** The last way up: when those who have it stand up, and before that, when the lamps come back and there is somebody they had not counted, and for how long. */
    private static final int TURNS_AT = 84, GUEST = 30, GUEST_GONE = 62;

    private static void guest(Lift car, int t) {
        if (t < 20 || t > GUEST_GONE + 8) return;
        car.lamps(t > 21 && t < 26 || t >= GUEST && t < GUEST_GONE || t == GUEST_GONE + 3 || t > GUEST_GONE + 5, true);
        if (t == GUEST) tell(players(car), LiftPayload.Step.GUEST);
        if (t == 20 || t == GUEST_GONE) car.level().playSound(null, car.at(0, 3, 0), ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.4f, 0.6f);
    }

    private static void off(Shaft shaft, Lift from) {
        shaft.go(Phase.RIDING);
        sound(from, ModSounds.LIFT_START.get(), 1.4f, 1);
        tell(players(from), LiftPayload.Step.RIDE);
    }

    // ---- out of the maze, with the hunter behind them
    /** When it reaches the shut doors, how long it beats on them before the car goes, and how near it has to be for the doors to wait for nobody. */
    private static final int SLAMS_AT = 48, SLAMS_FOR = 72;
    private static final double NEAR = 9;
    /** When the second of them gets to the doors, counted from the first blow, and how far to the side each stands. */
    private static final int SECOND = 25;
    private static final double SHOULDER = 0.85;

    /** Sends the car that goes down from a floor to that floor, if nobody is in it. It opens there and waits. */
    public void summon(MinecraftServer server, int id, int floor) {
        Shaft shaft = shaft(id);
        if (shaft == null || shaft.phase != Phase.IDLE || shaft.at == DOWN + floor || shaft.end(server, DOWN + floor) == null) return;
        Lift here = shaft.end(server, shaft.at);
        if (here == null || !players(here).isEmpty()) return;
        shaft.want = NONE;
        send(server, shaft, DOWN + floor);
    }

    /** Whether one of the two is right behind them. */
    private static boolean near(Lift car) {
        Vec3 door = Vec3.atBottomCenterOf(car.at(0, 0, 4));
        return Maze.hunters(car.level(), car.middle()).stream().anyMatch(it -> it.distanceToSqr(door) < NEAR * NEAR);
    }

    /** Nobody leaves the others in the maze by pushing a button, as long as there is time to wait for them. */
    private static boolean waits(Shaft shaft, Lift car) {
        return shaft.at >= DOWN && Maze.raging(car.level(), car.middle()) && Maze.waitsFor(car.level(), car.middle(), players(car)) && !near(car);
    }

    /** With everybody in it, or with the hunter at the doors, the car goes by itself. */
    private boolean flee(MinecraftServer server, Shaft shaft, Lift car) {
        if (!Maze.raging(car.level(), car.middle()) || car.door() == null || !car.door().opening()) return false;
        net.minecraft.world.phys.AABB in = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(car.at(-2, 0, -2), car.at(2, 3, 2));
        List<ServerPlayer> aboard = car.level().getPlayers(p -> p.isAlive() && !p.isSpectator() && in.contains(p.position()));
        shaft.aboard = aboard.isEmpty() || Maze.waitsFor(car.level(), car.middle(), aboard) && !near(car) ? 0 : shaft.aboard + 1;
        if (shaft.aboard < 2 || shaft.end(server, shaft.at - DOWN + 1) == null) return false;
        shaft.want = NONE;
        Halcyon.LOGGER.info("MAZE the elevator leaves with {} aboard, {} left behind", aboard.size(), Maze.waitsFor(car.level(), car.middle(), aboard) ? "somebody" : "nobody");
        send(server, shaft, shaft.at - DOWN + 1);
        return true;
    }

    /** Nobody who is still alive is left behind: whoever did not make it to the doors is in the car all the same, unless it has them in its hands. */
    private static void pull(Lift car) {
        for (ServerPlayer player : Maze.players(car.level(), car.middle())) {
            if (players(car).contains(player) || Parting.has(player) || player.getVehicle() instanceof com.halcyon.entity.Callus) continue;
            Vec3 to = Vec3.atBottomCenterOf(car.at(0, 0, 0));
            bring(player, car.level(), to);
            Halcyon.LOGGER.info("MAZE {} is pulled into the elevator", player.getScoreboardName());
        }
        seat(car);
    }

    /** With what they lie on, if they are down. */
    static void bring(ServerPlayer player, ServerLevel level, Vec3 to) {
        if (com.halcyon.hunt.Down.is(player) && player.getVehicle() != null) {
            Entity bed = player.getVehicle();
            if (bed.level() == level) bed.teleportTo(to.x, to.y, to.z);
            else bed.changeDimension(new DimensionTransition(level, to, Vec3.ZERO, bed.getYRot(), 0, DimensionTransition.DO_NOTHING));
            return;
        }
        player.stopRiding();
        player.teleportTo(level, to.x, to.y, to.z, player.getYRot(), player.getXRot());
    }

    /** Somebody got out of its hands when the car had already gone: they are where the others are, as soon as it stands still. */
    public void follow(MinecraftServer server, int id, ServerPlayer player) {
        Shaft shaft = shaft(id);
        Lift car = shaft == null || shaft.phase != Phase.IDLE ? null : shaft.end(server, shaft.at);
        if (car == null) return;
        bring(player, car.level(), Vec3.atBottomCenterOf(car.at(0, 0, 0)));
        Halcyon.LOGGER.info("MAZE {} follows the elevator to stop {}", player.getScoreboardName(), shaft.at);
    }

    /** They come round the corner as the doors shut, one and then the other. */
    private static void rush(Lift car) {
        Vec3 door = Vec3.atBottomCenterOf(car.at(0, 0, 5)), out = Maze.outside(car.level(), car.middle());
        for (var it : Maze.hunters(car.level(), car.middle())) {
            if (out != null && it.distanceToSqr(door) > out.distanceToSqr(door) + 36 && !it.isVehicle()) {
                it.teleportTo(out.x, out.y, out.z);
                out = null; // only one can turn up there at a time
            }
            it.rush(door);
        }
    }

    /** One tick of it at the doors, counted from the first blow. Once the car is on its way every blow is fainter than the last. */
    private static void slam(Shaft shaft, Lift car, int t) {
        if (shaft.both && t >= SECOND && (t - SECOND) % com.halcyon.entity.Callus.POUNDS == 0) second(car, t);
        if (t < 0 || t % com.halcyon.entity.Callus.POUNDS != 0) {
            if (t > 0 && t < SLAMS_FOR && t % com.halcyon.entity.Callus.POUNDS == 3) car.lamps(true, true);
            return;
        }
        ServerLevel level = car.level();
        int gone = t - SLAMS_FOR;
        if (t == 0) {
            var free = Maze.hunters(level, car.middle()).stream().filter(it -> !it.isVehicle()).toList();
            shaft.both = free.size() > 1;
            if (free.isEmpty()) { shaft.chase = false; return; } // they have their hands full
            beat(car, free.getFirst(), shaft.both ? -SHOULDER : 0);
        }
        int n = t / com.halcyon.entity.Callus.POUNDS;
        if (gone < 0) {
            BlockPos door = car.at(0, 1, 3);
            level.playSound(null, door, ModSounds.CALLUS_SLAM.get(), SoundSource.HOSTILE, n == 0 ? 2.6f : 1.7f, n == 0 ? 0.86f : 0.94f + level.random.nextFloat() * 0.12f);
            if (n == 1 || n == 5) level.playSound(null, car.at(0, 2, 5), ModSounds.CALLUS_ROAR.get(), SoundSource.HOSTILE, 1.4f, 0.8f);
            Vec3 in = Vec3.atCenterOf(car.at(0, 2, 2));
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CONCRETE.get().defaultBlockState()), in.x, in.y, in.z, n == 0 ? 14 : 5, 1, 0.3, 0.8, 0.03);
            level.sendParticles(com.halcyon.registry.ModParticles.HAZE.get(), in.x, in.y + 0.4, in.z, n == 0 ? 10 : 3, 1, 0.2, 0.8, 0.01);
            car.lamps(false, true);
            tell(players(car), LiftPayload.Step.SLAM);
            return;
        }
        if (gone > 190 || n % 7 == 3) return; // now and then it stops, and one thinks that was all
        float left = (float) Math.exp(-gone / 75.0);
        level.playSound(null, car.at(0, 3 + Math.min(4, gone / 30), 3), ModSounds.CALLUS_POUND.get(), SoundSource.HOSTILE, 0.06f + 1.5f * left, 0.78f + 0.2f * left);
        if (gone < 60) tell(players(car), LiftPayload.Step.POUND);
        if (gone == 40) level.playSound(null, car.at(0, 6, 3), ModSounds.CALLUS_ROAR.get(), SoundSource.HOSTILE, 0.4f, 0.62f);
    }

    private static void beat(Lift car, com.halcyon.entity.Callus it, double side) {
        Vec3 at = Vec3.atBottomCenterOf(car.at(0, 0, 4)).add(Vec3.atLowerCornerOf(car.facing().getNormal()).scale(0.75)).add(Vec3.atLowerCornerOf(car.facing().getClockWise().getNormal()).scale(side));
        it.pound(at, car.facing().getOpposite().toYRot(), SLAMS_FOR + LEG + FADE + 200);
        Halcyon.LOGGER.info("MAZE it is at the doors, {}", it.state());
    }

    /** The other one, which gets there a moment later and beats between the blows of the first. */
    private static void second(Lift car, int t) {
        ServerLevel level = car.level();
        if (t == SECOND) {
            var late = Maze.hunters(level, car.middle()).stream().filter(it -> !it.isVehicle() && it.state() != com.halcyon.entity.Butcher.State.SLAM).findFirst();
            if (late.isEmpty()) return;
            beat(car, late.get(), SHOULDER);
        }
        int gone = Math.max(0, t - SLAMS_FOR), n = (t - SECOND) / com.halcyon.entity.Callus.POUNDS;
        if (gone > 170 || n % 5 == 4) return;
        float left = (float) Math.exp(-gone / 75.0);
        level.playSound(null, car.at(0, 1 + Math.min(6, gone / 30), 3), (gone > 0 ? ModSounds.CALLUS_POUND : ModSounds.CALLUS_SLAM).get(), SoundSource.HOSTILE, t == SECOND ? 2.2f : 0.05f + 1.3f * left, 0.68f + 0.12f * left);
        if (gone < 60) tell(players(car), t == SECOND ? LiftPayload.Step.SLAM : LiftPayload.Step.POUND);
    }

    /** Whoever was away while the layout changed is brought up from the old one. */
    private static void fetch(MinecraftServer server, Shaft shaft) {
        Lift top = shaft.end(server, TOP);
        if (top == null) return;
        for (ServerPlayer player : shaft.under(server, p -> Underground.epoch(p.getZ()) < shaft.epoch)) {
            Vec3 to = Vec3.atBottomCenterOf(top.at(0, 0, 7));
            player.teleportTo(top.level(), to.x, to.y, to.z, player.getYRot(), player.getXRot());
        }
    }

    /** The cars that go down from the floors people are on are put up as soon as someone comes near, so that there is one to call. */
    private void cars(MinecraftServer server, Shaft shaft) {
        for (ServerPlayer player : shaft.under(server, p -> Underground.epoch(p.getZ()) == shaft.epoch)) {
            int stop = DOWN + Lift.index(player.level());
            Lift car = shaft.end(server, stop);
            if (car == null || shaft.at == stop || !car.middle().closerThan(player.blockPosition(), 64) || !car.loaded()) continue;
            if (!(car.level().getBlockEntity(car.panel(false)) instanceof LiftPanelEntity panel) || panel.id() != shaft.id) car.room(shaft.id, true);
            if (car.door() != null) car.door().hold(false);
        }
    }

    /** Nothing is moving: the doors are shut until somebody pushes the button, and stand open as long as anybody is in there or has to get in. */
    private void rest(MinecraftServer server, Shaft shaft, Lift here) {
        if (here.loaded()) {
            boolean on = shaft.below() || on(shaft, server) || (shaft.melt.choked(server) || shaft.purge.running()) && !players(here).isEmpty(); // nobody is shut in
            boolean kept = !players(here).isEmpty() || !shaft.boarding.isEmpty();
            shaft.open = kept ? Math.max(shaft.open, LINGERS) : Math.max(0, shaft.open - 10);
            if (here.door() != null) here.door().hold(on && (kept || shaft.open > 0 || hurried(shaft, here)));
            here.lamps(on, false);
            putOut(here);
        }
        if ((server.getTickCount() + shaft.id) % 40 == 0) show(server, shaft);
    }

    private void stop(MinecraftServer server, Shaft shaft) {
        Lift now = shaft.end(server, shaft.at);
        if (now != null) players(now).forEach(Seat::stand);
        if (now != null) tell(players(now), LiftPayload.Step.STOP);
        shaft.riders.clear();
        shaft.go(Phase.IDLE);
        for (int stop : new int[] {shaft.left, shaft.to}) {
            Lift end = shaft.end(server, stop);
            if (end == null) continue;
            ChunkPos at = new ChunkPos(end.middle());
            end.level().getChunkSource().removeRegionTicket(TICKET, at, 5, at);
        }
        show(server, shaft);
    }

    /** It lands on the roof, the lamps fail for a moment, and it drags itself across. */
    private void hit(Shaft shaft, Lift car, int leg) {
        if (shaft.hit != leg) return;
        int t = shaft.time - HIT_AT;
        if (t < 0 || t > 60) return;
        if (t == 0) {
            int right = car.level().random.nextInt(3) - 1, forward = car.level().random.nextInt(3) - 1;
            BlockPos dent = new BlockPos(right, 0, forward), roof = car.at(right, 4, forward);
            if (!shaft.dents.contains(dent) && shaft.dents.size() < 4) shaft.dents.add(dent);
            if (shaft.dents.contains(dent)) car.level().setBlock(roof, ModBlocks.DENTED_PLATING.get().defaultBlockState(), 2);
            setDirty();
            car.level().playSound(null, roof, ModSounds.LIFT_THUD.get(), SoundSource.HOSTILE, 2, 1);
            BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CONCRETE.get().defaultBlockState());
            car.level().sendParticles(dust, roof.getX() + 0.5, roof.getY() - 0.1, roof.getZ() + 0.5, 50, 1.4, 0.02, 1.4, 0.02);
            tell(players(car), LiftPayload.Step.HIT);
        }
        if (t < 26) car.lamps(t > 24 || t > 9 && t < 12 || t == 15, true);
        if (t == 34) car.level().playSound(null, car.at(-1, 4, -1), ModSounds.LIFT_SCRAPE.get(), SoundSource.HOSTILE, 1.4f, 0.95f);
    }

    /** Everyone aboard is sat down, each on the nearest seat that is free. Whoever finds none stands. */
    private static void seat(Lift car) {
        List<int[]> free = new ArrayList<>();
        for (int[] s : Lift.SEATS) if (!LiftSeat.taken(car.level(), car.at(s[0], 0, s[1]))) free.add(s);
        for (ServerPlayer player : players(car)) {
            if (Parting.has(player)) continue;
            Seat sat = Seat.of(player);
            if (sat != null) { sat.lock(true); continue; }
            if (player.isPassenger() || com.halcyon.hunt.Down.held(player) != null || !car.inside().contains(player.position()) || free.isEmpty()) continue;
            int[] best = free.stream().min(Comparator.comparingDouble(s -> car.at(s[0], 0, s[1]).distToCenterSqr(player.position()))).get();
            free.remove(best);
            Seat.sit(player, LiftSeat.spot(car.at(best[0], 0, best[1]), car.seatFacing(best)), car.seatFacing(best).toYRot(), true);
        }
    }

    static List<ServerPlayer> players(Lift car) {
        return car.level().getPlayers(p -> car.inside().intersects(p.getBoundingBox()));
    }

    static void tell(List<ServerPlayer> players, LiftPayload.Step step) {
        for (ServerPlayer player : players) PacketDistributor.sendToPlayer(player, new LiftPayload(step));
    }

    private static void sound(Lift car, SoundEvent sound, float volume, float pitch) {
        car.level().playSound(null, car.at(0, 2, 0), sound, SoundSource.BLOCKS, volume, pitch);
    }

    /** Everything that stands or lies in the car goes to the same place in the other one, looking the same way. */
    private static void move(Lift from, Lift to, Shaft shaft) {
        Vec3 way = Vec3.atLowerCornerOf(to.middle()).subtract(Vec3.atLowerCornerOf(from.middle()));
        Seat.moving = true;
        try {
            move0(from, to, shaft, way);
        } finally {
            Seat.moving = false;
        }
    }

    private static void move0(Lift from, Lift to, Shaft shaft, Vec3 way) {
        for (Entity entity : from.level().getEntities((Entity) null, from.inside().inflate(.5), e -> !e.isPassenger() && !e.isRemoved() && (e instanceof Seat || from.inside().intersects(e.getBoundingBox())))) {
            List<ServerPlayer> riders = new ArrayList<>();
            if (entity instanceof ServerPlayer player) riders.add(player);
            entity.getIndirectPassengers().forEach(e -> { if (e instanceof ServerPlayer player) riders.add(player); });
            Entity moved = entity.changeDimension(new DimensionTransition(to.level(), entity.position().add(way), entity.getDeltaMovement(), entity.getYRot(), entity.getXRot(), DimensionTransition.DO_NOTHING));
            if (moved != null) riders.forEach(p -> shaft.waiting.add(p.getUUID()));
        }
    }

    /** From a player's game: the other car is loaded and can be seen. */
    public static void arrived(ServerPlayer player) {
        for (Shaft shaft : get(player.server).shafts) shaft.waiting.remove(player.getUUID());
    }

    private static boolean creature(Entity entity) {
        return entity instanceof Mob && EntityType.getKey(entity.getType()).getNamespace().equals(Halcyon.MODID);
    }

    /** The doors stop creatures, see {@link com.halcyon.deco.SlidingDoor}. This is for those that got in some other way. */
    private static void putOut(Lift car) {
        for (LivingEntity one : car.level().getEntitiesOfClass(LivingEntity.class, car.inside().deflate(0.2), Lifts::creature)) {
            if (!car.inside().contains(one.position()) || one instanceof com.halcyon.entity.Outgrowth && !Lift.below(car.level())) continue;
            Vec3 out = Vec3.atBottomCenterOf(car.at(0, 0, 6));
            one.teleportTo(out.x, out.y, out.z);
        }
    }

    // ---- how deep it is, on all four panels
    void show(MinecraftServer server, Shaft shaft) {
        float gone = switch (shaft.phase) { // the first half waits for the far end to load, and must not run out of shaft
            case RIDING -> shaft.time < LEG ? 0.45f * shaft.time / LEG : 0.45f + 0.15f * (1 - (float) Math.exp(-(shaft.time - LEG) / 200f));
            case DARK, WAITING -> 0.6f;
            case ARRIVING -> 0.6f + 0.4f * Math.min(1, shaft.time / (float) (shaft.hit == 2 ? HIT_AT + HIT_LASTS : LAST_LEG));
            case OPENING -> 1;
            default -> 0;
        };
        boolean moving = shaft.phase != Phase.IDLE && shaft.phase != Phase.CLOSING && shaft.phase != Phase.SHUT;
        boolean nowhere = Stray.is(shaft.at) && (shaft.phase == Phase.IDLE || shaft.phase == Phase.OPENING); // it says nothing at all
        float was = depth(shaft, shaft.left), will = depth(shaft, shaft.to), depth = nowhere ? -1 : !moving ? depth(shaft, shaft.at) : was == LiftPanelEntity.CROSS || will == LiftPanelEntity.CROSS ? gone < 0.5f ? was : will : was + (will - was) * gone; // there is nothing to count on the way to a cross
        for (int stop : shaft.phase == Phase.IDLE ? new int[] {shaft.at} : new int[] {shaft.left, shaft.to}) {
            Lift end = shaft.end(server, stop);
            if (end == null || !end.loaded()) continue;
            for (boolean inside : new boolean[] {false, true})
                if (end.level().getBlockEntity(end.panel(inside)) instanceof LiftPanelEntity panel) {
                    boolean chosen = inside && shaft.phase == Phase.IDLE && shaft.want != NONE; // where it has been told to go next is all it says
                    if (chosen && !nowhere) panel.show(Math.round(depth(shaft, shaft.want)), depth(shaft, shaft.want) > depth ? -1 : 1);
                    else panel.show(Math.round(depth), !moving || nowhere ? 0 : shaft.to != TOP && (shaft.to == Practice.STOP || was == LiftPanelEntity.CROSS) || will > was || will == was && shaft.stray.down ? -1 : 1);
                }
        }
    }

    /** Which floor a stop is on, as the panels count them: 0 at the surface, 1 for the first floor below. Both cars of a floor say its number. On the way to where there is none, it counts to where it was sent. */
    private static float depth(Shaft shaft, int stop) {
        if (Stray.is(stop)) stop = shaft.stray.next;
        if (stop == Practice.STOP) {
            if (!shaft.practice.lured) return LiftPanelEntity.CROSS;
            stop = shaft.practice.next;
        }
        return stop == TOP ? 0 : 1 + (stop >= DOWN ? stop - DOWN : stop);
    }

    // ---- kept with the world
    private static Lifts load(CompoundTag tag, HolderLookup.Provider registries) {
        Lifts lifts = new Lifts();
        for (Tag each : tag.getList("Lifts", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) each;
            Shaft shaft = new Shaft(lifts.shafts.size(), ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("World"))), BlockPos.of(t.getLong("Top")), Direction.from2DDataValue(t.getInt("Facing")));
            shaft.at = shaft.to = shaft.left = t.contains("At") ? t.getInt("At") : TOP;
            shaft.deepest = t.contains("Deepest") ? t.getInt("Deepest") : -1;
            shaft.built = t.getBoolean("Built");
            if (shaft.at == Practice.STOP) shaft.at = shaft.to = shaft.left = TOP; // whoever kept it is not here
            shaft.epoch = t.getInt("Epoch");
            shaft.site = t.getBoolean("Site");
            shaft.born = t.contains("Since") ? t.getLong("Since") : now(); // older worlds counted days of the game: theirs stands until the next Sunday
            if (shaft.built && t.getInt("Form") < FORM) { // from when there was less below: a bare room, or no power and no locks
                shaft.epoch++;
                shaft.built = false;
                shaft.at = shaft.to = shaft.left = TOP;
                shaft.deepest = -1;
            }
            shaft.melt.load(t);
            shaft.purge.load(t);
            shaft.stray.load(t);
            shaft.practice.load(t);
            for (long dent : t.getLongArray("Dents")) shaft.dents.add(BlockPos.of(dent));
            lifts.shafts.add(shaft);
        }
        return lifts;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Shaft shaft : shafts) {
            CompoundTag t = new CompoundTag();
            t.putString("World", shaft.world.location().toString());
            t.putLong("Top", shaft.top.asLong());
            t.putInt("Facing", shaft.facing.get2DDataValue());
            t.putInt("At", shaft.at);
            t.putInt("Deepest", shaft.deepest);
            t.putBoolean("Built", shaft.built);
            t.putInt("Form", FORM);
            t.putInt("Epoch", shaft.epoch);
            if (shaft.site) t.putBoolean("Site", true);
            t.putLong("Since", shaft.born);
            shaft.melt.save(t);
            shaft.purge.save(t);
            shaft.stray.save(t);
            shaft.practice.save(t);
            t.putLongArray("Dents", shaft.dents.stream().mapToLong(BlockPos::asLong).toArray());
            list.add(t);
        }
        tag.put("Lifts", list);
        return tag;
    }
}
