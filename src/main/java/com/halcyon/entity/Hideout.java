package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.deco.Prop;
import com.halcyon.deco.Storage;
import com.halcyon.deco.StorageEntity;
import com.halcyon.facility.Director;
import com.halcyon.facility.Lodgings;
import com.halcyon.hunt.Down;
import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Stamina;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.network.HidePayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Vector3f;

/**
 * Somebody who hides in a locker. They ride this, which stands on the floor of it, so they stay where they are and everyone near knows. With the door
 * shut nothing hunts them, unless it saw them get in. What comes past stops to sniff at the door, and then they have to hold their breath: heard, they
 * are torn out. Nothing on the screen says how much breath is left; client/HideView.java shows it as it feels.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public class Hideout extends Entity {
    public enum State { IN, SHUT, OUT, TORN }

    /** Ticks: getting in, how long the door stands open for it, getting out, and being torn out. */
    public static final int IN = 26, DOOR = 17, OUT = 14, TORN = 9;
    /** The floor of a locker. */
    public static final double FLOOR = 0.08;
    /** Seconds a breath lasts: with nothing left in the legs, how much more after a rest, and after running it all out. */
    private static final float LEAST = 3.5f, MORE = 5.5f, WINDED = 2.5f;
    /** Ticks something sniffs before it can hear them breathe, how long it then has to hear them for, and how long nothing else stops there. */
    private static final int GRACE = 30, HEARD = 25, AGAIN = 400;
    /** How near the front of the door it has to come to stop there. */
    private static final double NEAR = 2.6;
    /** Ticks until somebody who has got in with a Lodger can hear it, and until it takes them. */
    private static final int COMPANY = 30, TAKEN = 78;

    private static final ResourceLocation HURRY = Halcyon.id("hurry");

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Hideout.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(Hideout.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> HOLDS = SynchedEntityData.defineId(Hideout.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> VISITED = SynchedEntityData.defineId(Hideout.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> LUNGS = SynchedEntityData.defineId(Hideout.class, EntityDataSerializers.FLOAT);

    private int time, choke, rest = 40, sniffed, sniffs, heard, knocked;
    private float lungs = 1, lasts = 1;
    private boolean wants;
    @Nullable private Prowler visitor;
    /** Whatever saw them get in. */
    private final List<Mob> knows = new ArrayList<>();
    @Nullable private Mob tearer;
    private int comes;

    public Hideout(EntityType<? extends Hideout> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    // ------------------------------------------------------------------ who, and where

    @Nullable
    public static Hideout of(@Nullable Entity who) {
        return who != null && who.getVehicle() instanceof Hideout h ? h : null;
    }

    /** Behind a shut door, where nothing sees them. */
    public static boolean hides(@Nullable Entity who) {
        Hideout h = of(who);
        return h != null && h.shut();
    }

    /** Nothing is to be heard of them, as long as they can keep it up. */
    public static boolean holds(@Nullable Entity who) {
        Hideout h = of(who);
        return h != null && h.holding();
    }

    public State state() {
        return State.values()[Mth.clamp(entityData.get(STATE), 0, 3)];
    }

    /** Ticks since it began. Both sides count for themselves. */
    public float age(float partial) {
        return time + partial;
    }

    public boolean holding() {
        return entityData.get(HOLDS);
    }

    /** Whether something is at the door. */
    public boolean visited() {
        return entityData.get(VISITED);
    }

    /** What is left of a breath, 0 to 1. */
    public float lungs() {
        return entityData.get(LUNGS);
    }

    private boolean shut() {
        StorageEntity box = box();
        return state() == State.SHUT && box != null && !box.standsOpen();
    }

    @Nullable
    public Player who() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Nullable
    public StorageEntity box() {
        return level().getBlockEntity(blockPosition()) instanceof StorageEntity s && s.kind() == Storage.Kind.LOCKER ? s : null;
    }

    /** A point given from the middle of the block's floor: x to the left of whoever looks out, z out of the door. */
    public Vec3 place(double x, double y, double z) {
        return position().add(new Vec3(x, y - FLOOR, z).yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        time = 0;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key) && level().isClientSide) time = 0;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, 0);
        builder.define(FROM, new Vector3f());
        builder.define(HOLDS, false);
        builder.define(VISITED, false);
        builder.define(LUNGS, 1f);
    }

    // ------------------------------------------------------------------ in and out

    /** Whether that is a locker, and they stand before its door. Asked by both sides. */
    public static boolean before(Player who, BlockPos pos) {
        StorageEntity box = Lodgings.at(who.level(), pos);
        if (box == null || box.busy()) return false;
        Direction out = box.getBlockState().getValue(Prop.FACING);
        Vec3 to = who.position().subtract(Vec3.atBottomCenterOf(box.getBlockPos()));
        double ahead = to.x * out.getStepX() + to.z * out.getStepZ(), aside = Math.abs(to.x * out.getStepZ()) + Math.abs(to.z * out.getStepX());
        return ahead > 0.5 && ahead < 4.4 && aside < 2 && Math.abs(to.y) < 1.3;
    }

    private static boolean can(ServerPlayer who) {
        return who.isAlive() && !who.isSpectator() && !who.isPassenger() && !who.isSleeping() && who.getForcedPose() == null && !Down.is(who) && Down.held(who) == null && Prompts.calm(who);
    }

    /** Into it, if they can. */
    public static void climb(ServerPlayer who, BlockPos pos) {
        if (!can(who) || !before(who, pos) || !who.canInteractWithBlock(pos, 1)) return;
        StorageEntity box = Lodgings.at(who.level(), pos);
        if (box.hider() != null) { // somebody is in there already
            Lodgings.rap(who.serverLevel(), box);
            return;
        }
        Hideout h = new Hideout(ModEntities.HIDEOUT.get(), who.level());
        Vec3 at = Vec3.atBottomCenterOf(box.getBlockPos());
        h.moveTo(at.x, at.y + FLOOR, at.z, box.getBlockState().getValue(Prop.FACING).toYRot(), 0);
        h.entityData.set(FROM, who.position().toVector3f());
        who.stopUsingItem();
        who.closeContainer();
        who.setSprinting(false);
        boolean soft = who.isShiftKeyDown();
        who.setShiftKeyDown(false); // or they would get off again at once
        who.level().addFreshEntity(h);
        if (!who.startRiding(h, true)) {
            h.discard();
            return;
        }
        box.hider(h);
        h.sound(ModSounds.LOCKER_OPEN.get(), soft ? 0.25f : 0.55f, 1);
        if (!soft) Noise.emit(who.serverLevel(), who.position(), 6, who);
    }

    /** Out of it now, for whatever else has to happen to them. */
    public static void leave(@Nullable Entity who) {
        Hideout h = of(who);
        if (h != null && !h.level().isClientSide) h.drop(h.outside(who, false));
    }

    private void drop(Vec3 to) {
        Player p = who();
        Prompts.cancel(this);
        letGo();
        ejectPassengers();
        discard();
        if (p == null || p.isRemoved()) return;
        p.teleportTo(to.x, to.y, to.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
    }

    /** Where they stand when they come out: in front of it, or beside that if something is there. */
    private Vec3 outside(Entity who, boolean aside) {
        double[][] places = aside ? new double[][] {{0.95, 0.95}, {-0.95, 0.95}, {0, 0.95}} : new double[][] {{0, 0.95}, {0, 0.82}, {0.6, 0.9}, {-0.6, 0.9}};
        for (double[] p : places) {
            Vec3 at = place(p[0], 0.01, p[1]);
            if (level().noCollision(who, who.getDimensions(Pose.STANDING).makeBoundingBox(at).deflate(0.01))) return at;
        }
        return new Vec3(entityData.get(FROM));
    }

    public static void on(HidePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer who)) return;
            if (payload.what() == HidePayload.What.IN) {
                climb(who, payload.at());
                return;
            }
            Hideout h = of(who);
            if (h == null) return;
            switch (payload.what()) {
                case OUT -> { if (h.state() == State.SHUT) h.comeOut(); }
                case KNOCK -> h.knock(who);
                case HOLD -> h.wants = true;
                case BREATHE -> h.wants = false;
                default -> {}
            }
        });
    }

    private void comeOut() {
        Prompts.cancel(this);
        letGo();
        entityData.set(HOLDS, false);
        enter(State.OUT);
        sound(ModSounds.LOCKER_OPEN.get(), 0.55f, 1);
        if (who() instanceof ServerPlayer p) Noise.emit(p.serverLevel(), p.position(), 6, p);
    }

    /** With the flat of a hand against the inside of the door. A Lodger does it as well. */
    private void knock(ServerPlayer who) {
        if (state() != State.SHUT || tickCount < knocked) return;
        knocked = tickCount + 7;
        StorageEntity box = box();
        if (box != null) box.jolt();
        sound(ModSounds.LODGER_ANSWER.get(), 1, 1);
        Noise.emit(who.serverLevel(), who.position(), 8, who);
    }

    private void sound(SoundEvent sound, float loud, float pitch) {
        level().playSound(null, getX(), getY() + 1.4, getZ(), sound, SoundSource.PLAYERS, loud, pitch * (0.95f + random.nextFloat() * 0.1f));
    }

    // ------------------------------------------------------------------ in there

    @Override
    public void tick() {
        super.tick();
        time++;
        StorageEntity box = box();
        if (box != null && !isRemoved()) box.hider(this);
        if (level().isClientSide) {
            if (box != null && switch (state()) {
                case IN -> time < DOOR;
                case SHUT -> false;
                case OUT -> time < OUT + 4;
                case TORN -> true;
            }) box.ease(state() == State.TORN ? 0.5f : 0.15f);
            return;
        }
        if (!(who() instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || Down.is(p)) {
            Prompts.cancel(this);
            letGo();
            ejectPassengers();
            discard();
            return;
        }
        if (box == null) { // somebody has taken it away
            drop(outside(p, false));
            return;
        }
        p.resetFallDistance();
        switch (state()) {
            case IN -> {
                if (time == DOOR) sound(ModSounds.LOCKER_CLOSE.get(), 0.45f, 1);
                if (time <= 12 && time % 3 == 0) saw(p); // after that the metal is in between
                if (time < IN) return;
                for (Mob m : knows) {
                    if (m.getTarget() == p) m.setTarget(null);
                    if (m instanceof Prowler w) w.forget();
                }
                enter(State.SHUT);
                comes = tickCount + 12;
                if (CHECKING) Halcyon.LOGGER.info("CHECK hideout shut, seen by {}", knows.size());
            }
            case SHUT -> {
                breathe(p, box);
                if (box.lodged() && !box.busy() && company(p, box)) return;
                if (!chased() && state() == State.SHUT) sniff(p, box);
            }
            case OUT -> { if (time >= OUT) drop(outside(p, false)); }
            case TORN -> { if (time >= TORN) torn(p); }
        }
    }

    private static final boolean CHECKING = System.getProperty("halcyon.shots") != null;

    private void breathe(ServerPlayer p, StorageEntity box) {
        boolean was = holding();
        if (choke > 0) choke--;
        boolean now = wants && choke == 0;
        if (now && !was) lasts = Stamina.winded(p) ? WINDED : LEAST + MORE * Stamina.get(p);
        if (now) {
            lungs -= 1 / (20 * lasts);
            Stamina.steal(p, 0); // nobody gets their breath back by holding it
            if (lungs <= 0) {
                lungs = 0;
                choke = 50;
                now = false;
                sound(ModSounds.LOCKER_GASP.get(), 1, 1);
                if (CHECKING) Halcyon.LOGGER.info("CHECK hideout gasp after {} s", String.format("%.1f", lasts));
                entityData.set(HOLDS, false);
                Noise.emit(p.serverLevel(), p.position(), 9, p);
            }
        } else lungs = Math.min(1, lungs + 1 / 110f);
        if (state() != State.SHUT) return;
        if (now != was) entityData.set(HOLDS, now);
        float shown = Math.round(lungs * 40) / 40f;
        if (shown != entityData.get(LUNGS)) entityData.set(LUNGS, shown);
        if (!now && time % 60 == 20) { // whoever stands before it can see and hear that there is somebody
            box.puffs();
            level().playSound(p, getX(), getY() + 1.4, getZ(), ModSounds.LOCKER_BREATH.get(), SoundSource.PLAYERS, 0.35f, 0.95f + random.nextFloat() * 0.1f);
        }
        if (p.getData(ModAttachments.SHINING) && time % 20 == 0) noise(6); // light comes out of the slits as well
    }

    /** They are not alone in there. True once it has them. */
    private boolean company(ServerPlayer p, StorageEntity box) {
        if (time == COMPANY || time == COMPANY + 26) level().playSound(null, getX(), getY() + 1.7, getZ(), ModSounds.LODGER_BREATH.get(), SoundSource.HOSTILE, 1.3f, 0.95f);
        if (time < TAKEN || Infection.immune(p)) return false;
        drop(place(0, 0.01, 0.62));
        Lodger.take(box, p);
        return true;
    }

    // ------------------------------------------------------------------ what comes to the door

    /** Where one stands to sniff at it. */
    public Vec3 front() {
        return place(0, 0.02, 1.2);
    }

    /** What looks at them as they climb in knows where they are. */
    private void saw(ServerPlayer p) {
        for (Mob m : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(24, 6, 24), m -> m.getTarget() == p && m.isAlive() && !m.isNoAi())) if (!knows.contains(m) && m.hasLineOfSight(p)) knows.add(m);
    }

    private boolean chased() {
        knows.removeIf(m -> {
            boolean over = time > 240 || !m.isAlive() || m.isRemoved() || m.getTarget() != null && m.getTarget() != who() || m.level() != level();
            if (over) hurry(m, false);
            return over;
        });
        if (knows.isEmpty()) return false;
        Vec3 front = front();
        for (Mob m : knows) {
            hurry(m, true);
            if (time % 10 == 1) Director.tell(m, front);
            if (tickCount >= comes && within(m, 1.7 + m.getBbWidth() / 2)) {
                tear(m);
                break;
            }
        }
        return true;
    }

    /** It does not walk there the way it does when it only looks about. */
    private static void hurry(Mob m, boolean on) {
        AttributeInstance speed = m.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null || speed.hasModifier(HURRY) == on) return;
        if (on) speed.addTransientModifier(new AttributeModifier(HURRY, 0.9, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else speed.removeModifier(HURRY);
    }

    /** At the front of the door, or that far from it, with nothing in between. */
    private boolean within(Mob m, double far) {
        Vec3 front = front();
        return Math.abs(m.getY() - getY()) < 1.6 && m.position().subtract(front).horizontalDistance() < far
                && level().clip(new ClipContext(front.add(0, 1, 0), m.position().add(0, Math.min(1, m.getBbHeight() * 0.7), 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** The ones that walk about and hunt people. Bosses, those that lie in wait, and those that pass for something else do not go from door to door. */
    private static boolean sniffs(Prowler m) {
        if (!m.isAlive() || m.isNoAi() || m.isNoGravity() || m.getTarget() != null || m.isVehicle() || m.isPassenger()) return false;
        return m instanceof Inkhound || m instanceof Seeper || m instanceof Moth || m instanceof Echo || m instanceof Rosemaw || m instanceof Viper || m instanceof Glutton
                || m instanceof Butcher b && !b.hidden() && (m instanceof Nocturnal || m instanceof Reef || m instanceof Guise || m instanceof Outgrowth || m instanceof Likeness || m instanceof Proctor);
    }

    @Nullable
    private Prowler nearest(double far) {
        Prowler best = null;
        for (Prowler m : level().getEntitiesOfClass(Prowler.class, getBoundingBox().inflate(far + 2, 2, far + 2), Hideout::sniffs))
            if ((best == null || m.distanceToSqr(this) < best.distanceToSqr(this)) && within(m, far)) best = m;
        return best;
    }

    private void sniff(ServerPlayer p, StorageEntity box) {
        if (visitor == null) {
            if (--rest > 0 || time % 5 != 0 || Infection.immune(p)) return;
            Prowler m = nearest(NEAR);
            if (m == null) return;
            visitor = m;
            sniffed = heard = 0;
            sniffs = 90 + random.nextInt(50);
            m.getNavigation().stop();
            entityData.set(VISITED, true);
            if (CHECKING) Halcyon.LOGGER.info("CHECK hideout {} sniffs for {}", m.getType().toShortString(), sniffs);
        }
        Prowler m = visitor;
        if (!m.isAlive() || m.isRemoved() || m.getTarget() != null || m.hurtTime > 0 || !within(m, NEAR + 1.5)) { // somebody has given it something else to think of
            Prompts.cancel(this);
            letGo();
            return;
        }
        sniffed++;
        m.hush(3);
        Vec3 to = place(0, 0.02, 0.85 + m.getBbWidth() / 2).subtract(m.position()).multiply(1, 0, 1);
        if (to.length() > 0.12) m.move(MoverType.SELF, to.normalize().scale(Math.min(to.length(), 0.09)));
        float yaw = m.getYRot() + Mth.clamp(Mth.wrapDegrees(getYRot() + 180 - m.getYRot()), -14, 14);
        m.setYRot(yaw);
        m.yBodyRot = m.yHeadRot = yaw;
        m.setXRot(-8 + 12 * Mth.sin(sniffed * 0.13f));
        if (sniffed == 6 && Prompts.free(p)) Prompts.hold(p, this, Prompts.Action.JUMP, "breath", () -> visitor == null ? 1 : Math.min(0.98f, sniffed / (float) sniffs));
        if (sniffed % 27 == 8) level().playSound(null, m.getX(), m.getEyeY(), m.getZ(), ModSounds.LOCKER_SNIFF.get(), SoundSource.HOSTILE, 1.2f, (m.getBbWidth() > 0.9f ? 0.85f : 1.05f) + random.nextFloat() * 0.1f);
        if (sniffed == 48 || sniffed == 84) { // a claw on the door
            box.twitch();
            level().playSound(null, getX(), getY() + 1.3, getZ(), ModSounds.LODGER_KNOCK.get(), SoundSource.HOSTILE, 0.9f, 0.85f);
        }
        if (sniffed > GRACE && !holding() && (heard += Stamina.get(p) < 0.5f ? 2 : 1) >= HEARD) {
            tear(m);
            return;
        }
        if (sniffed < sniffs) return;
        visitor = null;
        Prompts.cancel(this);
        visitor = m;
        letGo();
        m.forget();
        Director.away(m, front());
        if (CHECKING) Halcyon.LOGGER.info("CHECK hideout {} goes away, heard {}", m.getType().toShortString(), heard);
    }

    /** Whatever is at the door may do what it likes again. */
    private void letGo() {
        if (visitor != null) visitor.hush(0);
        visitor = null;
        rest = AGAIN;
        entityData.set(VISITED, false);
    }

    /** Something was to be heard from in here, that far. Whatever is close by does not have to look for long. */
    public void noise(double reach) {
        if (level().isClientSide || state() != State.SHUT || !(who() instanceof ServerPlayer p) || Infection.immune(p)) return;
        Mob m = visitor != null ? visitor : nearest(Math.min(reach, 7));
        if (m == null) return;
        if (visitor != null) tear(m);
        else if (!knows.contains(m)) {
            knows.add(m);
            comes = Math.max(comes, tickCount + 8);
            time = Math.min(time, 1);
        }
    }

    // ------------------------------------------------------------------ found

    private void tear(Mob m) {
        Prompts.miss(this);
        letGo();
        for (Mob k : knows) hurry(k, false);
        knows.clear();
        tearer = m;
        entityData.set(HOLDS, false);
        enter(State.TORN);
        sound(ModSounds.LODGER_DOOR.get(), 1.5f, 1);
        if (CHECKING) Halcyon.LOGGER.info("CHECK hideout torn open by {}", m.getType().toShortString());
    }

    private void torn(ServerPlayer p) {
        Mob m = tearer;
        drop(outside(p, true));
        if (m == null || !m.isAlive() || Infection.immune(p)) return;
        PacketDistributor.sendToPlayer(p, new GorePayload(0.15f));
        float harm = Math.min(3, p.getHealth() + p.getAbsorptionAmount() - 1);
        if (harm > 0.5f) p.hurt(m.damageSources().mobAttack(m), harm);
        m.setTarget(p);
        Noise.tell(m, p.position(), 1, p);
    }

    // ------------------------------------------------------------------ whoever is in it

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        Vec3 from = new Vec3(entityData.get(FROM)), front = place(0, 0.02, 0.95), in = place(0, FLOOR, 0.03), at = switch (state()) {
            case IN -> from.lerp(front, ramp(time, 0, 8)).lerp(in, ramp(time, 8, 19));
            case SHUT -> in;
            case OUT -> in.lerp(front, ramp(time, 4, OUT));
            case TORN -> in.lerp(front, ramp(time, 2, TORN));
        };
        move.accept(rider, at.x, at.y, at.z);
        if (rider instanceof LivingEntity e && state() != State.IN) e.yBodyRot = getYRot();
    }

    public static float ramp(float t, float a, float b) {
        t = Mth.clamp((t - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return outside(rider, false);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity rider) {
        return getPassengers().isEmpty();
    }

    @Override
    public void remove(RemovalReason reason) {
        StorageEntity box = level().isLoaded(blockPosition()) ? box() : null;
        if (box != null && box.hider() == this) box.hider(null);
        if (visitor != null) visitor.hush(0);
        for (Mob k : knows) hurry(k, false);
        super.remove(reason);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    /** Whoever leaves the game is written down in front of it, and not in the metal. */
    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        leave(event.getEntity());
    }

    /** The server may have stopped while they were in one. */
    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player p = event.getEntity();
        StorageEntity box = Lodgings.at(p.level(), BlockPos.containing(p.getX(), p.getY() + 0.1, p.getZ()));
        if (box == null) for (BlockPos in : BlockPos.betweenClosed(BlockPos.containing(p.getX() - 0.3, p.getY() + 0.6, p.getZ() - 0.3), BlockPos.containing(p.getX() + 0.3, p.getY() + 0.6, p.getZ() + 0.3)))
            if (box == null && !p.level().noCollision(p)) box = Lodgings.at(p.level(), in); // half out of it, or held off the ground by what was in there with them
        if (box == null || p.isPassenger()) return;
        Direction out = box.getBlockState().getValue(Prop.FACING);
        Vec3 at = Vec3.atBottomCenterOf(box.getBlockPos().relative(out));
        p.teleportTo(at.x, at.y, at.z);
    }

    /** There is no room in there to do anything with the hands. */
    @SubscribeEvent
    static void onShoot(com.tacz.guns.api.event.common.GunShootEvent event) {
        if (of(event.getShooter()) != null) event.setCanceled(true);
    }
}
