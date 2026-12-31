package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Somebody who has come off the Ward. All they want is to get back to it, and they take hold of any ankle on the way. */
public class Patient extends Stray {
    public enum State { THROWN, LIE, CRAWL, CLUTCH }

    private static final double REACH = 1.7;
    private int clutchIn = 30, dazed = 46;

    public Patient(EntityType<? extends Patient> type, Level level) {
        super(type, level);
        dazed = 34 + random.nextInt(34);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 34).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 3)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.SAFE_FALL_DISTANCE, 16);
    }

    static void off(ServerLevel level, Ward from, Vec3 at, Vec3 way) {
        Patient p = new Patient(ModEntities.PATIENT.get(), level);
        float yaw = Walker.yaw(way) + 180;
        p.moveTo(at.x, Math.max(from.getY(), at.y - 0.4), at.z, yaw, 0);
        p.yBodyRot = p.yHeadRot = yaw;
        p.belongs(from);
        for (int i = 0; i < 6 && !level.noCollision(p); i++) p.setPos(Mth.lerp(0.3, p.getX(), from.getX()), p.getY(), Mth.lerp(0.3, p.getZ(), from.getZ()));
        p.setDeltaMovement(way.scale(0.32).add(0, 0.12, 0));
        level.addFreshEntity(p);
        p.enter(State.THROWN);
    }

    public State state() {
        return State.values()[stateIndex()];
    }

    @Override
    protected void mind() {
        if (clutchIn > 0) clutchIn--;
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
                Player near = level().getNearestPlayer(this, ward == null ? 12 : 2.4);
                if (near != null && (!Spit.prey(near) || !hasLineOfSight(near))) near = null;
                if (near != null && clutchIn == 0 && near.distanceTo(this) < REACH && !com.halcyon.hunt.Prompts.frozen(near)) {
                    getNavigation().stop();
                    setTarget(near);
                    enter(State.CLUTCH);
                    playSound(ModSounds.PATIENT_CALL.get(), 1.3f, 1.2f);
                    return;
                }
                if (random.nextInt(130) == 0) playSound(ModSounds.PATIENT_CALL.get(), 0.9f, 0.85f + random.nextFloat() * 0.3f);
                if (ward != null) {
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
                    p.hurt(damageSources().mobAttack(this), 3);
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
