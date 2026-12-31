package com.halcyon.entity;

import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModSounds;
import java.util.ArrayDeque;
import java.util.Deque;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Twelve blocks of snake, as thick as whoever it had last. It lies in a heap in the dark and feels warmth; then it simply comes,
 * no faster than it has to, on land or in water. The strike can be seen coming, and there is only one side to be on.
 */
public class Anaconda extends Serpent {
    /** The same as in snake.py. */
    public static final float LENGTH = 12;
    private static final int PARTS = 9;
    private static final double SPEED = 0.95;

    private final Deque<Vec3> track = new ArrayDeque<>();
    private int still = 100;
    private Vec3 aim = Vec3.ZERO;
    private boolean dodged;
    private float side;

    public Anaconda(EntityType<? extends Anaconda> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 290).add(Attributes.MOVEMENT_SPEED, 0.34).add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.SAFE_FALL_DISTANCE, 24).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1);
    }

    @Override
    protected SwallowerPart[] pieces() {
        SwallowerPart[] p = new SwallowerPart[PARTS];
        p[0] = new SwallowerPart(this, 0.7f, 0.6f);
        p[1] = new SwallowerPart(this, 3.4f, 0.8f); // all of it, in a heap
        for (int i = 2; i < PARTS; i++) p[i] = new SwallowerPart(this, i < 7 ? 0.95f : 0.6f, i < 7 ? 0.8f : 0.5f);
        return p;
    }

    @Override
    protected Hold hold(State s) {
        return switch (s) {
            case LURK -> new Hold(1.02f, 0.80f, -6, 0, 0.12f);
            case ROAM -> new Hold(0.40f, 0.85f, 2, 0, 0.15f);
            case HUNT -> new Hold(0.62f, 0.90f, 6, 0.06f, 0.18f);
            case WIND, REEL -> new Hold(1.25f, 0.10f, 18, 0.80f, 0.22f);
            case LUNGE -> new Hold(0.95f, 1.40f, 0, 1, 0.9f);
            case RECOVER -> new Hold(0.38f, 1.10f, -6, 0.45f, 0.3f);
            case JAWS -> new Hold(1.15f, 0.90f, 14, 0.90f, 0.6f);
            case GULP -> new Hold(1.45f, 0.75f, 34, 0.50f, 0.2f);
            case DIGEST -> new Hold(1.05f, 0.85f, -6, 0.04f, 0.10f);
            case SPIT -> new Hold(1.50f, 1.20f, 8, 1, 0.35f); // clear of its own coils, or its jaw opens into them
            case STUNNED -> new Hold(0.30f, 1.00f, -10, 0.40f, 0.4f);
        };
    }

    @Override protected Hold dead() { return new Hold(0.20f, 0.95f, -4, 0.55f, 0.12f); }
    /** Whoever is in its mouth lies midway between the jaws. The upper one carries on where the neck points and only the lower one drops. */
    private double between() {
        return (neck[2] - (state() == State.JAWS || state() == State.GULP ? 28 * neck[3] : 0)) * Mth.DEG_TO_RAD;
    }

    @Override
    public Vec3 mouth() {
        return new Vec3(0, neck[0] + Math.sin(between()) * snout(), neck[1] + Math.cos(between()) * snout());
    }

    @Override
    public Vec3 down() {
        return new Vec3(0, -Math.sin(between()), -Math.cos(between()));
    }

    @Override protected double snout() { return 0.55; }
    @Override protected double eyes() { return -0.24; }
    @Override public boolean rooted() { return false; }
    @Override public double reach() { return 2.3; }
    @Override protected double headSize() { return 0.42; }

    // ------------------------------------------------------------------ hunting

    @Override
    protected void hunt(State state, @Nullable Player target) {
        if (target == null && sated == 0 && (state == State.LURK || state == State.ROAM) && tickCount % 5 == 0) { // warmth, and a good deal further if it can see it
            target = nearest(18, true);
            if (target == null) target = nearest(8, false);
            if (target != null) setTarget(target);
        }
        switch (state) {
            case LURK, ROAM -> {
                if (target != null) {
                    lost = 0;
                    enter(State.HUNT);
                    playSound(ModSounds.ANACONDA_HISS.get(), 1.8f, pitch());
                } else if (state == State.LURK) {
                    getNavigation().stop();
                    if (stateTicks > 900 && random.nextInt(300) == 0) enter(State.ROAM);
                } else {
                    wander(0.6);
                    if (stateTicks > 500) enter(State.LURK);
                }
            }
            case HUNT -> after(target);
            case WIND -> wind(target);
            case LUNGE -> lunge();
            default -> {
                getNavigation().stop();
                if (stateTicks > 26) enter(State.HUNT);
            }
        }
    }

    private void after(Player target) {
        boolean seen = hasLineOfSight(target);
        lost = seen ? 0 : lost + 1;
        if (lost > 240) {
            setTarget(null);
            enter(State.LURK);
            return;
        }
        double d = flat(target);
        getLookControl().setLookAt(target, 40, 30);
        double speed = d > 9 ? 7.4 : Pursuit.HEAVY;
        go(Pursuit.cutOff(this, target, speed), Pursuit.pace(this, target, speed));
        if (stateTicks % 30 == 5) playSound(ModSounds.ANACONDA_SLIDE.get(), 1.1f, pitch());
        if (seen && cooldown == 0 && d < 5.4 && Math.abs(target.getY() - getY()) < 2.2 && !target.isPassenger() && !Prompts.frozen(target)) {
            enter(State.WIND);
            dodged = false;
            side = random.nextBoolean() ? 1 : -1;
            playSound(ModSounds.ANACONDA_HISS.get(), 2.0f, 1.12f);
            int time = Prompts.window(target, 24);
            if (Prompts.free(target)) Prompts.press(target, this, side > 0 ? Prompts.Action.LEFT : Prompts.Action.RIGHT, time, true, "aside", ok -> dodged = ok);
        }
    }

    private void wind(Player target) {
        face(target.position(), 14);
        getNavigation().stop();
        Pursuit.press(this, target, 1.6); // it does not stand still for this
        if (stateTicks < Prompts.window(target, 24) + 1) return;
        getNavigation().stop();
        Vec3 to = (dodged ? target.position() : Pursuit.ahead(target, 4)).subtract(position());
        aim = to.multiply(1, 0, 1).normalize();
        if (dodged) { // out from under it as it comes
            Vec3 left = new Vec3(aim.z, 0, -aim.x).scale(side);
            target.setDeltaMovement(left.x * 0.75, 0.22, left.z * 0.75);
            target.hurtMarked = true;
        }
        enter(State.LUNGE);
        playSound(ModSounds.ANACONDA_STRIKE.get(), 2.0f, pitch());
    }

    private void lunge() {
        getNavigation().stop();
        if (!dodged && stateTicks > 1) for (Player p : level().players()) {
            Vec3 to = p.position().subtract(position());
            double along = to.dot(aim), beside = to.subtract(aim.scale(along)).horizontalDistance();
            if (prey(p) && !p.isPassenger() && beside < 0.85 && along > -0.3 && along < mouth().z + 0.6 && Math.abs(to.y) < 2.2) {
                take(p);
                return;
            }
        }
        if (stateTicks > 6 || horizontalCollision && stateTicks > 2) {
            Prompts.cancel(this);
            cooldown = dodged ? 60 : 30;
            enter(State.RECOVER);
            return;
        }
        setDeltaMovement(aim.x * SPEED * 0.8, getDeltaMovement().y, aim.z * SPEED * 0.8);
        hasImpulse = true;
    }

    // ------------------------------------------------------------------ where it is

    @Override
    protected void lay() {
        if (track.isEmpty()) for (int i = 1; i <= 50; i++) track.addLast(position().subtract(Vec3.directionFromRotation(0, getYRot()).scale(i * 0.24)));
        if (position().distanceToSqr(track.peekFirst()) > 0.05) {
            track.addFirst(position());
            while (track.size() > 70) track.removeLast();
        }
        still = Math.hypot(getX() - xo, getZ() - zo) > 0.02 ? 0 : still + 1;
        boolean heap = still > 40 && isAlive() && (state() == State.LURK || state() == State.DIGEST);
        parts[0].put(toWorld(mouth()));
        parts[1].out = heap;
        parts[1].put(position().add(0, 0.4, 0));
        double along = 0, next = 1.3;
        int part = 2;
        Vec3 from = position();
        for (Vec3 to : track) {
            along += from.distanceTo(to);
            from = to;
            if (along >= next && part < PARTS) {
                parts[part].out = !heap;
                parts[part++].put(to.add(0, 0.4, 0));
                next += 1.45;
            }
        }
        while (part < PARTS) parts[part++].put(from.add(0, 0.4, 0));
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {}

    @Override protected SoundEvent voice() { return ModSounds.ANACONDA_HISS.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.ANACONDA_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.ANACONDA_DEATH.get(); }
}
