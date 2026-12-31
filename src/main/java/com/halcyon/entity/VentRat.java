package com.halcyon.entity;

import com.halcyon.Config;
import com.halcyon.blood.Blood;
import com.halcyon.deco.Crawl;
import com.halcyon.deco.Duct;
import com.halcyon.hunt.Burrow;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.ToDoubleFunction;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * It lives in the ducts and finds its way through them by itself, up shafts and out of open ends. One alone keeps away from
 * people on their feet and watches from the opening. Someone on their belly in there with it is another matter, and so are three of them.
 * Its bite only hurts, and what it leaves behind under the skin is what makes people ill.
 * It bites, then it takes hold, and if nobody tears it off it goes in under the skin: see hunt/Burrow.java.
 */
public class VentRat extends Monster {
    public enum State { ROAM, HUNT, BITE, FLEE, LATCH, DIG }

    public static final byte EVENT_FLINCH = 74;
    private static final int BITE_TICKS = 14, BITE_LANDS = 5, DIG_TICKS = 26;
    /** How many there are at most around somebody, how far around, and how long until the next one comes, at least and at most. */
    private static final int MOST = 2, AROUND = 64, SOONEST = 3600, LATEST = 7200;
    /** When the next one may come to somebody, in game time. */
    private static final Map<Player, Long> NEXT = new WeakHashMap<>();
    private static final float GRIP = 16;
    /** From how far along the ducts it knows about someone. */
    private static final double SENSE = 22;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(VentRat.class, EntityDataSerializers.INT);
    /** 1 going up something, -1 going down it, 0 on the level. */
    private static final EntityDataAccessor<Integer> CLIMB = SynchedEntityData.defineId(VentRat.class, EntityDataSerializers.INT);
    /** Whoever it is holding on to. */
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(VentRat.class, EntityDataSerializers.INT);

    /** A way in or out: the duct, and the side of it that is open. */
    private record Mouth(BlockPos duct, Direction side) {
        BlockPos air() { return duct.relative(side); }
    }

    private final ArrayDeque<Vec3> way = new ArrayDeque<>();
    @Nullable private Mouth home;
    private int stateTicks, biteCooldown, backOff, scared, rest, replan, look, holdFor, bites, squeakAt;
    private float grip;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000, clientStateAge;

    public VentRat(EntityType<? extends VentRat> type, Level level) {
        super(type, level);
        xpReward = 3;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 13).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.ATTACK_DAMAGE, 2)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 0.6).add(Attributes.SAFE_FALL_DISTANCE, 12);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
        builder.define(CLIMB, 0);
        builder.define(HOST, -1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    public int climbing() {
        return entityData.get(CLIMB);
    }

    @Nullable
    public Entity host() {
        int id = entityData.get(HOST);
        return id < 0 ? null : level().getEntity(id);
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
        if (state == State.LATCH || state == State.DIG) return;
        entityData.set(HOST, -1);
        noPhysics = false;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new Mind());
    }

    private boolean prey(@Nullable LivingEntity e) {
        return e instanceof Player p && p.isAlive() && !Infection.spared(p) && Infection.get(p) < Infection.KIN && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    @Nullable
    private Player nearest() {
        Player best = null;
        for (Player p : level().players()) if (prey(p) && distanceToSqr(p) < SENSE * SENSE && (best == null || distanceToSqr(p) < distanceToSqr(best))) best = p;
        return best;
    }

    /** Whether it would come at them instead of keeping out of their way. */
    private boolean bold(Player p) {
        return Crawl.inside(p) || p.getHealth() < p.getMaxHealth() * 0.4f || level().getEntitiesOfClass(VentRat.class, getBoundingBox().inflate(9), VentRat::isAlive).size() >= 3;
    }

    /** Only something as loud as a shot means anything to it. */
    public void hear(Vec3 pos, double radius) {
        if (radius < 64 || pos.distanceTo(position()) > 26 || state() == State.LATCH || state() == State.DIG) return;
        scared = 70 + random.nextInt(50);
        way.clear();
        replan = 0;
    }

    /** It has been flung off somebody. */
    public void thrown(Vec3 dir) {
        enter(State.FLEE);
        entityData.set(CLIMB, 0);
        setNoGravity(false);
        way.clear();
        setDeltaMovement(dir.x * 0.4, 0.22, dir.z * 0.4);
        hasImpulse = true;
        scared = 50;
        rest = 12;
        bites = 0;
    }

    // ------------------------------------------------------------------ the ducts

    private boolean inDuct() {
        return Crawl.duct(level(), BlockPos.containing(getX(), getY() + 0.12, getZ()));
    }

    private BlockPos cell() {
        return BlockPos.containing(getX(), getY() + 0.12, getZ());
    }

    /** Under water, where it would only drown. */
    private static boolean flooded(LevelReader level, BlockPos at) {
        return !level.getFluidState(at).isEmpty();
    }

    private static boolean leads(LevelReader level, BlockPos from, Direction side) {
        return Duct.open(level.getBlockState(from), side) && Duct.open(level.getBlockState(from.relative(side)), side.getOpposite());
    }

    /** Every dry duct that can be reached from this one, nearest first, and the one before it on the way there. */
    private static Map<BlockPos, BlockPos> network(LevelReader level, BlockPos from, int most) {
        Map<BlockPos, BlockPos> before = new LinkedHashMap<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        before.put(from, from);
        next.add(from);
        while (!next.isEmpty() && before.size() < most) {
            BlockPos at = next.poll();
            for (Direction d : Direction.values()) {
                BlockPos to = at.relative(d);
                if (before.containsKey(to) || !leads(level, at, d) || flooded(level, to)) continue;
                before.put(to, at);
                next.add(to);
            }
        }
        return before;
    }

    private boolean fits(Vec3 feet) {
        return level().noCollision(this, getDimensions(getPose()).makeBoundingBox(feet).deflate(0.01));
    }

    private static Vec3 floorOf(BlockPos cell) {
        return Vec3.atBottomCenterOf(cell).add(0, Duct.SHEET + 0.005, 0);
    }

    /** The openings of one duct that nothing blocks, a shut cover included. */
    private List<Mouth> mouths(BlockPos cell) {
        BlockState state = level().getBlockState(cell);
        List<Mouth> all = new ArrayList<>();
        for (Direction d : Direction.values())
            if ((Duct.open(state, d) || d == Direction.DOWN && Duct.hole(state)) && !Crawl.duct(level(), cell.relative(d)) && !flooded(level(), cell.relative(d)) && fits(floorOf(cell.relative(d)))) all.add(new Mouth(cell, d));
        return all;
    }

    private void follow(Map<BlockPos, BlockPos> before, BlockPos to) {
        way.clear();
        List<Vec3> back = new ArrayList<>();
        for (BlockPos at = to; !at.equals(before.get(at)); at = before.get(at)) back.add(floorOf(at));
        Collections.reverse(back);
        way.addAll(back);
    }

    /** The place among these that scores lowest. */
    @Nullable
    private static BlockPos best(Iterable<BlockPos> places, ToDoubleFunction<BlockPos> score) {
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        for (BlockPos p : places) {
            double s = score.applyAsDouble(p);
            if (s < least) {
                least = s;
                best = p;
            }
        }
        return best;
    }

    /** One tick along the way, straight from middle to middle. Gives whether there is any left. */
    private boolean crawl(double speed) {
        double step = speed * Config.CREATURE_SPEED.get() / 20;
        while (!way.isEmpty() && way.peek().distanceTo(position()) < 0.07) way.poll();
        if (way.isEmpty()) {
            setDeltaMovement(Vec3.ZERO);
            entityData.set(CLIMB, inDuct() && Duct.open(level().getBlockState(cell()), Direction.DOWN) ? climbing() : 0);
            return false;
        }
        Vec3 to = way.peek().subtract(position());
        setNoGravity(true);
        getNavigation().stop();
        Vec3 move = to.length() <= step ? to : to.scale(step / to.length());
        setDeltaMovement(move);
        hasImpulse = true;
        boolean steep = Math.abs(to.y) > (inDuct() ? 0.02 : 0.25) && Math.abs(to.y) > to.horizontalDistance();
        entityData.set(CLIMB, steep ? to.y > 0 ? 1 : -1 : 0);
        if (steep) turn(wall(), 60, to.y > 0);
        else if (to.horizontalDistanceSqr() > 0.001) turn(to, 45, true);
        if (tickCount % (state() == State.HUNT ? 10 : 24) == 0) playSound(ModSounds.RAT_PATTER.get(), state() == State.HUNT ? 0.22f : 0.08f, 0.85f + random.nextFloat() * 0.35f);
        return true;
    }

    /** The way to the side that it has its feet on. */
    private Vec3 wall() {
        BlockPos at = cell();
        BlockState state = level().getBlockState(at);
        if (state.getBlock() instanceof Duct) {
            Direction now = Direction.fromYRot(getYRot() + (climbing() < 0 ? 180 : 0));
            if (!Duct.open(state, now)) return Vec3.atLowerCornerOf(now.getNormal());
            for (Direction d : Direction.Plane.HORIZONTAL) if (!Duct.open(state, d)) return Vec3.atLowerCornerOf(d.getNormal());
        } else if (home != null && home.side.getAxis().isHorizontal()) return Vec3.atLowerCornerOf(home.side.getOpposite().getNormal());
        return Vec3.directionFromRotation(0, getYRot());
    }

    private void turn(Vec3 to, float max, boolean towards) {
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) + (towards ? -90 : 90);
        setYRot(Mth.approachDegrees(getYRot(), yaw, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    /** Whether it can get up from the floor to that opening: a jump, or a wall right under it. Gives the floor. */
    @Nullable
    private Vec3 foot(Mouth m) {
        BlockPos at = m.air();
        for (int down = 0; down < 7; down++) {
            if (!level().getBlockState(at.below(down + 1)).getCollisionShape(level(), at.below(down + 1)).isEmpty()) {
                if (down > (m.side == Direction.DOWN ? 1 : 0)) {
                    if (m.side.getAxis().isVertical()) return null;
                    for (int i = 1; i <= down; i++) if (!level().getBlockState(m.duct.below(i)).isFaceSturdy(level(), m.duct.below(i), m.side)) return null;
                }
                return Vec3.atBottomCenterOf(at.below(down));
            }
        }
        return null;
    }

    /** Looks about for the nearest way into a duct. */
    private void findHome() {
        BlockPos here = blockPosition();
        List<Mouth> all = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(here.offset(-12, -3, -12), here.offset(12, 6, 12)))
            if (Crawl.duct(level(), p)) for (Mouth m : mouths(p.immutable())) if (foot(m) != null) all.add(m);
        home = all.stream().min(java.util.Comparator.comparingDouble(m -> m.air().distSqr(here))).orElse(null);
    }

    // ------------------------------------------------------------------ what it does

    /** All of it, as one goal, so that nothing else moves it. */
    private final class Mind extends Goal {
        Mind() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            stateTicks++;
            if (biteCooldown > 0) biteCooldown--;
            if (backOff > 0) backOff--;
            if (scared > 0) scared--;
            State s = state();
            if (s == State.LATCH) {
                latched();
                return;
            }
            if (s == State.DIG) {
                dig();
                return;
            }
            if (rest > 0 && s == State.FLEE && !onGround() && !inDuct()) { // in the air
                rest--;
                return;
            }
            if (--look <= 0) {
                look = 8;
                Player p = nearest();
                setTarget(p != null && (Crawl.inside(p) || hasLineOfSight(p) || inDuct() || getTarget() == p) ? p : null);
            }
            Player p = getTarget() instanceof Player q && prey(q) ? q : null;
            if (s == State.BITE) {
                bite(p);
                return;
            }
            if (p != null && scared == 0 && backOff == 0 && biteCooldown == 0 && bold(p) && reaches(p, 0.35)) {
                enter(State.BITE);
                return;
            }
            if (inDuct() || !way.isEmpty()) inside(p);
            else outside(p);
        }
    }

    private boolean reaches(Player p, double gap) {
        return p.getBoundingBox().inflate(gap, 0.25, gap).intersects(getBoundingBox()) && level().clip(new net.minecraft.world.level.ClipContext(getEyePosition(), p.getBoundingBox().getCenter(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private void set(State state) {
        if (state() != state) enter(state);
    }

    private void inside(@Nullable Player p) {
        boolean flee = p != null && (scared > 0 || backOff > 0), hunt = p != null && !flee && bold(p);
        set(flee ? State.FLEE : hunt ? State.HUNT : State.ROAM);
        boolean more = crawl(flee ? 7.5 : hunt ? 6 : 2.6);
        if (!inDuct()) return; // on its way in or out, and it cannot change its mind there
        if (--replan > 0 && (more || !flee && !hunt)) return;
        if (more && !way.isEmpty() && !centred()) { // only at a corner, or it would cut through the metal
            replan = 1;
            return;
        }
        BlockPos here = cell();
        Map<BlockPos, BlockPos> net = network(level(), here, 320);
        replan = 12;
        if (flee) {
            BlockPos far = best(net.keySet(), c -> -Math.min(c.getCenter().distanceTo(p.position()), 12) + 0.1 * c.distManhattan(here));
            if (far != null) follow(net, far);
            return;
        }
        if (hunt) {
            BlockPos at = Crawl.cell(p);
            if (Crawl.inside(p) && net.containsKey(at)) {
                follow(net, at);
                squeak(0.3f, 0.9f + random.nextFloat() * 0.3f);
                return;
            }
        }
        if (p != null) { // they are out there. It goes to the opening that is nearest them, and out if it dares
            Mouth out = null;
            double least = 14;
            for (BlockPos c : net.keySet()) for (Mouth m : mouths(c)) {
                double d = m.air().getCenter().distanceTo(p.position());
                if (d < least && (m.side != Direction.UP)) {
                    least = d;
                    out = m;
                }
            }
            if (out != null) {
                double d = distanceTo(p);
                if (!hunt && d < 4.5) { // seen. Back into the dark
                    backOff = 60;
                    replan = 0;
                    squeak(0.3f, 1.15f);
                    return;
                }
                if (!here.equals(out.duct)) follow(net, out.duct);
                else if (hunt) leave(out);
                else {
                    turn(p.position().subtract(position()), 30, true);
                    getLookControl().setLookAt(p, 40, 30);
                }
                return;
            }
        }
        replan = 20 + random.nextInt(90);
        List<BlockPos> all = new ArrayList<>(net.keySet());
        follow(net, all.get(random.nextInt(Math.min(all.size(), 40))));
    }

    private boolean centred() {
        return position().distanceTo(floorOf(cell())) < 0.25;
    }

    private void leave(Mouth m) {
        home = m;
        way.clear();
        Vec3 air = floorOf(m.air()), foot = foot(m);
        way.add(air);
        if (foot != null && air.y - foot.y > 0.3 && m.side.getAxis().isHorizontal()) way.add(foot.add(0, 0.02, 0)); // down the wall, head first
    }

    private void outside(@Nullable Player p) {
        setNoGravity(false);
        entityData.set(CLIMB, 0);
        if (p != null && scared == 0 && backOff == 0 && !Crawl.inside(p) && bold(p)) {
            set(State.HUNT);
            getLookControl().setLookAt(p, 40, 30);
            if (distanceTo(p) < 2.2 && Math.abs(p.getY() - getY()) < 0.7) { // the last bit straight at them, each from its own side
                getNavigation().stop();
                turn(p.position().subtract(position()), 40, true);
                Pursuit.press(this, p, 0.02, 6.6);
            } else if (--replan <= 0 || getNavigation().isDone()) {
                replan = 5;
                go(p.position(), Pursuit.pace(this, p, 6.6));
            }
            for (VentRat other : level().getEntitiesOfClass(VentRat.class, getBoundingBox().inflate(0.1), o -> o != this && o.getId() < getId())) {
                Vec3 off = position().subtract(other.position()).multiply(1, 0, 1);
                push(off.lengthSqr() < 1e-4 ? new Vec3(0.06, 0, 0).yRot(getId()) : off.normalize().scale(0.05));
            }
            return;
        }
        boolean hurry = p != null && distanceTo(p) < 9;
        set(hurry ? State.FLEE : State.ROAM);
        double speed = Pursuit.pace(this, hurry ? 7.2 : 2.8);
        if (home != null && (!Crawl.duct(level(), home.duct) || !fits(floorOf(home.air())))) home = null;
        if (home == null) {
            if (tickCount % 40 == 0) findHome();
            if (home == null) {
                if (!getNavigation().isDone() || !hurry && random.nextInt(50) != 0) return;
                Vec3 to = hurry ? DefaultRandomPos.getPosAway(this, 12, 4, p.position()) : DefaultRandomPos.getPos(this, 9, 3);
                if (to != null) getNavigation().moveTo(to.x, to.y, to.z, speed);
                return;
            }
        }
        Vec3 foot = foot(home);
        if (foot == null) {
            home = null;
            return;
        }
        Vec3 off = foot.subtract(position());
        if (off.horizontalDistance() < 0.6 && Math.abs(off.y) < 0.7) { // up, and in
            getNavigation().stop();
            way.add(new Vec3(foot.x, position().y, foot.z));
            way.add(floorOf(home.air()));
            way.add(floorOf(home.duct));
            return;
        }
        if (--replan <= 0 || getNavigation().isDone()) {
            replan = 10;
            if (!go(foot, speed) && random.nextInt(4) == 0) home = null;
        }
    }

    /** All the way there. What the game does by itself stops a block short. */
    private boolean go(Vec3 to, double speed) {
        return getNavigation().moveTo(getNavigation().createPath(to.x, to.y, to.z, 0), speed);
    }

    private void bite(@Nullable Player p) {
        getNavigation().stop();
        setDeltaMovement(isNoGravity() ? Vec3.ZERO : getDeltaMovement().multiply(0.4, 1, 0.4));
        if (p != null && climbing() == 0) turn(p.position().subtract(position()), 40, true);
        if (stateTicks == BITE_LANDS && p != null && reaches(p, 0.6)) {
            if (p.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
                playSound(ModSounds.RAT_BITE.get(), 0.5f, 0.9f + random.nextFloat() * 0.2f);
                if (p instanceof ServerPlayer player) {
                    PacketDistributor.sendToPlayer(player, new GorePayload(0.12f));
                    if (++bites >= 2 && Prompts.free(p) && !Burrow.has(p) && level().getEntitiesOfClass(VentRat.class, p.getBoundingBox().inflate(3), r -> r.host() == p).isEmpty()) {
                        latch(p);
                        return;
                    }
                }
            }
        }
        if (stateTicks < BITE_TICKS) return;
        biteCooldown = 14 + random.nextInt(14);
        backOff = 12 + random.nextInt(14);
        replan = 0;
        enter(State.FLEE);
    }

    // ------------------------------------------------------------------ on somebody, and in them

    private void latch(Player p) {
        grip = GRIP;
        holdFor = Prompts.unhurried(p, 62);
        way.clear();
        enter(State.LATCH);
        entityData.set(HOST, p.getId());
        entityData.set(CLIMB, 0);
        noPhysics = true;
        setNoGravity(true);
        playSound(ModSounds.RAT_SQUEAK.get(), 0.5f, 0.8f);
        Prompts.mashFrozen(p, this, Prompts.Action.JUMP, "rat", () -> 1 - grip / GRIP, () -> grip -= 2);
    }

    /** Where on them it hangs: on the chest, in front of the face. */
    public static Vec3 perch(Vec3 eye, float yaw) {
        return eye.add(Vec3.directionFromRotation(0, yaw).scale(0.42)).add(0, -0.36, 0);
    }

    @Nullable
    private Player hold() {
        getNavigation().stop();
        if (!(host() instanceof Player p) || !prey(p)) {
            Prompts.cancel(this);
            thrown(Vec3.directionFromRotation(0, getYRot()).scale(-1));
            return null;
        }
        Vec3 at = perch(p.getEyePosition(), p.getYRot());
        setDeltaMovement(Vec3.ZERO);
        setPos(at.x, at.y, at.z);
        setYRot(p.getYRot() + 180);
        yBodyRot = yHeadRot = getYRot();
        return p;
    }

    private void latched() {
        Player p = hold();
        if (p == null) return;
        if (grip <= 0) {
            Prompts.cancel(this);
            playSound(ModSounds.RAT_HURT.get(), 0.5f, 1f);
            thrown(p.getViewVector(1));
            hurt(damageSources().playerAttack(p), 4);
            return;
        }
        grip = Math.min(GRIP, grip + 0.05f);
        if (stateTicks % 9 == 0) {
            if (stateTicks % 18 == 0) playSound(ModSounds.RAT_GNAW.get(), 0.45f, 1f + random.nextFloat() * 0.2f);
            Blood.hit(p, position().add(0, 0.1, 0), new Vec3(random.nextGaussian() * 0.2, -0.4, random.nextGaussian() * 0.2), 2, Blood.Style.CUT);
            if (p instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(0.05f));
        }
        if (stateTicks < holdFor) return;
        Prompts.miss(this);
        enter(State.DIG);
        playSound(ModSounds.RAT_ENTER.get(), 0.8f, 1f);
    }

    /** Head first, until only the tail is left outside, and then not that either. */
    private void dig() {
        Player p = hold();
        if (p == null) return;
        if (stateTicks % 5 == 1) Blood.hit(p, position().add(0, 0.1, 0), new Vec3(0, -0.3, 0), 4, Blood.Style.BURST);
        if (stateTicks < DIG_TICKS || !(p instanceof ServerPlayer player)) return;
        PacketDistributor.sendToPlayer(player, new GorePayload(0.3f));
        Infection.add(player, 0.03f);
        Burrow.begin(player);
        discard();
    }

    /** 0 to 1: how much of it is already inside. */
    public float digging(float partial) {
        return state() == State.DIG ? Mth.clamp((clientStateAge - 1 + partial) / DIG_TICKS, 0, 1) : 0;
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL) || noPhysics && source.is(DamageTypes.IN_WALL)) return false;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        level().broadcastEntityEvent(this, EVENT_FLINCH);
        if (state() == State.LATCH) grip -= amount * 3;
        else if (state() != State.DIG) {
            scared = Math.max(scared, 40);
            replan = 0;
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        Prompts.cancel(this);
        noPhysics = false;
        setNoGravity(false);
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) Prompts.cancel(this);
        super.remove(reason);
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= 120 && !level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    // ------------------------------------------------------------------ the rest

    /** Keeps it in the building above ground, if it is in there. */
    public final com.halcyon.facility.Indoors.Leash leash = new com.halcyon.facility.Indoors.Leash(this);

    @Override
    public void move(net.minecraft.world.entity.MoverType type, Vec3 by) {
        super.move(type, level().isClientSide ? by : leash.step(by));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && isAlive()) leash.tick();
        if (level().isClientSide) {
            clientFlinchAge++;
            clientStateAge++;
        } else if (isNoAi()) entityData.set(CLIMB, 0);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override protected void doPush(Entity entity) {}
    @Override public boolean isPushable() { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(0.8); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.RAT_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.RAT_DEATH.get(); }
    @Override protected float getSoundVolume() { return 0.4f; }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        playSound(ModSounds.RAT_PATTER.get(), 0.08f, 0.9f + random.nextFloat() * 0.3f);
    }

    /** Seldom: once in twenty seconds at most. */
    private void squeak(float volume, float pitch) {
        if (tickCount < squeakAt) return;
        squeakAt = tickCount + 400 + random.nextInt(400);
        playSound(ModSounds.RAT_SQUEAK.get(), volume, pitch);
    }

    // ------------------------------------------------------------------ where they come from

    /** Ducts of any length have them, sooner or later. They come where nobody is looking. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 100 != 0 || !Config.VENT_RATS.get() || player.isSpectator()) return;
        ServerLevel level = player.serverLevel();
        if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        List<VentRat> about = level.getEntitiesOfClass(VentRat.class, player.getBoundingBox().inflate(AROUND), VentRat::isAlive);
        if (about.size() >= MOST) {
            if (!player.isCreative()) thin(level, about);
            return;
        }
        long now = level.getGameTime();
        Long next = NEXT.get(player);
        if (next != null && now < next && next - now <= LATEST) return;
        RandomSource random = player.getRandom();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 1500; i++) {
            at.set(player.getBlockX() + random.nextInt(49) - 24, player.getBlockY() + random.nextInt(17) - 8, player.getBlockZ() + random.nextInt(49) - 24);
            if (!level.isLoaded(at) || !Crawl.duct(level, at)) continue;
            if (spawn(level, player, at.immutable(), random)) // whoever is with them does not bring another
                for (ServerPlayer p : level.players()) if (p.distanceToSqr(player) < AROUND * AROUND) NEXT.put(p, now + SOONEST + random.nextInt(LATEST - SOONEST));
            return;
        }
    }

    /** There are more than there should be, such as when two people meet: those that nobody sees go. */
    private static void thin(ServerLevel level, List<VentRat> about) {
        int over = about.size() - MOST;
        for (VentRat rat : about) {
            if (over <= 0) return;
            if (rat.state() != State.ROAM || rat.isPersistenceRequired() || rat.hasCustomName() || level.players().stream().anyMatch(p -> p.distanceToSqr(rat) < 9 * 9 || p.hasLineOfSight(rat))) continue;
            rat.discard();
            over--;
        }
    }

    private static boolean spawn(ServerLevel level, ServerPlayer player, BlockPos found, RandomSource random) {
        if (flooded(level, found)) return false;
        List<BlockPos> all = new ArrayList<>(network(level, found, 200).keySet());
        if (all.size() < 8) return false; // too short to live in
        all.removeIf(c -> {
            double d = c.getCenter().distanceTo(player.position());
            return d < 9 || d > 40 || Duct.hole(level.getBlockState(c)) || com.halcyon.facility.Indoors.outside(level, c.getCenter()); // none above ground but in the building
        });
        VentRat rat = all.isEmpty() ? null : ModEntities.VENT_RAT.get().create(level);
        if (rat == null) return false;
        Vec3 to = floorOf(all.get(random.nextInt(all.size())));
        rat.moveTo(to.x, to.y, to.z, random.nextFloat() * 360, 0);
        return !player.hasLineOfSight(rat) && level.addFreshEntity(rat);
    }
}
