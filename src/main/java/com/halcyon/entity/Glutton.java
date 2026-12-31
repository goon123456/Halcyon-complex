package com.halcyon.entity;

import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Somebody who could not stop. It bounds after people on all fours, and what it cannot reach with its mouth it reaches with its tongue. */
public class Glutton extends Swallower {
    /** When the tongue leaves its mouth, how far it goes, and when it is back. The clip "strike" has the same times. */
    public static final int LICK = 8, BACK = 17, STRIKE = 20;
    private static final double TONGUE = 8.5;
    private boolean ducked;

    public Glutton(EntityType<? extends Glutton> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 320).add(Attributes.MOVEMENT_SPEED, 0.34).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    @Override
    public Vec3 mouth() {
        return switch (state()) {
            case JAWS, GULP -> new Vec3(0, 2.05, 0.35);
            case SPIT -> new Vec3(0, 1.30, 0.95);
            case HUNT -> new Vec3(0, 1.45, 0.85);
            case STUNNED -> new Vec3(0, 1.35, 0.85);
            default -> new Vec3(0, 1.62, 0.60);
        };
    }

    @Override
    public Vec3 down() {
        return state() == State.JAWS || state() == State.GULP ? new Vec3(0, -0.90, -0.44) : new Vec3(0, -0.45, -0.89);
    }

    @Override protected double eyes() { return 0.05; }
    @Override public double reach() { return 2.1; }
    @Override protected double headSize() { return 0.48; }
    @Override public Vec3 bodyAt() { return toWorld(new Vec3(0, 1.0, 0.25)); }

    // ------------------------------------------------------------------ hunting

    @Override
    protected void hunt(State state, @Nullable Player target) {
        if (target == null && sated == 0 && (state == State.LURK || state == State.ROAM) && tickCount % 5 == 0 && (target = nearest(22, true)) != null) setTarget(target);
        switch (state) {
            case LURK, ROAM -> {
                if (target != null) {
                    lost = 0;
                    enter(State.HUNT);
                    playSound(ModSounds.GLUTTON_CROAK.get(), 2.0f, pitch());
                    return;
                }
                wander(0.55);
                if (state == State.LURK && stateTicks > 200) enter(State.ROAM);
                else if (state == State.ROAM && stateTicks > 500) enter(State.LURK);
            }
            case HUNT -> after(target);
            case WIND -> {
                face(target.position(), 14);
                getNavigation().stop();
                Pursuit.press(this, target, 2);
                if (stateTicks > Prompts.window(target, 22) - LICK) {
                    getNavigation().stop();
                    enter(State.LUNGE);
                    playSound(ModSounds.GLUTTON_TONGUE.get(), 1.8f, pitch());
                }
            }
            case LUNGE -> lick(target);
            case REEL -> reel(target);
            default -> {
                getNavigation().stop();
                if (stateTicks > 20) enter(State.HUNT);
            }
        }
    }

    private void after(Player target) {
        boolean seen = hasLineOfSight(target);
        lost = seen ? 0 : lost + 1;
        if (seen) trail = target.position();
        if (lost > 200) {
            setTarget(null);
            enter(State.ROAM);
            return;
        }
        getLookControl().setLookAt(target, 40, 30);
        double d = distanceTo(target);
        double speed = d > 8 ? 7.4 : Pursuit.HEAVY;
        go(Pursuit.cutOff(this, target, speed), Pursuit.pace(this, target, speed));
        if (!seen || cooldown > 0 || d > 7 || target.isPassenger() || Prompts.frozen(target)) return;
        enter(State.WIND);
        ducked = false;
        playSound(ModSounds.GLUTTON_CROAK.get(), 1.6f, 1.2f);
        if (Prompts.free(target)) Prompts.timing(target, this, Prompts.Action.SNEAK, Prompts.window(target, 22) + 1, 0.55f, 0.93f, "under", ok -> ducked = ok);
    }

    private void lick(Player target) {
        getNavigation().stop();
        if (stateTicks < LICK) face(target.position(), 12);
        if (stateTicks == LICK + 1) {
            Vec3 to = target.position().subtract(position()).multiply(1, 0, 1);
            boolean ahead = to.lengthSqr() < 1 || to.normalize().dot(Vec3.directionFromRotation(0, yBodyRot)) > 0.93;
            if (!ducked && ahead && distanceTo(target) < TONGUE && hasLineOfSight(target) && !target.isPassenger()) {
                Prompts.miss(this);
                hook(target);
                enter(State.REEL);
                playSound(ModSounds.ENDING_SQUELCH.get(), 1.7f, 1.25f);
                return;
            }
        }
        if (stateTicks < STRIKE) return;
        cooldown = ducked ? 60 : 28;
        enter(State.RECOVER);
    }

    /** Stuck to it, and coming. */
    private void reel(Player target) {
        getNavigation().stop();
        double gap = flat(target);
        if (stateTicks > 40 || distanceTo(target) > TONGUE + 3) { // caught on something
            hook(null);
            cooldown = 40;
            enter(State.RECOVER);
            return;
        }
        face(target.position(), 20);
        if (gap < 1.7 && Math.abs(target.getY() - getY()) < 2) {
            take(target);
            return;
        }
        Vec3 pull = position().add(0, 0.5, 0).subtract(target.position()).normalize().scale(0.62);
        target.setDeltaMovement(pull.x, Math.max(pull.y, 0.10), pull.z);
        target.fallDistance = 0;
        target.hurtMarked = true;
    }

    // ------------------------------------------------------------------ the rest

    /** Its belly is where they are, so that is where to shoot. */
    @Override
    public float shot(Vec3 from, Vec3 dir) {
        float share = super.shot(from, dir);
        return share <= 1 && (state() == State.GULP || state() == State.DIGEST) ? 1 : share;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(state() == State.REEL || state() == State.LUNGE ? 9 : 1.5, 1, state() == State.REEL || state() == State.LUNGE ? 9 : 1.5);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        playSound(ModSounds.GLUTTON_STEP.get(), state() == State.HUNT ? 1.2f : 0.6f, pitch());
    }

    @Override protected SoundEvent voice() { return ModSounds.GLUTTON_CROAK.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.GLUTTON_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.GLUTTON_DEATH.get(); }
}
