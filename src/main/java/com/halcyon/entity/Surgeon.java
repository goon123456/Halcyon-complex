package com.halcyon.entity;

import com.halcyon.Config;
import com.halcyon.blood.Blood;
import com.halcyon.deco.Big;
import com.halcyon.deco.Pair;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.limb.ArmJar;
import com.halcyon.limb.Arms;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * It has made itself out of its patients. Two needles, or enough blood lost, and it carries you to its table and straps you down.
 * It wants one arm. It is careful, and you wake up. Somewhere on the same floor there is now a jar with something knocking in it.
 */
public class Surgeon extends Butcher {
    public static final ResourceKey<DamageType> DISSECTED = damage("dissected");
    /** Ticks into an operation: they are lying down, the saw starts, the arm comes off, it is held up to the light, and it goes to put it away. The clip has the same. */
    public static final int LAY = 22, BEGIN = 200, OFF = 256, SHOW = 266, LENGTH = 350;
    /** Where the middle of the table is from where it stands: to its left for a left arm. And how high somebody's back lies, there and on a floor. */
    public static final double ASIDE = 0.41, OUT = 0.95, PAD = 0.90, FLOOR = 0.03;
    /** How many straps have to come loose, and how much somebody else has to hurt it. */
    private static final int STRAPS = 3;
    private static final float ENOUGH = 36;
    private static final int NEEDLES = 2, SATED = 2400;
    /** 1: on the floor. 2: it is the right arm. 4: there is no arm left to take. 8: it has the arm. From 16: how many straps are loose. */
    private static final EntityDataAccessor<Integer> HOW = SynchedEntityData.defineId(Surgeon.class, EntityDataSerializers.INT);

    /** When the operation began, in game time, so that nobody's game shows it at another speed. */
    private static final EntityDataAccessor<Long> BEGAN = SynchedEntityData.defineId(Surgeon.class, EntityDataSerializers.LONG);

    @Nullable private BlockPos home;
    @Nullable private Vec3 stand, jar;
    private float standYaw, hurt;
    private int straps, asked, nextStrap, stuck;
    private final Map<UUID, long[]> needles = new HashMap<>();
    /** Whose arm it is carrying. */
    @Nullable private Arms.Owner arm;

    public Surgeon(EntityType<? extends Surgeon> type, Level level) {
        super(type, level);
        xpReward = 60;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.SAFE_FALL_DISTANCE, 16);
    }

    /**
     * Makes sure that a table has its Surgeon. Call it as often as you like, for instance whenever somebody comes near.
     * Killed, it stays away for a day of the game. table is the first cell of the operating table.
     */
    public static void keep(ServerLevel level, BlockPos table, Direction facing) {
        if (!Config.SURGEON.get() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        Theatres.Entry e = Theatres.of(level).at(table);
        long now = level.getGameTime();
        if (e != null) {
            if (e.died() > 0 && now - e.died() < 24000) return;
            if (e.died() == 0) {
                if (level.getEntity(e.who()) != null) return;
                if (!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(e.last()))) return; // it is somewhere where nobody is
            }
        }
        Surgeon s = ModEntities.SURGEON.get().create(level);
        if (s == null) return;
        s.home = table.immutable();
        Place place = s.place(table, facing, HumanoidArm.LEFT);
        Vec3 at = place != null ? place.stand : Vec3.atBottomCenterOf(table.above());
        s.moveTo(at.x, at.y, at.z, place != null ? place.yaw : 0, 0);
        s.yBodyRot = s.yHeadRot = s.getYRot();
        s.setPersistenceRequired();
        level.addFreshEntity(s);
        Theatres.of(level).put(table, new Theatres.Entry(s.getUUID(), s.blockPosition(), 0));
    }

    @Override @Nullable public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return 16; }
    @Override protected int strikeLands() { return 7; }
    @Override protected double strikeReach() { return 1.5; }
    @Override protected ResourceKey<DamageType> death() { return DISSECTED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.SURGEON_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.SURGEON_BREATH.get(); }
    @Override protected SoundEvent step() { return ModSounds.SURGEON_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.SURGEON_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.SURGEON_DEATH.get(); }

    // ------------------------------------------------------------------ what it knows

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(HOW, 0);
        builder.define(BEGAN, 0L);
    }

    private void how(int bit, boolean on) {
        int now = entityData.get(HOW);
        entityData.set(HOW, on ? now | bit : now & ~bit);
    }

    public boolean onFloor() { return (entityData.get(HOW) & 1) != 0; }
    public boolean rightArm() { return (entityData.get(HOW) & 2) != 0; }
    /** Whoever is there has only one arm left, and is not going to wake up. */
    public boolean finishing() { return (entityData.get(HOW) & 4) != 0; }
    /** How many of the straps have come loose. */
    public int loose() { return entityData.get(HOW) >> 4 & 3; }
    /** It has somebody's arm in its hand. */
    public boolean carrying() { return (entityData.get(HOW) & 8) != 0; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home != null) tag.putLong("Home", home.asLong());
        if (arm != null) tag.put("Arm", arm.save());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Home")) home = BlockPos.of(tag.getLong("Home"));
        if (tag.contains("Arm")) {
            arm = Arms.Owner.load(tag.getCompound("Arm"));
            how(8, true);
            how(2, arm.right());
            victim(arm.id());
            enter(State.STASH);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && state() == State.OPERATE && level().getGameTime() - entityData.get(BEGAN) - clientStateAge > 1) clientStateAge++;
    }

    /** It goes round a table, not over it, whoever is lying there. */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new GroundPathNavigation(this, level) {
            @Override
            protected PathFinder createPathFinder(int nodes) {
                nodeEvaluator = new WalkNodeEvaluator() {
                    @Override
                    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
                        return context.getBlockState(new BlockPos(x, y - 1, z)).is(ModBlocks.OPERATING_TABLE.get()) ? PathType.BLOCKED : super.getPathType(context, x, y, z);
                    }
                };
                nodeEvaluator.setCanPassDoors(true);
                return new PathFinder(nodeEvaluator, nodes);
            }
        };
    }

    // ------------------------------------------------------------------ looking for a patient

    /** It keeps to its theatre, and does not wait to be found. */
    @Override
    protected void roam() {
        if (home != null && stateTicks % 100 == 1) {
            Theatres.of((ServerLevel) level()).moved(home, getUUID(), blockPosition());
            Place at = home.distSqr(blockPosition()) > 22 * 22 ? place(home, HumanoidArm.LEFT) : null;
            if (at != null) getNavigation().moveTo(at.stand.x, at.stand.y, at.stand.z, 0.7);
        }
        wander(0.6);
        if (random.nextInt(260) == 0) playSound(ModSounds.SURGEON_HUM.get(), 1.1f, 0.95f + random.nextFloat() * 0.1f);
        if (sated > 0 || stateTicks % 10 != 0) return;
        Player p = nearest(26, true);
        if (p == null) p = nearest(9, false);
        if (p == null) return;
        setTarget(p);
        playSound(ModSounds.SURGEON_BREATH.get(), 2f, 1.2f);
        enter(State.CHASE);
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        go(Pursuit.cutOff(this, target, 7.2), Pursuit.pace(this, target, 7.2));
    }

    /** Each blow leaves a needle's worth in them, for half a minute. */
    @Override
    protected void wound(Player p) {
        float before = p.getHealth() + p.getAbsorptionAmount();
        super.wound(p);
        if (p.getHealth() + p.getAbsorptionAmount() >= before) return;
        long[] n = needles.computeIfAbsent(p.getUUID(), k -> new long[2]);
        if (level().getGameTime() > n[1]) n[0] = 0;
        n[0]++;
        n[1] = level().getGameTime() + 600;
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, n[0] >= NEEDLES ? 120 : 60, n[0] >= NEEDLES ? 1 : 0, false, false, true));
    }

    @Override
    protected boolean spent(Player p) {
        long[] n = needles.get(p.getUUID());
        return super.spent(p) || n != null && n[0] >= NEEDLES && level().getGameTime() <= n[1];
    }

    // ------------------------------------------------------------------ the table

    /** Where it stands for this table, and which way it faces. */
    private record Place(Vec3 stand, float yaw) {}

    /** Beside the table on whichever side there is room, with their head at the end that puts the right shoulder in front of it. */
    @Nullable
    private Place place(BlockPos table, Direction facing, HumanoidArm side) {
        BlockPos other = Big.step(table, facing, 0, 0, 1);
        Vec3 middle = Vec3.atBottomCenterOf(table).add(Vec3.atBottomCenterOf(other)).scale(0.5);
        Place best = null;
        for (Direction d : new Direction[] {facing.getClockWise(), facing.getCounterClockWise()}) {
            Vec3 at = stand(middle, d.toYRot(), side);
            if (!level().noCollision(this, getType().getDimensions().makeBoundingBox(at).deflate(0.02))) continue;
            if (best == null || at.distanceToSqr(position()) < best.stand.distanceToSqr(position())) best = new Place(at, d.toYRot());
        }
        return best;
    }

    private static Vec3 stand(Vec3 middle, float yaw, HumanoidArm side) {
        return middle.subtract(new Vec3(side == HumanoidArm.LEFT ? ASIDE : -ASIDE, 0, OUT).yRot(-yaw * Mth.DEG_TO_RAD));
    }

    @Nullable
    private Place place(BlockPos table, HumanoidArm side) {
        BlockState s = level().getBlockState(table);
        return s.is(ModBlocks.OPERATING_TABLE.get()) && s.getValue(Pair.CELL) == 0 ? place(table, s.getValue(Big.FACING), side) : null;
    }

    /** The table to use: its own, or the nearest it can get to. */
    @Nullable
    private Place findTable(HumanoidArm side) {
        if (home != null && home.distSqr(blockPosition()) < 60 * 60) {
            Place own = place(home, side);
            if (own != null && reaches(own)) return own;
        }
        Place best = null;
        for (BlockPos at : BlockPos.betweenClosed(blockPosition().offset(-24, -3, -24), blockPosition().offset(24, 3, 24))) {
            if (!level().getBlockState(at).is(ModBlocks.OPERATING_TABLE.get())) continue;
            Place p = place(at.immutable(), side);
            if (p != null && (best == null || p.stand.distanceToSqr(position()) < best.stand.distanceToSqr(position())) && reaches(p)) best = p;
        }
        return best;
    }

    private boolean reaches(Place p) {
        if (p.stand.distanceToSqr(position()) < 2) return true;
        Path path = getNavigation().createPath(p.stand.x, p.stand.y, p.stand.z, 1);
        return path != null && path.canReach();
    }

    @Override
    protected void keep() {
        if (!(getTarget() instanceof Player p)) return;
        HumanoidArm side = p.getMainArm().getOpposite();
        needles.remove(p.getUUID());
        how(4, Arms.lost(p));
        how(2, side == HumanoidArm.RIGHT);
        Place table = findTable(side);
        stand = table == null ? null : table.stand;
        standYaw = table == null ? 0 : table.yaw;
        how(1, table == null);
        hurt = 0;
        stuck = 0;
        enter(State.DRAG);
        playSound(ModSounds.SURGEON_HUM.get(), 1.6f, 1);
        Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 3f, 1.04f); // which is how anybody else gets to know
    }

    @Override
    protected void special(State state, @Nullable Player p) {
        switch (state) {
            case DRAG -> drag(p);
            case OPERATE -> operate(p);
            case STASH -> stash();
            default -> enter(p == null ? State.ROAM : State.CHASE);
        }
    }

    private void drag(Player p) {
        if (p.getVehicle() != this) {
            enter(State.CHASE);
            return;
        }
        if (stateTicks % 70 == 40) playSound(ModSounds.SURGEON_BREATH.get(), 1.4f, 0.9f);
        if (stand != null) {
            double far = stand.subtract(position()).horizontalDistance();
            if (far > 1.7 || far > 0.9 && stateTicks % 6 != 0 && !getNavigation().isDone()) {
                go(stand, Pursuit.pace(this, 4.4));
                stuck = getDeltaMovement().horizontalDistanceSqr() < 1e-4 ? stuck + 1 : 0;
                if (stateTicks < 500 && stuck < 50) return;
                stand = null;
            }
        } else if (stateTicks < 14) return;
        getNavigation().stop();
        how(1, stand == null);
        if (stand == null) {
            stand = position();
            standYaw = freeYaw();
        }
        straps = asked = 0;
        entityData.set(HOW, entityData.get(HOW) & 15);
        nextStrap = LAY + 14;
        entityData.set(BEGAN, level().getGameTime());
        enter(State.OPERATE);
        playSound(ModSounds.SURGEON_STRAP.get(), 1.6f, 1);
    }

    /** On the floor it needs room in front of it. */
    private float freeYaw() {
        for (int i = 0; i < 8; i++) {
            float yaw = getYRot() + 45 * (i % 2 == 0 ? i / 2 : -(i + 1) / 2);
            Vec3 middle = position().add(new Vec3(rightArm() ? -ASIDE : ASIDE, 0.35, OUT).yRot(-yaw * Mth.DEG_TO_RAD));
            if (level().noCollision(this, AABB.ofSize(middle, 1.3, 0.5, 1.3))) return yaw;
        }
        return getYRot();
    }

    private void operate(Player p) {
        getNavigation().stop();
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        int t = stateTicks;
        if (p.getVehicle() != this && t < LENGTH) {
            enter(bereft());
            return;
        }
        if (stand != null) {
            float k = t < 8 ? 0.35f : 1;
            Vec3 at = position().lerp(stand, k);
            setPos(at.x, getY(), at.z);
            setYRot(Mth.rotLerp(k, getYRot(), standYaw));
            yBodyRot = yBodyRotO = getYRot();
            setYHeadRot(getYRot());
        }
        if (t == LAY || t == LAY + 5 || t == LAY + 9) playSound(ModSounds.SURGEON_STRAP.get(), 1.5f, 0.9f + random.nextFloat() * 0.2f);
        if (t == LAY + 12 || t == 130) playSound(ModSounds.SURGEON_HUM.get(), 1.5f, 1);
        if (t == nextStrap && t < BEGIN - 26) ask(p);
        if (t == BEGIN - 3) Prompts.miss(this);
        Vec3 cut = cut();
        if (t == BEGIN) {
            playSound(ModSounds.SURGEON_SAW.get(), 2f, 1);
            Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.4f, 0.98f);
        }
        if (t == BEGIN + 26) Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.4f, 1.1f);
        if (t >= BEGIN + 4 && t < OFF && t % 3 == 0) {
            Blood.hit(p, cut, new Vec3(random.nextGaussian() * 0.35, 0.5, random.nextGaussian() * 0.35), 3 + (t - BEGIN) * 0.12f, Blood.Style.CUT);
            if (t % 9 == 0) gore(p, 0.12f);
        }
        if (t == OFF) off((ServerLevel) level(), p, cut);
        if (t > OFF && t < OFF + 40 && t % 5 == 0) Blood.hit(p, cut, new Vec3(0, -0.4, 0), 6, Blood.Style.CUT);
        if (t == SHOW + 6) playSound(ModSounds.SURGEON_BREATH.get(), 1.8f, 0.8f);
        if (t < LENGTH) return;
        letGo();
        setTarget(null);
        enter(bereft());
    }

    /** The next strap. Three of them have to come loose before it picks up the saw. */
    private void ask(Player p) {
        int window = Math.max(18, Prompts.window(p, 26));
        Prompts.Action[] which = {Prompts.Action.LEFT, Prompts.Action.RIGHT, Prompts.Action.JUMP};
        float from = 0.52f + random.nextFloat() * 0.18f;
        nextStrap = stateTicks + window + 8;
        Prompts.timing(p, this, which[(asked++ + random.nextInt(2)) % 3], window, from, from + 0.24f, "strap", ok -> {
            if (state() != State.OPERATE) return;
            playSound(ModSounds.SURGEON_STRAP.get(), 1.6f, ok ? 1.3f : 0.75f);
            nextStrap = stateTicks + 8;
            if (!ok) return;
            entityData.set(HOW, entityData.get(HOW) & 15 | ++straps << 4);
            if (straps >= STRAPS) throwOff(p);
        });
    }

    private void off(ServerLevel level, Player p, Vec3 cut) {
        playSound(ModSounds.GORE_TEAR.get(), 2.2f, 1.1f);
        Blood.hit(p, cut, new Vec3(0, 0.3, 0), 34, Blood.Style.BURST);
        Blood.burst(level, cut, Vec3.directionFromRotation(0, yBodyRot).scale(-0.6).add(0, 0.4, 0), 20, Blood.Kind.RED);
        gore(p, 0.5f);
        if (finishing()) {
            Ending.voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 0.95f);
            letGo();
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(DISSECTED, this), Float.MAX_VALUE);
            if (p.isAlive()) {
                throwOff(p);
                return;
            }
            sated = 500;
            setTarget(null);
            enter(State.ROAM);
            return;
        }
        arm = Arms.take(p);
        how(8, true);
        p.setHealth(Math.max(p.getHealth(), 7)); // it does not lose its patients
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LENGTH - OFF + 200, 1, false, false, false));
    }

    @Override
    protected State bereft() {
        if (arm == null) return State.ROAM;
        jar = null;
        stuck = 0;
        return State.STASH;
    }

    /** Where the saw goes in. */
    private Vec3 cut() {
        return toWorld(0, onFloor() ? 0.25 : 1.05, 0.56);
    }

    /** Loose, by themselves or because somebody would not have it. */
    @Override
    protected void hurtWhile(State state, float amount) {
        if (state != State.DRAG && state != State.OPERATE || state == State.OPERATE && stateTicks >= OFF) return;
        if ((hurt += amount) > ENOUGH && getTarget() instanceof Player p) throwOff(p);
    }

    // ------------------------------------------------------------------ and what it does with it

    /** Off with it, a good way away, and down on the floor somewhere. */
    private void stash() {
        if (arm == null) {
            enter(State.ROAM);
            return;
        }
        if (jar == null) {
            for (int i = 0; i < 4 && jar == null; i++) {
                double far = stateTicks < 40 ? 22 + random.nextInt(14) : 8 + random.nextInt(14), a = random.nextDouble() * Math.PI * 2;
                BlockPos at = floor(blockPosition().offset((int) (Math.cos(a) * far), 0, (int) (Math.sin(a) * far)));
                if (at == null) continue;
                Path path = getNavigation().createPath(at, 0);
                if (path != null && path.canReach()) jar = Vec3.atBottomCenterOf(at);
            }
            if (jar == null && stateTicks > 80) jar = position();
            return;
        }
        boolean there = position().subtract(jar).horizontalDistanceSqr() < 1.4;
        if (!there) {
            go(jar, Pursuit.pace(this, 5.4));
            stuck = getDeltaMovement().horizontalDistanceSqr() < 1e-4 ? stuck + 1 : 0;
            if (stuck < 60 && stateTicks < 900) return;
        }
        getNavigation().stop();
        putDown(there ? jar : position());
        sated = SATED;
        trail = null;
        setTarget(null);
        enter(State.ROAM);
    }

    /** Somewhere to stand near there, or null. */
    @Nullable
    private BlockPos floor(BlockPos at) {
        if (!level().isLoaded(at)) return null;
        for (int y = 3; y >= -4; y--) {
            BlockPos p = at.above(y);
            if (level().getBlockState(p.below()).isFaceSturdy(level(), p.below(), Direction.UP) && level().getBlockState(p).isAir() && level().getBlockState(p.above()).isAir()) return p;
        }
        return null;
    }

    private void putDown(Vec3 at) {
        if (arm == null) return;
        ArmJar.put((ServerLevel) level(), at, random.nextFloat() * 360, arm);
        arm = null;
        how(8, false);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        putDown(position());
        if (home != null) Theatres.of((ServerLevel) level()).put(home, new Theatres.Entry(getUUID(), blockPosition(), level().getGameTime()));
    }

    /** Nobody leaves the game from its table and comes back inside it. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity().getVehicle() instanceof Surgeon s && !s.level().isClientSide) {
            s.letGo();
            s.setTarget(null);
            s.enter(s.bereft());
        }
    }

    // ------------------------------------------------------------------ whoever it has

    /** Their eyes, in its own space: behind its left shoulder, or up from the table. */
    public Vec3 eyes() {
        if (state() == State.DRAG) return new Vec3(0.30, 1.50, -0.50);
        return new Vec3(rightArm() ? 0.52 : -0.52, (onFloor() ? FLOOR : PAD) + 0.38, OUT + 0.17); // a little back, or its face is in theirs
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        if (state() != State.DRAG && state() != State.OPERATE) {
            super.positionRider(rider, move);
            return;
        }
        Vec3 at = position().add(eyes().yRot(-yBodyRot * Mth.DEG_TO_RAD));
        move.accept(rider, at.x, at.y - rider.getEyeHeight(), at.z);
        if (rider instanceof LivingEntity e) e.yBodyRot = yBodyRot + 180;
    }

    /** A point in its own space, for whoever is looking. */
    public Vec3 toView(double x, double y, double z) {
        return toWorld(x, y, z);
    }

    /** Down off the table, or wherever there is room. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity who) {
        State s = state();
        if (s != State.DRAG && s != State.OPERATE) return super.getDismountLocationForPassenger(who);
        EntityDimensions size = who.getDimensions(Pose.STANDING);
        double side = rightArm() ? -ASIDE : ASIDE;
        for (Vec3 at : new Vec3[] {toWorld(side, s == State.OPERATE && !onFloor() ? 0.92 : 0.02, OUT), toWorld(0, 0, 0.9), toWorld(0.9, 0, 0), toWorld(-0.9, 0, 0), toWorld(0, 0, -0.9), position()})
            if (level().noCollision(who, size.makeBoundingBox(at).deflate(0.01))) return at;
        return position();
    }

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case CHASE, STASH -> new Vec3(0, 1.98, 0.42);
            case OPERATE -> onFloor() ? new Vec3(0, 1.15, 0.5) : new Vec3(0, 1.95, 0.42);
            case HOLD -> new Vec3(0, 2.05, 0.20);
            default -> new Vec3(0, 2.05, 0.25);
        };
    }

    @Override
    public Vec3 chestAt() {
        return onFloor() && state() == State.OPERATE ? toWorld(0, 0.9, 0.2) : super.chestAt();
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = miss(headAt(), from, dir) < 0.24;
        Blood.aim(this, head ? headAt() : chestAt(), from, dir, 1);
        return head ? 1.01f : 0.85f;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 130;
    }
}
