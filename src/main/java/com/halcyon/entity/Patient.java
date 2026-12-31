package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Somebody who has come off the Ward. All they want is to get back to it, and they take hold of any ankle on the way. */
public class Patient extends Stray {
    public enum State { THROWN, LIE, CRAWL, CLUTCH }

    private static final double REACH = 1.7;
    /** Ticks until one that was in somebody has nothing left, and how long it can hold on. */
    private static final int LASTS = 360, HOLDS = 110;
    private int clutchIn = 30, dazed = 46, hungry;
    /** It was not on the Ward but in one of them, and what it wants to hold is something else. */
    private boolean tame;
    @Nullable private Mob caught;
    private Vec3 at = Vec3.ZERO;

    public Patient(EntityType<? extends Patient> type, Level level) {
        super(type, level);
        dazed = 20 + random.nextInt(24);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 34).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 3)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.SAFE_FALL_DISTANCE, 16);
    }

    static Patient off(ServerLevel level, Ward from, Vec3 at, Vec3 way) {
        Patient p = new Patient(ModEntities.PATIENT.get(), level);
        float yaw = Walker.yaw(way) + 180;
        p.moveTo(at.x, Math.max(from.getY(), at.y - 0.4), at.z, yaw, 0);
        p.yBodyRot = p.yHeadRot = yaw;
        p.belongs(from);
        for (int i = 0; i < 6 && !level.noCollision(p); i++) p.setPos(Mth.lerp(0.3, p.getX(), from.getX()), p.getY(), Mth.lerp(0.3, p.getZ(), from.getZ()));
        p.setDeltaMovement(way.scale(0.32).add(0, 0.12, 0));
        level.addFreshEntity(p);
        p.enter(State.THROWN);
        return p;
    }

    /** It wants somebody else first. */
    void hungry() {
        hungry = 400;
        dazed = 8 + random.nextInt(14);
    }

    /** Out of the front of them. */
    public static void out(ServerLevel level, Player who, Vec3 way) {
        Patient p = new Patient(ModEntities.PATIENT.get(), level);
        float yaw = Walker.yaw(way);
        p.tame = true;
        p.moveTo(who.getX(), who.getY() + 0.5, who.getZ(), yaw, 0);
        p.yBodyRot = p.yHeadRot = yaw;
        p.setDeltaMovement(way.scale(0.34).add(0, 0.16, 0));
        level.addFreshEntity(p);
        p.enter(State.THROWN);
    }

    /** Whether it is worth holding, and can be. */
    private boolean holds(Mob m) {
        return m != this && m.isAlive() && m instanceof Enemy && !(m instanceof Stray) && !(m instanceof Titan) && m.getMaxHealth() < 500 && !m.isPassenger();
    }

    /** All it wants is somebody. It is not particular. */
    private void serve() {
        if (tickCount > LASTS) {
            kill();
            return;
        }
        switch (state()) {
            case THROWN -> {
                if (stateTicks > 9 && onGround()) enter(State.CRAWL);
            }
            case CLUTCH -> {
                Mob m = caught;
                if (m == null || !m.isAlive() || m.level() != level() || m.distanceTo(this) > 4 || stateTicks > HOLDS) {
                    kill();
                    return;
                }
                m.getNavigation().stop();
                m.setDeltaMovement(0, Math.min(0, m.getDeltaMovement().y), 0);
                if (m.position().subtract(at).horizontalDistanceSqr() > 0.01) m.setPos(at.x, m.getY(), at.z);
                m.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 8, 6, false, false, false));
                setYRot(Mth.approachDegrees(getYRot(), Walker.yaw(m.position().subtract(position())), 14));
                yBodyRot = yHeadRot = getYRot();
                if (stateTicks % 26 == 4) playSound(stateTicks % 52 == 4 ? ModSounds.PATIENT_CALL.get() : ModSounds.GORE_GRAB.get(), 1, 1.15f);
            }
            default -> {
                if (caught == null || !holds(caught) || stateTicks % 20 == 0) {
                    caught = null;
                    for (Mob m : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(14, 4, 14), this::holds)) if (caught == null || m.distanceToSqr(this) < caught.distanceToSqr(this)) caught = m;
                }
                if (caught == null) return;
                double far = Math.sqrt(caught.getBoundingBox().distanceToSqr(position().add(0, 0.3, 0)));
                if (far < 1.1) {
                    getNavigation().stop();
                    at = caught.position();
                    enter(State.CLUTCH);
                    playSound(ModSounds.PATIENT_CALL.get(), 1.3f, 1.2f);
                    return;
                }
                if (stateTicks % 6 == 1) getNavigation().moveTo(caught, Pursuit.pace(this, 4));
                if (far < 2.5) getMoveControl().setWantedPosition(caught.getX(), caught.getY(), caught.getZ(), Pursuit.pace(this, 4));
            }
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Tame", tame);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        tame = tag.getBoolean("Tame");
    }

    public State state() {
        return State.values()[stateIndex()];
    }

    @Override
    protected void mind() {
        if (tame) {
            serve();
            return;
        }
        if (clutchIn > 0) clutchIn--;
        if (hungry > 0) hungry--;
        Ward ward = from() instanceof Ward w ? w : null;
        switch (state()) {
            case THROWN -> {
                if (stateTicks > 17 && onGround()) enter(State.LIE);
            }
            case LIE -> {
                getNavigation().stop();
                if (stateTicks < dazed || ward == null && random.nextInt(60) != 0) return;
                enter(State.CRAWL);
                playSound(ModSounds.PATIENT_CALL.get(), 1.2f, 0.9f + random.nextFloat() * 0.25f);
            }
            case CRAWL -> {
                Player near = level().getNearestPlayer(this, ward == null ? 12 : hungry > 0 ? 26 : 2.4 + 3 * ward.stage());
                if (near != null && (!Spit.prey(near) || !hasLineOfSight(near))) near = null;
                if (near != null && clutchIn == 0 && near.distanceTo(this) < REACH && !com.halcyon.hunt.Prompts.frozen(near)) {
                    getNavigation().stop();
                    setTarget(near);
                    enter(State.CLUTCH);
                    playSound(ModSounds.PATIENT_CALL.get(), 1.3f, 1.2f);
                    return;
                }
                if (random.nextInt(130) == 0) playSound(ModSounds.PATIENT_CALL.get(), 0.9f, 0.85f + random.nextFloat() * 0.3f);
                if (near != null && ward != null && clutchIn == 0) {
                    if (stateTicks % 6 == 1) getNavigation().moveTo(near, Pursuit.pace(this, 4.2));
                    if (near.distanceTo(this) < 2.5) getMoveControl().setWantedPosition(near.getX(), near.getY(), near.getZ(), Pursuit.pace(this, 4.2));
                } else if (ward != null) {
                    if (ward.takes(this)) return;
                    if (stateTicks % 8 == 1) getNavigation().moveTo(getNavigation().createPath(ward.getX(), ward.getY(), ward.getZ(), 1), Pursuit.pace(this, ward.calls() ? 4.4 : 2.1));
                    if (ward.distanceTo(this) < 5) getMoveControl().setWantedPosition(ward.getX(), ward.getY(), ward.getZ(), Pursuit.pace(this, 2.1));
                } else if (near != null) {
                    if (stateTicks % 8 == 1) getNavigation().moveTo(near, Pursuit.pace(this, 2.1));
                } else enter(State.LIE); // nobody to go back to
            }
            case CLUTCH -> { // an ankle
                if (!(getTarget() instanceof Player p) || !Spit.prey(p) || p.distanceTo(this) > REACH + 0.6 || stateTicks > 70) {
                    clutchIn = 60 + random.nextInt(60);
                    enter(State.CRAWL);
                    return;
                }
                Vec3 d = p.position().subtract(position());
                setYRot(Mth.approachDegrees(getYRot(), Walker.yaw(d), 14));
                yBodyRot = yHeadRot = getYRot();
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 8, 3, false, false, false));
                if (stateTicks % 22 == 10) {
                    p.hurt(damageSources().mobAttack(this), 6);
                    p.playSound(ModSounds.GORE_GRAB.get(), 0.9f, 1.2f);
                }
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) Blood.burst(server, position().add(0, 0.3, 0), new Vec3(0, 0.3, 0), 12, Blood.Kind.RED);
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.PATIENT_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.PATIENT_HURT.get(); }
    @Override public float getVoicePitch() { return isDeadOrDying() ? 0.75f : 0.92f + random.nextFloat() * 0.2f; }
    @Override protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) { if (random.nextInt(4) == 0) playSound(ModSounds.PATIENT_DRAG.get(), 0.5f, 1); }
}
