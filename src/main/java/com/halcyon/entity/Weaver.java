package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Clutch;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModSounds;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Eight legs, and the arms and most of the face of somebody. It does not want anybody dead. It wants them warm, and still: it hangs from
 * the ceiling until somebody walks under it, spits silk at whoever runs, ties up whoever it catches and leaves its eggs in them. Then it lets them go.
 */
public class Weaver extends Butcher {
    /** Ticks of the end of it. art/creatures/weaver.py has the same. */
    public static final int KILL = 128, WRAP = 8, STUNG = 62, LAID = 104, DROP = 114;
    /** When the silk leaves it, and how long that can be seen. */
    private static final int SPIT = 14, SPAT = 30;
    private static final int WARNED = 9;
    /** How tall it is, which is how far under the ceiling it hangs. */
    public static final float HEIGHT = 1.5f;
    private static final EntityDataAccessor<Integer> STRAND = SynchedEntityData.defineId(Weaver.class, EntityDataSerializers.INT);

    private int spitCooldown, climbCooldown = 200;
    private double ceiling;
    private boolean asked, dodged, landed;
    /** Whoever has hurt it while they had its eggs, and until when it minds. */
    @Nullable private UUID angry;
    private long until;

    /** 0 to 1, only on the client: how far over it has turned, and for how long there has been silk between it and somebody. */
    public float clientOver, clientOverOld;
    public int clientStrandAge;

    public Weaver(EntityType<? extends Weaver> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 310).add(Attributes.MOVEMENT_SPEED, 0.29).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    @Override public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return 18; }
    @Override protected int strikeLands() { return 8; }
    @Override protected double strikeReach() { return 1.8; }
    @Override protected ResourceKey<DamageType> death() { return Weaverling.HATCHED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.WEAVER_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.WEAVER_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.WEAVER_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.WEAVER_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.WEAVER_DEATH.get(); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STRAND, 0);
    }

    /** Who the silk goes to at this moment. */
    @Nullable
    public Entity strand() {
        return entityData.get(STRAND) == 0 ? null : level().getEntity(entityData.get(STRAND));
    }

    // ------------------------------------------------------------------ who it wants

    private static boolean webbed(LivingEntity p) {
        return p.getVehicle() instanceof Cocoon;
    }

    @Override
    protected boolean prey(@Nullable LivingEntity e) {
        if (!super.prey(e) || !(e instanceof Player p)) return false;
        if (p.getVehicle() instanceof Bound b && b.lying()) return false;
        return !Clutch.has(p) || p.getVehicle() == this || p.getUUID().equals(angry) && level().getGameTime() < until;
    }

    /** Whoever is stuck does not have to be weak first. */
    @Override
    protected boolean spent(Player p) {
        return webbed(p) || p.getHealth() <= p.getMaxHealth() * 0.75f;
    }

    @Override
    protected boolean busy(Player p) {
        return p.isPassenger() && !webbed(p);
    }

    @Override
    protected void taking(Player p) {
        Cocoon.free(p);
    }

    @Override
    protected int savedUntil() {
        return LAID;
    }

    /** It does not go on hanging there. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        setNoGravity(false);
        if (state() == State.REST || state() == State.SLIP) enter(State.ROAM);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() instanceof Player by) {
            angry = by.getUUID();
            until = level().getGameTime() + 600;
        }
        return super.hurt(source, amount);
    }

    // ------------------------------------------------------------------ hunting

    @Override
    protected void enter(State state) {
        super.enter(state);
        boolean up = state == State.REST || state == State.SLIP;
        if (isNoGravity() != up) setNoGravity(up);
        asked = dodged = landed = false;
        if (entityData.get(STRAND) != 0) entityData.set(STRAND, 0);
    }

    @Override
    protected void roam() {
        if (spitCooldown > 0) spitCooldown--;
        wander(0.6);
        if (stateTicks % 160 == 90) playSound(growl(), 1.0f, 0.9f + random.nextFloat() * 0.2f);
        if (climbCooldown > 0) climbCooldown--;
        else if (stateTicks % 20 == 0 && sated == 0 && onGround()) climb();
        if (state() != State.ROAM || sated > 0 || stateTicks % 10 != 0) return;
        Player p = nearest(20, true);
        if (p == null) return;
        setTarget(p);
        playSound(growl(), 1.9f, 1.1f);
        enter(State.CHASE);
    }

    /** For checks: it does not go up to any ceiling. */
    public void stayDown() {
        climbCooldown = Integer.MAX_VALUE;
    }

    /** Up on its own thread, to wait, if there is a ceiling to wait under. */
    private void climb() {
        climbCooldown = 60;
        Vec3 from = position().add(0, 1, 0);
        HitResult hit = level().clip(new ClipContext(from, from.add(0, 8.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.MISS || hit.getLocation().y - getY() < 3.8 || !level().noCollision(this, getBoundingBox().expandTowards(0, hit.getLocation().y - getY() - HEIGHT - 0.05, 0))) return;
        ceiling = hit.getLocation().y;
        enter(State.REST);
    }

    @Override
    protected void special(State state, @Nullable Player target) {
        if (state != State.REST) getNavigation().stop();
        switch (state) {
            case REST -> hang();
            case SLIP -> drop(target);
            case SLAM -> land(target);
            case INHALE -> spit(target);
            default -> enter(State.ROAM);
        }
    }

    private void hang() {
        getNavigation().stop();
        double left = ceiling - HEIGHT - getY();
        setDeltaMovement(0, left > 0.03 ? Math.min(0.16, left) : 0, 0);
        if (left > 0.03) {
            if (stateTicks > 120) enter(State.ROAM); // something is in the way
            return;
        }
        if (stateTicks > 20 * 90) {
            climbCooldown = 600;
            enter(State.ROAM);
            return;
        }
        for (Player p : level().players()) {
            Vec3 to = p.position().subtract(position());
            if (!prey(p) || Prompts.frozen(p) || to.y > 0 || to.y < -9 || to.horizontalDistance() > 2.4 + 6 * p.getDeltaMovement().horizontalDistance() || !hasLineOfSight(p)) continue;
            setTarget(p);
            climbCooldown = 500;
            enter(State.SLIP);
            return;
        }
    }

    /** A hiss, and then it lets go. */
    private void drop(Player p) {
        if (stateTicks == 1) {
            playSound(ModSounds.WEAVER_DROP.get(), 2f, 1);
        }
        ask(p, WARNED + 6, "drop");
        if (stateTicks < WARNED) {
            setDeltaMovement(Vec3.ZERO);
            face(p.position(), 30);
            return;
        }
        if (isNoGravity()) setNoGravity(false);
        Vec3 to = p.position().subtract(position());
        setDeltaMovement(Mth.clamp(to.x * 0.3, -0.35, 0.35), -0.85, Mth.clamp(to.z * 0.3, -0.35, 0.35));
        if (!onGround() && stateTicks < 50) return;
        boolean a = asked, d = dodged;
        enter(State.SLAM);
        asked = a;
        dodged = d;
        playSound(ModSounds.GORE_DROP.get(), 1.6f, 0.7f);
    }

    private void land(Player p) {
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        if (!landed && (asked || stateTicks > 8)) {
            landed = true;
            if (!asked) Prompts.miss(this);
            if (dodged) aside(p);
            else if (gap(p) < 1.6) {
                wound(p);
                Cocoon.web(p);
            }
        }
        if (stateTicks >= 14) enter(State.CHASE);
    }

    /** To the left or to the right, as late as that can be answered before the blow comes, which is this many ticks into what it does. */
    private void ask(Player p, int blow, String caption) {
        int time = Prompts.window(p, blow);
        if (stateTicks == Math.max(1, blow - time)) Prompts.press(p, this, random.nextBoolean() ? Prompts.Action.LEFT : Prompts.Action.RIGHT, time, true, caption, ok -> {
            asked = true;
            dodged = ok;
        });
    }

    /** Out of its way, by as much as somebody can jump. */
    private void aside(Player p) {
        Vec3 way = p.position().subtract(position()).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.04 ? Vec3.directionFromRotation(0, p.getYRot() + 90) : way.normalize();
        p.push(way.x * 0.6, 0.18, way.z * 0.6);
        p.hurtMarked = true;
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        if (spitCooldown > 0) spitCooldown--;
        else if (seen && !Prompts.frozen(target) && gap > 3.5 && gap < 13 && !target.isPassenger() && onGround()) {
            enter(State.INHALE);
            return;
        }
        go(Pursuit.cutOff(this, target, 7), Pursuit.pace(this, target, 7));
    }

    /** Silk, from as far away as it can see. */
    private void spit(Player p) {
        face(p.position(), 25);
        if (stateTicks == 1) {
            playSound(growl(), 1.5f, 1.35f);
        }
        ask(p, SPIT + 4, "spit");
        if (stateTicks == SPIT) {
            playSound(ModSounds.WEAVER_SPIT.get(), 1.7f, 1);
            if (!hasLineOfSight(p)) dodged = asked = true;
            else entityData.set(STRAND, p.getId());
        }
        if (stateTicks >= SPIT && !landed && (asked || stateTicks > SPIT + 7)) {
            landed = true;
            if (!asked) Prompts.miss(this);
            if (dodged) aside(p);
            else {
                Cocoon.web(p);
                gore(p, 0.12f);
            }
        }
        if (stateTicks == SPIT + 8) entityData.set(STRAND, 0);
        if (stateTicks < SPAT) return;
        spitCooldown = 150;
        enter(State.CHASE);
    }

    // ------------------------------------------------------------------ what it does with whoever it has

    @Override
    protected void finish() {
        getNavigation().stop();
        int t = stateTicks;
        Player p = getTarget() instanceof Player q && q.getVehicle() == this && q.isAlive() ? q : null;
        if (t <= DROP && p == null) { // someone took them away from it
            letGo();
            enter(getTarget() == null ? State.ROAM : State.CHASE);
            return;
        }
        if (t == 3) Ending.voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, 1);
        if (t >= WRAP && t < STUNG && (t - WRAP) % 11 == 0) {
            playSound(ModSounds.WEAVER_WRAP.get(), 1.5f, 0.9f + 0.005f * t);
            silk(6);
        }
        if (t == STUNG) {
            Vec3 at = belly();
            playSound(ModSounds.GORE_CRUNCH.get(), 1.7f, 1.2f);
            playSound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 1);
            Ending.voice(this, ModSounds.ENDING_SQUEEZED.get(), 2.3f, 1.12f); // through the silk
            Blood.hit(p, at, at.subtract(position()).normalize(), 14, Blood.Style.BURST);
            gore(p, 0.6f);
        }
        if (t > STUNG && t < LAID && (t - STUNG) % 7 == 0) { // one of them each time
            playSound(ModSounds.WEAVER_LAY.get(), 1.6f, 0.95f + random.nextFloat() * 0.1f);
            gore(p, 0.22f);
            if (t < STUNG + 30) Blood.burst((ServerLevel) level(), belly(), new Vec3(0, -0.3, 0), 3, Blood.Kind.RED);
        }
        if (t == LAID) {
            playSound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.8f);
            Ending.voice(this, ModSounds.ENDING_GASP.get(), 1.8f, 0.95f);
            if (p instanceof ServerPlayer player) Clutch.begin(player);
        }
        if (t == DROP) {
            letGo();
            Vec3 at = toWorld(0, 0, 1.1);
            HitResult wall = level().clip(new ClipContext(position().add(0, 0.6, 0), at.add(0, 0.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (wall.getType() != HitResult.Type.MISS) at = toWorld(0, 0, 0.5);
            Cocoon.wrap(p, new Vec3(at.x, getY(), at.z), yBodyRot + 90);
            playSound(ModSounds.GORE_DROP.get(), 1.2f, 1.1f);
        }
        if (t < KILL) return;
        angry = null;
        sated = 700;
        trail = null;
        climbCooldown = 200;
        setTarget(null);
        enter(State.ROAM);
    }

    private Vec3 belly() {
        return toWorld(0, Tearing.HOLD.y + 0.1, Tearing.HOLD.z - 0.15);
    }

    private void silk(int count) {
        Vec3 at = belly();
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()), at.x, at.y, at.z, count, 0.25, 0.4, 0.25, 0.02);
    }

    /** 0 to 1: how much of whoever it has is wrapped up. */
    public float wrapped(float partial) {
        return state() != State.KILL ? 0 : Mth.clamp((clientStateAge - 1 + partial - WRAP) / (STUNG - WRAP - 6), 0, 1);
    }

    /** Its hands turn them while the silk goes on. Three times round, and they end up facing it. */
    public float turned(float age) {
        return state() != State.KILL ? 0 : 1080 * Tearing.ramp(age, WRAP, STUNG - 6);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        super.positionRider(rider, move);
        if (state() == State.KILL && rider instanceof LivingEntity e) e.yBodyRot = yBodyRot + 180 + turned(level().isClientSide ? clientStateAge : stateTicks) % 360;
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) return;
        clientOverOld = clientOver;
        State s = state();
        boolean over = s == State.REST || s == State.SLIP && clientStateAge < WARNED + 1;
        clientOver = Mth.clamp(clientOver + (over ? 0.05f : -0.16f), 0, 1);
        clientStrandAge = strand() == null ? 0 : clientStrandAge + 1;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || super.isInvulnerableTo(source);
    }

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case REST -> new Vec3(0, HEIGHT - 1.05, 0.70);
            case HOLD, KILL -> new Vec3(0, 1.48, 0.48);
            default -> new Vec3(0, 0.84, 0.72);
        };
    }

    @Override
    public Vec3 chestAt() {
        return toWorld(0, state() == State.REST ? HEIGHT - 0.8 : 0.85, 0.1);
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        boolean head = miss(headAt(), from, dir) < 0.24;
        Blood.aim(this, head ? headAt() : chestAt(), from, dir, 1);
        return head ? 1.7f : 0.85f;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = super.getBoundingBoxForCulling();
        return state() == State.REST || state() == State.SLIP ? box.expandTowards(0, 8, 0) : strand() != null ? box.minmax(strand().getBoundingBox()) : box;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState block) {
        playSound(step(), state() == State.CHASE ? 0.9f : 0.4f, 0.9f + random.nextFloat() * 0.2f);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setNoGravity(state() == State.REST);
    }
}
