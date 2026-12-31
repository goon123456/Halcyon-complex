package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.hunt.Clutch;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** What was in the egg. It is the Weaver a third of the size, it comes with others, and it will not touch anybody who still has eggs in them. */
public class Weaverling extends Prowler {
    public static final ResourceKey<DamageType> HATCHED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("hatched"));
    /** It is drawn this much smaller than it was sculpted. */
    public static final float SIZE = 0.33f;
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(Weaverling.class, EntityDataSerializers.BOOLEAN);

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientStrikeAge = 1000;

    public Weaverling(EntityType<? extends Weaverling> type, Level level) {
        super(type, level);
        xpReward = 2;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.MOVEMENT_SPEED, 0.32).add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.FOLLOW_RANGE, 20)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.38f));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, Weaverling::prey));
    }

    private static boolean prey(LivingEntity e) {
        return e instanceof Player p && !Infection.spared(p) && Infection.get(p) < Infection.KIN && !Clutch.has(p) && !(Bound.of(p) != null && Bound.of(p).lying());
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && (!(target instanceof Player) || prey(target));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLIMBING, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) clientStrikeAge++;
        else {
            entityData.set(CLIMBING, horizontalCollision && !isNoAi() && getTarget() != null && getTarget().getY() > getY() + 1.2); // only after somebody who is up there
        }
    }

    @Override
    public boolean onClimbable() {
        return entityData.get(CLIMBING);
    }

    public boolean climbing() {
        return entityData.get(CLIMBING);
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        level().broadcastEntityEvent(this, (byte) 4);
        return super.doHurtTarget(target);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) clientStrikeAge = 0;
        else super.handleEntityEvent(id);
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= 60 && !level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    @Override protected SoundEvent getAmbientSound() { return ModSounds.WEAVERLING_CHITTER.get(); }
    @Override public int getAmbientSoundInterval() { return 90; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.WEAVERLING_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.WEAVERLING_DEATH.get(); }
    @Override protected float getSoundVolume() { return 0.7f; }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        playSound(ModSounds.WEAVER_STEP.get(), 0.18f, 1.7f + random.nextFloat() * 0.3f);
    }

    /** Lets one out, going somewhere. */
    public static Weaverling spawn(ServerLevel level, Vec3 at, Vec3 going) {
        Weaverling w = ModEntities.WEAVERLING.get().create(level);
        if (w == null) return null;
        w.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
        w.setYBodyRot(w.getYRot());
        w.setYHeadRot(w.getYRot());
        w.setDeltaMovement(going);
        w.leash.born(50 + level.random.nextInt(40));
        level.addFreshEntity(w);
        return w;
    }

    /** The eggs in somebody have hatched, and they all want out the same way. */
    public static void hatch(ServerPlayer who) {
        ServerLevel level = who.serverLevel();
        boolean lying = who.getVehicle() instanceof Bound b && b.lying();
        if (who.getVehicle() instanceof Bound b) {
            Vec3 at = b.position();
            float yaw = b.getYRot();
            b.letGo();
            b.discard();
            if (lying) who.moveTo(at.x, at.y + 0.02, at.z, yaw, 0);
        } else who.stopRiding();
        Weaverling first = ModEntities.WEAVERLING.get().create(level);
        if (first == null) return;
        first.moveTo(who.getX(), who.getY() + 0.1, who.getZ(), who.getYRot(), 0);
        first.setInvisible(true); // until it is out
        first.setInvulnerable(true);
        first.setSilent(true);
        level.addFreshEntity(first);
        who.invulnerableTime = 0;
        who.hurt(InnerHarm.of(HATCHED, first), (who.getMaxHealth() + who.getAbsorptionAmount()) * 20);
        if (!who.isAlive()) {
            Ending e = Ending.begin(Ending.Kind.HATCH, first, who);
            if (e != null && lying) e.lie();
            if (e != null) return;
        }
        // a totem, or something else that would not have it. They come out all the same
        first.out();
        burst(level, who.position().add(0, who.isAlive() ? 1 : 0.3, 0), who.getYRot(), 6);
        Blood.hit(who, who.position().add(0, 1.05, 0), Vec3.directionFromRotation(0, who.getYRot()).scale(-1), 30, Blood.Style.BURST);
        PacketDistributor.sendToPlayer(who, new GorePayload(0.8f));
    }

    /** The game makes everything without an effect on it visible again on its first tick. Not one that is still in somebody. */
    @Override
    protected void updateInvisibilityStatus() {
        super.updateInvisibilityStatus();
        if (isInvulnerable()) setInvisible(true);
    }

    /** It is no longer in anybody. */
    void out() {
        setInvisible(false);
        setInvulnerable(false);
        setSilent(false);
        leash.born(60);
    }

    static void burst(ServerLevel level, Vec3 at, float yaw, int count) {
        level.playSound(null, at.x, at.y, at.z, ModSounds.EGGS_HATCH.get(), net.minecraft.sounds.SoundSource.HOSTILE, 2.4f, 1);
        for (int i = 0; i < count; i++) {
            double a = Mth.TWO_PI * i / count + level.random.nextGaussian() * 0.3;
            spawn(level, at.add(Math.cos(a) * 0.1, 0.05, Math.sin(a) * 0.1), new Vec3(Math.cos(a) * 0.20, 0.30 + 0.12 * level.random.nextFloat(), Math.sin(a) * 0.20));
        }
    }

    /** An egg sac on the floor gives way. */
    public static void sac(ServerLevel level, BlockPos pos) {
        Vec3 at = Vec3.atBottomCenterOf(pos).add(0, 0.35, 0);
        level.removeBlock(pos, false);
        Blood.burst(level, at, new Vec3(0, 0.6, 0), 14, Blood.Kind.MIXED);
        burst(level, at, 0, 2 + level.random.nextInt(3));
    }
}
