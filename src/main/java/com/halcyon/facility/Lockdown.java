package com.halcyon.facility;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.deco.Growth;
import com.halcyon.deco.Lamp;
import com.halcyon.deco.Pipe;
import com.halcyon.deco.Shutter;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.hunt.Noise;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Meltdown;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Now and then a floor that has power loses it again. Sometimes that is all, and it comes back by itself after a while. Mostly it is a lockdown:
 * shutters come down round the part where people are, and one of them goes up once more to let something in.
 * It ends when somebody resets the floor's power console, or by itself after a few minutes. Any shutter can be forced up by hand, slowly and not
 * quietly, so nobody is ever shut in for good. When the reactor goes, all of it is over at once.
 * None of it is ever explained on the screen: people are to find out by themselves.
 * Nothing is saved: after a restart the lamps come on as their chunks load, and shutters that nobody knows of go away.
 */
public final class Lockdown {
    /** How far on foot the part goes that is sealed. */
    static final int REACH = 40;
    /** When the lamps are all out, when the shutters come down, and when something is let in. */
    private static final int OUT = 50, SEAL = 100, LET_IN = 280;
    private static final int LASTS = 4200, SHORT = 1200;
    /** How far a shutter has to be forced before it gives, in quarters of a block, and how much of that is done each time. Holding use does it five times a second. */
    private static final float GIVES = 6, FORCE = GIVES / 40;

    private static final Map<Annex.Place, Lockdown> NOW = new HashMap<>();
    /** By underground, how many ticks people have still to spend on floors with power before the next one. */
    private static final Map<String, Integer> WAIT = new HashMap<>();

    private final Annex.Place place;
    private final BlockPos from;
    private final List<Gate> gates = new ArrayList<>();
    @Nullable private final Floor.Section section;
    private final List<BlockPos> lamps;
    private int next, age, ends, alone, brought;
    private boolean over;

    /** One shutter. Its rows are counted from the top. */
    private static final class Gate {
        final List<BlockPos[]> rows;
        final BlockPos middle;
        final Direction out;
        final int half, steps;
        float down;
        int drawn = -1;
        boolean open, landed;
        long forced;
        /** What comes in under it, and when it comes down again behind that. */
        @Nullable Mob guest;
        int shuts;

        Gate(List<BlockPos[]> rows, BlockPos middle, Direction out, int half) {
            this.rows = rows; this.middle = middle; this.out = out; this.half = half; steps = rows.size() * 4;
        }

        /** Everything under it, down to the floor. */
        AABB way() {
            Direction side = out.getClockWise();
            return AABB.encapsulatingFullBlocks(middle.relative(side, -half), middle.relative(side, half).above(rows.size() - 1)).deflate(out.getStepX() != 0 ? .3 : 0, 0, out.getStepZ() != 0 ? .3 : 0);
        }
    }

    private Lockdown(Annex.Place place, BlockPos from, @Nullable Floor.Section section) {
        this.place = place;
        this.from = from;
        this.section = section;
        lamps = new ArrayList<>(place.lamps());
        lamps.sort(Comparator.comparingDouble(at -> -at.distSqr(from))); // the far ones first
        ends = section != null ? LASTS : SHORT + place.level().random.nextInt(600);
    }

    // ---- for the others
    /** Whether a floor that has all of its fuses is without power all the same. */
    static boolean dark(@Nullable Annex.Place place) {
        Lockdown it = place == null || NOW.isEmpty() ? null : NOW.get(place);
        return it != null && !it.over;
    }

    /** Someone uses the power console. False if it had not tripped. */
    static boolean reset(Annex.Place place, BlockPos at) {
        if (!dark(place)) return false;
        NOW.get(place).end(at);
        return true;
    }

    public static boolean holds(ServerLevel level, BlockPos pos) {
        return find(level, pos) != null;
    }

    static void forget() {
        NOW.clear();
        WAIT.clear();
        FORCED.clear();
    }

    @Nullable
    private static Gate find(ServerLevel level, BlockPos pos) {
        Lockdown it = NOW.isEmpty() ? null : NOW.get(Annex.place(level, pos));
        if (it != null) for (Gate gate : it.gates) for (BlockPos[] row : gate.rows) for (BlockPos p : row) if (p.equals(pos)) return gate;
        return null;
    }

    /** For commands. */
    public static int force(ServerPlayer player, boolean sealed) {
        Annex.Place place = Annex.place(player.level(), player.blockPosition());
        if (place == null || !place.powered() || NOW.containsKey(place)) return 0;
        Floor.Section section = sealed ? section(place, player.blockPosition()) : null;
        if (sealed && section == null) return 0;
        begin(place, player.blockPosition(), section);
        return 1;
    }

    /** For commands: how many of the lamps near someone are dead, whether the floor has power or not. */
    public static int lamps(ServerPlayer player) {
        Annex.Place place = Annex.place(player.level(), player.blockPosition());
        if (place == null) return 0;
        List<BlockPos> near = (Ruin.dark(place) ? place.everyLamp(null) : place.lamps()).stream().filter(at -> at.closerThan(player.blockPosition(), 60) && place.level().isLoaded(at)).toList();
        Halcyon.LOGGER.info("CHECK lamps near: {} of {} dead, power {}", near.stream().filter(at -> place.level().getBlockState(at).getValue(Lamp.DEAD)).count(), near.size(), place.powered());
        List<com.halcyon.deco.SlidingDoorEntity> doors = place.doors(null).stream().filter(place.level()::isLoaded).map(place.level()::getBlockEntity).filter(com.halcyon.deco.SlidingDoorEntity.class::isInstance).map(com.halcyon.deco.SlidingDoorEntity.class::cast).toList();
        Halcyon.LOGGER.info("CHECK doors loaded: {} of {} open, {} on the floor", doors.stream().filter(d -> d.getBlockState().getValue(com.halcyon.deco.SlidingDoor.OPEN)).count(), doors.size(), place.doors(null).size());
        return near.size();
    }

    /** For commands: puts someone inside, in front of one of the shutters, or behind it. */
    public static int go(ServerPlayer player, int which, boolean outside) {
        Lockdown it = NOW.get(Annex.place(player.level(), player.blockPosition()));
        if (it == null || which >= it.gates.size()) return 0;
        Gate gate = it.gates.get(which);
        Direction to = outside ? gate.out.getOpposite() : gate.out;
        Vec3 at = Vec3.atBottomCenterOf(gate.middle.relative(to, -2));
        player.teleportTo(player.serverLevel(), at.x, at.y, at.z, to.toYRot(), 2);
        Halcyon.LOGGER.info("CHECK shutter {} of {}, {} wide, down {} of {}, lamps lit {}", which, it.gates.size(), gate.half * 2 + 1, gate.down, gate.steps, it.lamps.stream().filter(p -> it.place.level().isLoaded(p) && it.place.level().getBlockState(p).getValue(Lamp.LIT)).count());
        return 1;
    }

    // ---- when
    static void tick(MinecraftServer server) {
        NOW.values().removeIf(it -> server.getLevel(it.place.level().dimension()) != it.place.level() || it.go());
        double minutes = Config.LOCKDOWN_MINUTES.get();
        if (server.getTickCount() % 20 != 0 || minutes <= 0 || !server.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        Map<Annex.Place, List<ServerPlayer>> floors = new HashMap<>();
        net.minecraft.util.RandomSource random = server.overworld().random;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Annex.Place place = player.isSpectator() || !player.isAlive() || !Lift.below(player.level()) || player.level().getDifficulty() == Difficulty.PEACEFUL ? null : Annex.place(player.level(), player.blockPosition());
            if (place != null && place.powered() && !Theme.of(place.floor()).maze() && !Theme.of(place.floor()).trials()) floors.computeIfAbsent(place, k -> new ArrayList<>()).add(player);
        }
        Map<String, Annex.Place> most = new HashMap<>();
        floors.forEach((place, players) -> most.merge(place.key(), place, (a, b) -> floors.get(a).size() >= floors.get(b).size() ? a : b));
        most.forEach((key, place) -> {
            if (NOW.keySet().stream().anyMatch(p -> p.key().equals(key))) return;
            int wait = WAIT.computeIfAbsent(key, k -> (int) (minutes * 1200 * (.5 + .4 * random.nextFloat()))) - 20;
            if (wait <= 0) {
                List<ServerPlayer> players = floors.get(place);
                wait = start(place, players.get(random.nextInt(players.size()))) ? (int) (minutes * 1200 * (.6 + .8 * random.nextFloat())) : 200; // not now, but soon
            }
            WAIT.put(key, wait);
        });
    }

    /** Not in the middle of something else, nor beside the lift, nor on the stairs. */
    private static boolean start(Annex.Place place, ServerPlayer player) {
        Meltdown melt = Ruin.melt(place);
        if (melt != null && melt.running() || player.isPassenger() || place.safe(player.blockPosition()) || Residents.hunting(place)) return false;
        Floor.Section section = section(place, player.blockPosition());
        if (section == null) return false;
        begin(place, player.blockPosition(), place.level().random.nextInt(3) == 0 ? null : section);
        return true;
    }

    @Nullable
    private static Floor.Section section(Annex.Place place, BlockPos at) {
        Floor floor = place.plan().floors.get(place.floor());
        BlockPos local = place.plan(at);
        if (Math.abs(local.getY() - floor.y - 2) > 6) return null;
        Floor.Section section = floor.section(local, REACH);
        return section == null || section.gates().isEmpty() || flooded(place.plan(), section) ? null : section;
    }

    /** Whether the hallways are under water there, where no shutter can come down. */
    static boolean flooded(Underground plan, Floor.Section section) {
        return section.gates().stream().anyMatch(gate -> gate.middles().stream().allMatch(at -> plan.at(at.getX(), at.getY() + 1, at.getZ()) instanceof BlockState s && !s.getFluidState().isEmpty()));
    }

    private static void begin(Annex.Place place, BlockPos from, @Nullable Floor.Section section) {
        Lockdown it = new Lockdown(place, from, section);
        NOW.put(place, it);
        it.hear(ModSounds.BLACKOUT.get(), 1);
        Halcyon.LOGGER.info("CHECK {} on floor {} at {}, {} shutters", section == null ? "blackout" : "lockdown", place.floor(), from, section == null ? 0 : section.gates().size());
    }

    // ---- what happens
    private List<ServerPlayer> players() {
        return place.level().getPlayers(p -> p.isAlive() && !p.isSpectator() && place.equals(Annex.place(p.level(), p.blockPosition())));
    }

    private void hear(SoundEvent sound, float volume) {
        for (ServerPlayer player : players()) player.playNotifySound(sound, SoundSource.AMBIENT, volume, 1);
    }

    /** @return whether nothing is left of it */
    private boolean go() {
        ServerLevel level = place.level();
        age++;
        gates.forEach(this::move);
        if (over) {
            if (gates.stream().anyMatch(gate -> gate.down > 0 && level.isLoaded(gate.middle))) return false;
            for (Gate gate : gates) for (BlockPos[] row : gate.rows) for (BlockPos at : row) if (level.isLoaded(at) && level.getBlockState(at).is(ModBlocks.SHUTTER)) clear(level, at);
            return true;
        }
        double left = Math.max(0, 1 - age / (double) OUT) * 100;
        for (; next < lamps.size() && (age >= OUT || lamps.get(next).distSqr(from) >= left * left); next++) {
            BlockPos at = lamps.get(next);
            if (!level.isLoaded(at)) {
                Annex.away(level, at);
                continue;
            }
            Lamp.kill(level, at);
            if (next % 4 == 0 && at.closerThan(from, 60)) level.playSound(null, at, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 1, .6f + level.random.nextFloat() * .2f);
        }
        Meltdown melt = Ruin.melt(place);
        alone = players().isEmpty() ? alone + 1 : 0;
        if (melt != null && melt.running() || --ends <= 0 || alone > SHORT) {
            end(from);
            return false;
        }
        if (age == OUT) {
            shutDoors();
            if (section == null) Residents.stir(place, players());
        }
        if (section == null) return false;
        if (age == SEAL) {
            Underground plan = place.plan();
            for (Floor.Gate g : section.gates()) gates.add(new Gate(rows(plan, g).stream().map(row -> java.util.Arrays.stream(row).map(place::real).toArray(BlockPos[]::new)).toList(), place.real(middle(plan, g)), g.out(), g.half()));
            for (Gate gate : gates) sound(gate, ModSounds.SHUTTER_MOVE.get(), 2);
            hear(ModSounds.LOCKDOWN_HORN.get(), .8f);
        }
        if (age >= LET_IN && age % 40 == 0 && age < LET_IN + 1200) {
            List<ServerPlayer> players = players();
            if (!players.isEmpty() && brought < (players.size() > 2 ? 2 : 1) && gates.stream().noneMatch(gate -> gate.guest != null) && letIn(players)) brought++;
        }
        return false;
    }

    /** What a card opened shuts again. On the inside of each is a terminal that works without power, so nobody is locked in. */
    private void shutDoors() {
        int height = place.plan().floors.get(place.floor()).y;
        place.plan().things.data.long2ObjectEntrySet().forEach(e -> {
            BlockPos local = BlockPos.of(e.getLongKey()), at = place.real(local);
            if (e.getValue().contains("Needs") && Math.abs(local.getY() - height) < 4 && place.level().isLoaded(at) && place.level().getBlockEntity(at) instanceof SlidingDoorEntity door) door.set(false);
        });
    }

    private void end(BlockPos at) {
        over = true;
        for (Gate gate : gates) {
            gate.open = true;
            gate.guest = null;
            if (gate.down > 0) sound(gate, ModSounds.SHUTTER_MOVE.get(), 1.5f);
        }
        Annex.start(place, at);
        Halcyon.LOGGER.info("CHECK power back on floor {} after {} ticks", place.floor(), age);
    }

    // ---- the shutters
    private static boolean fills(@Nullable BlockState state) {
        return state != null && (state.isAir() || state.getBlock() instanceof Growth || state.getBlock() instanceof Pipe || state.is(Blocks.COBWEB));
    }

    /** Of the places it could go, the one with the least in its way. */
    private static BlockPos middle(Underground plan, Floor.Gate gate) {
        return gate.middles().stream().max(Comparator.comparingInt(at -> rows(plan, gate, at).stream().mapToInt(row -> row.length).sum())).orElseThrow();
    }

    static List<BlockPos[]> rows(Underground plan, Floor.Gate gate) {
        return rows(plan, gate, middle(plan, gate));
    }

    private static List<BlockPos[]> rows(Underground plan, Floor.Gate gate, BlockPos middle) {
        List<BlockPos[]> rows = new ArrayList<>();
        for (int y = gate.high() - 1; y >= 0; y--) {
            List<BlockPos> row = new ArrayList<>();
            for (int i = -gate.half(); i <= gate.half(); i++) {
                BlockPos at = middle.relative(gate.out().getClockWise(), i).above(y);
                if (fills(plan.at(at.getX(), at.getY(), at.getZ()))) row.add(at);
            }
            rows.add(row.toArray(BlockPos[]::new));
        }
        return rows;
    }

    private void sound(Gate gate, SoundEvent sound, float volume) {
        place.level().playSound(null, gate.middle.above(), sound, SoundSource.BLOCKS, volume, .92f + place.level().random.nextFloat() * .16f);
    }

    private void move(Gate gate) {
        ServerLevel level = place.level();
        if (!level.isLoaded(gate.middle)) return;
        if (gate.guest != null) follow(gate);
        if (gate.open) gate.down = Math.max(0, gate.down - .5f);
        else if (gate.down < gate.steps && level.getGameTime() - gate.forced > 12 && level.getEntitiesOfClass(LivingEntity.class, gate.way(), e -> e.isAlive() && !e.isSpectator()).isEmpty()) { // not on anyone
            gate.down = Math.min(gate.steps, gate.down + (gate.landed ? .12f : .5f));
            if (gate.down == gate.steps) {
                if (!gate.landed) {
                    sound(gate, ModSounds.SHUTTER_SLAM.get(), 2.5f);
                    for (ServerPlayer player : level.getPlayers(p -> p.blockPosition().closerThan(gate.middle, 16))) PacketDistributor.sendToPlayer(player, new AnnexEndPayload(AnnexEndPayload.Step.QUAKE, 22));
                }
                gate.landed = true;
            }
        }
        draw(gate);
    }

    private void draw(Gate gate) {
        int down = (int) gate.down;
        if (down == gate.drawn) return;
        gate.drawn = down;
        ServerLevel level = place.level();
        BlockState shutter = ModBlocks.SHUTTER.get().defaultBlockState().setValue(Shutter.AXIS, gate.out.getClockWise().getAxis());
        for (int r = 0; r < gate.rows.size(); r++) {
            int fill = Math.clamp(down - 4L * r, 0, 4);
            for (BlockPos at : gate.rows.get(r)) {
                BlockState there = level.getBlockState(at);
                boolean mine = there.is(ModBlocks.SHUTTER);
                if (fill == 0 && r > 0) {
                    if (mine) clear(level, at);
                } else if (mine || fills(there) || there.canBeReplaced()) {
                    Shutter.Head head = r > 0 ? Shutter.Head.NONE : at.getX() == gate.middle.getX() && at.getZ() == gate.middle.getZ() ? Shutter.Head.LAMP : Shutter.Head.BOX;
                    level.setBlock(at, shutter.setValue(Shutter.DROP, fill).setValue(Shutter.EDGE, down == 4 * r + fill).setValue(Shutter.HEAD, head), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /** Puts back what was there before a shutter. */
    public static void clear(ServerLevel level, BlockPos pos) {
        Annex.Place place = Annex.place(level, pos);
        BlockPos local = place == null ? null : place.plan(pos);
        BlockState before = local == null ? null : place.plan().at(local.getX(), local.getY(), local.getZ());
        level.setBlock(pos, before != null && fills(before) ? Block.updateFromNeighbourShapes(before, level, pos) : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static final Map<UUID, Long> FORCED = new HashMap<>();

    /** Someone pushes at a shutter. */
    public static void crank(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        Gate gate = find(level, pos);
        long now = level.getGameTime();
        Long last = FORCED.get(player.getUUID());
        if (gate == null || gate.open || !gate.landed || last != null && now - last < 3 && now >= last) return;
        FORCED.put(player.getUUID(), now);
        gate.forced = now;
        int before = (int) ((gate.steps - gate.down) * 2);
        gate.down -= last == null || now - last > 12 || now < last ? FORCE : FORCE * (now - last) / 4f; // by time, so that a game that stutters is no slower at it
        float done = (gate.steps - gate.down) / GIVES;
        if ((int) ((gate.steps - gate.down) * 2) != before || done <= FORCE / GIVES * 1.5f) {
            level.playSound(null, pos, ModSounds.SHUTTER_CRANK.get(), SoundSource.BLOCKS, 1.4f, .9f + level.random.nextFloat() * .2f);
            Noise.emit(level, Vec3.atCenterOf(pos), 26, player);
        }
        if (done >= .999f) {
            gate.open = true;
            level.playSound(null, pos, ModSounds.SHUTTER_MOVE.get(), SoundSource.BLOCKS, 2, 1);
            Halcyon.LOGGER.info("CHECK shutter at {} forced", gate.middle);
        }
    }

    // ---- what is let in
    /** One of the shutters goes up again, out of sight if there is one, and something is behind it. */
    private boolean letIn(List<ServerPlayer> players) {
        ServerLevel level = place.level();
        Gate best = null;
        double least = Double.MAX_VALUE;
        for (Gate gate : gates) {
            if (!gate.landed || gate.open || gate.down < gate.steps || !level.isPositionEntityTicking(gate.middle)) continue;
            Vec3 at = Vec3.atBottomCenterOf(gate.middle);
            double near = players.stream().mapToDouble(p -> p.position().distanceTo(at)).min().orElse(0);
            boolean seen = players.stream().anyMatch(p -> level.clip(new ClipContext(p.getEyePosition(), at.add(Vec3.atLowerCornerOf(gate.out.getNormal()).scale(-1)).add(0, 1.4, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS);
            if (near < 10) continue;
            double score = near + (seen ? 40 : 0) + (gate.half < 2 ? 15 : 0) + level.random.nextInt(12);
            if (score < least) { least = score; best = gate; }
        }
        if (best == null) return false;
        BlockPos behind = best.middle.relative(best.out, 3);
        for (int i = 0; i < 12; i++) {
            EntityType<? extends Mob> type = Residents.kind(place.floor(), null, level.random);
            if (type == ModEntities.GUISE.get()) continue; // that one only waits
            Vec3 at = Vec3.atBottomCenterOf(behind);
            if (!level.isPositionEntityTicking(behind) || !level.noCollision(new AABB(at, at).inflate(type.getWidth() / 2, 0, type.getWidth() / 2).expandTowards(0, type.getHeight(), 0).move(0, .05, 0))) continue;
            Mob mob = type.create(level);
            if (mob == null) continue;
            mob.moveTo(at.x, at.y, at.z, best.out.getOpposite().toYRot(), 0);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(behind), MobSpawnType.SPAWNER, null);
            level.addFreshEntityWithPassengers(mob);
            best.guest = mob;
            best.open = true;
            best.shuts = age + 120;
            sound(best, ModSounds.SHUTTER_MOVE.get(), 3);
            Halcyon.LOGGER.info("CHECK {} let in at {}", type.toShortString(), best.middle);
            return true;
        }
        return false;
    }

    /** It is told where they are, and if it has not come in by itself when the shutter wants to shut, it has now. */
    private void follow(Gate gate) {
        Mob mob = gate.guest;
        ServerPlayer near = players().stream().min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        if (near != null && age % 20 == 0 && gate.down == 0) Noise.tell(mob, near.position(), .8f, near);
        if (age < gate.shuts) return;
        double past = mob.position().subtract(Vec3.atBottomCenterOf(gate.middle)).dot(Vec3.atLowerCornerOf(gate.out.getNormal()));
        if (mob.isAlive() && past > -1) {
            BlockPos in = gate.middle.relative(gate.out, -2);
            mob.teleportTo(in.getX() + .5, in.getY(), in.getZ() + .5);
        }
        Halcyon.LOGGER.info("CHECK {} is in, {} by itself", mob.getType().toShortString(), past > -1 ? "not" : "all");
        gate.guest = null;
        gate.open = gate.landed = false;
        sound(gate, ModSounds.SHUTTER_MOVE.get(), 2);
    }
}
