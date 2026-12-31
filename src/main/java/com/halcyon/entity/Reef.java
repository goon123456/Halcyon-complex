package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A heavyset shark that hits like a wave. It sees badly, but it smells blood, and the worse you are hurt the further off it knows.
 * It is slow until it charges, it cannot turn while it does, and it is too big for small places. It bites people in half.
 */
public class Reef extends Butcher {
    public static final ResourceKey<DamageType> BITTEN = damage("bitten");
    private static final int SLAM_LANDS = 12, SLAM_TICKS = 26, RUN_UP = 14;
    private static final double WAVE = 0.55, WAVE_REACH = 7.5;

    private int chargeCooldown = 40, slamCooldown = 60;
    private Vec3 aim = Vec3.ZERO;
    private boolean struck;
    /** Those who jumped, and those it has already reached. */
    private final Set<UUID> clear = new HashSet<>(), asked = new HashSet<>();

    public Reef(EntityType<? extends Reef> type, Level level) {
        super(type, level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER, 0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 360).add(Attributes.MOVEMENT_SPEED, 0.23).add(Attributes.ATTACK_DAMAGE, 10)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.SAFE_FALL_DISTANCE, 12);
    }

    @Override public Tearing tearing() { return Tearing.BITE; }
    @Override protected int strikeTicks() { return 18; }
    @Override protected int strikeLands() { return 8; }
    @Override protected double strikeReach() { return 1.35; }
    @Override protected ResourceKey<DamageType> death() { return BITTEN; }
    @Override protected SoundEvent strikeSound() { return ModSounds.REEF_BITE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.REEF_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.REEF_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.REEF_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.REEF_DEATH.get(); }

    /** From how far away it smells someone: next to nothing when whole, a long way when nearly dead. */
    private static double scent(Player p) {
        float hurt = 1 - p.getHealth() / p.getMaxHealth();
        return hurt < 0.05f ? 0 : 14 + 46 * hurt;
    }

    @Override
    protected void roam() {
        wander(0.75);
        if (sated > 0 || stateTicks % 10 != 0) return;
        Player seen = nearest(14, true);
        if (seen != null) {
            setTarget(seen);
            enter(State.CHASE);
            return;
        }
        for (Player p : level().players())
            if (prey(p) && distanceTo(p) < scent(p)) {
                setTarget(p);
                enter(State.WATCH);
                return;
            }
    }

    @Override
    protected void special(State state, @Nullable Player target) {
        if (target == null) {
            enter(State.ROAM);
            return;
        }
        switch (state) {
            case WATCH -> { // it stops, and lifts its nose
                getNavigation().stop();
                if (stateTicks == 6) playSound(ModSounds.REEF_SNIFF.get(), 2f, 0.95f + random.nextFloat() * 0.1f);
                if (stateTicks > 30) face(target.position(), 5);
                if (stateTicks > 56) enter(State.CHASE);
            }
            case CHARGE -> charge(target);
            case SLAM -> slam();
            default -> enter(State.CHASE);
        }
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        if (chargeCooldown > 0) chargeCooldown--;
        if (slamCooldown > 0) slamCooldown--;
        if (!seen && distanceTo(target) < scent(target)) lostSight = Math.min(lostSight, 100); // it still has the smell
        boolean level = Math.abs(target.getY() - getY()) < 1.3 && onGround();
        if (seen && level && chargeCooldown == 0 && gap > 4.5 && gap < 15) {
            enter(State.CHARGE);
            return;
        }
        if (seen && level && slamCooldown == 0 && gap > 1.2 && gap < 5.5 - 9 * Pursuit.leaving(this, target)) {
            enter(State.SLAM);
            return;
        }
        go(Pursuit.cutOff(this, target, Pursuit.HEAVY), isInWater() ? 1.7 : Pursuit.pace(this, target, Pursuit.HEAVY));
    }

    /** A straight line, once it has started. Stepping out of the way works, and so does a wall. */
    private void charge(Player target) {
        getNavigation().stop();
        if (stateTicks <= RUN_UP) {
            face(target.position(), 14);
            if (stateTicks == 2) playSound(ModSounds.REEF_GROWL.get(), 2.4f, 1.15f);
            aim = Pursuit.ahead(target, Math.min(20, gap(target) * 2)).subtract(position()).multiply(1, 0, 1).normalize();
            struck = false;
            return;
        }
        face(position().add(aim.scale(4)), 20);
        setDeltaMovement(getDeltaMovement().multiply(0.4, 1, 0.4).add(aim.scale(0.42)));
        hasImpulse = true;
        for (Player p : level().players()) {
            if (struck || !prey(p) || !getBoundingBox().inflate(0.35, 0, 0.35).move(aim.scale(0.3)).intersects(p.getBoundingBox())) continue;
            struck = true;
            float damage = Math.min(9, p.getHealth() + p.getAbsorptionAmount() - 1);
            playSound(ModSounds.REEF_SLAM.get(), 1.4f, 1.3f);
            if (damage > 0.5f) p.hurt(damageSources().mobAttack(this), damage);
            p.setDeltaMovement(aim.x * 0.95, 0.4, aim.z * 0.95);
            p.hurtMarked = true;
        }
        boolean wall = horizontalCollision && stateTicks > RUN_UP + 4;
        if (wall) {
            playSound(ModSounds.REEF_SLAM.get(), 1.8f, 0.9f);
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (!wall && !struck && stateTicks < RUN_UP + 38) return;
        chargeCooldown = 130 + random.nextInt(60);
        strikeCooldown = Math.max(strikeCooldown, 14);
        enter(wall || !struck ? State.DAZED : State.CHASE);
    }

    /** Both fists and all of its weight. What goes along the floor from there can be jumped. */
    private void slam() {
        getNavigation().stop();
        if (stateTicks < SLAM_LANDS - 1 && getTarget() != null) Pursuit.press(this, getTarget(), 1);
        if (stateTicks == 1) {
            clear.clear();
            asked.clear();
        }
        for (Player p : level().players()) {
            double d = gap(p);
            if (asked.contains(p.getUUID()) || !prey(p) || d > WAVE_REACH || !hasLineOfSight(p) || !Prompts.free(p)) continue;
            int arrives = SLAM_LANDS + (int) (d / WAVE) - stateTicks + 1;
            if (arrives > Prompts.window(p, 18) || arrives < 10) continue; // not yet, or too late to be fair
            asked.add(p.getUUID());
            Prompts.timing(p, this, Prompts.Action.JUMP, arrives, Mth.clamp((arrives - 10f) / arrives, 0.3f, 0.7f), 0.96f, "wave", ok -> {
                if (ok) clear.add(p.getUUID());
            });
        }
        if (stateTicks == 2) playSound(ModSounds.REEF_GROWL.get(), 2f, 1.05f);
        if (stateTicks == SLAM_LANDS) playSound(ModSounds.REEF_SLAM.get(), 3f, 0.9f + random.nextFloat() * 0.1f);
        double r = (stateTicks - SLAM_LANDS + 1) * WAVE;
        if (r > 0 && r <= WAVE_REACH + WAVE) wave(r);
        if (stateTicks < Math.max(SLAM_TICKS, SLAM_LANDS + WAVE_REACH / WAVE)) return;
        slamCooldown = 150 + random.nextInt(80);
        enter(State.CHASE);
    }

    private void wave(double r) {
        ServerLevel server = (ServerLevel) level();
        Vec3 at = toWorld(0, 0, 0.7);
        int n = (int) (8 + r * 5);
        for (int i = 0; i < n; i++) {
            double a = (i + random.nextFloat()) * Mth.TWO_PI / n, x = at.x + Math.cos(a) * (r + 0.6), z = at.z + Math.sin(a) * (r + 0.6);
            BlockPos floor = BlockPos.containing(x, getY() - 0.5, z);
            BlockState block = level().getBlockState(floor);
            if (block.isAir()) continue;
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), x, floor.getY() + 1.1, z, 3, 0.15, 0.1, 0.15, 0.16);
            if (i % 4 == 0) server.sendParticles(ModParticles.HAZE.get(), x, floor.getY() + 1.2, z, 0, Math.cos(a), 0.3, Math.sin(a), 0.10);
        }
        for (Player p : level().players()) {
            if (!prey(p) || gap(p) > r || gap(p) < r - WAVE * 2.5 || Math.abs(p.getY() - getY()) > 1.3 || !clear.add(p.getUUID()) || !p.onGround() || !hasLineOfSight(p)) continue;
            float damage = Math.min((float) (9 - r * 0.6), p.getHealth() + p.getAbsorptionAmount() - 1);
            if (damage > 0.5f) p.hurt(damageSources().mobAttack(this), damage);
            Vec3 away = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            p.setDeltaMovement(away.x * 0.5, 0.45, away.z * 0.5);
            p.hurtMarked = true;
        }
    }

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case CHASE -> new Vec3(0, 1.80, 0.70);
            case CHARGE -> new Vec3(0, 1.59, 0.97);
            case WATCH -> new Vec3(0, 2.04, 0.50);
            case STRIKE -> stateTicks < 7 ? new Vec3(0, 2.08, 0.32) : new Vec3(0, 1.45, 1.05);
            case HOLD -> new Vec3(-0.26, 2.08, 0.42);
            case SNATCH -> new Vec3(0, 1.74, 0.77);
            case SLAM -> stateTicks < 11 ? new Vec3(0, 2.15, 0.16) : stateTicks < 17 ? new Vec3(0, 0.96, 1.12) : new Vec3(0, 1.5, 0.8);
            default -> new Vec3(0, 1.85, 0.68);
        };
    }

    /** Its hide and its skull take most of it. The gills do not, and neither does the inside of its mouth. */
    @Override
    public float shot(Vec3 from, Vec3 dir) {
        Vec3 head = headAt(), chest = chestAt(), ahead = Vec3.directionFromRotation(0, yBodyRot), side = new Vec3(ahead.z, 0, -ahead.x);
        Vec3 throat = chest.lerp(head, 0.55);
        State s = state();
        boolean open = (s == State.STRIKE || s == State.HOLD || s == State.KILL || s == State.CHARGE) && dir.dot(ahead) < -0.6;
        double gills = Math.min(miss(throat.add(side.scale(0.27)), from, dir), miss(throat.subtract(side.scale(0.27)), from, dir));
        boolean inHead = miss(head, from, dir) < 0.30, inGills = gills < 0.17 && Math.abs(dir.dot(ahead)) < 0.85;
        Blood.aim(this, inGills ? throat : inHead ? head : chest, from, dir, inGills || inHead && open ? 1 : 0.55f);
        return inGills || inHead && open ? 1.01f : inHead ? 0.5f : 0.65f;
    }
}
