package com.halcyon.entity;

import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Something that keeps somebody where they are: silk, or a table. Whoever lies in it has their head at -Z and their waist in the middle. */
public abstract class Bound extends Entity {
    private boolean lettingGo;

    protected Bound(EntityType<? extends Bound> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** On their back, and drawn that way by client/BoundRenderer.java. */
    public abstract boolean lying();

    /** They cannot simply get up. */
    protected abstract boolean holds();

    @Nullable
    public Player occupant() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Nullable
    public static Bound of(@Nullable Entity who) {
        return who != null && who.getVehicle() instanceof Bound b ? b : null;
    }

    /** A point given as left, up, forward, where forward is towards their feet. */
    public Vec3 out(double x, double y, double z) {
        return position().add(new Vec3(x, y, z).yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    /** Where their belly is. */
    public Vec3 belly() {
        return lying() ? out(0, 0.28, -0.32) : position().add(0, 1.05, 0);
    }

    @Override
    public void tick() {
        super.tick();
        Player p = occupant();
        if (p != null) p.setForcedPose(lying() ? Pose.SLEEPING : null);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (passenger instanceof Player p) p.setForcedPose(null);
    }

    /** Out of it, for something else to take them. */
    protected void letOff() {
        lettingGo = true;
        ejectPassengers();
        lettingGo = false;
    }

    /** They are free. Somewhere that they can stand. */
    protected void letGo() {
        Player p = occupant();
        letOff();
        if (p == null || level().isClientSide || !p.isAlive()) return;
        for (double[] to : new double[][] {{0, 0, 0}, {0.95, 0, 0}, {-0.95, 0, 0}, {0, 0, 1.5}, {0, 0, -1.5}}) for (double down : new double[] {0, -0.5, -0.9, -1}) {
            if (lying() && !(this instanceof Cocoon) && to[0] == 0 && to[2] == 0) continue;
            Vec3 at = out(to[0], down + 0.02, to[2]);
            if (!level().noCollision(p, net.minecraft.world.entity.EntityType.PLAYER.getDimensions().makeBoundingBox(at)) || level().noCollision(p, net.minecraft.world.entity.EntityType.PLAYER.getDimensions().makeBoundingBox(at.add(0, -0.15, 0)))) continue;
            p.teleportTo(at.x, at.y, at.z);
            return;
        }
        p.teleportTo(getX(), getY() + 0.05, getZ());
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        Vec3 at = lying() ? out(0, 0.24, -0.68) : position();
        move.accept(rider, at.x, at.y, at.z);
        if (lying() && rider instanceof LivingEntity e) e.yBodyRot = getYRot();
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    private int crouches;

    /** Whether whoever is down has let go. The game forgets that they crouch once a tick, and hears of it again a little later. */
    protected boolean givesUp(Player p) {
        if (p.isShiftKeyDown()) crouches = 6;
        return --crouches > 0 && tickCount > 40;
    }

    /** Called when whoever is in it leaves the game. */
    protected void left(Player p) {
        letGo();
        discard();
    }

    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Bound b && !b.level().isClientSide && !b.lettingGo && !com.halcyon.lift.Seat.moving && !b.isRemoved() && b.holds()
                && event.getEntityMounting() instanceof LivingEntity e && e.isAlive() && !e.isRemoved()) event.setCanceled(true);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Bound b = of(event.getEntity());
        if (b != null) b.left(event.getEntity());
    }

    /** Whoever cannot move is left alone by everything but what is in them. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        Surgery.knock(event.getEntity());
        Bound b = of(event.getEntity());
        if (b == null || !b.lying() || b instanceof Fallen || com.halcyon.hunt.Down.is(event.getEntity()) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || event.getSource() instanceof InnerHarm) return;
        if (event.getSource().is(DamageTypes.IN_WALL) || b.holds()) event.setCanceled(true);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
