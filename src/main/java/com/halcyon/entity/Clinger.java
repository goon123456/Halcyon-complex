package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.dive.Diving;
import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A length of gut with a child's arms and a ring of teeth. It lives in flooded rooms, several together. It bites, and then it takes
 * hold of a diver's air hose and drinks the tank empty, until it is torn off. Whoever has no air left it simply eats at.
 */
public class Clinger extends Monster {
    public enum State { DRIFT, CHASE, BITE, LATCH, FLEE }

    public static final byte EVENT_FLINCH = 77;
    private static final int BITE_TICKS = 12, BITE_LANDS = 5;
    private static final float GRIP = 14;
    private static final double SWIM = 0.25, IDLE = 0.05, DART = 0.34;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Clinger.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(Clinger.class, EntityDataSerializers.INT);

    private int stateTicks, cooldown, look;
    private float grip;
    private Vec3 heading = Vec3.ZERO;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000, clientStateAge;

    public Clinger(EntityType<? extends Clinger> type, Level level) {
        super(type, level);
        xpReward = 4;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 14).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 24);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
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

    /** Whoever it has hold of. */
    @Nullable
    public Entity host() {
        int id = entityData.get(HOST);
        return id < 0 ? null : level().getEntity(id);
    }

    private void enter(State state) {
        if (state != State.LATCH) {
            entityData.set(HOST, -1);
            noPhysics = false;
        }
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
    }

    private boolean prey(@Nullable Entity e) {
        return e instanceof Player p && p.isAlive() && !Infection.immune(p) && Infection.get(p) < Infection.KIN && p.level() == level() && level().getDifficulty() != Difficulty.PEACEFUL;
    }

    @Nullable
    private Player nearest() {
        Player best = null;
        for (Player p : level().players()) {
            double d = distanceToSqr(p);
            if (prey(p) && p.isInWater() && d < 16 * 16 && (d < 6 * 6 || hasLineOfSight(p)) && (best == null || d < distanceToSqr(best))) best = p;
        }
        return best;
    }

    @Override public boolean isPushedByFluid() { return false; }
    @Override protected void registerGoals() {}

    // ------------------------------------------------------------------ its day

    @Override
    protected void customServerAiStep() {
        stateTicks++;
        if (cooldown > 0) cooldown--;
        State s = state();
        if (s == State.LATCH) {
            latched();
            return;
        }
        boolean wet = isInWater();
        setNoGravity(wet);
        if (!wet) return; // on a floor it can only flap
        if (--look <= 0) {
            look = 8;
            Player p = nearest();
            setTarget(p);
            if (p != null && s == State.DRIFT) {
                enter(s = State.CHASE);
                playSound(ModSounds.CLINGER_CHITTER.get(), 1f, 0.9f + random.nextFloat() * 0.3f);
            }
        }
        Player target = getTarget() instanceof Player p && prey(p) ? p : null;
        switch (s) {
            case DRIFT -> {
                if (stateTicks % 70 == 1 || horizontalCollision || verticalCollision) heading = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.35, random.nextGaussian()).normalize();
                steer(heading, IDLE);
            }
            case CHASE -> {
                if (target == null || !target.isInWater()) {
                    enter(State.DRIFT);
                    return;
                }
                Vec3 to = perch(target.getEyePosition(), target.getYRot()).subtract(position());
                double d = to.length();
                Vec3 wriggle = new Vec3(Mth.sin(tickCount * 0.5f + getId()), Mth.cos(tickCount * 0.37f + getId()), Mth.cos(tickCount * 0.43f)).scale(Math.min(0.35, d * 0.08));
                steer(to.normalize().add(wriggle).normalize(), SWIM);
                if (d < 1.2 && cooldown == 0 && !Prompts.frozen(target)) {
                    enter(State.BITE);
                    playSound(ModSounds.CLINGER_BITE.get(), 1f, 0.9f + random.nextFloat() * 0.2f);
                }
            }
            case BITE -> {
                setDeltaMovement(getDeltaMovement().scale(0.8));
                if (stateTicks == BITE_LANDS && target != null && distanceTo(target) < 2.2 && target.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
                    Blood.hit(target, target.getEyePosition().add(0, -0.4, 0), getDeltaMovement(), 3, Blood.Style.CUT);
                    if (Prompts.free(target) && !Prompts.frozen(target) && !target.isPassenger() && level().getEntitiesOfClass(Clinger.class, target.getBoundingBox().inflate(3), c -> c.host() == target).isEmpty()) {
                        latch(target);
                        return;
                    }
                }
                if (stateTicks >= BITE_TICKS) {
                    cooldown = 30 + random.nextInt(30);
                    heading = position().subtract(target == null ? position().add(1, 0, 0) : target.position()).add(0, random.nextGaussian() * 0.6, 0).normalize();
                    enter(State.FLEE);
                }
            }
            case FLEE -> {
                steer(heading, DART);
                if (stateTicks > 24) enter(target != null ? State.CHASE : State.DRIFT);
            }
            default -> { }
        }
    }

    private void steer(Vec3 way, double speed) {
        setDeltaMovement(getDeltaMovement().add(way.scale(speed).subtract(getDeltaMovement()).scale(0.2)));
        if (way.horizontalDistanceSqr() > 1e-4) {
            setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, 18));
            setXRot(Mth.approachDegrees(getXRot(), (float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG), 10));
            yBodyRot = yHeadRot = getYRot();
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (isEffectiveAi() && isInWater()) {
            move(MoverType.SELF, getDeltaMovement());
            calculateEntityAnimation(false);
        } else super.travel(input);
    }

    // ------------------------------------------------------------------ on somebody

    /** Where on them it hangs: at the hose, below the chin. */
    public static Vec3 perch(Vec3 eye, float yaw) {
        return eye.add(Vec3.directionFromRotation(0, yaw).scale(0.40)).add(0, -0.42, 0);
    }

    private void latch(Player p) {
        grip = GRIP;
        enter(State.LATCH);
        entityData.set(HOST, p.getId());
        noPhysics = true;
        setNoGravity(true);
        playSound(ModSounds.CLINGER_CHITTER.get(), 1f, 1.3f);
        Prompts.mash(p, this, Prompts.Action.JUMP, "clinger", () -> 1 - grip / GRIP, () -> grip -= 2);
    }

    private void thrown(Vec3 way) {
        Prompts.cancel(this);
        heading = way.normalize();
        cooldown = 60;
        enter(State.FLEE);
        setDeltaMovement(heading.scale(DART));
    }

    private void latched() {
        if (!(host() instanceof Player p) || !prey(p) || p.isPassenger()) {
            thrown(Vec3.directionFromRotation(0, getYRot()).scale(-1));
            return;
        }
        Vec3 at = perch(p.getEyePosition(), p.getYRot());
        setDeltaMovement(Vec3.ZERO);
        setPos(at.x, at.y, at.z);
        setYRot(p.getYRot() + 180);
        yBodyRot = yHeadRot = getYRot();
        if (grip <= 0) {
            playSound(ModSounds.CLINGER_HURT.get(), 1f, 1f);
            thrown(p.getViewVector(1));
            hurt(damageSources().playerAttack(p), 4);
            return;
        }
        grip = Math.min(GRIP, grip + 0.05f);
        boolean air = Diving.under(p) && Diving.leak(p, Diving.LEAK); // their hose first
        if (stateTicks % 20 != 10) return;
        playSound(ModSounds.CLINGER_SUCK.get(), 0.9f, 0.9f + random.nextFloat() * 0.2f);
        if (air) ((ServerLevel) level()).sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, at.x, at.y + 0.2, at.z, 16, 0.15, 0.1, 0.15, 0.05);
        else if (p.hurt(damageSources().mobAttack(this), 2)) { // and when that is empty, them
            Blood.hit(p, at, new Vec3(random.nextGaussian() * 0.2, -0.3, random.nextGaussian() * 0.2), 3, Blood.Style.CUT);
            if (p instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new GorePayload(0.05f));
        }
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypeTags.IS_DROWNING)) return false;
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        level().broadcastEntityEvent(this, EVENT_FLINCH);
        if (state() == State.LATCH) grip -= amount * 3;
        else if (source.getEntity() != null) {
            heading = position().subtract(source.getEntity().position()).add(0, 0.3, 0).normalize();
            cooldown = Math.max(cooldown, 30);
            enter(State.FLEE);
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        Prompts.cancel(this);
        enter(State.DRIFT);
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
        setDeltaMovement(getDeltaMovement().scale(0.9).add(0, isInWater() ? 0.004 : 0, 0)); // belly up, and slowly to the ceiling
        if (++deathTime >= 160 && !level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            clientFlinchAge++;
            clientStateAge++;
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override protected void doPush(Entity entity) {}
    @Override public boolean isPushable() { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(1.2); }
    @Override protected SoundEvent getAmbientSound() { return state() == State.DRIFT ? ModSounds.CLINGER_CHITTER.get() : null; }
    @Override public int getAmbientSoundInterval() { return 240; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.CLINGER_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.CLINGER_DEATH.get(); }
    @Override protected float getSoundVolume() { return 0.8f; }
    @Override protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState block) {}
}
