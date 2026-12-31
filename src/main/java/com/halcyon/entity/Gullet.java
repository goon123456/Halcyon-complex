package com.halcyon.entity;

import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.hunt.Pulse;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A mouth with a gut behind it, and nothing else: no eyes, no face. It lives in the ground and feels feet. The earth moves where it
 * is, it comes up under whoever is walking there, and it has to stay up for a while afterwards. Someone who creeps, it never notices.
 */
public class Gullet extends Serpent {
    /** The same as in snake.py. */
    public static final float LENGTH = 9.6f;
    private static final double MOUTHFUL = 1.35;
    private boolean leapt;
    private Vec3 under = Vec3.ZERO;

    public Gullet(EntityType<? extends Gullet> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 265).add(Attributes.MOVEMENT_SPEED, 0.34).add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 2.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.SAFE_FALL_DISTANCE, 64);
    }

    @Override
    protected SwallowerPart[] pieces() {
        return new SwallowerPart[] {new SwallowerPart(this, 1.2f, 1.1f), new SwallowerPart(this, 0.95f, 0.9f), new SwallowerPart(this, 0.95f, 0.9f), new SwallowerPart(this, 0.95f, 0.9f)};
    }

    /** All of it is in the ground. */
    public boolean buried() {
        State s = state();
        return s == State.LURK || s == State.ROAM || s == State.HUNT || s == State.WIND;
    }

    @Override
    protected Hold hold(State s) {
        return switch (s) {
            case LURK, ROAM, HUNT -> new Hold(-1.9f, 0, 90, 0, 0.14f);
            case WIND -> new Hold(-1.5f, 0, 90, 0.2f, 0.2f);
            case LUNGE, REEL -> new Hold(2.5f, 0.05f, 89, 1, 0.45f);
            case RECOVER -> new Hold(2.5f, 0.75f, 38, 0.35f, 0.14f);
            case JAWS -> new Hold(2.3f, 0.15f, 80, 0.60f, 0.4f);
            case GULP -> new Hold(2.7f, 0.05f, 88, 0.12f, 0.12f);
            case DIGEST -> new Hold(1.7f, 0.70f, 30, 0.05f, 0.10f);
            case SPIT -> new Hold(1.7f, 1.10f, -18, 1, 0.30f);
            case STUNNED -> new Hold(1.0f, 1.35f, -24, 0.45f, 0.20f);
        };
    }

    @Override protected Hold dead() { return new Hold(0.42f, 1.9f, -14, 0.55f, 0.10f); }
    @Override protected double snout() { return 0.45; }
    @Override protected double eyes() { return -0.12; }
    @Override public boolean rooted() { return true; }
    @Override public double reach() { return 2.6; }
    @Override protected double headSize() { return 0.55; }

    // ------------------------------------------------------------------ hunting

    @Override
    protected void hunt(State state, @Nullable Player target) {
        if (target == null && sated == 0 && tickCount % 5 == 0) for (Player p : level().players())
            if (prey(p) && !p.isCrouching() && p.onGround() && Pulse.moving(p) && distanceToSqr(p) < 12 * 12) {
                setTarget(target = p);
                trail = p.position();
            }
        switch (state) {
            case LURK, ROAM -> {
                getNavigation().stop();
                if (target != null) {
                    lost = 0;
                    enter(State.HUNT);
                    playSound(ModSounds.GULLET_RUMBLE.get(), 1.6f, pitch());
                }
            }
            case HUNT -> after(target);
            case WIND -> wind(target);
            case LUNGE -> erupt();
            default -> { // up, and with nothing in its mouth
                getNavigation().stop();
                if (target != null) face(target.position(), 5);
                if (stateTicks == 30) playSound(ModSounds.GULLET_ROAR.get(), 1.8f, pitch());
                if (stateTicks < 90) return;
                cooldown = 25;
                dig(20);
                enter(target != null ? State.HUNT : State.LURK);
            }
        }
        if (level().isClientSide || !buried()) return;
        if (state() == State.HUNT && getDeltaMovement().horizontalDistanceSqr() > 0.002) dig(5);
        if (state() == State.WIND) dig(3 + stateTicks / 2);
    }

    /** It goes to where the last step was, not to where they are. */
    private void after(Player target) {
        if (!target.isCrouching() && target.onGround() && Pulse.moving(target) && distanceToSqr(target) < 20 * 20) {
            trail = target.position();
            lost = 0;
        }
        if (++lost > 200 || trail == null) {
            setTarget(null);
            enter(State.LURK);
            return;
        }
        double d = trail.subtract(position()).horizontalDistance();
        double speed = d > 7 ? 7.4 : Pursuit.HEAVY;
        if (d > 0.8) go(lost < 3 ? Pursuit.cutOff(this, target, speed) : trail, Pursuit.pace(this, target, speed));
        if (stateTicks % 34 == 6) playSound(ModSounds.GULLET_RUMBLE.get(), 1.2f, pitch());
        if (cooldown > 0 || lost > 14 || flat(target) > 2.2 || Math.abs(target.getY() - getY()) > 2 || target.isPassenger() || Prompts.frozen(target)) return;
        enter(State.WIND);
        leapt = false;
        playSound(ModSounds.GULLET_RUMBLE.get(), 2.2f, 1.25f);
        if (Prompts.free(target)) Prompts.timing(target, this, Prompts.Action.JUMP, Prompts.window(target, 28), 0.62f, 0.94f, "leap", ok -> leapt = ok);
    }

    /** Right under them now, and still under them if they only walk. */
    private void wind(Player target) {
        int time = Prompts.window(target, 28);
        getNavigation().stop();
        if (stateTicks < time - 1) Pursuit.press(this, target, -0.65, 6.0); // quicker than a walk, not than a run
        if (stateTicks <= time) return;
        under = position();
        if (leapt) {
            Vec3 away = target.position().subtract(position()).multiply(1, 0, 1);
            away = (away.lengthSqr() < 0.01 ? target.getViewVector(1).multiply(1, 0, 1) : away).normalize();
            target.setDeltaMovement(away.x * 0.85, 0.42, away.z * 0.85);
            target.hurtMarked = true;
        }
        enter(State.LUNGE);
        dig(60);
        playSound(ModSounds.GULLET_ERUPT.get(), 2.4f, pitch());
    }

    private void erupt() {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (!leapt && stateTicks >= 2 && stateTicks <= 5) for (Player p : level().players())
            if (prey(p) && !p.isPassenger() && p.position().subtract(under).horizontalDistance() < MOUTHFUL && Math.abs(p.getY() - getY()) < 2.6) {
                take(p);
                return;
            }
        if (stateTicks < 12) return;
        Prompts.cancel(this);
        enter(State.RECOVER);
    }

    /** The ground over it gives. */
    private void dig(int n) {
        if (!(level() instanceof ServerLevel server)) return;
        BlockPos below = BlockPos.containing(getX(), getY() - 0.2, getZ());
        BlockState block = server.getBlockState(below);
        if (block.getRenderShape() == RenderShape.INVISIBLE) return;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), getX(), getY() + 0.1, getZ(), n, 0.45, 0.05, 0.45, 0.15);
        if (tickCount % 6 == 0) playSound(block.getSoundType(server, below, this).getBreakSound(), 0.7f, 0.6f);
    }

    // ------------------------------------------------------------------ where it is

    @Override
    protected void lay() {
        for (SwallowerPart p : parts) p.out = !buried();
        Vec3 neckAt = toWorld(new Vec3(0, neck[0], neck[1]));
        parts[0].put(toWorld(mouth()));
        for (int i = 1; i < parts.length; i++) parts[i].put(neckAt.lerp(position(), i / 3.4));
    }

    /** Nothing up here to hit while it is down there. */
    @Override
    public boolean isPickable() {
        return !buried() && super.isPickable();
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {}

    @Override protected SoundEvent voice() { return ModSounds.GULLET_RUMBLE.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.GULLET_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.GULLET_DEATH.get(); }
}
