package com.halcyon.facility;

import com.halcyon.deco.Lamp;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Lifts;
import com.halcyon.lift.Meltdown;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * An underground that comes apart: how the reactor is made to do it, how long that leaves, which way is up, and what comes down meanwhile.
 * lift/Meltdown.java keeps the time. Only what nobody stands on is broken, so the way back is never shut, and nobody can dig any better than before.
 */
public final class Ruin {
    private static final TagKey<Block> WALLS = TagKey.create(net.minecraft.core.registries.Registries.BLOCK, com.halcyon.Halcyon.id("annex_walls"));
    static final int CORE = Underground.FLOORS - 1;
    /** Blocks a second that people make on the way, counted along the corridors, and what they get on top of it. */
    private static final float PACE = 3.6f;
    private static final int SPARE = 45;
    /** The real way is longer than the straight lines it is taken for, most of all through the caves of the Core. */
    private static final float WINDING = 1.35f;

    private Ruin() {}

    /** The reactor's console, once its floor has power. The first time it warns, the second time it does it. */
    static boolean overload(Player player, Annex.Place place) {
        Meltdown melt = Lifts.get(place.level().getServer()).melt(place.id());
        if (melt == null || melt.running() || place.epoch() != melt.epoch()) {
            return false;
        }
        if (melt.arm(place.level().getGameTime())) {
            return true;
        }
        if (com.halcyon.Config.SHARED_ANNEX.get() && player instanceof ServerPlayer who) ask(who, place);
        else begin(place);
        return true;
    }

    // ---- whoever is below has a say in it
    /** Who has said what about one reactor, and until when they can. */
    private static final class Vote {
        final Annex.Place place;
        final long until;
        final java.util.Set<java.util.UUID> yes = new java.util.HashSet<>(), no = new java.util.HashSet<>();
        Vote(Annex.Place place, long until) { this.place = place; this.until = until; }
    }
    private static final java.util.Map<Integer, Vote> VOTES = new java.util.HashMap<>();
    /** How long they have to answer and how long nobody is asked again, in ticks, and how long somebody has to have done nothing not to be counted, in milliseconds. */
    private static final int ANSWERS = 1200, RESTS = 1200, IDLE = 300_000;

    private static List<ServerPlayer> voters(net.minecraft.server.MinecraftServer server, Annex.Place place) {
        return server.getPlayerList().getPlayers().stream().filter(p -> p.isAlive() && !p.isSpectator() && under(p, place.id(), place.epoch()) && net.minecraft.Util.getMillis() - p.getLastActionTime() < IDLE).toList();
    }

    /** Somebody at the console wants it. Whoever works it has said yes by that, and everybody else below is asked. */
    private static void ask(ServerPlayer who, Annex.Place place) {
        long now = who.server.overworld().getGameTime();
        Vote vote = VOTES.get(place.id());
        if (vote != null && (vote.place.epoch() != place.epoch() || now > vote.until + RESTS || now < vote.until - ANSWERS)) vote = null;
        if (vote != null && now > vote.until) { // they said no just now
            place.level().playSound(null, who.blockPosition(), ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.6f, 0.5f);
            return;
        }
        boolean first = vote == null;
        if (first) VOTES.put(place.id(), vote = new Vote(place, now + ANSWERS));
        vote.no.remove(who.getUUID());
        vote.yes.add(who.getUUID());
        if (settle(who.server, vote) || !first) return;
        for (ServerPlayer other : voters(who.server, place)) if (other != who) {
            other.sendSystemMessage(Component.translatableWithFallback("halcyon.end.vote", "%s is about to overload the reactor. Everyone still below will die. %s %s", who.getDisplayName(), choice("yes", "Let it blow"), choice("no", "Stop it")));
            other.playNotifySound(ModSounds.SWITCH.get(), SoundSource.AMBIENT, 0.8f, 0.6f);
        }
    }

    private static Component choice(String what, String text) {
        return net.minecraft.network.chat.ComponentUtils.wrapInSquareBrackets(Component.translatableWithFallback("halcyon.end.vote." + what, text)).withStyle(s -> s.withColor(what.equals("yes") ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.GREEN)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/reactor " + what)));
    }

    /** /reactor yes, or no. False if nobody has asked them. */
    public static boolean answer(ServerPlayer who, boolean yes) {
        for (Vote vote : VOTES.values()) if (under(who, vote.place.id(), vote.place.epoch()) && who.isAlive() && !who.isSpectator() && who.server.overworld().getGameTime() <= vote.until) {
            (yes ? vote.no : vote.yes).remove(who.getUUID());
            (yes ? vote.yes : vote.no).add(who.getUUID());
            settle(who.server, vote);
            return true;
        }
        return false;
    }

    /** Sets it off if more than half of those who are below by now want it. */
    private static boolean settle(net.minecraft.server.MinecraftServer server, Vote vote) {
        Meltdown melt = Lifts.get(server).melt(vote.place.id());
        List<ServerPlayer> all = voters(server, vote.place);
        long yes = all.stream().filter(p -> vote.yes.contains(p.getUUID())).count();
        if (melt == null || melt.running() || melt.epoch() != vote.place.epoch() || yes == 0 || yes * 2 <= all.size()) return false;
        VOTES.remove(vote.place.id());
        com.halcyon.Halcyon.LOGGER.info("{} of {} below want the reactor of lift {} to go", yes, all.size(), vote.place.id());
        begin(vote.place);
        return true;
    }

    /** People leave and die while the others make up their minds. */
    static void votes(net.minecraft.server.MinecraftServer server) {
        if (VOTES.isEmpty() || server.getTickCount() % 20 != 0) return;
        long now = server.overworld().getGameTime();
        for (Vote vote : List.copyOf(VOTES.values())) {
            if (now > vote.until + RESTS) VOTES.remove(vote.place.id());
            else if (now <= vote.until) settle(server, vote);
        }
    }

    private static int begin(Annex.Place place) {
        int seconds = seconds(place.plan());
        com.halcyon.Halcyon.LOGGER.info("The reactor under lift {} goes in {} seconds", place.id(), seconds);
        Lifts.get(place.level().getServer()).melt(place.id()).begin(place.level().getServer(), seconds * 20);
        return seconds;
    }

    /** For commands: at once, whatever floor they are on. 0 seconds for as long as it would really take. Returns how long, or 0 if they are not in one. */
    public static int begin(ServerPlayer player, int seconds) {
        Annex.Place place = Annex.place(player.level(), player.blockPosition());
        Meltdown melt = place == null ? null : Lifts.get(player.server).melt(place.id());
        if (melt == null || place.epoch() != melt.epoch()) return 0;
        if (seconds <= 0) return begin(place);
        melt.begin(player.server, seconds * 20);
        return seconds;
    }

    /** Where the way up from a floor starts, in the plan: its lift. */
    private static BlockPos up(int floor) {
        return new BlockPos(0, Underground.HEIGHTS[floor], 0);
    }

    /** How far it is from the reactor to the lift of its floor, going round corners. */
    static int way(Underground u) {
        return Math.abs(u.things.reactor.getX()) + Math.abs(u.things.reactor.getZ());
    }

    static int seconds(Underground u) {
        return Math.round((SPARE + way(u) * WINDING / PACE) / 5) * 5;
    }

    /** Whether they are down there, in this lift's underground. */
    public static boolean under(ServerPlayer player, int id, int epoch) {
        return Lift.below(player.level()) && Underground.id(player.getX()) == id && Underground.epoch(player.getZ()) == epoch;
    }

    // ---- the power
    /** The reactor was all the power there is: from the moment it is set off no floor has any, whatever fuses it got. */
    static boolean dark(@Nullable Annex.Place place) {
        Meltdown melt = place == null ? null : melt(place);
        return melt != null && melt.running() && melt.epoch() == place.epoch();
    }

    /** The lamps of a floor that are still to go out, the ones furthest from somebody first. */
    private record Going(ServerLevel level, List<BlockPos> lamps, BlockPos last, int[] next, int[] time) {}
    private static final List<Going> GOING = new ArrayList<>();
    /** How many blocks a tick the dark comes nearer. */
    private static final double COMES = 2.6;
    private static final int FROM = 110;

    /** Every light on every floor goes out, down to those with a battery. Only the klaxons still flash, and the car of the lift has its own. */
    public static void blackout(net.minecraft.server.MinecraftServer server, int id, int epoch) {
        for (int floor = 0; floor < Underground.FLOORS; floor++) {
            ServerLevel level = server.getLevel(Lift.floor(floor));
            if (level == null) continue;
            Annex.Place place = new Annex.Place(level, id, epoch, floor);
            BlockPos middle = place.real(up(floor)), from = level.players().stream().filter(p -> under(p, id, epoch)).map(ServerPlayer::blockPosition).findFirst().orElse(middle);
            if (level.getChunkSource().getLoadedChunksCount() == 0) continue; // the rest go out as they are loaded: Annex.onTick
            List<BlockPos> lamps = new ArrayList<>(place.everyLamp(null));
            lamps.sort(java.util.Comparator.comparingDouble(at -> -at.distSqr(from)));
            for (BlockPos door : place.doors(null)) {
                if (level.isLoaded(door)) open(level, door);
                else Annex.away(level, door);
            }
            GOING.add(new Going(level, lamps, from, new int[1], new int[1]));
            for (ServerPlayer player : level.players()) if (under(player, id, epoch)) player.playNotifySound(ModSounds.BLACKOUT.get(), SoundSource.AMBIENT, 1, .85f);
        }
    }

    /** Without power nothing holds a door shut. */
    static void open(ServerLevel level, BlockPos at) {
        if (level.getBlockEntity(at) instanceof com.halcyon.deco.SlidingDoorEntity door) door.set(true);
    }

    private static boolean goOut(Going going) {
        double left = Math.max(0, FROM - ++going.time[0] * COMES);
        for (; going.next[0] < going.lamps.size() && (left == 0 || going.lamps.get(going.next[0]).distSqr(going.last) >= left * left); going.next[0]++) {
            BlockPos at = going.lamps.get(going.next[0]);
            if (!going.level.isLoaded(at)) {
                Annex.away(going.level, at);
                continue;
            }
            Lamp.kill(going.level, at);
            if (going.next[0] % 3 == 0 && at.closerThan(going.last, 50)) going.level.playSound(null, at, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1.2f, .55f + going.level.random.nextFloat() * .2f);
        }
        return going.next[0] >= going.lamps.size();
    }

    // ---- what comes down
    private record Piece(FallingBlockEntity what, BlockState state) {}
    private static final List<Piece> FALLING = new ArrayList<>();

    /** Between the shocks: dust out of the ceiling, and now and then a piece of it. */
    public static void crumble(ServerLevel any, List<ServerPlayer> players, float how) {
        java.util.Map<ServerLevel, List<ServerPlayer>> floors = new java.util.LinkedHashMap<>(); // every floor is a world of its own
        for (ServerPlayer player : players) floors.computeIfAbsent(player.serverLevel(), l -> new ArrayList<>()).add(player);
        floors.forEach((level, there) -> crumble0(level, there, how));
    }

    private static void crumble0(ServerLevel level, List<ServerPlayer> players, float how) {
        RandomSource r = level.random;
        for (ServerPlayer player : players) {
            BlockPos at = player.blockPosition();
            if (r.nextFloat() < .15f + .45f * how) for (int i = 0; i < 12; i++) if (drop(level, at.offset(r.nextInt(21) - 10, 1, r.nextInt(21) - 10), r)) break;
            for (int i = 0; i < 4; i++) {
                BlockPos.MutableBlockPos p = at.offset(r.nextInt(15) - 7, 1, r.nextInt(15) - 7).mutable();
                int high = 0;
                while (high < 12 && level.getBlockState(p).isAir()) { p.move(Direction.UP); high++; }
                BlockState roof = level.getBlockState(p);
                if (high > 1 && high < 12 && roof.is(WALLS)) level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, roof), p.getX() + .5, p.getY() - .1, p.getZ() + .5, 7, .4, 0, .4, 0);
            }
        }
    }

    /** One shock round everybody who is down there. how: 0 at the start, 1 at the end. */
    public static void quake(ServerLevel any, List<ServerPlayer> players, float how) {
        java.util.Map<ServerLevel, List<ServerPlayer>> floors = new java.util.LinkedHashMap<>(); // every floor is a world of its own
        for (ServerPlayer player : players) floors.computeIfAbsent(player.serverLevel(), l -> new ArrayList<>()).add(player);
        floors.forEach((level, there) -> quake0(level, there, how));
    }

    private static void quake0(ServerLevel level, List<ServerPlayer> players, float how) {
        RandomSource r = level.random;
        for (ServerPlayer player : players) {
            BlockPos at = player.blockPosition();
            for (int i = 0, left = 5 + (int) (how * 9); i < 90 && left > 0; i++) if (drop(level, at.offset(r.nextInt(19) - 9, 1, r.nextInt(19) - 9), r)) left--;
            int fires = how > .2f ? 1 + r.nextInt(2) : 0;
            float dark = .05f + .20f * how;
            for (BlockPos p : BlockPos.randomBetweenClosed(r, 1400, at.getX() - 14, at.getY() - 1, at.getZ() - 14, at.getX() + 14, at.getY() + 9, at.getZ() + 14)) {
                if (!level.isLoaded(p)) continue;
                BlockState state = level.getBlockState(p);
                if (state.getBlock() instanceof Lamp lamp && lamp.kind() != Lamp.Kind.ALARM && state.getValue(Lamp.LIT) && r.nextFloat() < dark * 4) {
                    level.setBlock(p, state.setValue(Lamp.DEAD, true).setValue(Lamp.LIT, false), Block.UPDATE_CLIENTS);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX() + .5, p.getY() + .5, p.getZ() + .5, 14, .2, .1, .2, .2);
                    level.playSound(null, p, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1, .7f);
                } else if ((state.is(ModBlocks.STEEL_PIPE) || state.is(ModBlocks.RUSTED_PIPE)) && r.nextInt(30) == 0) {
                    level.setBlock(p, ModBlocks.BURST_PIPE.get().withPropertiesOf(state), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    level.playSound(null, p, ModSounds.STEAM.get(), SoundSource.BLOCKS, 1.2f, 1);
                } else if (fires > 0 && state.isAir() && !p.closerThan(at, 4) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && wall(level, p)) {
                    level.setBlock(p, Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL); // against a wall, so that there is a way past it
                    fires--;
                }
            }
        }
    }

    private static boolean wall(Level level, BlockPos p) {
        int free = 0;
        boolean wall = false;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(p.relative(side)).isAir()) free++;
            else wall |= level.getBlockState(p.relative(side)).isFaceSturdy(level, p.relative(side), side.getOpposite());
        }
        return wall && free == 3 && Direction.Plane.HORIZONTAL.stream().anyMatch(side -> level.getBlockState(p.relative(side, 2)).isAir() && level.getBlockState(p.relative(side.getOpposite())).isFaceSturdy(level, p.relative(side.getOpposite()), side));
    }

    /** Breaks a piece out of the ceiling over some place, if there is one with only rock behind it. It smashes when it lands and leaves nothing in the way. */
    private static boolean drop(ServerLevel level, BlockPos under, RandomSource r) {
        if (!level.isLoaded(under) || !level.getBlockState(under).isAir()) return false;
        BlockPos.MutableBlockPos p = under.mutable();
        int high = 0;
        while (high < 16 && level.getBlockState(p).isAir()) { p.move(Direction.UP); high++; }
        BlockState roof = level.getBlockState(p);
        if (high < 2 || high == 16 || !roof.is(WALLS) || !roof.isCollisionShapeFullBlock(level, p) || roof.hasBlockEntity()) return false;
        if (roof.is(ModBlocks.PLATING.get()) || roof.is(ModBlocks.DENTED_PLATING.get())) return false; // the car of a lift: it is the way out, and nobody in it is to be knocked off its panel
        BlockPos above = p.above();
        if (level.getBlockState(above).is(Blocks.DEEPSLATE) && r.nextBoolean()) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        FallingBlockEntity piece = FallingBlockEntity.fall(level, p.below(), roof);
        piece.dropItem = false;
        piece.disableDrop();
        piece.setHurtsEntities(1.2f, 5);
        FALLING.add(new Piece(piece, roof));
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, roof), p.getX() + .5, p.getY() - .1, p.getZ() + .5, 24, .5, .1, .5, .05);
        return true;
    }

    /** A piece of whatever is over this place, for lift/Rush.java. */
    public static void fall(ServerLevel level, BlockPos under) {
        drop(level, under, level.random);
    }

    /** They end in dust. */
    public static void tick() {
        GOING.removeIf(Ruin::goOut);
        for (Iterator<Piece> i = FALLING.iterator(); i.hasNext(); ) {
            Piece piece = i.next();
            if (!piece.what.isRemoved()) continue;
            i.remove();
            if (!(piece.what.level() instanceof ServerLevel level)) continue;
            Vec3 at = piece.what.position();
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, piece.state), at.x, at.y + .3, at.z, 50, .5, .25, .5, .12);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + .2, at.z, 6, .4, .1, .4, .02);
            level.playSound(null, at.x, at.y, at.z, piece.state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.4f, .5f + level.random.nextFloat() * .2f);
        }
    }

    public static void forget() {
        VOTES.clear();
        FALLING.clear();
        GOING.clear();
    }

    /** Whatever lived at the site above goes with it. */
    public static void quiet(net.minecraft.server.MinecraftServer server, int id) {
        Residents.above(server, id).forEach(Mob::kill);
    }

    /** How much more there is to meet, and how much sooner, in an underground that has come back this many times. */
    static int more(int times) { return Mth.clamp(times, 0, 3); }
    static float sooner(int times) { return Math.max(.5f, 1 - .15f * times); }

    static Meltdown melt(Annex.Zone zone) {
        int id = zone instanceof Annex.Place p ? p.id() : ((Site) zone).id();
        return Lifts.get(zone.level().getServer()).melt(id);
    }

    static void toughen(Annex.Zone zone, Mob mob) {
        Meltdown melt = melt(zone);
        if (melt != null) Meltdown.toughen(mob, melt.times());
    }
}
