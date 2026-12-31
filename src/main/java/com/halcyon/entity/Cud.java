package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody the Paunch had for a while and brought up again. They walk on their hands and feet with their belly up and their head hanging, and
 * the belly is full of what it filled them with. They give it to whoever they can reach, and all of it when they are shot there.
 */
public class Cud extends Prowler {
    public enum State { HATCH, ROAM, HUNT, SPIT, BITE, KILL }

    public static final byte EVENT_FLINCH = 79;
    // the same as in art/creatures/cud.py
    private static final int HATCH_TICKS = 30, SPIT_TICKS = 24, SPIT_LANDS = 13, BITE_TICKS = 14, BITE_LANDS = 7;
    /** Never more than this many at once. */
    static final int MOST = 14;
    private static final double SENSE = 34;
    private static final Vec3 BELLY = new Vec3(0, 0.94, -0.06);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Cud.class, EntityDataSerializers.INT);

    private int stateTicks, spitIn = 30, biteIn, look, replan, orphaned = -1;
    private boolean popped;
    /** Where the Paunch is that they came out of. There is a pit round it, and they go up the side of that as they would over a floor. */
    @Nullable private Vec3 round;
    private boolean climbs;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientFlinchAge = 1000, clientStateAge;

    public Cud(EntityType<? extends Cud> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 36).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.SAFE_FALL_DISTANCE, 16);
    }

    /** How many are about here. */
    static int about(Level level, Vec3 at) {
        return level.getEntitiesOfClass(Cud.class, AABB.ofSize(at, 70, 30, 70), Cud::isAlive).size();
    }

    /** One comes out of what has just come down here. */
    static void hatch(ServerLevel level, Mob by, Vec3 at) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || about(level, at) >= MOST) return;
        Cud c = new Cud(ModEntities.CUD.get(), level);
        float yaw = level.random.nextFloat() * 360;
        c.moveTo(at.x, at.y + 0.02, at.z, yaw, 0);
        c.setYBodyRot(yaw);
        c.setYHeadRot(yaw);
        if (!level.noCollision(c)) {
            Vec3 in = by.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.6);
            c.setPos(at.x + in.x, at.y + 0.1, at.z + in.z);
            if (!level.noCollision(c)) return;
        }
        c.setPersistenceRequired();
        if (by instanceof Paunch) c.round = by.position();
        if (by instanceof Paunch && by.getTarget() != null) c.setTarget(by.getTarget());
        c.enter(State.HATCH);
        level.addFreshEntity(c);
        c.playSound(ModSounds.CUD_HATCH.get(), 1.6f, 0.92f + c.random.nextFloat() * 0.16f);
    }

    /** What filled it is dead. */
    void orphan() {
        orphaned = 30 + random.nextInt(120);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, State.ROAM.ordinal());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
    }

    private void set(State state) {
        if (state() != state) enter(state);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (State s : State.values()) if (s.name().equals(tag.getString("Pose"))) enter(s); // to look at it with NoAI
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new Mind());
    }

    private boolean prey(@Nullable Entity e) {
        return e instanceof Player p && Spit.prey(p) && Infection.get(p) < Infection.KIN && p.level() == level();
    }

    @Nullable
    private Player nearest() {
        Player best = null;
        for (Player p : level().players())
            if (prey(p) && distanceToSqr(p) < SENSE * SENSE && (hasLineOfSight(p) || p == getTarget() || round != null && p.position().distanceTo(round) < 24 || distanceToSqr(p) < 36 && !p.isCrouching()) && (best == null || distanceToSqr(p) < distanceToSqr(best))) best = p;
        return best;
    }

    /** All of it, as one goal, so that nothing else moves it. */
    private final class Mind extends Goal {
        Mind() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            stateTicks++;
            if (spitIn > 0) spitIn--;
            if (biteIn > 0) biteIn--;
            switch (state()) {
                case HATCH -> {
                    getNavigation().stop();
                    if (stateTicks >= HATCH_TICKS) enter(State.ROAM);
                }
                case SPIT -> spit();
                case BITE -> bite();
                case KILL -> {
                    getNavigation().stop();
                    if (stateTicks > 150) enter(State.ROAM);
                }
                default -> go();
            }
        }
    }

    private void turn(Vec3 to, float max) {
        setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90, max));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    private void go() {
        if (--look <= 0) {
            look = 8;
            setTarget(nearest());
        }
        if (!(getTarget() instanceof Player p) || !prey(p)) {
            set(State.ROAM);
            if (!getNavigation().isDone() || random.nextInt(30) != 0) return;
            Vec3 to = DefaultRandomPos.getPos(this, 8, 3);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, Pursuit.pace(this, 2.2));
            return;
        }
        set(State.HUNT);
        getLookControl().setLookAt(p, 40, 30);
        double d = p.position().subtract(position()).horizontalDistance();
        boolean fair = !Prompts.frozen(p) && onGround() && Math.abs(p.getY() - getY()) < 1.8 && hasLineOfSight(p);
        if (fair && d < 1.7 && biteIn == 0) {
            getNavigation().stop();
            enter(State.BITE);
            return;
        }
        if (fair && d > 2.4 && d < 5.5 && spitIn == 0) {
            getNavigation().stop();
            enter(State.SPIT);
            playSound(ModSounds.CUD_SPIT.get(), 1.4f, 0.93f + random.nextFloat() * 0.14f);
            return;
        }
        if (climb(p)) return;
        double speed = d < 4 && spitIn > 0 && biteIn > 0 ? 3.2 : 5.6;
        Vec3 to = Pursuit.cutOff(this, p, speed);
        if (d < 3.5 && biteIn > 0) to = p.position().add(position().subtract(p.position()).multiply(1, 0, 1).normalize().yRot((getId() & 1) == 0 ? 0.8f : -0.8f).scale(3));
        if (--replan <= 0 || getNavigation().isDone()) {
            replan = 5;
            getNavigation().moveTo(getNavigation().createPath(to.x, to.y, to.z, 0), Pursuit.pace(this, speed));
        }
    }

    /** Whether it is on its way out of the pit. */
    private boolean climb(Player p) {
        if (round == null) return false;
        if (!climbs && getY() < round.y - 1.5 && p.getY() > getY() + 1.5) climbs = true;
        if (climbs && (onGround() && getY() > round.y - 0.6 || p.getY() < getY() - 1.5)) climbs = false;
        if (!climbs) return false;
        getNavigation().stop();
        // straight out from the middle, and a little to the side of that every few seconds, should there be something over it
        Vec3 out = position().subtract(round).multiply(1, 0, 1).normalize().yRot(0.7f * Mth.sin(getId() * 2.1f + tickCount / 70 * 1.9f)), to = position().add(out.scale(3));
        getMoveControl().setWantedPosition(to.x, getY(), to.z, Pursuit.pace(this, 4.5));
        return true;
    }

    @Override
    public boolean onClimbable() {
        return climbs && horizontalCollision || super.onClimbable();
    }

    private void spit() {
        getNavigation().stop();
        Player p = prey(getTarget()) ? (Player) getTarget() : null;
        if (p != null && stateTicks < SPIT_LANDS - 2) turn(p.position().subtract(position()), 20);
        if (stateTicks == SPIT_LANDS && p != null) {
            Vec3 from = position().add(new Vec3(0, 0.55, 0.75).yRot(-yBodyRot * Mth.DEG_TO_RAD)), to = Pursuit.ahead(p, 4).add(0, 0.8, 0);
            Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
            double far = Mth.clamp(to.subtract(from).horizontalDistance(), 1.5, 6);
            Gob.toss((ServerLevel) level(), this, from, new Vec3(from.x + ahead.x * far, to.y, from.z + ahead.z * far), Mth.clamp(far * 1.9, 5, 11), Spit.BILE, 0.34f);
        }
        if (stateTicks < SPIT_TICKS) return;
        spitIn = 40 + random.nextInt(40);
        enter(State.HUNT);
    }

    private void bite() {
        getNavigation().stop();
        Player p = prey(getTarget()) ? (Player) getTarget() : null;
        if (p != null && stateTicks < BITE_LANDS) {
            turn(p.position().subtract(position()), 25);
            Pursuit.press(this, p, 0.9);
        }
        if (stateTicks == BITE_LANDS && p instanceof ServerPlayer player && distanceTo(p) < 1.9 && hasLineOfSight(p) && !Prompts.frozen(p)) {
            playSound(ModSounds.CUD_BITE.get(), 1.2f, 0.92f + random.nextFloat() * 0.16f);
            if (p.getHealth() + p.getAbsorptionAmount() > 2 || !Spit.drown(this, player)) {
                float before = Infection.vigour(p);
                if (Spit.hurt(this, player, (float) getAttributeValue(Attributes.ATTACK_DAMAGE), 0.2f)) Infection.bite(player, 0.005f, before);
            } else return;
        }
        if (stateTicks < BITE_TICKS) return;
        biteIn = 10 + random.nextInt(12);
        enter(State.HUNT);
    }

    /** It has had somebody. */
    void had() {
        setTarget(null);
        enter(State.KILL);
    }

    // ------------------------------------------------------------------ being hurt

    /** What a bullet gets: over 1 is what they are full of. */
    public float shot(Vec3 from, Vec3 dir) {
        Vec3 belly = position().add(BELLY.yRot(-yBodyRot * Mth.DEG_TO_RAD));
        double along = belly.subtract(from).dot(dir);
        popped = from.add(dir.scale(along)).distanceTo(belly) < 0.30;
        Vec3 at = popped ? belly : position().add(0, 0.62, 0);
        Blood.aim(this, at, from, dir, 1);
        return popped ? 1.2f : 0.7f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL) || source.getEntity() instanceof Paunch || source.getEntity() instanceof Cud) return false;
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && isAlive()) level().broadcastEntityEvent(this, EVENT_FLINCH);
        return hit;
    }

    /** It goes the way a full thing goes. Not over whoever is some way off. */
    @Override
    public void die(DamageSource source) {
        Prompts.cancel(this);
        if (level() instanceof ServerLevel server) {
            Vec3 at = position().add(BELLY.yRot(-yBodyRot * Mth.DEG_TO_RAD));
            for (int i = 0; i < 5; i++) {
                double a = i * Mth.TWO_PI / 5 + random.nextFloat();
                Vec3 to = new Vec3(getX() + Math.cos(a) * (1.2 + random.nextFloat()), getY() + 0.05, getZ() + Math.sin(a) * (1.2 + random.nextFloat()));
                Gob.toss(server, this, at, to, 9 + random.nextInt(4), Spit.BILE, 0.3f);
            }
            Blood.burst(server, at, new Vec3(0, 0.7, 0), 16, Blood.Kind.RED);
            for (ServerPlayer p : server.players()) if (Spit.prey(p) && !Prompts.frozen(p) && p.distanceTo(this) < 1.9 && p.getHealth() > 5) {
                Spit.hurt(this, p, 4, 0.3f);
                Infection.add(p, 0.004f);
            }
        }
        super.die(source);
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= 160 && !level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            clientFlinchAge++;
            clientStateAge++;
            com.halcyon.client.Spatter.cud(this);
        } else if (orphaned > 0 && --orphaned == 0) hurt(damageSources().starve(), 1000);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------ the rest

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected void doPush(Entity entity) { if (entity instanceof Cud) super.doPush(entity); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.CUD_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.CUD_DEATH.get(); }
    @Override @Nullable protected SoundEvent getAmbientSound() { return state() == State.ROAM || state() == State.HUNT ? ModSounds.CUD_CALL.get() : null; }
    @Override public int getAmbientSoundInterval() { return 100; }
    @Override protected boolean isSunBurnTick() { return false; }
    @Override protected void playStepSound(BlockPos pos, BlockState block) { playSound(ModSounds.CUD_STEP.get(), 0.4f, 0.9f + random.nextFloat() * 0.25f); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(0.8); }
    @Override public boolean canAttack(LivingEntity target) { return target instanceof Player && super.canAttack(target); }
}
