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
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.joml.Vector3f;

/**
 * Somewhere a player sits, and the short clip of them sitting down: they are walked the last step to it, turned, and lowered. It is not
 * drawn; the bench is a block of its own. While it is locked they stay put whatever they press, which is what a ride in the lift wants
 * and what a cutscene will want: {@link #sit} puts anyone anywhere, {@link #stand} lets them up again. Whoever locks it has to go on saying so, see {@link #lock}.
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

    /** For how long it stays locked when nobody says so again, in ticks: nobody is kept by a ride that is no more. */
    private static final int LEASE = 100;

    private int time, left, empty, kept;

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

    public void lock(boolean locked) {
        entityData.set(LOCKED, locked);
        kept = 0;
    }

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
        if (locked() && ++kept > LEASE) {
            Halcyon.LOGGER.info("SEAT at {} was forgotten and lets go", position());
            lock(false);
            entityData.set(LEAVING, true);
        }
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

    /** The one sitting here presses what gets people off things. See mixin/PlayerMixin.java: only that can be refused, so that a /tp, another world or a creature still gets them off. */
    public void asked() {
        if (!locked()) entityData.set(LEAVING, true); // getting up is a clip as well
    }

    /** They leave the game: on their feet, so that the seat is not saved with them. */
    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Seat seat = of(event.getEntity());
        if (seat == null) return;
        event.getEntity().stopRiding();
        seat.discard();
    }

    /**
     * Seats used to be saved with people, and one that was teleported off a ride was still tied to it in another world: the game then had them where the seat was,
     * however often they came back. Whoever still has one is let off. If it was on no bench, nobody knows any more where they were, and they wake up where they would after a death.
     */
    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Seat seat = of(event.getEntity());
        if (seat == null || !(event.getEntity() instanceof ServerPlayer player)) return;
        boolean bench = seat.level().getBlockState(net.minecraft.core.BlockPos.containing(seat.position().add(0, .1, 0))).getBlock() instanceof LiftSeat;
        player.stopRiding();
        seat.discard();
        Halcyon.LOGGER.info("SEAT {} came back tied to one at {}, {}", player.getScoreboardName(), seat.position(), bench ? "and gets up" : "which is nowhere: they go to where they sleep");
        if (bench) return;
        var home = player.findRespawnPositionAndUseSpawnBlock(true, net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
        player.teleportTo(home.newLevel(), home.pos().x, home.pos().y, home.pos().z, home.yRot(), home.xRot());
    }
}
