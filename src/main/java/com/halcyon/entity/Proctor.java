package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.facility.Trials;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * It runs the trials: it watches from behind its pane, and once people are in the ward it goes in to them. There is no hurting it before the trials are over.
 * After that it is only somebody with needles for a hand. It takes hold by the throat, and what goes in is what it breathes itself.
 */
public class Proctor extends Butcher {
    public static final ResourceKey<DamageType> INJECTED = damage("injected");
    /** Ticks into the end of somebody: the needles are in, they are empty, and it lets go. */
    private static final int IN = 14, EMPTY = 46, OVER = 70;

    /** Where it stands and writes. Not kept with the world, like all of it. */
    @Nullable private Vec3 post;
    private float postYaw;

    public Proctor(EntityType<? extends Proctor> type, Level level) {
        super(type, level);
        xpReward = 60;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 260).add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.SAFE_FALL_DISTANCE, 16);
    }

    public static Proctor put(ServerLevel level, Vec3 at, float yaw, boolean writes) {
        Proctor p = ModEntities.PROCTOR.get().create(level);
        if (p == null) return null;
        p.moveTo(at.x, at.y, at.z, yaw, 0);
        p.yBodyRot = p.yHeadRot = yaw;
        if (writes) {
            p.post = at;
            p.postYaw = yaw;
            p.enter(State.WATCH);
        }
        p.setPersistenceRequired();
        level.addFreshEntity(p);
        return p;
    }

    /** Whether this is the one behind the pane. */
    public boolean writes() { return post != null; }

    /** For client/TrialView, which has one of its own that only one person sees. */
    public void pose(State state) {
        if (state() != state) enter(state);
    }

    @Override @Nullable public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return 16; }
    @Override protected int strikeLands() { return 7; }
    @Override protected double strikeReach() { return 1.5; }
    @Override protected ResourceKey<DamageType> death() { return INJECTED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.PROCTOR_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.PROCTOR_BREATH.get(); }
    @Override protected SoundEvent step() { return ModSounds.PROCTOR_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.PROCTOR_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.PROCTOR_DEATH.get(); }

    /** It walks its ward, from one bed to the next, and looks. */
    @Override
    protected void roam() {
        if (post != null) {
            enter(State.WATCH);
            return;
        }
        if (getNavigation().isDone() && stateTicks % 40 == 20) {
            Vec3 to = Trials.round(this);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.78);
        }
        if (stateTicks % 6 != 0 || sated > 0) return;
        Player p = nearest(20, true);
        if (p == null || distanceToSqr(p) > 49 && !faces(p) || p.isShiftKeyDown() && distanceToSqr(p) > 81) p = nearest(2.2, true);
        if (p == null) return;
        setTarget(p);
        playSound(ModSounds.PROCTOR_SEES.get(), 2f, 1);
        enter(State.CHASE);
    }

    private boolean faces(Player p) {
        return p.position().subtract(position()).normalize().dot(Vec3.directionFromRotation(0, yHeadRot)) > 0.25;
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        go(Pursuit.cutOff(this, target, 5.0), Pursuit.pace(this, target, 5.0));
    }


    @Override
    protected void special(State state, @Nullable Player p) {
        if (state != State.WATCH || post == null) {
            enter(p == null ? State.ROAM : State.CHASE);
            return;
        }
        getNavigation().stop();
        setPos(post.x, getY(), post.z);
        setYRot(postYaw);
        yBodyRot = postYaw;
        Player who = level().getNearestPlayer(getX(), getY(), getZ(), 18, e -> !e.isSpectator());
        if (who != null) getLookControl().setLookAt(who, 6, 20);
    }

    @Override
    protected State bereft() {
        return post == null ? State.ROAM : State.WATCH;
    }

    @Override
    protected void finish() {
        getNavigation().stop();
        int t = stateTicks;
        if (t < EMPTY) {
            if (!(getTarget() instanceof Player p) || !p.isAlive() || p.getVehicle() != this) {
                letGo();
                enter(State.CHASE);
                return;
            }
            if (t == 2) playSound(growl(), 1.8f, 0.8f);
            if (t == IN) {
                playSound(ModSounds.TRIAL_NEEDLE.get(), 1.8f, 0.9f);
                Blood.hit(p, neck(), new Vec3(0, 0.1, 0), 8, Blood.Style.CUT);
                gore(p, 0.25f);
                Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, 1.05f);
            }
            if (t == 30) Ending.voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1);
            if (t > IN && t % 6 == 0) gore(p, 0.08f);
            return;
        }
        if (t == EMPTY && getTarget() instanceof Player p) {
            Blood.hit(p, neck(), new Vec3(0, -0.2, 0), 18, Blood.Style.BURST);
            Vec3 under = toWorld(0, 0.05, 0.75);
            letGo();
            p.moveTo(under.x, getY() + 0.05, under.z);
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(INJECTED, this), Float.MAX_VALUE);
            if (p.isAlive()) {
                throwOff(p);
                return;
            }
            setTarget(null);
        }
        if (t < OVER) return;
        sated = 200;
        trail = null;
        enter(State.ROAM);
    }

    private Vec3 neck() {
        return toWorld(0.05, 1.45, 0.72);
    }

    // ------------------------------------------------------------------ being hurt

    private boolean safe() {
        return level() instanceof ServerLevel && Trials.running(this);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (safe() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() instanceof ServerPlayer by && state() == State.ROAM && post == null) hear(by.position(), 1, by); // it only turns round
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case CHASE -> new Vec3(0, 1.98, 0.32);
            default -> new Vec3(0, 2.05, 0.10);
        };
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        return miss(headAt(), from, dir) < 0.24 ? 1.8f : miss(chestAt(), from, dir) < 0.5 ? 1 : 0.7f;
    }

    /** Its cylinders let go. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) {
            Trials.puff(server, toWorld(0, 1.4, -0.3), 40, 1.2);
            playSound(ModSounds.TRIAL_GAS.get(), 1.6f, 1.2f);
        }
    }

    @Override
    public float getVoicePitch() {
        return Mth.clamp(super.getVoicePitch(), 0.92f, 1.06f);
    }
}
