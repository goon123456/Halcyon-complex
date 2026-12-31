package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Pursuit;
import com.halcyon.infection.Infection;
import com.halcyon.registry.ModSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * What the infection was for. It grows in somebody until there is no more room, and comes out of the front of them. It walks on
 * tentacles, and it keeps what it liked of whoever it was: their head, their arms and the skin of their back.
 */
public class Outgrowth extends Butcher {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Outgrowth.class, EntityDataSerializers.OPTIONAL_UUID);
    /** What they had on, see Worn. It takes that along with what it is on. */
    private static final EntityDataAccessor<CompoundTag> WORN = SynchedEntityData.defineId(Outgrowth.class, EntityDataSerializers.COMPOUND_TAG);
    /** How long it leaves someone alone who has just come back, so that dying beside it is not dying again and again. */
    private static final int MERCY = 1200;
    /** Who has come back lately, and when that ends. */
    private static final Map<UUID, Long> BACK = new HashMap<>();
    /** While it is being born. */
    @Nullable private Ending birth;

    public Outgrowth(EntityType<? extends Outgrowth> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 310).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(WORN, new CompoundTag());
    }

    /** Whose head it has. */
    @Nullable
    public UUID owner() {
        return entityData.get(OWNER).orElse(null);
    }

    /** What the pieces of them that it wears have on. Only to look at. */
    public CompoundTag worn() {
        return entityData.get(WORN);
    }

    /** Before the player it is in dies of it. */
    public void inside(Player who) {
        entityData.set(OWNER, Optional.of(who.getUUID()));
        moveTo(who.getX(), who.getY(), who.getZ(), who.getYRot(), 0);
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        setPersistenceRequired();
        enter(State.DRESS);
    }

    /** After. */
    public void comeOut(ServerPlayer who) {
        birth = Ending.begin(Ending.Kind.BIRTH, this, who);
        if (birth != null) entityData.set(WORN, birth.worn());
    }

    /** Still in there, as far as anybody can tell. */
    public boolean unborn() {
        return state() == State.DRESS && (birth == null || birth.age() < Ending.BURST);
    }

    @Override public Tearing tearing() { return Tearing.PULL; }
    @Override protected int strikeTicks() { return 18; }
    @Override protected int strikeLands() { return 8; }
    @Override protected double strikeReach() { return 1.9; }
    @Override protected ResourceKey<DamageType> death() { return Nocturnal.TORN; }
    @Override protected SoundEvent strikeSound() { return ModSounds.OUTGROWTH_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.OUTGROWTH_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.OUTGROWTH_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.OUTGROWTH_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.OUTGROWTH_DEATH.get(); }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered()) BACK.put(event.getEntity().getUUID(), event.getEntity().level().getGameTime() + MERCY);
    }

    @Override
    protected boolean prey(@Nullable LivingEntity e) {
        if (!super.prey(e)) return false;
        long left = BACK.getOrDefault(e.getUUID(), 0L) - level().getGameTime();
        return left <= 0 || left > MERCY; // more than that is from another world
    }

    /** Whoever starts it again has had their mercy. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() instanceof Player by) BACK.remove(by.getUUID());
        return super.hurt(source, amount);
    }

    @Override
    protected void roam() {
        wander(0.6);
        if (stateTicks % 160 == 90) playSound(growl(), 1.1f, 0.9f + random.nextFloat() * 0.2f);
        if (sated > 0 || stateTicks % 10 != 0) return;
        Player p = nearest(22, true);
        if (p == null) return;
        setTarget(p);
        playSound(growl(), 2f, 1.1f);
        enter(State.CHASE);
    }

    @Override
    protected void special(State state, @Nullable Player target) {
        if (state != State.DRESS) {
            enter(State.ROAM);
            return;
        }
        getNavigation().stop();
        if (birth != null ? !birth.over() : stateTicks < 20) return;
        birth = null;
        leash.born(50); // above ground it gets no further than that
        sated = 60;
        enter(State.ROAM);
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        go(Pursuit.cutOff(this, target, 7), Pursuit.pace(this, target, 7));
    }

    /** Some of it stays in the wound. */
    @Override
    protected void wound(Player p) {
        float before = p.getHealth();
        super.wound(p);
        if (p instanceof ServerPlayer player && p.getHealth() < before) Infection.add(player, 0.03f);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || unborn() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean isPushable() {
        return state() != State.DRESS && super.isPushable();
    }

    @Override
    public boolean hidden() {
        return state() == State.DRESS;
    }

    @Override
    protected Vec3 head() {
        return state() == State.DRESS ? new Vec3(0, 0.6, 0.5) : new Vec3(0, 0.75, 0.36);
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        boolean maw = miss(headAt(), from, dir) < 0.26;
        Blood.aim(this, maw ? headAt() : chestAt(), from, dir, 1);
        return maw ? 1.01f : 0.85f;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner() != null) tag.putUUID("Owner", owner());
        tag.put("Worn", worn());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        entityData.set(WORN, tag.getCompound("Worn"));
    }
}
