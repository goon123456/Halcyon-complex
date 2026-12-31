package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.hunt.Down;
import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModSounds;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * Somebody's whole skin, with nobody in it, flat on the floor. When nobody looks it comes nearer. Whoever steps on it has it round a leg,
 * and it goes on from there, the way anybody gets dressed, until it has them on. Others can cut them out of it. Alone they can still get it off,
 * and then it is not dead and lies down somewhere else. How it is laid out, hung and pulled on is in client/Sheet.java.
 */
public class Hollow extends Prowler {
    public enum State {
        LIE,
        /** Nearer, along the floor, while nobody looks. */
        CREEP,
        /** It pulls itself together round a leg. */
        GRAB,
        WEAR,
        /** It has somebody in it now: the Ending first, and then it goes for a walk. */
        FULL,
        /** Off again. */
        SHED,
        /** To somewhere else, as fast as a rug can. */
        FLEE
    }

    /** Ticks. */
    public static final int GRAB = 8, SHED = 14;
    /** How far it is from the feet to the top of the head, by the order in which it goes on: legs, trunk, arms, head. */
    public static final float WHOLE = 2.52f;
    /** From the middle of it to its feet, when it lies there, and half as wide as it is without the arms. */
    public static final double HALF = 1.0, WIDE = 0.42;
    public static final byte EVENT_FLINCH = 76, EVENT_CUT = 77;
    public static final ResourceKey<DamageType> WORN = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("dressed"));

    /** How much of it is on at once, and how much more every tick. All of it takes about twenty seconds. */
    private static final float START = 0.34f, CLIMB = 0.0054f;
    private static final float BLADE = 0.044f, NAILS = 0.021f;
    /** So many right answers from somebody who is alone. */
    private static final int ENOUGH = 4;
    private static final double HELP = 48, REACH = 3.2, NOTICES = 15;
    private static final String SPARED = "HalcyonHollowSpared";
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Hollow.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> ON = SynchedEntityData.defineId(Hollow.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> CUT = SynchedEntityData.defineId(Hollow.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(Hollow.class, EntityDataSerializers.VECTOR3);

    private int stateTicks, ask, round, right, flinchCooldown, unseen, still, stagger;
    private boolean lettingGo;
    private Vec3 heading = Vec3.ZERO;
    private final Set<ServerPlayer> cutting = new HashSet<>();
    @Nullable private Ending ending;

    /** Only used on the client. */
    public Object clientAnimation;
    public int clientStateAge = 1000, clientFlinchAge = 1000, clientCutAge = 1000;
    /** On the client: how much floor there is behind whoever has it on. */
    public float clientRoom = 9;
    private boolean stood;
    private float shownOn, shownOnOld, shownCut, shownCutOld;

    public Hollow(EntityType<? extends Hollow> type, Level level) {
        super(type, level);
        xpReward = 20;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 180).add(Attributes.MOVEMENT_SPEED, 0.2).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.FOLLOW_RANGE, 48);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
        builder.define(ON, 0f);
        builder.define(CUT, 0f);
        builder.define(FROM, new Vector3f());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!STATE.equals(key)) return;
        clientStateAge = 0;
        refreshDimensions();
        if (level().isClientSide && stood != upright()) {
            stood = upright();
            if (lerpSteps > 0) snap(lerpX, lerpY, lerpZ, (float) lerpYRot);
            clientRoom = room(this, getYRot());
        }
    }

    private void snap(double x, double y, double z, float yaw) {
        setPos(x, y, z);
        xo = xOld = x;
        yo = yOld = y;
        zo = zOld = z;
        turn(yaw);
    }

    /** How far it is to the wall behind something that looks that way. */
    public static float room(Entity from, float yaw) {
        Vec3 at = from.position().add(0, 0.25, 0), to = at.subtract(Vec3.directionFromRotation(0, yaw).scale(2.4));
        HitResult hit = from.level().clip(new ClipContext(at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from));
        return hit.getType() == HitResult.Type.MISS ? 9 : (float) Math.max(0.35, hit.getLocation().distanceTo(at) - 0.05);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) { // to look at it with NoAI
        super.readAdditionalSaveData(tag);
        for (State s : State.values()) if (s.name().equals(tag.getString("Pose"))) enter(s);
        if (tag.contains("On")) entityData.set(ON, tag.getFloat("On"));
        if (tag.contains("Cut")) entityData.set(CUT, tag.getFloat("Cut"));
    }

    @Override
    protected void registerGoals() {}

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
        refreshDimensions();
    }

    /** Whether it is on somebody, and its place is where their feet are. Otherwise it is the middle of what lies there. */
    public boolean upright() {
        return switch (state()) {
            case GRAB, WEAR, FULL -> true;
            default -> false;
        };
    }

    @Nullable
    public Player victim() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /** How far it is on: 0 to WHOLE. */
    public float on(float partial) {
        return level().isClientSide ? Mth.lerp(partial, shownOnOld, shownOn) : entityData.get(ON);
    }

    /** How far it has been cut open down the back: 0 to 1. */
    public float cut(float partial) {
        return level().isClientSide ? Mth.lerp(partial, shownCutOld, shownCut) : entityData.get(CUT);
    }

    /** Where its feet were when it was stepped on, from where they are now: left and forward. The middle number is how far it was turned. */
    public Vector3f from() {
        return entityData.get(FROM);
    }

    private void slide(float by) {
        entityData.set(ON, Mth.clamp(entityData.get(ON) + by, 0.2f, WHOLE));
    }

    private Vec3 ahead() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    private float pitch() {
        return 0.94f + random.nextFloat() * 0.12f;
    }

    /** The game lifts whatever gets wider to where its middle was. This is on the floor and stays there. */
    @Override
    public void refreshDimensions() {
        Vec3 at = position();
        super.refreshDimensions();
        setPos(at.x, at.y, at.z);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return switch (state()) {
            case GRAB, WEAR, FULL -> EntityDimensions.scalable(0.6f, 1.9f);
            case CREEP, FLEE -> EntityDimensions.scalable(0.6f, 0.8f); // what is lower does not get over anything
            default -> EntityDimensions.scalable(1.1f, 0.2f);
        };
    }

    // ------------------------------------------------------------------ what it does

    private static boolean prey(Player p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && !Infection.spared(p) && Infection.get(p) < Infection.KIN && !p.isPassenger() && !Down.is(p);
    }

    /** Whether they stand on it. */
    private boolean steps(Player p) {
        Vec3 at = p.position().subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD);
        return Math.abs(at.y) < 0.45 && Math.abs(at.x) < WIDE && Math.abs(at.z) < HALF && p.level().getGameTime() >= p.getPersistentData().getLong(SPARED);
    }

    /** Whether anybody has it in front of their eyes, however far down the hallway. */
    private boolean watched() {
        for (Player p : level().players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            Vec3 eye = p.getEyePosition(), to = position().add(0, 0.15, 0).subtract(eye);
            double far = to.length();
            if (far > 40 || to.dot(p.getViewVector(1)) < 0.35 * far) continue;
            for (double z : new double[] {0, HALF * 0.8, -HALF * 0.8}) if (level().clip(new ClipContext(eye, position().add(ahead().scale(z)).add(0, 0.15, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        stateTicks++;
        switch (state()) {
            case LIE -> lie();
            case CREEP -> creep();
            case GRAB -> {
                Player p = victim();
                if (p == null) shed();
                else if (stateTicks >= GRAB) {
                    enter(State.WEAR);
                    playSound(ModSounds.GORE_STRETCH.get(), 1.4f, 1.2f);
                    Ending.voice(this, ModSounds.ENDING_GASP.get(), 1.8f, 1.05f);
                    ask = 26;
                    right = round = 0;
                }
            }
            case WEAR -> wear(victim());
            case FULL -> full();
            case SHED -> {
                if (stateTicks >= SHED) flee();
            }
            case FLEE -> {
                if (stateTicks % 11 == 1) playSound(ModSounds.HOLLOW_CREEP.get(), 0.9f, 1.25f);
                if (stateTicks > 40 && getNavigation().isDone() || stateTicks > 240) rest(200);
            }
        }
    }

    /** Lying there, and nobody is any the wiser. */
    public boolean idle() {
        return state() == State.LIE;
    }

    /** Down again, and it does nothing for so long. */
    private void rest(int ticks) {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        entityData.set(ON, 0f);
        still = ticks;
        unseen = 0;
        enter(State.LIE);
    }

    private void lie() {
        if (level().getDifficulty() == Difficulty.PEACEFUL) return;
        if (still > 0) still--;
        for (Player p : level().players()) if (p instanceof ServerPlayer who && who.distanceToSqr(this) < 4 && prey(who) && steps(who)) {
            grab(who);
            return;
        }
        if (stateTicks % 170 == 90 && random.nextInt(2) == 0 && level().hasNearbyAlivePlayer(getX(), getY(), getZ(), 9)) playSound(ModSounds.HOLLOW_BREATH.get(), 0.5f, pitch());
        if (stateTicks % 5 != 0 || still > 0) return;
        unseen = watched() ? 0 : unseen + 5;
        if (unseen < 25) return;
        Player p = level().getNearestPlayer(getX(), getY(), getZ(), NOTICES, e -> e instanceof Player q && prey(q));
        if (p == null || Math.abs(p.getY() - getY()) > 3 || p.distanceToSqr(this) < 2.2) return;
        if (getNavigation().moveTo(p, 1)) enter(State.CREEP);
    }

    private void creep() {
        Player p = level().getNearestPlayer(getX(), getY(), getZ(), NOTICES + 4, e -> e instanceof Player q && prey(q));
        if (p == null || watched() || stateTicks > 260) {
            rest(p == null ? 60 : 24);
            return;
        }
        if (p.distanceToSqr(this) < 1.7) { // at their heels. The next step back is theirs
            rest(12);
            return;
        }
        if (stateTicks % 10 == 0) getNavigation().moveTo(p, 1);
        if (stateTicks % 18 == 2) playSound(ModSounds.HOLLOW_CREEP.get(), 0.32f, pitch());
        if (stateTicks > 20 && getNavigation().isDone()) rest(80);
    }

    private void grab(ServerPlayer p) {
        p.stopSleeping();
        p.stopUsingItem();
        p.closeContainer();
        Vec3 feet = position().add(ahead().scale(HALF)), at = p.position();
        float lay = getYRot();
        turn(p.getYRot()); // it comes round behind them. The client brings it there in the time it takes to close
        Vector3f from = feet.subtract(at).yRot(getYRot() * Mth.DEG_TO_RAD).toVector3f();
        from.y = Mth.wrapDegrees(lay - getYRot());
        entityData.set(FROM, from);
        entityData.set(ON, START);
        entityData.set(CUT, 0f);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        moveTo(at.x, at.y, at.z, getYRot(), 0);
        enter(State.GRAB);
        p.startRiding(this, true);
        playSound(ModSounds.HOLLOW_GRAB.get(), 1.7f, pitch());
        playSound(ModSounds.GORE_GRAB.get(), 1.1f, 1.15f);
        Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2f, 1.1f);
    }

    private void turn(float yaw) {
        setYRot(yaw);
        yBodyRot = yHeadRot = yBodyRotO = yHeadRotO = yRotO = yaw;
    }

    // ------------------------------------------------------------------ getting dressed

    private void wear(@Nullable Player p) {
        if (p == null || !p.isAlive()) {
            shed();
            return;
        }
        boolean alone = true;
        Player near = null;
        for (Player other : level().players()) {
            if (other == p || !other.isAlive() || other.isSpectator() || Down.is(other) || Infection.get(other) >= Infection.KIN || other.distanceToSqr(this) > HELP * HELP || Math.abs(other.getY() - getY()) > 12) continue;
            alone = false;
            if (near == null || other.distanceToSqr(this) < near.distanceToSqr(this)) near = other;
            if (!(other instanceof ServerPlayer friend)) continue;
            boolean can = reaches(friend);
            if (cutting.contains(friend)) {
                if (can) continue;
                cutting.remove(friend);
                Prompts.cancel(this, friend);
            } else if (can && Prompts.free(friend)) {
                cutting.add(friend);
                Prompts.mash(friend, this, Prompts.Action.USE, "cut", () -> entityData.get(CUT), () -> cut(friend));
            }
        }
        cutting.removeIf(f -> f.isRemoved() || !f.isAlive());
        float before = entityData.get(ON);
        slide(CLIMB);
        float on = entityData.get(ON);
        if (stateTicks % 26 == 12) playSound(random.nextInt(3) == 0 ? ModSounds.GORE_STRETCH.get() : ModSounds.HOLLOW_CREEP.get(), 1.1f, pitch());
        if (stateTicks % 74 == 50) Ending.voice(this, on > 1.95f ? ModSounds.ENDING_DROWN.get() : ModSounds.ENDING_SCREAM.get(), 2f, pitch());
        for (float at : new float[] {0.55f, 0.95f, 1.35f, 1.98f}) if (before < at && on >= at) { // the knees, the waist, the chest, the hands
            playSound(ModSounds.HOLLOW_GRAB.get(), 1.3f, 0.85f);
            squeeze(p, 2);
        }
        if (on > 0.9f) walk(near);
        if (--ask <= 0 && Prompts.free(p)) ask(p, alone);
        if (state() == State.WEAR && on >= WHOLE - 0.005f) finish(p);
    }

    /** The legs are its own now. It takes them away from the others, a few steps at a time. */
    private void walk(@Nullable Player near) {
        if (--stagger <= 0) {
            stagger = 34 + random.nextInt(20);
            Vec3 away = near == null || near.distanceToSqr(this) > 144 ? Vec3.directionFromRotation(0, random.nextFloat() * 360) : position().subtract(near.position()).multiply(1, 0, 1).normalize();
            heading = away.yRot((random.nextFloat() - 0.5f) * 0.9f);
        }
        if (stagger < 22 || !onGround()) return;
        Vec3 next = position().add(heading.scale(0.7));
        boolean floor = level().clip(new ClipContext(next.add(0, 0.5, 0), next.add(0, -1.2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this)).getType() != HitResult.Type.MISS;
        if (!floor) return;
        turn(Mth.rotLerp(0.12f, getYRot(), (float) (Mth.atan2(heading.z, heading.x) * Mth.RAD_TO_DEG) - 90));
        double pace = cutting.isEmpty() ? 0.09 : 0.03; // not with somebody holding on to it
        setDeltaMovement(heading.x * pace, getDeltaMovement().y, heading.z * pace);
        if (stagger % 11 == 0) playSound(ModSounds.STEP_FLESH.get(), 0.8f, 0.9f);
    }

    private Vec3 middle() {
        return position().add(0, 1.0, 0);
    }

    private boolean reaches(ServerPlayer friend) {
        if (friend.isPassenger()) return false;
        Vec3 eye = friend.getEyePosition(), to = middle().add(0, 0.2, 0).subtract(eye);
        return to.length() < REACH && (to.length() < 1.2 || to.normalize().dot(friend.getViewVector(1)) > 0.6);
    }

    /** Something to cut with. */
    public static boolean blade(ItemStack stack) {
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.getItem() instanceof ShearsItem || stack.is(net.neoforged.neoforge.common.Tags.Items.TOOLS_SHEAR) || stack.is(net.neoforged.neoforge.common.Tags.Items.MELEE_WEAPON_TOOLS);
    }

    private void cut(ServerPlayer friend) {
        if (state() != State.WEAR || !reaches(friend)) return;
        boolean sharp = blade(friend.getMainHandItem()) || blade(friend.getOffhandItem());
        float now = Math.min(1, entityData.get(CUT) + (sharp ? BLADE : NAILS));
        entityData.set(CUT, now);
        slide(-0.012f);
        level().broadcastEntityEvent(this, EVENT_CUT);
        friend.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        if (random.nextInt(3) == 0) playSound(sharp ? ModSounds.HOLLOW_CUT.get() : ModSounds.GORE_STRETCH.get(), 1.2f, pitch());
        if (random.nextInt(3) == 0) Blood.burst((net.minecraft.server.level.ServerLevel) level(), position().add(0, Mth.lerp(now, 0.5, 1.6), 0).subtract(ahead().scale(0.2)), ahead().scale(-0.2), 4, Blood.Kind.RED);
        if (now < 1) return;
        playSound(ModSounds.ENDING_UNZIP.get(), 1.9f, 1.05f);
        kill(friend);
    }

    /** In two, from the neck to the seat. There is nothing in it that could heal. */
    private void kill(@Nullable Player by) {
        letGo(true);
        hurtTime = 0;
        invulnerableTime = 0;
        super.hurt(by == null ? damageSources().generic() : damageSources().playerAttack(by), Float.MAX_VALUE);
    }

    /** What they can do about it themselves. With others about it only gains them time. */
    private void ask(Player p, boolean alone) {
        ask = 60;
        java.util.function.Consumer<Boolean> done = ok -> {
            if (state() != State.WEAR || p.getVehicle() != this) return;
            ask = alone ? 14 : 30;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
            if (ok) {
                slide(alone ? -0.34f : -0.12f);
                playSound(ModSounds.GORE_STRETCH.get(), 1.3f, 1.1f);
                if (alone && ++right >= ENOUGH) shed();
                return;
            }
            slide(0.16f);
            playSound(ModSounds.HOLLOW_GRAB.get(), 1.4f, 0.9f);
            Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2f, pitch());
            squeeze(p, 2);
        };
        if (round++ % 3 == 2) Prompts.timing(p, this, Prompts.Action.JUMP, Prompts.window(p, 32), 0.52f, 0.78f, "seam", done::accept);
        else Prompts.press(p, this, random.nextBoolean() ? Prompts.Action.LEFT : Prompts.Action.RIGHT, Prompts.window(p, 25), true, "sleeve", done::accept);
    }

    /** It is a size too small. That never finishes anyone. */
    private void squeeze(Player p, float damage) {
        damage = Math.min(damage, p.getHealth() + p.getAbsorptionAmount() - 1);
        if (damage < 0.5f) return;
        p.invulnerableTime = 0;
        if (p.hurt(InnerHarm.of(WORN, this), damage) && p instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(0.12f));
    }

    // ------------------------------------------------------------------ and off again

    /** They are out of it, and it is not dead. */
    private void shed() {
        letGo(true);
        playSound(ModSounds.ENDING_PEEL.get(), 1.7f, 1.15f);
        down(State.SHED);
    }

    /** From round somebody's feet to the floor behind them, which is where the rest of it is already. */
    private void down(State then) {
        Vec3 at = position().subtract(ahead().scale(HALF));
        setPos(at.x, at.y, at.z);
        setDeltaMovement(Vec3.ZERO);
        enter(then);
        entityData.set(ON, 0f);
    }

    private void flee() {
        Vec3 from = position(), best = null;
        Player p = level().getNearestPlayer(this, 24);
        if (p != null) from = p.position();
        for (int i = 0; i < 12; i++) {
            Vec3 to = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(this, 22, 5, from);
            if (to != null && (best == null || to.distanceToSqr(from) > best.distanceToSqr(from))) best = to;
        }
        if (best == null || !getNavigation().moveTo(best.x, best.y, best.z, 2.1)) {
            rest(200);
            return;
        }
        enter(State.FLEE);
    }

    private void letGo(boolean alive) {
        if (level().isClientSide) return;
        Prompts.cancel(this);
        cutting.clear();
        Player p = victim();
        if (p == null) return;
        if (alive) p.getPersistentData().putLong(SPARED, level().getGameTime() + 60);
        lettingGo = true;
        ejectPassengers();
        lettingGo = false;
        if (!alive || !p.isAlive() || p.isRemoved()) return;
        Vec3 eye = position().add(0, 0.7, 0), ahead = ahead();
        double clear = Mth.clamp(level().clip(new ClipContext(eye, eye.add(ahead.scale(1.1)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation().distanceTo(eye) - 0.4, 0, 0.7);
        p.teleportTo(getX() + ahead.x * clear, getY() + 0.02, getZ() + ahead.z * clear);
        p.setDeltaMovement(ahead.x * 0.25, 0.15, ahead.z * 0.25);
        p.hurtMarked = true;
        p.fallDistance = 0;
    }

    // ------------------------------------------------------------------ all of it

    private void finish(Player p) {
        Prompts.miss(this);
        cutting.clear();
        p.invulnerableTime = 0;
        p.hurt(InnerHarm.of(WORN, this), (p.getMaxHealth() + p.getAbsorptionAmount()) * 20);
        if (p.isAlive()) { // something they had with them would not have it
            shed();
            return;
        }
        letGo(false);
        p.moveTo(getX(), getY(), getZ());
        entityData.set(ON, WHOLE);
        ending = Ending.begin(Ending.Kind.EMPTIED, this, p);
        enter(State.FULL);
    }

    /** For a while it is somebody. Then it is not any more. */
    private void full() {
        if (ending != null && !ending.over()) {
            if (ending.age() < Ending.WALKS) {
                setDeltaMovement(0, getDeltaMovement().y, 0);
                return;
            }
            Vec3 on = position().add(ahead().scale(0.8));
            boolean way = level().noCollision(this, getBoundingBox().move(ahead().scale(0.4)).inflate(-0.05)) && level().clip(new ClipContext(on.add(0, 0.5, 0), on.add(0, -1.2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this)).getType() != HitResult.Type.MISS;
            if (!way) turn(getYRot() + 8); // it has not had eyes for long
            else setDeltaMovement(ahead().x * 0.055, getDeltaMovement().y, ahead().z * 0.055);
            return;
        }
        if (ending != null) {
            ending = null;
            stateTicks = 1;
        }
        if (stateTicks % 60 == 2) {
            Vec3 to = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(this, 18, 4);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.55);
        }
        if (stateTicks % 90 == 40) playSound(ModSounds.HOLLOW_BREATH.get(), 1.2f, 0.85f);
        if (stateTicks < 200 || stateTicks < 700 && watched()) return;
        playSound(ModSounds.ENDING_SLOUGH.get(), 1.2f, 0.9f); // it has kept nobody for long
        getNavigation().stop();
        down(State.SHED);
        stateTicks = SHED - 40;
    }

    // ------------------------------------------------------------------ whoever it has

    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Hollow h && !h.level().isClientSide && !h.lettingGo && !h.isRemoved() && h.isAlive()
                && event.getEntityMounting() instanceof LivingEntity e && e.isAlive() && !e.isRemoved()) event.setCanceled(true);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity().getVehicle() instanceof Hollow h) h.shed();
    }

    /** What is meant for one of them hits the other as well: it is a thin skin, but it is between them. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().getVehicle() instanceof Hollow h) || event.getSource().is(WORN) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        event.setCanceled(true);
        if (!(event.getSource().getEntity() instanceof Player by) || by == event.getEntity()) return;
        h.invulnerableTime = 0;
        h.hurt(event.getSource(), event.getAmount());
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        move.accept(rider, getX(), getY(), getZ());
        if (rider instanceof LivingEntity e) e.yBodyRot = getYRot();
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() {
        return null;
    }

    // ------------------------------------------------------------------ being hurt

    /** Called for every bullet before its damage is dealt. A hole in it is only a hole. */
    public float shot(Vec3 from, Vec3 dir) {
        Vec3 at = upright() ? middle() : position().add(0, 0.05, 0);
        Blood.aim(this, at, from, dir, 0.4f);
        return 0.55f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING) || source.getEntity() != null && source.getEntity() == victim()) return false;
        if (source.is(DamageTypeTags.IS_FIRE)) amount *= 3; // it is as dry as paper
        if (source.getEntity() instanceof Player p && source.isDirect() && blade(p.getMainHandItem())) amount *= 2.5f;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        if (flinchCooldown == 0 && amount >= 1) {
            flinchCooldown = 12;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (state() == State.WEAR) slide(-Math.min(amount, 20) * 0.006f);
        else if (state() == State.LIE || state() == State.CREEP) { // it has been found out
            if (random.nextInt(3) == 0 || state() == State.CREEP) flee();
        }
        return true;
    }

    @Override
    public void die(DamageSource source) {
        boolean stood = upright();
        super.die(source);
        if (level().isClientSide) return;
        letGo(true);
        if (stood) down(State.SHED);
        getNavigation().stop();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) letGo(true);
        super.remove(reason);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (deathTime >= 20 * 45 && !level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void tick() {
        super.tick();
        if (flinchCooldown > 0) flinchCooldown--;
        yBodyRot = yHeadRot = getYRot();
        if (!level().isClientSide) return;
        clientStateAge++;
        clientFlinchAge++;
        clientCutAge++;
        if (upright() && tickCount % 5 == 0) clientRoom = room(this, getYRot());
        shownOnOld = shownOn;
        shownCutOld = shownCut;
        float on = entityData.get(ON);
        if (tickCount < 3) shownOnOld = shownOn = on;
        shownOn += (on - shownOn) * (state() == State.SHED || !isAlive() ? 0.28f : 0.4f);
        if (Math.abs(on - shownOn) < 0.004f) shownOn = on;
        shownCut += (entityData.get(CUT) - shownCut) * 0.4f;
    }

    /** From lying there to standing on somebody it does not go, it is. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (distanceToSqr(x, y, z) > 0.3) {
            snap(x, y, z, yaw);
            steps = 1;
        }
        super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else if (id == EVENT_CUT) clientCutAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2);
    }

    @Override protected void doPush(Entity entity) {}
    @Override public boolean isPushable() { return false; }
    /** Not once it is dead, and not while the scene goes on. */
    @Override public boolean isPickable() { return isAlive() && !(state() == State.FULL && ending != null); }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (state() == State.FULL) super.playStepSound(pos, state);
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.HOLLOW_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.HOLLOW_DEATH.get(); }
}
