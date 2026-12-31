package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModEntities;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import org.joml.Vector3f;

/**
 * Somewhere a player sits, and the short clip of them sitting down: they are walked the last step to it, turned, and lowered. It is not
 * drawn; the bench is a block of its own. While it is locked they stay put whatever they press, which is what a ride in the lift wants
 * and what a cutscene will want: {@link #sit} puts anyone anywhere, {@link #stand} lets them up again.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public class Seat extends Entity {
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> LOCKED = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SAT = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LEAVING = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.BOOLEAN);
    /** Ticks: the step to the seat, when the lowering starts, how long that takes, and how long getting up takes. */
    public static final int STEP = 10, LOWER_AT = 7, LOWER = 12, RISE = 9;
    /** How far below standing someone sits. */
    private static final double DROP = .3;
    /** While the lift carries them to its other car they are let off for a moment. */
    public static boolean moving;

    private int time, left, empty;

    public Seat(EntityType<? extends Seat> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /**
     * Sits someone down. "at" is where their feet would be if they stood where they are to sit, and "yaw" is the way they then face.
     * Locked, they cannot get up by themselves.
     */
    @Nullable
    public static Seat sit(ServerPlayer player, Vec3 at, float yaw, boolean locked) {
        if (player.isPassenger() || !player.isAlive() || player.isSpectator()) return null;
        Seat seat = new Seat(ModEntities.SEAT.get(), player.level());
        seat.moveTo(at.x, at.y, at.z, yaw, 0);
        seat.entityData.set(FROM, player.position().toVector3f());
        seat.entityData.set(LOCKED, locked);
        player.level().addFreshEntity(seat);
        if (player.startRiding(seat, true)) return seat;
        seat.discard();
        return null;
    }

    /** Lets them up: they rise, and are on their feet a moment later. */
    public static void stand(ServerPlayer player) {
        if (player.getVehicle() instanceof Seat seat) seat.entityData.set(LEAVING, true);
    }

    @Nullable
    public static Seat of(@Nullable Entity who) {
        return who != null && who.getVehicle() instanceof Seat seat ? seat : null;
    }

    public boolean locked() { return entityData.get(LOCKED); }

    public void lock(boolean locked) { entityData.set(LOCKED, locked); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FROM, new Vector3f());
        builder.define(LOCKED, false);
        builder.define(SAT, false);
        builder.define(LEAVING, false);
    }

    @Override
    public void tick() {
        super.tick();
        time++;
        if (entityData.get(LEAVING)) left++;
        if (level().isClientSide) return;
        if (time > STEP + LOWER && !entityData.get(SAT)) entityData.set(SAT, true);
        empty = getPassengers().isEmpty() ? empty + 1 : 0;
        if (empty > 5 || left > RISE) {
            lock(false);
            ejectPassengers();
            discard();
        }
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** From 0, on their feet, to 1, sat down. */
    public float down(float partial) {
        if (entityData.get(LEAVING)) return 1 - ease((left + partial) / RISE);
        return entityData.get(SAT) ? 1 : ease((time + partial - LOWER_AT) / LOWER);
    }

    private float there(float partial) {
        return entityData.get(SAT) || entityData.get(LEAVING) ? 1 : ease((time + partial) / STEP);
    }

    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction move) {
        float there = there(1), down = down(1);
        Vector3f from = entityData.get(FROM);
        move.accept(rider, Mth.lerp(there, from.x, getX()), getY() - DROP * down, Mth.lerp(there, from.z, getZ()));
        if (rider instanceof LivingEntity living) turn(living, there);
    }

    private void turn(LivingEntity rider, float there) {
        float body = Mth.rotLerp(there, rider.yBodyRot, getYRot());
        rider.yBodyRot = body;
        float head = Mth.clamp(Mth.wrapDegrees(rider.getYRot() - getYRot()), -105, 105); // they can look about, not behind them
        if (there >= 1) {
            rider.yRotO += getYRot() + head - rider.getYRot();
            rider.setYRot(getYRot() + head);
            rider.setYHeadRot(rider.getYRot());
        }
    }

    @Override
    public void onPassengerTurned(Entity rider) {
        if (rider instanceof LivingEntity living) turn(living, there(1));
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(.6); // on their feet in front of it, if there is room
        net.minecraft.core.BlockPos to = net.minecraft.core.BlockPos.containing(position().add(ahead).add(0, .5, 0));
        return level().getBlockState(to).getCollisionShape(level(), to).isEmpty() ? position().add(ahead) : position();
    }

    @Override
    protected boolean canAddPassenger(Entity rider) { return getPassengers().isEmpty(); }

    @Override
    public boolean isPickable() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(LOCKED, tag.getBoolean("Locked"));
        entityData.set(SAT, tag.getBoolean("Sat"));
        entityData.set(FROM, new Vector3f(tag.getFloat("FromX"), 0, tag.getFloat("FromZ")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Locked", locked());
        tag.putBoolean("Sat", entityData.get(SAT));
        tag.putFloat("FromX", entityData.get(FROM).x);
        tag.putFloat("FromZ", entityData.get(FROM).z);
    }

    @SubscribeEvent
    static void onMount(EntityMountEvent event) {
        if (!event.isDismounting() || moving || !(event.getEntityBeingMounted() instanceof Seat seat) || seat.isRemoved() || event.getLevel().isClientSide) return;
        if (!(event.getEntityMounting() instanceof ServerPlayer player) || !player.isAlive() || player.hasDisconnected()) return;
        if (seat.locked()) event.setCanceled(true);
        else if (!seat.entityData.get(LEAVING)) { // getting up is a clip as well
            seat.entityData.set(LEAVING, true);
            event.setCanceled(true);
        }
    }

    /** The seats in a box, for the lift to lock and unlock. */
    static java.util.List<Seat> in(ServerLevel level, net.minecraft.world.phys.AABB box) {
        return level.getEntitiesOfClass(Seat.class, box.inflate(1));
    }
}
