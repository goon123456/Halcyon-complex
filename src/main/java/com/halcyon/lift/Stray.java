package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.deco.Lamp;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.facility.StrayRooms;
import com.halcyon.facility.Underground;
import com.halcyon.infection.Infection;
import com.halcyon.lift.Lifts.Phase;
import com.halcyon.lift.Lifts.Shaft;
import com.halcyon.network.LiftPayload;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

/**
 * Once in a while a lift stops where there is no stop: see {@link StrayRooms}. Its lamps go out one after the other, from the far end towards the lift,
 * and with the last of them the lift goes on, whoever is in it. For those who are not another one comes. It is not the same lift. It brings them
 * to where the others are, and leaves something in them for it.
 * The place lies beside the real layout of some floor, so it goes when that layout does, and no floor has more than one of it in a layout.
 */
final class Stray {
    private static final int FIRST = -200, ASIDE = 1216;
    /** One ride in so many, and how many quiet rides there are at least between two. */
    private static final int ODDS = 8, CALM = 4;
    /** How long the lift stays, how long at most once the door at the end has been opened, and for how long the lamps go out before that. */
    private static final int STAYS = 1200, OPENED = 800, DYING = 640, LAST = 80;
    /** For those left behind: when the lift behind the doors changes, when it opens, and when it stops asking. */
    private static final int GROWS = 200, OPENS = 360, TAKES = OPENS + 1200, BOARDING = 100;
    /** Of the way in the dark. */
    private static final int SWALLOWED = 24, INSIDE = 90;
    /** A scripted check gets no stop it did not ask for. */
    private static final boolean CHANCE = System.getProperty("halcyon.shots") == null;
    private static final float COSTS = 0.2f, AT_MOST = 0.9f;
    static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Halcyon.id("annex/vault_wrong_stop"));

    private final Shaft shaft;
    /** Where the lift was really going. */
    int next = Lifts.TOP;
    /** And whether that is down from where it came from. */
    boolean down;
    /** On which floors this layout has had one already, one bit each, and which layout that was. */
    private int used, layout;
    private int calm;

    // not kept: after a restart the lift stays its whole time again, and the other one comes again
    private int stood, goes;
    private final Map<Integer, Left> left = new HashMap<>();

    private static final class Left {
        int time, boarding, shutting, dark = -1;
        final Set<UUID> riders = new HashSet<>();
    }

    Stray(Shaft shaft) {
        this.shaft = shaft;
    }

    static boolean is(int stop) { return stop <= FIRST; }
    static int stop(int floor) { return FIRST - floor; }
    static int floor(int stop) { return FIRST - stop; }

    static BlockPos middle(int id, int epoch) {
        return new BlockPos(Underground.middleX(id) + ASIDE, Underground.LEVEL, Underground.middleZ(epoch));
    }

    // ---- on the way
    /** Where a ride really ends: where it was sent, or here. */
    int turn(MinecraftServer server, int to, boolean anyone, boolean forced) {
        if (!anyone || is(shaft.at) || shaft.melt.running() || shaft.purge.running()) return to;
        if (layout != shaft.epoch) {
            layout = shaft.epoch;
            used = 0;
        }
        if (!forced) {
            if (!CHANCE || shaft.deepest < 0) return to; // the first time down is what it says it is
            if (calm > 0) { calm--; return to; }
            if (server.overworld().random.nextInt(ODDS) != 0) return to;
        }
        List<Integer> free = new ArrayList<>(); // never on the floor they come from or go to: the way there is hidden by the change of worlds
        for (int floor = 0; floor < Underground.FLOORS; floor++)
            if ((used & 1 << floor) == 0 && floor != on(shaft.at) && floor != on(to) && server.getLevel(Lift.floor(floor)) != null) free.add(floor);
        if (free.isEmpty()) return to;
        int floor = free.get(server.overworld().random.nextInt(free.size()));
        used |= 1 << floor;
        calm = CALM;
        next = to;
        down = to != Lifts.TOP && on(to) > on(shaft.at);
        Halcyon.LOGGER.info("STRAY lift {} will stop beside floor {} on its way from {} to {}", shaft.id, floor, shaft.at, to);
        return stop(floor);
    }

    private static int on(int stop) {
        return stop >= Lifts.DOWN ? stop - Lifts.DOWN : stop;
    }

    private static Rotation turned(Direction facing) {
        return switch (facing) { case NORTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.CLOCKWISE_90; case EAST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; };
    }

    /** From the drawing to the world. */
    private static BlockPos real(Lift car, BlockPos drawn) {
        return car.at(0, 0, 4).offset(drawn.offset(-StrayRooms.MIDDLE, 0, 0).rotate(turned(car.facing())));
    }

    /** Before the car itself, which belongs in front of it. */
    void build(Lift car) {
        long seed = car.middle().asLong() ^ car.level().getSeed() + Lift.index(car.level());
        StrayRooms.draw(seed).place(car.level(), real(car, BlockPos.ZERO), turned(car.facing()), true);
        if (car.level().getBlockEntity(real(car, StrayRooms.CASE)) instanceof com.halcyon.deco.StorageEntity box) box.setLootTable(LOOT, car.level().random.nextLong());
        else Halcyon.LOGGER.warn("STRAY there is no case at {}", real(car, StrayRooms.CASE));
    }

    void arrived() {
        stood = 0;
        goes = STAYS;
    }

    /** It could not go because somebody stood in the doors: it tries again before long. */
    void stuck() {
        stood = goes - LAST;
    }

    /** One tick of standing there with its doors open. */
    void stand(MinecraftServer server, Lifts lifts, Lift car) {
        if (goes == 0) goes = STAYS;
        int t = ++stood, left = goes - t;
        ServerLevel level = car.level();
        if (car.loaded() && t % 5 == 0) {
            if (car.door() != null) car.door().hold(true);
            car.lamps(true, left < 200);
            BlockState door = level.getBlockState(real(car, StrayRooms.WAY));
            if (left > OPENED && door.hasProperty(BlockStateProperties.OPEN) && door.getValue(BlockStateProperties.OPEN)) {
                goes = t + OPENED;
                Halcyon.LOGGER.info("STRAY the door at the end is open");
            }
        }
        List<BlockPos> lamps = StrayRooms.lamps();
        int out = left > DYING ? 0 : Math.min(lamps.size(), 1 + (DYING - left) * lamps.size() / (DYING - LAST));
        for (int i = 0; i < out; i++) {
            BlockPos at = real(car, lamps.get(i));
            if (!level.isLoaded(at) || !lit(level, at)) continue;
            Lamp.kill(level, at);
            level.playSound(null, at, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.6f, 0.5f);
        }
        if (left == 200) sound(car, ModSounds.LIFT_START.get(), 1.6f, 0.7f);
        if (left == LAST || left == LAST / 2) sound(car, ModSounds.LIFT_DING.get(), 1.6f, 0.55f);
        if (left <= 0) lifts.send(server, shaft, next);
    }

    private static boolean lit(ServerLevel level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return state.getBlock() instanceof Lamp && !state.getValue(Lamp.DEAD);
    }

    private static void sound(Lift car, SoundEvent sound, float volume, float pitch) {
        car.level().playSound(null, car.at(0, 2, 2), sound, SoundSource.BLOCKS, volume, pitch);
    }

    // ---- without them
    private boolean there(ServerPlayer player) {
        return Math.abs(player.getX() - middle(shaft.id, shaft.epoch).getX()) < 128 && Math.abs(player.getZ() - middle(shaft.id, shaft.epoch).getZ()) < 128 && Underground.epoch(player.getZ()) == shaft.epoch;
    }

    /** Looks for those the lift has left behind. It asks where people are and keeps nothing, so nobody who comes back into the game there is forgotten. */
    void tick(MinecraftServer server, Lifts lifts) {
        if (used == 0 && left.isEmpty()) return;
        if (server.getTickCount() % 10 == 0 && layout == shaft.epoch)
            for (ServerPlayer player : shaft.under(server, p -> p.isAlive() && !p.isSpectator() && there(p))) {
                int stop = stop(Lift.index(player.level()));
                if (shaft.at != stop && !left.containsKey(stop)) {
                    left.put(stop, new Left());
                    Halcyon.LOGGER.info("STRAY {} is left behind beside floor {}", player.getScoreboardName(), floor(stop));
                }
            }
        left.entrySet().removeIf(e -> {
            Lift car = shaft.end(server, e.getKey());
            return car == null || !wait(server, car, e.getValue());
        });
    }

    /** @return false once nobody is left there */
    private boolean wait(MinecraftServer server, Lift car, Left it) {
        if (it.dark >= 0) return ride(server, car, it);
        ServerLevel level = car.level();
        List<ServerPlayer> all = level.getPlayers(p -> p.isAlive() && !p.isSpectator() && Underground.id(p.getX()) == shaft.id && there(p));
        if (all.isEmpty() || shaft.at == stop(Lift.index(level))) return false;
        if (!car.loaded()) return true;
        int t = ++it.time;
        SlidingDoorEntity door = car.door();
        if (t == 1) {
            car.lamps(false, false);
            if (door != null) door.hold(false);
            for (boolean inside : new boolean[] {false, true}) if (level.getBlockEntity(car.panel(inside)) instanceof LiftPanelEntity panel) panel.show(-1, 0);
            for (BlockPos lamp : StrayRooms.lamps()) Lamp.kill(level, real(car, lamp));
        }
        // it comes up the hallway from the far end, and then it is behind the doors
        for (int i = 0; i < 4; i++) if (t == 40 + 36 * i)
            level.playSound(null, real(car, new BlockPos(StrayRooms.MIDDLE, 1, 50 - 15 * i)), ModSounds.ALIVE_BREATH.get(), SoundSource.HOSTILE, 1.6f, 0.75f - 0.05f * i);
        if (t == GROWS) grow(car);
        if (t == GROWS + 20) sound(car, ModSounds.LIFT_SCRAPE.get(), 1.8f, 0.6f);
        if (t == GROWS + 90) sound(car, ModSounds.LIFT_STOP.get(), 1.6f, 0.6f);
        if (t == OPENS - 20) sound(car, ModSounds.LIFT_DING.get(), 1.6f, 0.4f);
        if (t < OPENS) return true;
        List<ServerPlayer> aboard = Lifts.players(car);
        aboard.removeIf(p -> !all.contains(p));
        if (it.shutting == 0) {
            if (t % 5 == 0) {
                if (door != null) door.hold(true);
                car.lamps(false, true);
            }
            if ((t - OPENS) % 90 == 30) sound(car, ModSounds.ALIVE_BREATH.get(), 1.2f, 0.6f);
            if (t >= TAKES) { // it does not wait to be asked for ever, and some cannot walk
                take(car, it, all);
                return true;
            }
            it.boarding = aboard.isEmpty() || door != null && door.moving() ? 0 : it.boarding + 1;
            if (it.boarding > (aboard.size() == all.size() ? 20 : BOARDING)) it.shutting = 1;
            return true;
        }
        if (it.shutting++ % 40 == 1 && door != null) door.hold(false);
        if (aboard.isEmpty()) { // out again
            it.shutting = it.boarding = 0;
            return true;
        }
        if (door == null || !door.opening() && !door.moving() || it.shutting > 300) take(car, it, aboard);
        return true;
    }

    /** What the car has become: the same car, but grown. */
    private static void grow(Lift car) {
        ServerLevel level = car.level();
        BlockState flesh = ModBlocks.FLESH_BLOCK.get().defaultBlockState();
        for (int u = -1; u <= 4; u++) for (int f = -3; f <= 3; f++) for (int r = -3; r <= 3; r++) {
            BlockPos at = car.at(r, u, f);
            BlockState state = level.getBlockState(at);
            if (state.is(ModBlocks.PLATING.get()) || state.is(ModBlocks.HAZARD_CONCRETE.get()) || state.is(ModBlocks.GRATE.get()) || state.is(ModBlocks.DENTED_PLATING.get())) level.setBlock(at, flesh, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        sound(car, ModSounds.ALIVE_CLOSE.get(), 1.6f, 0.7f);
    }

    private void take(Lift car, Left it, List<ServerPlayer> who) {
        it.dark = 0;
        it.riders.clear();
        who.forEach(p -> it.riders.add(p.getUUID()));
        Lifts.tell(who, LiftPayload.Step.DARK);
        Halcyon.LOGGER.info("STRAY the other one takes {} of those left beside floor {}, after {} ticks", who.size(), Lift.index(car.level()), it.time);
    }

    /** Swallowed, for a while nothing but the sound of it, and then they are in the lift with the others. */
    private boolean ride(MinecraftServer server, Lift car, Left it) {
        List<ServerPlayer> riders = new ArrayList<>();
        for (UUID id : it.riders) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer p && p.isAlive()) riders.add(p);
        int t = ++it.dark;
        if (t == 14) for (ServerPlayer p : riders) p.playNotifySound(ModSounds.STOMACH_GULP.get(), SoundSource.HOSTILE, 1.2f, 0.7f);
        if (t == SWALLOWED) for (ServerPlayer p : riders) {
            p.playNotifySound(ModSounds.STOMACH_INSIDE.get(), SoundSource.HOSTILE, 1.1f, 0.8f);
            if (!Infection.immune(p)) Infection.set(p, Math.max(Infection.get(p), Math.min(AT_MOST, Infection.get(p) + COSTS)));
        }
        if (t < INSIDE) return true;
        if (t == INSIDE) {
            Lift to = shaft.phase == Phase.IDLE ? shaft.end(server, shaft.at) : null;
            if (to == null) { // it is under way with somebody: they have to wait for it
                it.dark--;
                return true;
            }
            for (ServerPlayer p : riders) {
                Lifts.bring(p, to.level(), Vec3.atBottomCenterOf(to.at(0, 0, 0)));
                Halcyon.LOGGER.info("STRAY {} is brought to stop {}, infection {}", p.getScoreboardName(), shaft.at, Infection.get(p));
            }
            return true;
        }
        if (t == INSIDE + 40) {
            Lifts.tell(riders, LiftPayload.Step.LIGHT);
            for (ServerPlayer p : riders) p.level().playSound(null, p.blockPosition(), ModSounds.STOMACH_VOMIT.get(), SoundSource.PLAYERS, 0.9f, 0.9f);
        }
        if (t < INSIDE + 50) return true;
        Lifts.tell(riders, LiftPayload.Step.STOP);
        it.dark = -1; // and back for the rest of them, if there are any
        it.riders.clear();
        it.time = GROWS + 60;
        it.boarding = it.shutting = 0;
        return true;
    }

    // ---- kept with the world
    void load(CompoundTag tag) {
        if (!tag.contains("Stray")) return;
        CompoundTag t = tag.getCompound("Stray");
        next = t.getInt("Next");
        down = t.getBoolean("Down");
        used = t.getInt("Used");
        layout = t.getInt("Layout");
        calm = t.getInt("Calm");
    }

    void save(CompoundTag tag) {
        CompoundTag t = new CompoundTag();
        t.putInt("Next", next);
        t.putBoolean("Down", down);
        t.putInt("Used", used);
        t.putInt("Layout", layout);
        t.putInt("Calm", calm);
        tag.put("Stray", t);
    }
}
