package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.deco.Fixture;
import com.halcyon.deco.Klaxon;
import com.halcyon.deco.Wet;
import com.halcyon.lift.Lifts;
import com.halcyon.registry.ModBlocks;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * The way out, for ears and eyes. Each crossing of the hallways has a klaxon on the side that leads back to the floor's lift, and so has each
 * room over its door. While they sound, only those between a player and their lift do, and they go off one after the other, away from the
 * player and towards the lift. Every other hallway stays dark and quiet.
 * To have them sound, call {@link #ring}. They stop by themselves when the time is up.
 */
public final class Klaxons {
    /** How far ahead of a player, in blocks on foot, and how fast the blast runs along the hallways, in blocks a tick. */
    private static final int AHEAD = 58;
    private static final float RUNS = 1.6f;
    private static final int PERIOD = 40, HURRIED = 26;

    private record Key(int id, int epoch) {}
    private static final class Ringing { long until; boolean hurry; }
    private static final Map<Key, Ringing> RINGING = new HashMap<>();

    private Klaxons() {}

    /**
     * Sounds them on every floor of one underground for so many ticks from now, for whoever is there and wherever they go. Call it once, or
     * again and again while something goes on. It is not kept when the server stops.
     * id, epoch: the lift, and the layout of its underground (Meltdown.epoch()). hurry: faster, for the last of it.
     */
    public static void ring(MinecraftServer server, int id, int epoch, int ticks, boolean hurry) {
        Ringing r = RINGING.computeIfAbsent(new Key(id, epoch), k -> new Ringing());
        r.until = server.overworld().getGameTime() + ticks;
        r.hurry = hurry;
    }

    public static void quiet(int id, int epoch) {
        RINGING.remove(new Key(id, epoch));
    }

    static void forget() {
        RINGING.clear();
    }

    static void tick(MinecraftServer server) {
        if (RINGING.isEmpty()) return;
        long now = server.overworld().getGameTime();
        for (Iterator<Map.Entry<Key, Ringing>> i = RINGING.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Key, Ringing> e = i.next();
            if (now >= e.getValue().until) { i.remove(); continue; }
            Set<BlockPos> done = new HashSet<>(); // they are numbered through all floors in the plan
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                if (player.isAlive() && !player.isSpectator() && Ruin.under(player, e.getKey().id, e.getKey().epoch)) lead(player, now, e.getValue().hurry ? HURRIED : PERIOD, done);
        }
    }

    private static void lead(ServerPlayer player, long now, int period, Set<BlockPos> done) {
        Annex.Place place = Annex.place(player.level(), player.blockPosition());
        if (place == null) return;
        List<Floor.Horn> way = place.plan().floors.get(place.floor()).wayOut(place.plan(player.blockPosition()));
        for (Floor.Horn horn : way) {
            if (way.getFirst().far() - horn.far() > AHEAD) return;
            if (due(horn.far(), now, period) && done.add(horn.at())) blow(place.level(), place.real(horn.at()), horn.face(), horn.facing(), horn.far(), horn.volume());
        }
        Lifts.Doorway lift = due(0, now, period) && (way.isEmpty() || way.getFirst().far() <= AHEAD) ? Lifts.get(player.server).arrival(player.server, place.id(), place.floor()) : null;
        if (lift != null && done.add(new BlockPos(0, Underground.HEIGHTS[place.floor()], 0))) blow(place.level(), lift.over(), AttachFace.WALL, lift.facing(), 0, 2.2f);
    }

    /** The same along some other way. "far" is how far it is from each to the end of that. */
    static void lead(Annex.Place place, List<Floor.Horn> way, long now, int period, Set<BlockPos> done) {
        for (Floor.Horn horn : way) {
            if (way.getFirst().far() - horn.far() > AHEAD) return;
            if (due(horn.far(), now, period) && done.add(horn.at())) blow(place.level(), place.real(horn.at()), horn.face(), horn.facing(), horn.far(), horn.volume());
        }
    }

    /** The further from the lift, the sooner. */
    private static boolean due(int far, long now, int period) {
        return Math.floorMod(now + (int) (far / RUNS), period) == 0;
    }

    private static void blow(ServerLevel level, BlockPos at, AttachFace face, Direction facing, int far, float volume) {
        if (!level.isLoaded(at)) return;
        BlockState state = level.getBlockState(at);
        if (!state.is(ModBlocks.KLAXON.get())) { // floors from before there were any get theirs now
            if (!gives(state)) return;
            state = state(face, facing).setValue(Wet.IN, state.is(Blocks.WATER));
            level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (System.getProperty("halcyon.shots") != null) Halcyon.LOGGER.info("KLAXON at {}, {} {}, {} from the lift{}", at.toShortString(), face, facing, far, volume > 0 ? "" : ", silent");
        Klaxon.blow(level, at, state, volume, 1.12f - 0.28f * Math.min(1, far / 200f));
    }

    /** Whether one may hang where this is: nothing, water, or only what grows and runs down a wall. */
    static boolean gives(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER) || state.getBlock() instanceof MultifaceBlock;
    }

    static BlockState state(AttachFace face, Direction facing) {
        return ModBlocks.KLAXON.get().defaultBlockState().setValue(Fixture.FACE, face).setValue(Fixture.FACING, facing);
    }

    /** For commands: so many seconds where they are. */
    public static int ring(ServerPlayer player, int seconds) {
        Annex.Place place = Annex.place(player.level(), player.blockPosition());
        if (place == null) return 0;
        if (seconds == 0) quiet(place.id(), place.epoch());
        else ring(player.server, place.id(), place.epoch(), seconds * 20, false);
        return 1;
    }

    /** For commands: whether every room of so many layouts is led out of, and how long the longest silence on the way is. */
    public static int test(int layouts) {
        int rooms = 0, wrong = 0, bare = 0, longest = 0, horns = 0, floors = 0;
        for (int i = 0; i < layouts; i++) {
            Underground u = new Underground(i * 7919L + 5);
            for (Floor floor : u.floors) {
                floors++;
                horns += floor.horns();
                bare += floor.bare();
                for (Floor.Piece p : u.pieces) {
                    if (p.floor() != floor.depth || p.room() == null || p.room().kind == Floor.Kind.LANDING) continue;
                    rooms++;
                    List<Floor.Horn> way = floor.wayOut(new BlockPos(p.room().x, floor.y, p.room().z));
                    if (way.isEmpty()) { wrong++; Halcyon.LOGGER.info("KLAXONS layout {} floor {}: nothing leads out of {}", i, floor.depth, p.name()); continue; }
                    int last = way.getFirst().far();
                    for (Floor.Horn h : way) { if (last - h.far() > 30) Halcyon.LOGGER.info("KLAXONS layout {} floor {}: {} blocks of silence before {} on the way out of {}", i, floor.depth, last - h.far(), h.at(), p.name()); longest = Math.max(longest, last - h.far()); last = h.far(); }
                    longest = Math.max(longest, last);
                }
            }
        }
        Halcyon.LOGGER.info("KLAXONS {} rooms on {} floors, {} without a way, {} klaxons a floor, {} places in all where none fits, longest gap {} blocks", rooms, floors, wrong, horns / Math.max(1, floors), bare, longest);
        return wrong == 0 ? 1 : 0;
    }
}
