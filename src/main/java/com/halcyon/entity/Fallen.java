package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.hunt.Down;
import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prompts;
import com.halcyon.limb.Arms;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Somebody who is down, see hunt/Down.java: on their back on the floor, dragged along it by a friend who walks backwards with both hands under their arms, or over that friend's shoulder.
 * Used, they are dragged. Used by somebody who crouches, they are lifted. Whoever has hold of them lets go by crouching, by being hit,
 * or by using a table that somebody can be patched up on. By themselves they can only push themselves along with their heels.
 */
public class Fallen extends Bound {
    /** How much slower whoever holds them walks, dragging and carrying. */
    private static final double DRAGGING = 0.52, CARRYING = 0.34;
    /** From the one who pulls to the middle of the one who is pulled, and how fast the two of them can turn, in degrees a tick. */
    private static final double REACH = 1.05;
    private static final float PIVOT = 3.2f;
    private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(Fallen.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LIFTED = SynchedEntityData.defineId(Fallen.class, EntityDataSerializers.BOOLEAN);

    /** 0: down, and bleeding. 1: only asleep. 2: on a table, strapped down. */
    private static final EntityDataAccessor<Integer> DRUGGED = SynchedEntityData.defineId(Fallen.class, EntityDataSerializers.INT);
    /** How long somebody stays strapped down. */
    private static final int STRAPPED = 20 * 75;

    /** Ticks until they wake up, or are let go. */
    private int drug;
    private float left = -1;
    private boolean crouched;
    private double fall, trail;
    private int struck, told;
    private Vec3 last = Vec3.ZERO;
    /** On the client: where it is going, and for how much longer. */
    private int steps;
    /** Who had hold of them when a lift took both of them to another floor, and how. */
    @Nullable private UUID before, by;
    private boolean wasLifted;
    private double toX, toY, toZ;
    private float toYaw;

    public Fallen(EntityType<? extends Fallen> type, Level level) {
        super(type, level);
        noPhysics = false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(HOLDER, 0);
        builder.define(LIFTED, false);
        builder.define(DRUGGED, 0);
    }

    /** Whoever has hold of them. */
    @Nullable
    public Player holder() {
        return entityData.get(HOLDER) != 0 && level().getEntity(entityData.get(HOLDER)) instanceof Player p ? p : null;
    }

    /** Over a shoulder, and not only by the arms. */
    public boolean lifted() {
        return entityData.get(LIFTED) && holder() != null;
    }

    /** Held up by the armpits, with only their heels on the floor. */
    public boolean dragged() {
        return !entityData.get(LIFTED) && holder() != null;
    }

    @Override public boolean lying() { return true; }
    @Override protected boolean holds() { return asleep() || occupant() != null && occupant().isShiftKeyDown(); }
    @Override public float maxUpStep() { return 1.1f; }
    @Override protected double getDefaultGravity() { return 0.08; }

    /** Puts somebody down where they are, or at a place. */
    @Nullable
    public static Fallen lay(ServerPlayer who, @Nullable Vec3 at) {
        Fallen f = ModEntities.FALLEN.get().create(who.serverLevel());
        if (f == null) return null;
        if (at == null) at = who.position();
        f.moveTo(at.x, at.y, at.z, who.getYRot(), 0);
        f.last = at;
        if (who.getVehicle() instanceof Bound b) b.letOff();
        who.stopRiding();
        who.serverLevel().addFreshEntity(f);
        who.startRiding(f, true);
        return f;
    }

    public static void voice(Entity from, SoundEvent sound, float volume, float pitch) {
        Ending.voice(from, sound, volume, pitch);
    }

    // ------------------------------------------------------------------ asleep, and not hurt at all: the mad surgeon's, see surgeon/Dose.java

    public boolean asleep() { return entityData.get(DRUGGED) != 0; }
    public boolean strapped() { return entityData.get(DRUGGED) == 2; }

    public static boolean asleep(@Nullable Entity who) {
        return who != null && who.getVehicle() instanceof Fallen f && f.asleep();
    }

    /** Somebody goes down where they stand. Whoever is down already, or in the grip of something, stays as they are. */
    public static void sedate(ServerPlayer who, int ticks) {
        if (who.getVehicle() instanceof Fallen f && f.asleep()) {
            f.drug = Math.max(f.drug, ticks);
            return;
        }
        if (Down.is(who) || who.getVehicle() instanceof LivingEntity || who.getVehicle() instanceof Bound || !Prompts.calm(who)) return;
        Fallen held = Down.held(who);
        if (held != null) held.release();
        com.halcyon.entity.Hideout.leave(who);
        com.halcyon.infection.Fits.stop(who);
        who.stopUsingItem();
        Fallen f = lay(who, null);
        if (f == null) return;
        f.drug = ticks;
        f.entityData.set(DRUGGED, 1);
        who.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, ticks, 0, false, false));
        voice(who, ModSounds.ENDING_BREATH.get(), 1.4f, 0.9f);
        f.playSound(ModSounds.GORE_DROP.get(), 0.8f, 0.9f);
    }

    /** On a table, and wide awake. */
    void strap(Vec3 at, float yaw) {
        if (!(occupant() instanceof ServerPlayer on)) return;
        release();
        entityData.set(DRUGGED, 2);
        drug = STRAPPED;
        noPhysics = true;
        moveTo(at.x, at.y, at.z, yaw, 0);
        last = at;
        on.removeEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
        playSound(ModSounds.SURGEON_STRAP.get(), 1.2f, 1);
        com.halcyon.surgeon.Tools.scream(on, 1.8f);
    }

    /** On their feet again. */
    public void wake() {
        if (occupant() instanceof ServerPlayer on) on.removeEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
        release();
        entityData.set(DRUGGED, 0);
        letGo();
        discard();
    }

    private void sleep(ServerPlayer on) {
        if (--drug <= 0) {
            wake();
            return;
        }
        if (strapped()) {
            if (drug % 90 == 0) voice(on, ModSounds.ENDING_SQUEEZED.get(), 1.2f, 1.05f);
            return;
        }
        held();
        if (holder() instanceof ServerPlayer by) {
            if (lifted()) {
                setPos(by.position());
                setYRot(by.yBodyRot + 180);
            } else pull(by);
        } else {
            fall = onGround() ? 0 : Math.max(-2, fall - 0.08);
            move(MoverType.SELF, new Vec3(0, isInWater() ? 0.05 : fall - 0.04, 0));
        }
        if (drug % 80 == 0) voice(on, ModSounds.ENDING_BREATH.get(), 0.6f, 0.8f);
    }

    // ------------------------------------------------------------------ taking hold, and letting go

    @Override
    public boolean isPickable() {
        return occupant() != null && holder() == null;
    }

    /** They are longer than what they lie in is wide. */
    @Override
    public float getPickRadius() {
        return 0.45f;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player == occupant() || holder() != null || Down.is(player) || asleep(player) || com.halcyon.surgeon.Tools.held(player)) return InteractionResult.PASS;
        if (hand == InteractionHand.MAIN_HAND && level().isClientSide && com.halcyon.infection.AdrenalineItem.ready(player.getMainHandItem()) && !player.isShiftKeyDown()) return InteractionResult.PASS;
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer who) {
            ItemStack with = who.getMainHandItem();
            if (com.halcyon.infection.AdrenalineItem.ready(with) && !who.isShiftKeyDown()) return InteractionResult.PASS; // then the hand does it
            if (with.is(ModItems.TRAUMA_KIT.get()) && !who.isShiftKeyDown() && !asleep()) here(who, with);
            else take(who, who.isShiftKeyDown());
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private boolean fit(ServerPlayer who) {
        return Down.up(who) && !who.isPassenger() && who.getForcedPose() == null && !Prompts.frozen(who) && who.level() == level() && (lifted() || who.distanceToSqr(this) < 4.5 * 4.5);
    }

    public boolean take(ServerPlayer who, boolean lift) {
        if (holder() != null || Down.held(who) != null || !fit(who) || !(occupant() instanceof ServerPlayer on)) return false;
        if (com.halcyon.deco.Crawl.flat(who) || Arms.lost(who)) lift = false; // no room for it, or no arm
        who.stopUsingItem();
        who.setSprinting(false);
        if (strapped()) { // off the table, and under again
            entityData.set(DRUGGED, 1);
            drug = Math.min(drug, 20 * 20);
            noPhysics = false;
        }
        entityData.set(LIFTED, lift);
        entityData.set(HOLDER, who.getId());
        by = who.getUUID();
        who.setData(ModAttachments.HOLDING, getId());
        Down.burden(who, lift ? CARRYING : DRAGGING);
        crouched = who.isShiftKeyDown();
        fall = 0;
        noPhysics = lift;
        voice(on, ModSounds.ENDING_SQUEEZED.get(), 1.5f, 1.05f);
        playSound(ModSounds.GORE_STRETCH.get(), 0.7f, 0.8f);
        return true;
    }

    /** Down on the floor, just in front of whoever had them if that is where there is room. */
    public void release() {
        Player who = holder();
        boolean was = entityData.get(LIFTED);
        entityData.set(HOLDER, 0);
        by = null;
        entityData.set(LIFTED, false);
        noPhysics = false;
        if (who == null) return;
        who.setData(ModAttachments.HOLDING, 0);
        Down.burden(who, 0);
        if (!was) return;
        Vec3 ahead = Vec3.directionFromRotation(0, who.getYRot());
        setYRot(who.getYRot() + 90);
        setPos(who.position().add(0, 0.1, 0));
        move(MoverType.SELF, ahead.scale(0.7));
        playSound(ModSounds.GORE_DROP.get(), 0.7f, 1.1f);
    }

    /** With what is in a trauma kit, on the floor. Worse than on a table, and it can be done anywhere. */
    private void here(ServerPlayer who, ItemStack kit) {
        if (!onGround()) return;
        kit.consume(1, who);
        operate(position(), getYRot(), Surgery.Kind.FLOOR, who);
    }

    /** From whatever holds them now to where they are patched up. */
    public void operate(Vec3 at, float yaw, Surgery.Kind kind, @Nullable ServerPlayer hands) {
        if (!(occupant() instanceof ServerPlayer on)) return;
        store(on);
        release();
        letOff();
        discard();
        Surgery.lieDown(on, at, yaw, kind, hands);
    }

    // ------------------------------------------------------------------ the blood

    private void store(ServerPlayer on) {
        if (left >= 0) on.setData(ModAttachments.BLEEDING, Math.max(1, Math.round(left)));
    }

    /** Whatever it was, it only opens them further. */
    public void hit(ServerPlayer on, float amount) {
        if (amount <= 0 || tickCount - struck < 10) return;
        struck = tickCount;
        left -= Math.min(200, 10 + amount * 25);
        Blood.hit(on, position().add(0, 0.3, 0), new Vec3(0, 0.5, 0), Math.min(12, 2 + amount), Blood.Style.CUT);
        PacketDistributor.sendToPlayer(on, new GorePayload(0.2f));
        if (tickCount > 40) voice(on, ModSounds.ENDING_SQUEEZED.get(), 1.6f, 1.1f);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            client();
            return;
        }
        if (asleep() && Down.is(occupant())) { // now it is more than sleep
            entityData.set(DRUGGED, 0);
            noPhysics = false;
        }
        if (!(occupant() instanceof ServerPlayer on) || !on.isAlive() || !Down.is(on) && !asleep()) {
            Player was = occupant();
            release();
            if (was != null) letGo();
            discard();
            return;
        }
        if (!asleep() && left < 0) left = on.getData(ModAttachments.BLEEDING);
        if (before != null) {
            if (holder() != null || tickCount > 60) before = null;
            else if (level().getPlayerByUUID(before) instanceof ServerPlayer by && take(by, wasLifted)) before = null;
        }
        if (asleep()) {
            sleep(on);
            return;
        }
        held();
        float rate = 1;
        if (holder() instanceof ServerPlayer by) {
            if (lifted()) {
                setPos(by.position());
                setYRot(by.yBodyRot + 180);
                rate = 0.9f;
            } else if (pull(by)) rate = 1.25f;
        } else {
            Vec3 way = push(on);
            fall = onGround() ? 0 : Math.max(-2, fall - 0.08);
            if (isInWater()) fall = Math.max(fall, -0.05);
            move(MoverType.SELF, way.add(0, fall - 0.04, 0));
            if (way != Vec3.ZERO) rate = 1.5f;
        }
        if (!Down.hope(on, 400)) rate = 3; // there is nobody left who could come
        if (givesUp(on)) rate = 15; // they let go
        if (Showing.has(on)) rate = 0; // nobody can come just now
        left -= rate;
        if (tickCount % 10 == 0) store(on);
        on.setHealth(Math.min(on.getHealth(), 1));
        if (left <= 0) {
            release();
            Vec3 at = position();
            letOff();
            on.setPos(at);
            discard();
            Down.die(on);
            return;
        }
        bleed(on);
    }

    /** Whether whoever has hold of them still has. */
    private void held() {
        if (entityData.get(HOLDER) != 0) {
            ServerPlayer by = holder() instanceof ServerPlayer p ? p : null;
            if (by == null || !fit(by) || by.isShiftKeyDown() && !crouched) release();
            else {
                if (!by.isShiftKeyDown()) crouched = false;
                by.setSprinting(false);
            }
        }
    }

    /** Always in front of whoever pulls, who can only turn as fast as the two of them can. */
    private boolean pull(ServerPlayer by) {
        Vec3 from = position().subtract(by.position());
        float way = from.horizontalDistance() < 0.2 ? getYRot() : (float) (Mth.atan2(from.z, from.x) * Mth.RAD_TO_DEG) - 90;
        way = Mth.approachDegrees(way, by.getYRot(), PIVOT);
        setYRot(Mth.approachDegrees(getYRot(), way, 14));
        Vec3 step = by.position().add(Vec3.directionFromRotation(0, way).scale(REACH)).subtract(position()).multiply(1, 0, 1);
        if (step.length() > 0.6) step = step.normalize().scale(0.6);
        fall = onGround() ? 0 : Math.max(-2, fall - 0.08);
        double higher = by.getY() - getY(), up = higher > 0.6 && horizontalCollision ? 0.25 : fall - 0.04;
        if (isInWater()) up = Mth.clamp(higher * 0.3, -0.2, 0.2);
        move(MoverType.SELF, step.add(0, up, 0));
        return step.horizontalDistance() > 0.02;
    }

    /** What they can still do by themselves: a hand's breadth at a time. */
    private Vec3 push(ServerPlayer on) {
        if (Math.abs(on.zza) < 0.1f || on.isShiftKeyDown()) return Vec3.ZERO;
        setYRot(Mth.approachDegrees(getYRot(), on.getYRot(), 2.5f));
        double shove = Math.max(0, Mth.sin(tickCount * 0.22f));
        return Vec3.directionFromRotation(0, getYRot()).scale(Math.signum(on.zza) * 0.045 * shove);
    }

    /** What they leave behind on the floor, and who comes to see where it leads. */
    private void bleed(ServerPlayer on) {
        ServerLevel server = (ServerLevel) level();
        double gone = position().subtract(last).horizontalDistance();
        last = position();
        if (gone < 3) trail += gone;
        boolean up = lifted();
        if (trail > (up ? 2.2 : 0.55)) {
            trail = 0;
            Blood.burst(server, up ? position().add(0, 1.1, 0) : out(0, 0.12, -0.2), new Vec3(random.nextGaussian() * 0.04, -0.2, random.nextGaussian() * 0.04), up ? 2.5f : 4, Blood.Kind.RED);
            if (!up && random.nextInt(3) == 0) playSound(ModSounds.ENDING_SQUELCH.get(), 0.35f, 0.75f);
            told++;
        }
        if (tickCount % 60 == 0) {
            if (told > 0) {
                Player to = holder();
                if (to == null) for (Player p : server.players()) if (p != on && Down.up(p) && p.distanceToSqr(this) < 144 && (to == null || p.distanceToSqr(this) < to.distanceToSqr(this))) to = p;
                Noise.emit(server, position(), up ? 14 : 24, to);
            }
            told = 0;
        }
        if (tickCount % 110 == 70) voice(on, tickCount % 220 == 70 ? ModSounds.ENDING_BREATH.get() : ModSounds.ENDING_SQUEEZED.get(), 1.1f, 0.85f);
    }

    // ------------------------------------------------------------------ where it is drawn

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        toX = x;
        toY = y;
        toZ = z;
        toYaw = yaw;
        this.steps = 3;
    }

    private void client() {
        if (lifted()) { // with them, and not after them
            Player by = holder();
            steps = 0;
            setPos(by.position());
            setYRot(by.yBodyRot + 180);
            return;
        }
        if (steps <= 0) return;
        setPos(getX() + (toX - getX()) / steps, getY() + (toY - getY()) / steps, getZ() + (toZ - getZ()) / steps);
        setYRot(getYRot() + Mth.wrapDegrees(toYaw - getYRot()) / steps);
        steps--;
    }

    /** Head down behind a friend's back, or on the floor. */
    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        if (!lifted()) {
            super.positionRider(rider, move);
            if (dragged()) {
                Vec3 at = out(0, 0.80, -0.66);
                move.accept(rider, at.x, at.y, at.z);
            }
            return;
        }
        Player by = holder();
        Vec3 at = by.position().add(new Vec3(0.24, 0.80, -0.62).yRot(-by.yBodyRot * Mth.DEG_TO_RAD));
        move.accept(rider, at.x, at.y, at.z);
        if (rider instanceof LivingEntity e) e.yBodyRot = by.yBodyRot;
    }

    /** They have left the game. They go on when they are back. */
    @Override
    protected void left(Player p) {
        if (p instanceof ServerPlayer on) store(on);
        release();
        super.left(p);
    }

    /** They are never saved with a world, but it is how a lift takes them along. */
    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (asleep()) tag.putInt("Drug", drug);
        if (by == null) return; // the holder may be on the other floor already
        tag.putUUID("Holder", by);
        tag.putBoolean("Lifted", entityData.get(LIFTED));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        drug = tag.getInt("Drug");
        entityData.set(DRUGGED, drug > 0 ? 1 : 0);
        if (!tag.hasUUID("Holder")) return;
        before = tag.getUUID("Holder");
        wasLifted = tag.getBoolean("Lifted");
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && holder() != null) release();
        super.remove(reason);
    }
}
