package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One of the Litter that has ripped itself loose. They go round whoever it is and come from all sides, until he whistles. When he no longer can, anything will do. */
public class Dog extends Stray {
    public enum State { FALL, HUNT, BITE, LEAP, HANG, BACK, FERAL }

    // the same as in art/creatures/litter.py
    public static final int BITES = 16, BITTEN = 7, LEAPS = 14;
    private int biteIn = 10, leapIn = 30, side;
    private boolean caught;

    public Dog(EntityType<? extends Dog> type, Level level) {
        super(type, level);
        side = random.nextInt(8);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 28).add(Attributes.MOVEMENT_SPEED, 0.36).add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.SAFE_FALL_DISTANCE, 16);
    }

    static void off(ServerLevel level, Litter from, Vec3 at, Vec3 way) {
        Dog d = new Dog(ModEntities.DOG.get(), level);
        float yaw = Walker.yaw(way);
        d.moveTo(at.x, Math.max(from.getY(), at.y - 0.4), at.z, yaw, 0);
        d.yBodyRot = d.yHeadRot = yaw;
        d.belongs(from);
        for (int i = 0; i < 6 && !level.noCollision(d); i++) d.setPos(Mth.lerp(0.3, d.getX(), from.getX()), d.getY(), Mth.lerp(0.3, d.getZ(), from.getZ()));
        d.setDeltaMovement(way.scale(0.35).add(0, 0.16, 0));
        level.addFreshEntity(d);
    }

    public State state() {
        return State.values()[stateIndex()];
    }

    @Nullable
    private LivingEntity hunted(@Nullable Litter pack) {
        if (getTarget() instanceof Player p && Spit.prey(p) && p.distanceTo(this) < 40 && tickCount % 40 != 0) return p;
        Player near = level().getNearestPlayer(getX(), getY(), getZ(), 36, e -> e instanceof Player p && Spit.prey(p) && (hasLineOfSight(p) || p == getTarget()));
        setTarget(near != null ? near : pack != null ? pack.getTarget() : null);
        return getTarget();
    }

    @Override
    protected void mind() {
        if (biteIn > 0) biteIn--;
        if (leapIn > 0) leapIn--;
        Litter pack = from() instanceof Litter l ? l : null;
        boolean wild = pack != null && !pack.manned();
        State state = state();
        if (wild && (state == State.HUNT || state == State.BACK || state == State.HANG)) {
            enter(State.FERAL);
            return;
        }
        LivingEntity target = state == State.FERAL ? getTarget() : hunted(pack);
        switch (state) {
            case FALL -> {
                if (stateTicks > 12 && onGround()) enter(State.HUNT);
            }
            case HUNT -> {
                if (pack != null && pack.calls()) {
                    enter(State.BACK);
                    return;
                }
                if (target == null) {
                    if (pack != null && stateTicks > 60) enter(State.BACK);
                    return;
                }
                double d = target.distanceTo(this);
                getLookControl().setLookAt(target, 30, 30);
                if (biteIn == 0 && d < 1.7 && hasLineOfSight(target)) {
                    enter(State.BITE);
                    return;
                }
                if (leapIn == 0 && d > 2.6 && d < 5.5 && onGround() && hasLineOfSight(target) && Math.abs(target.getY() - getY()) < 1.5) {
                    enter(State.LEAP);
                    caught = false;
                    playSound(ModSounds.DOG_BARK.get(), 1.4f, 1.05f + random.nextFloat() * 0.1f);
                    Vec3 v = Pursuit.ahead(target instanceof net.minecraft.server.level.ServerPlayer p ? p : null, 5);
                    v = (v == null ? target.position() : v).subtract(position());
                    setDeltaMovement(v.x * 0.13, 0.34 + 0.02 * d, v.z * 0.13);
                    hasImpulse = true;
                    return;
                }
                if (stateTicks % 5 == 1) { // round them first, each from its own side
                    double a = (side + stateTicks * 0.02) * Mth.PI / 4, r = biteIn > 0 || d > 7 ? 3.2 : 0;
                    getNavigation().moveTo(getNavigation().createPath(target.getX() + Math.sin(a) * r, target.getY(), target.getZ() + Math.cos(a) * r, 0), Pursuit.pace(this, d > 6 ? 6.6 : 5.6));
                    if (getNavigation().isDone()) getNavigation().moveTo(target, Pursuit.pace(this, 5.8));
                }
                if (random.nextInt(45) == 0) playSound(random.nextInt(3) == 0 ? ModSounds.DOG_GROWL.get() : ModSounds.DOG_BARK.get(), 1.2f, 0.92f + random.nextFloat() * 0.16f);
            }
            case BITE -> {
                if (target == null) {
                    enter(State.HUNT);
                    return;
                }
                turn(target.position(), 18);
                if (stateTicks == BITTEN && target.distanceTo(this) < 2.1) {
                    playSound(ModSounds.DOG_BITE.get(), 1.2f, 0.95f + random.nextFloat() * 0.1f);
                    target.invulnerableTime = 0;
                    target.hurt(damageSources().mobAttack(this), 4);
                }
                if (stateTicks >= BITES) {
                    biteIn = 16 + random.nextInt(22);
                    side = random.nextInt(8);
                    enter(State.HUNT);
                }
            }
            case LEAP -> {
                if (!caught && target instanceof Player p && p.getBoundingBox().inflate(0.35).intersects(getBoundingBox()) && !com.halcyon.hunt.Prompts.frozen(p)) {
                    caught = true;
                    p.invulnerableTime = 0;
                    boolean hit = p.hurt(damageSources().mobAttack(this), 3) || p.getHealth() <= 1.01f && !p.getAbilities().invulnerable;
                    if (hit && level().getEntitiesOfClass(Dog.class, p.getBoundingBox().inflate(2), o -> o != this && o.state() == State.HANG && o.getTarget() == p).size() < 2) {
                        playSound(ModSounds.DOG_BITE.get(), 1.4f, 0.9f);
                        enter(State.HANG);
                        return;
                    }
                }
                if (stateTicks > LEAPS && onGround() || stateTicks > 40) {
                    leapIn = 70 + random.nextInt(60);
                    enter(State.HUNT);
                }
            }
            case HANG -> { // by its teeth, from whatever it got
                if (!(target instanceof Player p) || !Spit.prey(p) || stateTicks > 66 || p.distanceTo(this) > 2.6) {
                    leapIn = 90 + random.nextInt(60);
                    enter(State.HUNT);
                    return;
                }
                getNavigation().stop();
                double a = (p.yBodyRot + (side % 2 == 0 ? 62 : -62)) * Mth.DEG_TO_RAD;
                Vec3 at = p.position().add(-Math.sin(a) * 0.72, 0, Math.cos(a) * 0.72), v = at.subtract(position());
                setDeltaMovement(v.x * 0.55, Math.min(getDeltaMovement().y, v.y * 0.5), v.z * 0.55);
                turn(p.position(), 40);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, 1, false, false, false));
                if (stateTicks % 18 == 9) {
                    playSound(ModSounds.DOG_GROWL.get(), 1, 1.1f);
                    p.hurt(damageSources().mobAttack(this), 2);
                }
            }
            case BACK -> {
                if (pack == null || stateTicks > 200 || target != null && !pack.calls() && stateTicks > 90) {
                    enter(State.HUNT);
                    return;
                }
                if (pack.takes(this)) return;
                if (stateTicks % 6 == 1) getNavigation().moveTo(getNavigation().createPath(pack.getX(), pack.getY(), pack.getZ(), 1), Pursuit.pace(this, 6.8));
                if (pack.distanceTo(this) < 5) getMoveControl().setWantedPosition(pack.getX(), pack.getY(), pack.getZ(), Pursuit.pace(this, 5));
            }
            case FERAL -> feral(pack);
        }
    }

    /** Nobody tells it what is food any more. */
    private void feral(@Nullable Litter pack) {
        LivingEntity t = getTarget();
        if (t == null || !t.isAlive() || t instanceof Player || stateTicks % 90 == 0) {
            t = pack != null && random.nextInt(4) != 0 ? pack : null;
            if (t == null) for (Dog d : level().getEntitiesOfClass(Dog.class, getBoundingBox().inflate(14), o -> o != this && o.isAlive())) if (t == null || d.distanceToSqr(this) < t.distanceToSqr(this)) t = d;
            if (t == null) t = level().getNearestPlayer(this, 20) instanceof Player p && Spit.prey(p) ? p : null;
            setTarget(t);
        }
        if (t == null) {
            if (pack == null) enter(State.HUNT);
            return;
        }
        double d = Math.sqrt(t.getBoundingBox().distanceToSqr(getBoundingBox().getCenter()));
        turn(t.position(), 20);
        if (d < 1.5) {
            if (biteIn > 0) return;
            biteIn = 14 + random.nextInt(10);
            playSound(ModSounds.DOG_BITE.get(), 1.2f, 0.95f);
            level().broadcastEntityEvent(this, Titan.EVENT_FLINCH);
            if (t instanceof Litter l) l.eaten(8);
            else t.hurt(damageSources().mobAttack(this), 5);
            if (level() instanceof ServerLevel server) Blood.burst(server, position().add(getLookAngle().scale(0.8)).add(0, 0.7, 0), new Vec3(0, 0.25, 0), 6, Blood.Kind.RED);
        } else if (stateTicks % 5 == 1) {
            getNavigation().moveTo(getNavigation().createPath(t.getX(), t.getY(), t.getZ(), 1), Pursuit.pace(this, 6.2));
            if (d < 4) getMoveControl().setWantedPosition(t.getX(), t.getY(), t.getZ(), Pursuit.pace(this, 6));
        }
        if (random.nextInt(20) == 0) playSound(ModSounds.DOG_BARK.get(), 1.3f, 1.1f);
    }

    private void turn(Vec3 to, float most) {
        setYRot(Mth.approachDegrees(getYRot(), Walker.yaw(to.subtract(position())), most));
        yBodyRot = yHeadRot = getYRot();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Dog && state() == State.FERAL) return bitten(source, amount);
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && state() == State.HANG) enter(State.FALL);
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) Blood.burst(server, position().add(0, 0.5, 0), new Vec3(0, 0.3, 0), 12, Blood.Kind.RED);
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.DOG_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.DOG_HURT.get(); }
    @Override public float getVoicePitch() { return isDeadOrDying() ? 0.8f : 0.94f + random.nextFloat() * 0.14f; }
}
