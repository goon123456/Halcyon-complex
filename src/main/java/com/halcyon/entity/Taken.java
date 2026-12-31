package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.facility.Trials;
import com.halcyon.hunt.Down;
import com.halcyon.hunt.Prompts;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Somebody who has walked into the first room of the trials. They ride this until they are awake again: the gas, or a needle for those whose mask keeps it out,
 * then the dark, and then somewhere else. What it looks like from inside is client/TrialView.java, by the same clock. Everything they have stays on them
 * until the moment it gets dark, and at that moment facility/Trials.java puts it away.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public class Taken extends Entity {
    public enum State { GAS, DARK, WAKE }

    /** Ticks: until it is dark, how long that lasts, and coming to. */
    public static final int GAS = 214, DARK = 104, WAKE = 76;
    /** The light behind the pane, when the gas comes, when they go down on the floor, and for those with a mask when they are taken hold of and when the needle goes in. */
    public static final int LIGHT = 20, HISS = 46, FALL = 140, GRAB = 96, NEEDLE = 112, DROP = 134;
    /** When they are dragged through the light, in the dark. */
    public static final int DRAG = 30, DRAGGED = 72;

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Taken.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> MASKED = SynchedEntityData.defineId(Taken.class, EntityDataSerializers.BOOLEAN);
    /** The corner of the rooms, see facility/TrialRooms. */
    private static final EntityDataAccessor<BlockPos> CORNER = SynchedEntityData.defineId(Taken.class, EntityDataSerializers.BLOCK_POS);

    private int time;
    /** Only on the client: whoever comes for them. */
    @Nullable public Proctor puppet;

    public Taken(EntityType<? extends Taken> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Nullable
    public static Taken of(@Nullable Entity who) {
        return who != null && who.getVehicle() instanceof Taken t ? t : null;
    }

    public State state() { return State.values()[Mth.clamp(entityData.get(STATE), 0, 2)]; }
    public boolean masked() { return entityData.get(MASKED); }
    public Vec3 corner() { return Vec3.atLowerCornerOf(entityData.get(CORNER)); }
    /** Ticks since it began. Both sides count for themselves. */
    public float age(float partial) { return time + partial; }

    @Nullable
    public Player who() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /** Whether they are off their feet, for those who look at them. */
    public boolean lies() {
        return state() == State.DARK || state() == State.GAS && time >= (masked() ? DROP : FALL) || state() == State.WAKE && time < 40;
    }

    public static boolean can(ServerPlayer who) {
        return who.isAlive() && !who.isSpectator() && !who.isCreative() && !who.isPassenger() && !Down.is(who) && Down.held(who) == null;
    }

    /** asleep: they do not see it happen, and only wake up. */
    public static void take(ServerPlayer who, BlockPos corner, boolean masked, boolean asleep) {
        Taken t = new Taken(ModEntities.TAKEN.get(), who.level());
        t.moveTo(who.getX(), who.getY(), who.getZ(), who.getYRot(), 0);
        t.entityData.set(CORNER, corner);
        t.entityData.set(MASKED, masked);
        who.stopUsingItem();
        who.closeContainer();
        who.setSprinting(false);
        who.setShiftKeyDown(false); // or they would get off again at once
        who.level().addFreshEntity(t);
        if (!who.startRiding(t, true)) {
            t.discard();
            return;
        }
        if (asleep) t.enter(State.DARK);
        else t.sound(ModSounds.CELL_DOOR_STOP.get(), 2, 0.7f);
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        time = 0;
        if (state == State.DARK && who() instanceof ServerPlayer p) {
            Vec3 to = Trials.asleep(p);
            if (to == null) drop();
            else moveTo(to.x, to.y, to.z, Trials.faces(to), 0);
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key) && level().isClientSide) time = 0;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, 0);
        builder.define(MASKED, false);
        builder.define(CORNER, BlockPos.ZERO);
    }

    private void sound(SoundEvent sound, float loud, float pitch) {
        level().playSound(null, getX(), getY() + 1, getZ(), sound, SoundSource.PLAYERS, loud, pitch);
    }

    @Override
    public void tick() {
        super.tick();
        time++;
        Player p = who();
        if (p != null) {
            if (p.getForcedPose() != (lies() ? Pose.SLEEPING : null)) p.setForcedPose(lies() ? Pose.SLEEPING : null);
            p.resetFallDistance();
        }
        if (level().isClientSide) return;
        if (!(p instanceof ServerPlayer who) || !p.isAlive() || p.isSpectator()) {
            ejectPassengers();
            discard();
            return;
        }
        switch (state()) {
            case GAS -> {
                boolean m = masked();
                if (time == LIGHT) sound(ModSounds.SWITCH.get(), 1.2f, 0.8f);
                if (!m && (time == HISS + 30 || time == HISS + 52 || time == HISS + 74)) sound(ModSounds.FIT_COUGH.get(), 1, 1);
                if (m && time == GRAB) sound(ModSounds.GORE_GRAB.get(), 1.5f, 0.9f);
                if (m && time == NEEDLE) sound(ModSounds.TRIAL_NEEDLE.get(), 1.6f, 1);
                if (time == (m ? DROP : FALL) + 7) sound(ModSounds.ENDING_THUD.get(), 1, 1);
                if (time > FALL + 10 && time % 13 == 0) sound(ModSounds.PROCTOR_STEP.get(), 0.6f + (time - FALL) * 0.008f, 1);
                if (time == FALL + 40) sound(ModSounds.PROCTOR_BREATH.get(), 1.3f, 1);
                if (time >= GAS) enter(State.DARK);
            }
            case DARK -> {
                if (time == 6 || time == 40) sound(ModSounds.TRIAL_DRAG.get(), 1, 1);
                if (time == DRAGGED + 12) sound(ModSounds.TRIAL_LOCK.get(), 1.4f, 0.9f);
                if (time == DRAGGED + 22) sound(ModSounds.PROCTOR_BREATH.get(), 1, 0.9f);
                if (time >= DARK) enter(State.WAKE);
            }
            case WAKE -> {
                if (time == 8) sound(ModSounds.LOCKER_GASP.get(), 0.9f, 1);
                if (time >= WAKE) drop();
            }
        }
    }

    private void drop() {
        Player p = who();
        Prompts.cancel(this);
        ejectPassengers();
        discard();
        if (p == null || p.isRemoved()) return;
        p.setForcedPose(null);
        p.teleportTo(getX(), getY(), getZ());
        p.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    protected void removePassenger(Entity rider) {
        super.removePassenger(rider);
        if (rider instanceof Player p) p.setForcedPose(null);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        move.accept(rider, getX(), getY(), getZ());
        if (rider instanceof LivingEntity e && state() != State.GAS) e.yBodyRot = getYRot();
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return position();
    }

    @Override public boolean shouldRiderSit() { return false; }
    @Override protected boolean canAddPassenger(Entity rider) { return getPassengers().isEmpty(); }
    @Override public boolean isPickable() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    /** Whoever leaves the game in the middle of it wakes up there, or walks in again. */
    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Taken t = of(event.getEntity());
        if (t != null && !t.level().isClientSide) t.drop();
    }

    /** Nobody gets up from it by crouching, and nothing else happens to them meanwhile. */
    @SubscribeEvent
    static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Taken t && !t.level().isClientSide && !t.isRemoved() && event.getEntityMounting() instanceof ServerPlayer p && p.isAlive() && !p.isRemoved() && !p.hasDisconnected()
                && p.isShiftKeyDown()) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        if (of(event.getEntity()) != null && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onShoot(com.tacz.guns.api.event.common.GunShootEvent event) {
        if (of(event.getShooter()) != null) event.setCanceled(true);
    }
}
