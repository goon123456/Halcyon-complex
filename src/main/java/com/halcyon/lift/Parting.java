package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.deco.Lamp;
import com.halcyon.entity.Callus;
import com.halcyon.facility.Annex;
import com.halcyon.hunt.Down;
import com.halcyon.limb.Arms;
import com.halcyon.limb.Severed;
import com.halcyon.network.AnnexEndPayload;
import com.halcyon.network.GorePayload;
import com.halcyon.network.LiftPayload;
import com.halcyon.network.PartingPayload;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What happens at the doors of a lift as they shut with somebody on either side of them. One runs for it, one holds out a hand, and how that ends
 * depends on what the lift is leaving for. While it goes on neither of the two decides where they go; the way they are moved is worked out here, the
 * same on the server and in both of their games. What it looks like is in client/PartingView.java.
 * Places are measured from the middle of the car's floor: x to the left of somebody who looks out of the doors, y up, z out through them.
 */
public final class Parting {
    public enum Kind {
        /** The time is up: the doors shut on the arm of the one outside, and the other one has it. */
        ARM,
        /** The time is up, on a floor where something lives that takes people: it has their legs before the doors are shut. */
        TAKEN,
        /** Late, but not too late: they are pulled in by the arm. */
        HAULED,
        /** Too late, on a floor that will still be there: their fingers slip apart. */
        SLIP,
        /** Too late, and nobody is in there to hold out a hand. */
        ALONE,
        /** Nobody is left behind. What was after them gets an arm in. */
        CLAW
    }

    /** Ticks since the doors began to shut, which takes them 74: when they are on the arm, and when they are through it. */
    public static final int JAM = 56, CUT = 75;
    /** The one in the car: lets go of it, begins to crawl, has the wall behind them, and is themselves again. */
    public static final int DROP = 120, CRAWL = 127, WALL = 176, CALM = 196;
    /** The one outside, when nothing down there lives any longer. */
    public static final int DIES = 134;
    /** Something has them, they are out of sight, and that was it. */
    public static final int SNATCH = 42, SWALLOWED = 82, EATEN = 96;
    /** The hands are pulled back out of the doors, and what beats on them from outside. */
    public static final int LETS_GO = 50;
    public static final int[] BEATS = {80, 88, 95, 106};
    /** The arm of something: it is in, and it is off. */
    public static final int REACHES_IN = 40, CLAWED = 90;

    /** Where the two stand at the doors, and how far somebody runs in a tick. */
    private static final double INSIDE = 1.75, OUTSIDE = 3.84, PACE = 0.28;
    /** How far off somebody can still think they will make it, and how far off they still do. */
    private static final double FAR = 12, MAKES_IT = 7.5, JUST = 3.5;
    /** Whose limbs can be told from the rest of them, by the name of their mesh. */
    private static final Set<String> LIMBS = Set.of("nocturnal", "reef", "surgeon", "weaver", "inkhound", "brood_mother", "frost");
    /** What takes people on the floors that have such a thing. */
    private static final Map<String, String> TAKERS = Map.of("Surgery", "surgeon", "The webs", "weaver", "Nursery", "brood_mother", "Mess", "frost");

    /** Everybody who is in the middle of it. */
    private static final Set<UUID> BUSY = new HashSet<>();
    /** For commands: what the next one is to be, whatever would be right. */
    @Nullable static Kind next;
    /** And whose limb is in it, if any. */
    static String nextLimb = "";

    final Kind kind;
    private final Lift car;
    @Nullable private final UUID in, out;
    private final Vec3 inAt, outAt;
    private final int run;
    private final float back;
    private final String limb;
    @Nullable private final ResourceKey<DamageType> kills;
    @Nullable private final Mob claw;
    private int time;
    private boolean cut, inDone, outDone, staged;

    private Parting(Kind kind, Lift car, @Nullable ServerPlayer in, @Nullable ServerPlayer out, int run, float back, String limb, @Nullable Mob claw, @Nullable ResourceKey<DamageType> kills) {
        this.kind = kind; this.car = car; this.run = run; this.back = back; this.limb = limb; this.claw = claw; this.kills = kills;
        this.in = in == null ? null : in.getUUID();
        this.out = out == null ? null : out.getUUID();
        inAt = in == null ? Vec3.ZERO : local(car.middle(), car.facing(), in.position());
        outAt = out == null ? Vec3.ZERO : local(car.middle(), car.facing(), out.position());
        inDone = in == null;
        outDone = out == null;
    }

    // ------------------------------------------------------------------ places

    public static Vec3 world(BlockPos middle, Direction facing, Vec3 at) {
        Vec3 left = Vec3.atLowerCornerOf(facing.getCounterClockWise().getNormal()), ahead = Vec3.atLowerCornerOf(facing.getNormal());
        return Vec3.atBottomCenterOf(middle).add(left.scale(at.x)).add(0, at.y, 0).add(ahead.scale(at.z));
    }

    static Vec3 local(BlockPos middle, Direction facing, Vec3 at) {
        Vec3 d = at.subtract(Vec3.atBottomCenterOf(middle));
        return new Vec3(d.dot(Vec3.atLowerCornerOf(facing.getCounterClockWise().getNormal())), d.y, d.dot(Vec3.atLowerCornerOf(facing.getNormal())));
    }

    /** 0 before a, 1 after b, and gently from one to the other. */
    public static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** How long until the doors begin to shut: somebody who will be pulled in is waited for. */
    public static int doors(Kind kind, int run) {
        return kind == Kind.HAULED ? Math.max(0, run - 8) : 0;
    }

    /** Pushed back over the floor by their own feet, a bit at a time. */
    public static float crawled(float t) {
        float k = 0;
        for (int i = 0; i < 5; i++) k += ramp(t, CRAWL + i * 10, CRAWL + i * 10 + 6) / 5;
        return k;
    }

    /** Where the feet of one of the two are, t ticks into it. */
    public static Vec3 feet(Kind kind, boolean inside, float t, Vec3 from, int run, float back) {
        if (inside) {
            float to = ramp(t, 0, 10);
            double x = Mth.lerp(to, from.x, 0.10), z = Mth.lerp(to, from.z, INSIDE), y = Mth.lerp(to, from.y, 0);
            switch (kind) {
                case ARM -> z += -0.75 * ramp(t, CUT, CUT + 9) - 2.15 * crawled(t);
                case TAKEN -> z += 0.22 * ramp(t, SNATCH, SNATCH + 5) - 0.45 * ramp(t, SNATCH + 9, SNATCH + 16) - 1.3 * ramp(t, EATEN - 8, EATEN + 14);
                case HAULED -> {
                    float pull = ramp(t, run + 4, run + 14);
                    z -= 2.35 * pull;
                    x += 0.35 * pull;
                }
                case SLIP -> z += 0.18 * ramp(t, 72, 80);
                default -> {}
            }
            return new Vec3(x, Math.max(0, y), z);
        }
        float there = Mth.clamp(t / run, 0, 1);
        double x = Mth.lerp(there, from.x, 0.02), z = Mth.lerp(there, from.z, OUTSIDE), y = Mth.lerp(there, from.y, 0);
        switch (kind) {
            case ARM -> z += 1.35 * ramp(t, CUT, CUT + 13);
            case TAKEN -> {
                float k = Mth.clamp((t - SNATCH) / (SWALLOWED - SNATCH), 0, 1);
                z += back * k * k;
            }
            case HAULED -> {
                float k = ramp(t, run + 4, run + 15);
                z -= 3.45 * k;
                x -= 0.42 * k;
            }
            default -> {}
        }
        return new Vec3(x, y, z);
    }

    // ------------------------------------------------------------------ which of them it is

    /** Whether somebody is about to be left behind by a car with nobody in it. */
    static boolean anyoneNear(Lift car) {
        return outside(car, false) != null;
    }

    /** Whoever could be at the doors before they are shut: the nearest of them, on their feet and with nothing in the way. */
    @Nullable
    private static ServerPlayer outside(Lift car, boolean runningOnly) {
        Vec3 door = world(car.middle(), car.facing(), new Vec3(0, 0, 4));
        return car.level().getPlayers(p -> {
            if (!free(p) || car.inside().intersects(p.getBoundingBox())) return false;
            Vec3 at = local(car.middle(), car.facing(), p.position());
            if (at.z < 3.55 || Math.abs(at.y) > 1.2 || at.horizontalDistance() > FAR + 4) return false;
            if (runningOnly && !(p.isSprinting() && p.getLookAngle().multiply(1, 0, 1).normalize().dot(door.subtract(p.position()).multiply(1, 0, 1).normalize()) > 0.6)) return false;
            for (double up : new double[] {0.6, 1.5})
                if (car.level().clip(new ClipContext(door.add(0, up, 0), p.position().add(0, up, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) return false;
            return true;
        }).stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(door))).orElse(null);
    }

    private static boolean free(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !Down.is(p) && Down.held(p) == null && (!p.isPassenger() || Seat.of(p) != null) && !BUSY.contains(p.getUUID());
    }

    /**
     * @param kills what becomes of those who are left behind, or null if they live
     * @param timer whether the lift leaves by itself, so that nobody can say they only meant to stay
     * @param chase whether the hunter of the maze is at their heels: there nobody is left behind
     */
    @Nullable
    static Parting begin(Lift car, @Nullable ResourceKey<DamageType> kills, boolean timer, boolean chase) {
        if (!car.loaded() || car.door() == null || !timer && (car.door().moving() || !car.door().opening())) return null; // nobody looks at each other through shut doors
        Kind forced = next;
        String forcedLimb = nextLimb;
        next = null;
        nextLimb = "";
        Vec3 door = world(car.middle(), car.facing(), new Vec3(0, 0, 3));
        ServerPlayer in = Lifts.players(car).stream().filter(Parting::free).min(Comparator.comparingDouble(p -> p.distanceToSqr(door))).orElse(null);
        ServerPlayer out = forced == Kind.CLAW ? null : outside(car, !timer && !chase && forced == null);
        Parting made = null;
        if (out != null && (in != null || timer)) {
            double far = out.position().distanceTo(world(car.middle(), car.facing(), new Vec3(0, 0, OUTSIDE)));
            int run = Mth.clamp((int) Math.ceil(far / PACE), 8, 44);
            String taker = TAKERS.getOrDefault(Annex.floorName(car.level()), "");
            Kind kind;
            if (in == null) kind = Kind.ALONE;
            else if (forced != null) kind = forced;
            else if (chase || out.isSprinting() && far < (timer ? JUST : MAKES_IT)) kind = Kind.HAULED;
            else if (kills == null) kind = Kind.SLIP;
            else kind = taker.isEmpty() && !Arms.lost(out) ? Kind.ARM : Kind.TAKEN;
            if (kind == Kind.TAKEN) run = Math.min(run, SNATCH - 8); // their hands have to be close at least
            if (chase && far > MAKES_IT) return null; // it has them, or they are in the car all the same
            made = new Parting(kind, car, in, out, run, room(car), kind != Kind.TAKEN ? "" : !forcedLimb.isEmpty() ? forcedLimb : taker.isEmpty() ? "nocturnal" : taker, null, kills);
        } else if (in != null && !chase) {
            Mob after = hunter(car);
            if (after != null || !forcedLimb.isEmpty()) made = new Parting(Kind.CLAW, car, null, null, 0, 0, after == null ? forcedLimb : mesh(after), after, null);
            if (made != null) made.staged = after == null;
        }
        if (made != null) made.start(in, out);
        return made;
    }

    /** How far they can be dragged. */
    private static float room(Lift car) {
        Vec3 from = world(car.middle(), car.facing(), new Vec3(0, 0.5, OUTSIDE)), to = world(car.middle(), car.facing(), new Vec3(0, 0.5, OUTSIDE + 12));
        double free = car.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getLocation().distanceTo(from);
        return (float) Math.max(1.5, free - 0.8);
    }

    private static String mesh(Entity what) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(what.getType());
        return id.getNamespace().equals(Halcyon.MODID) ? id.getPath() : "";
    }

    /** Something that is after one of those in the car, and will be at the doors in time. */
    @Nullable
    private static Mob hunter(Lift car) {
        List<ServerPlayer> aboard = Lifts.players(car);
        Vec3 door = world(car.middle(), car.facing(), new Vec3(0, 1, 4));
        return car.level().getEntitiesOfClass(Mob.class, new AABB(door, door).inflate(14), m -> m.isAlive() && !(m instanceof Callus) && !m.isNoAi() && m.getTarget() instanceof ServerPlayer p && aboard.contains(p) && LIMBS.contains(mesh(m)))
                .stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(door))).orElse(null);
    }

    // ------------------------------------------------------------------ how it goes

    /** Until when the car stays, whatever its doors do. */
    int stays() {
        return switch (kind) {
            case ARM -> CUT + 26;
            case TAKEN -> EATEN;
            case HAULED -> run + 32;
            case SLIP -> 92;
            case ALONE -> CUT;
            case CLAW -> CLAWED + 10;
        };
    }

    private int ends(boolean inside) {
        return switch (kind) {
            case ARM -> inside ? CALM : DIES;
            case TAKEN -> inside ? EATEN + 26 : EATEN;
            case HAULED -> run + 32;
            case SLIP, ALONE -> inside ? 92 : kills != null ? DIES : 112;
            case CLAW -> CLAWED + 10;
        };
    }

    int doors() { return doors(kind, run); }
    int time() { return time; }

    /** Somebody who is in the middle of it is left alone by everything else that happens to them. */
    public static boolean has(ServerPlayer player) { return BUSY.contains(player.getUUID()); }

    private void start(@Nullable ServerPlayer in, @Nullable ServerPlayer out) {
        for (ServerPlayer p : new ServerPlayer[] {this.in == null ? null : in, this.out == null ? null : out}) {
            if (p == null) continue;
            BUSY.add(p.getUUID());
            if (Seat.of(p) != null) Seat.of(p).discard();
            p.stopUsingItem();
            p.closeContainer();
        }
        PartingPayload payload = new PartingPayload(Optional.of(kind), this.in == null ? -1 : in.getId(), this.out == null ? -1 : out.getId(), car.middle(), car.facing(), inAt, outAt, run, back, limb, kills != null);
        for (ServerPlayer p : car.level().players()) if (p.blockPosition().closerThan(car.middle(), 64)) PacketDistributor.sendToPlayer(p, payload);
        if (kills == Meltdown.LOST && out != null && kind != Kind.HAULED) PacketDistributor.sendToPlayer(out, new AnnexEndPayload(AnnexEndPayload.Step.BLAST, ends(false))); // what reaches the others first gives them this long
        Halcyon.LOGGER.info("PARTING {} at {}, in {}, out {}, run {}, limb {}", kind, car.middle().toShortString(), in == null ? "-" : in.getScoreboardName(), out == null ? "-" : out.getScoreboardName(), run, limb);
    }

    @Nullable
    private ServerPlayer player(@Nullable UUID who) {
        ServerPlayer p = who == null ? null : car.level().getServer().getPlayerList().getPlayer(who);
        return p != null && p.isAlive() && p.level() == car.level() ? p : null;
    }

    private Vec3 at(double x, double y, double z) { return world(car.middle(), car.facing(), new Vec3(x, y, z)); }

    private void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
        car.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private void bleed(Vec3 at, double toIn, float amount) {
        Blood.burst(car.level(), at, Vec3.atLowerCornerOf(car.facing().getNormal()).scale(-toIn).add(0, 0.15, 0), amount, Blood.Kind.RED);
    }

    /** @return false once it is over for everybody */
    boolean tick() {
        int t = ++time;
        ServerPlayer one = inDone ? null : player(in), other = outDone ? null : player(out);
        if (!inDone && lost(one) || !outDone && lost(other)) {
            stop(one, other);
            return false;
        }
        if (one != null) put(one, true, t);
        if (other != null) put(other, false, t);
        switch (kind) {
            case ARM -> arm(t, one, other);
            case TAKEN -> taken(t, one, other);
            case HAULED -> hauled(t, one, other);
            case SLIP, ALONE -> late(t, one, other);
            case CLAW -> { if (!claw(t)) return false; }
        }
        if (!inDone && t >= ends(true)) {
            inDone = true;
            release(one);
        }
        if (!outDone && t >= ends(false)) {
            outDone = true;
            release(other);
            if (kills != null && kind != Kind.HAULED) other.hurt(new DamageSource(car.level().registryAccess().holderOrThrow(kills)), Float.MAX_VALUE);
        }
        return !inDone || !outDone || t < stays();
    }

    private static boolean lost(@Nullable ServerPlayer p) { return p == null || p.isPassenger() || Down.is(p); }

    private void put(ServerPlayer p, boolean inside, int t) {
        Vec3 to = feet(kind, inside, t, inside ? inAt : outAt, run, back);
        Vec3 w = at(to.x, to.y, to.z);
        p.setPos(w.x, w.y, w.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        float yaw = (inside ? car.facing() : car.facing().getOpposite()).toYRot();
        p.setYRot(yaw);
        p.setYHeadRot(yaw);
        p.setYBodyRot(yaw);
    }

    private void release(@Nullable ServerPlayer p) {
        if (p != null) BUSY.remove(p.getUUID());
    }

    /** Something came between them. Everybody goes on from where they are. */
    private void stop(@Nullable ServerPlayer one, @Nullable ServerPlayer other) {
        if (in != null) BUSY.remove(in);
        if (out != null) BUSY.remove(out);
        if (cut && other != null) Arms.give(other);
        for (ServerPlayer p : car.level().players()) PacketDistributor.sendToPlayer(p, PartingPayload.over(car.middle()));
        Halcyon.LOGGER.info("PARTING {} is broken off at {}", kind, time);
    }

    private void arm(int t, ServerPlayer one, ServerPlayer other) {
        ServerLevel level = car.level();
        Vec3 gap = at(0, 1.25, 3);
        if (t == run + 3) sound(gap, ModSounds.GORE_GRAB.get(), 0.5f, 1.3f);
        if (t == JAM) {
            sound(gap, ModSounds.ENDING_THUD.get(), 1.4f, 1.2f);
            sound(gap, ModSounds.ENDING_SCREAM.get(), 2, 1.05f);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.POUND);
        }
        if (t == JAM + 8) sound(gap, ModSounds.GORE_STRETCH.get(), 1.2f, 0.9f);
        if (t == JAM + 12) {
            sound(gap, ModSounds.ENDING_BONES.get(), 1.3f, 1);
            bleed(gap, 0.1, 5);
        }
        if (t == CUT) {
            sound(gap, ModSounds.GORE_CRUNCH.get(), 2, 0.9f);
            sound(gap, ModSounds.GORE_TEAR.get(), 1.4f, 1);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.HIT);
            bleed(at(0, 1.25, 2.6), 0.5, 22);
            bleed(at(0, 1.25, 3.4), -0.5, 22);
            if (one != null) PacketDistributor.sendToPlayer(one, new GorePayload(0.35f));
            Arms.take(other);
            cut = true;
            splatter(level);
        }
        if (t == CUT + 5) sound(other.position(), ModSounds.ENDING_SCREAM.get(), 1.6f, 0.92f); // through the doors
        if (t > CUT && t < DIES && (t - CUT) % 9 == 4) Blood.burst(level, other.position().add(0, 1 - 0.5 * ramp(t, CUT, CUT + 13), 0), new Vec3(0, 0.35, 0), 7, Blood.Kind.RED);
        if (t > CUT && t < DROP && (t - CUT) % 11 == 6) bleed(at(0, 0.85, feet(kind, true, t, inAt, run, back).z + 0.75), 0, 2.5f);
        if (one == null) return;
        if (t == CUT + 3) sound(one.position(), ModSounds.ENDING_GASP.get(), 1.1f, 1.05f);
        if (t == CUT + 22) sound(one.position(), ModSounds.ENDING_BREATH.get(), 0.9f, 1.2f);
        if (t == DROP) {
            Vec3 hand = feet(kind, true, t, inAt, run, back);
            Severed.drop(level, at(hand.x + (one.getMainArm() == HumanoidArm.RIGHT ? -0.12 : 0.12), 0.75, hand.z + 0.72), car.facing().toYRot() + 25, Optional.of(new Arms.Owner(other == null ? out : other.getUUID(), other == null ? "" : other.getGameProfile().getName(), other != null && Arms.side(other) == HumanoidArm.RIGHT)), "");
        }
        if (t == CRAWL - 2) sound(one.position(), ModSounds.ENDING_SCREAM.get(), 1, 1.16f);
        if (t >= CRAWL && t < WALL && (t - CRAWL) % 10 == 2) sound(one.position(), ModSounds.ENDING_THUD.get(), 0.35f, 1.5f);
        if (t == WALL) sound(one.position(), ModSounds.ENDING_THUD.get(), 0.8f, 0.9f);
        if (t == WALL + 4) sound(one.position(), ModSounds.ENDING_BREATH.get(), 1, 1.25f);
    }

    /** On the floor of the car, where it stays until the car is made again. */
    private void splatter(ServerLevel level) {
        BlockPos floor = car.at(0, 0, 2);
        if (level.getBlockState(floor).isAir()) level.setBlock(floor, stain(), Block.UPDATE_CLIENTS);
    }

    private static BlockState stain() {
        return ModBlocks.BLOOD_SPLATTER.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true);
    }

    /** The car they are now in was made without it. */
    void carry(Lift to) {
        if (!cut) return;
        BlockPos floor = to.at(0, 0, 2);
        if (to.level().getBlockState(floor).isAir()) to.level().setBlock(floor, stain(), Block.UPDATE_CLIENTS);
    }

    private void taken(int t, ServerPlayer one, ServerPlayer other) {
        Vec3 gap = at(0, 1.25, 3);
        if (t == run + 3) sound(gap, ModSounds.GORE_GRAB.get(), 0.5f, 1.3f);
        if (t == SNATCH - 14) for (BlockPos p : BlockPos.betweenClosed(car.middle().offset(-14, 0, -14), car.middle().offset(14, 6, 14))) // it comes with the dark
            if (local(car.middle(), car.facing(), Vec3.atBottomCenterOf(p)).z > 3.5) Lamp.kill(car.level(), p);
        if (t == SNATCH - 12) sound(at(0, 2, 5), ModSounds.LAMP_TICK.get(), 1.6f, 0.5f);
        if (t == SNATCH) {
            sound(gap, ModSounds.GORE_GRAB.get(), 1.8f, 0.7f);
            sound(gap, ModSounds.ENDING_SCREAM.get(), 2, 1);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.POUND);
        }
        if (t == SNATCH + 3) bleed(at(0, 0.9, 4.2), -0.4, 9);
        if (t > SNATCH && t < SWALLOWED && t % 8 == 0 && other != null) Blood.burst(car.level(), other.position().add(0, 0.2, 0), new Vec3(0, 0.1, 0), 5, Blood.Kind.RED);
        if (t == SWALLOWED && other != null) sound(other.position(), ModSounds.ENDING_SCREAM.get(), 1.7f, 0.82f);
        if (t == EATEN - 8 && other != null) {
            sound(other.position(), ModSounds.GORE_TEAR.get(), 2, 0.8f);
            sound(other.position(), ModSounds.GORE_CRUNCH.get(), 1.8f, 0.8f);
        }
        if (one != null && t == SNATCH + 4) sound(one.position(), ModSounds.ENDING_GASP.get(), 1, 1.05f);
        if (one != null && t == EATEN + 4) sound(one.position(), ModSounds.ENDING_BREATH.get(), 1, 1.2f);
    }

    private void hauled(int t, ServerPlayer one, ServerPlayer other) {
        if (t == run + 3) sound(at(0, 1.25, 3), ModSounds.GORE_GRAB.get(), 0.9f, 1.2f);
        if (t == run + 6) sound(at(0, 1.25, 3), ModSounds.ENDING_GASP.get(), 1, 1.1f);
        if (t == run + 15) {
            sound(other.position(), ModSounds.ENDING_THUD.get(), 1, 1);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.POUND);
        }
        if (t == run + 21) sound(other.position(), ModSounds.ENDING_BREATH.get(), 0.9f, 1.1f);
    }

    private void late(int t, @Nullable ServerPlayer one, ServerPlayer other) {
        if (one != null && t == run + 3 && run + 3 < LETS_GO) sound(at(0, 1.25, 3), ModSounds.GORE_GRAB.get(), 0.4f, 1.4f);
        if (t == JAM) sound(at(0, 1.4, 3.8), ModSounds.ENDING_GASP.get(), 1.1f, 1);
        for (int i = 0; i < BEATS.length; i++) if (t == BEATS[i] && other != null) {
            sound(at(0, 1.4, 3.3), ModSounds.CALLUS_POUND.get(), 0.7f - 0.1f * i, 1.5f + 0.06f * i);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.POUND);
        }
        if (kills != null && t == BEATS[3] + 4 && other != null) sound(other.position(), ModSounds.ENDING_SCREAM.get(), 1.5f, 1);
    }

    private boolean claw(int t) {
        Vec3 gap = at(0, 1.3, 3), in = at(0, 1.3, 2.2);
        if (!staged && t < REACHES_IN + 4 && (claw == null || !claw.isAlive() || claw.isRemoved() || claw.distanceToSqr(at(0, 0, 4)) > 16 * 16)) { // it did not get there
            stop(null, null);
            return false;
        }
        if (claw != null && claw.isAlive() && t < CLAWED) { // creatures are kept out of the car, and left to themselves they would give up at the doors
            Vec3 there = at(0, 0, 4.9);
            if (t < REACHES_IN - 4) {
                if (t % 5 == 1) claw.getNavigation().moveTo(there.x, there.y, there.z, 1.5);
            } else {
                claw.getNavigation().stop();
                claw.setPos(claw.position().lerp(there, t < REACHES_IN ? 0.4 : 1));
                claw.setDeltaMovement(Vec3.ZERO);
                claw.setYRot(car.facing().getOpposite().toYRot());
                claw.setYBodyRot(claw.getYRot());
                claw.setYHeadRot(claw.getYRot());
            }
        }
        if (t == REACHES_IN) sound(gap, ModSounds.GORE_GRAB.get(), 1.4f, 0.6f);
        if (t == JAM) {
            sound(gap, ModSounds.ENDING_THUD.get(), 1.6f, 0.9f);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.HIT);
        }
        if (t == JAM + 8 || t == JAM + 17) sound(in, ModSounds.LIFT_SCRAPE.get(), 0.8f, 1.5f);
        if (t == JAM + 14 || t == JAM + 24) {
            sound(gap, ModSounds.ENDING_BONES.get(), 1.3f, 0.8f);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.POUND);
        }
        if (t == CLAWED) {
            sound(gap, ModSounds.GORE_CRUNCH.get(), 2, 0.75f);
            Lifts.tell(Lifts.players(car), LiftPayload.Step.HIT);
            Blood.Kind blood = claw == null ? null : Blood.of(claw);
            if (blood != null) Blood.burst(car.level(), at(0, 1.3, 2.6), Vec3.atLowerCornerOf(car.facing().getNormal()).scale(-0.5), 20, blood);
            Severed.drop(car.level(), at(0, 1.1, 1.7), car.facing().toYRot(), Optional.empty(), limb);
            if (claw != null && claw.isAlive()) claw.hurt(car.level().damageSources().generic(), 8);
        }
        return true;
    }

    // ------------------------------------------------------------------ and meanwhile

    /** Nothing else gets a say in how this ends. */
    @EventBusSubscriber(modid = Halcyon.MODID)
    static final class Events {
        @SubscribeEvent
        static void onHurt(LivingIncomingDamageEvent event) {
            if (event.getEntity() instanceof ServerPlayer p && has(p)) event.setCanceled(true);
        }

        /** Whoever is gone in the middle of it comes back whole. */
        @SubscribeEvent
        static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer p && BUSY.remove(p.getUUID())) Lifts.get(p.server).shafts.forEach(s -> { if (s.parting != null && p.getUUID().equals(s.parting.out) && s.parting.cut) Arms.give(p); });
        }

        @SubscribeEvent
        static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
            BUSY.clear();
            next = null;
            nextLimb = "";
        }
    }
}
