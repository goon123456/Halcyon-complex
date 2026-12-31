package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Infection;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The boss of the Core: everybody who was down there, in one skin, on top of the reactor. It cannot go anywhere, it is tied to every wall of the
 * room, and it is full. It throws up on whoever it can see. Hardly anything gets through the fat of it, but on it hang four sacs, and those
 * tear. What was in one is what it brings up from then on, so whoever breaks them decides what they will be hit with next, and there is more of
 * it every time. It draws them in under its skin whenever it is not bringing anything up, and for a good while after each piece that is shot out
 * of one: they can only be got at while it is at its worst.
 */
public class Paunch extends Monster implements Showing.Staged {
    public enum State {
        SLEEP, WAKE,
        /** Turning after somebody, and making up its mind. */
        WATCH,
        /** It heaves, and then it all comes up in one go, for a while. */
        SPEW,
        /** A few mouthfuls, one after the other, a long way. */
        LOB,
        /** The same, with somebody in each. */
        COUGH,
        /** One of the ones round its foot has got hold of someone. */
        GRAB,
        /** One of the sacs has gone. */
        BURST,
        /** It has killed somebody, and is not done with them. */
        KILL,
        /** Straight up, and all of that comes down again. */
        RAIN
    }

    public static final ResourceKey<DamageType> DROWNED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("drowned"));
    public static final byte EVENT_FLINCH = 78;
    /** Where the sacs hang, and half how big they are. The same as in art/creatures/paunch.py. */
    public static final Vec3[] SACS = {new Vec3(2.55, 2.20, 1.35), new Vec3(-2.42, 3.12, 1.42), new Vec3(2.02, 3.30, -1.95), new Vec3(-2.30, 1.95, -1.75)};
    public static final double[] SIZE = {1.02, 0.94, 0.96, 1.05};
    public static final Vec3 MOUTH = new Vec3(0, 3.50, 2.05);
    /** Roughly the rest of it: middle, and half its size. */
    private static final Vec3[][] BODY = {{new Vec3(0, 1.05, 0), new Vec3(2.62, 1.25, 2.55)}, {new Vec3(0.1, 2.25, -0.1), new Vec3(2.2, 1.45, 2.1)}, {new Vec3(-0.05, 3.45, 0.1), new Vec3(1.95, 1.3, 1.85)}, {new Vec3(0.3, 4.7, -0.2), new Vec3(1.65, 1.35, 1.45)}};
    /** Ticks. client/PaunchRenderer.java moves it by these. */
    public static final int WAKE = 64, HEAVE = 26, REACHES = 13, FAR_REACHES = 25, CONVULSION = 74, RAINS = 70;
    /** Of all it has: what each sac takes before it goes, and what it loses besides when one does. */
    private static final float SAC = 0.10f, RIPS = 0.08f;
    /** What the fat alone can never lose while there is a sac left, and how much of what is left then goes in one piece. */
    private static final float LEAST = 0.12f, PIECE = 0.05f;
    /** In how many pieces a sac goes, and for how long all of them are drawn in after each. */
    private static final int PIECES = 3, SHY = 95;
    /** How much of what hits the fat gets through, for as long as there is a sac left. */
    private static final float FAT = 0.25f, TIGHT = 0.10f, OPEN = 1.2f;
    /** How far it sees, how near somebody has to be for the short ones, and from where on it sends the long ones. */
    private static final double SIGHT = 36, NEAR = 7.2, FAR = 13;

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.INT);
    /** What is left of each of the sacs, 0 to 255, in a byte each. */
    private static final EntityDataAccessor<Integer> LEFT = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.INT);
    /** What it is bringing up. */
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.INT);
    /** How far off, and how far down, what it brings up is to land, and for how long it goes on. */
    private static final EntityDataAccessor<Float> REACH = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DROP = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LONG = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.INT);
    /** Whoever is being held. */
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.INT);

    /** Whether what hangs on it can be got at. */
    private static final EntityDataAccessor<Boolean> OUT = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.BOOLEAN);
    /** Whether whoever it is reaching for is a long way off. */
    private static final EntityDataAccessor<Boolean> LONG_ARM = SynchedEntityData.defineId(Paunch.class, EntityDataSerializers.BOOLEAN);

    /** A tick's worth of it on its way through the air. */
    public static final class Slug {
        public Vec3 was, at, v;
        public int age;
        public final int born;
        public final Spit kind;
        public boolean down;

        Slug(Vec3 at, Vec3 v, Spit kind, int born) {
            this.was = this.at = at;
            this.v = v;
            this.kind = kind;
            this.born = born;
        }
    }

    private final PaunchPart[] parts = new PaunchPart[SACS.length];
    private final float[] left = {1, 1, 1, 1};
    private final List<Slug> stream = new ArrayList<>();
    private final Map<UUID, Integer> soaked = new HashMap<>();
    private final Set<UUID> hostile = new HashSet<>();
    private int stateTicks, wait = 40, grabIn = 60, coughIn = 200, alone, hitSac = -1, newest, volleys, flinches, shy, crowd = 1, rootsIn = 160, rainIn = 200, haulIn = 200, answerIn;
    private float grip, facing, nextFit = LEAST;
    private float outness = 1, outnessOld = 1;
    private Vec3 reachedAt = Vec3.ZERO;
    private boolean settled;
    @Nullable private BlockPos place;
    @Nullable private ServerPlayer held;

    /** Only used on the client. */
    public Object clientAnimation;
    public int clientStateAge = 1000, clientFlinchAge = 1000;

    public Paunch(EntityType<? extends Paunch> type, Level level) {
        super(type, level);
        for (int i = 0; i < parts.length; i++) parts[i] = new PaunchPart(this, i);
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        xpReward = 400;
        setPersistenceRequired();
        noCulling = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 5000).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.ATTACK_DAMAGE, 12)
                .add(Attributes.FOLLOW_RANGE, SIGHT).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1);
    }

    // ------------------------------------------------------------------ where it sits

    /** Puts it there, asleep, unless this layout has had it already. May be called as often as wanted. */
    @Nullable
    public static Paunch keep(ServerLevel level, BlockPos pos, float yaw) {
        Casts all = Casts.paunches(level);
        if (all.near(pos, com.halcyon.lift.Lift.below(level) ? 900 : 48) || level.getDifficulty() == Difficulty.PEACEFUL) return null;
        Paunch paunch = new Paunch(ModEntities.PAUNCH.get(), level);
        paunch.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        paunch.setYBodyRot(yaw);
        paunch.setYHeadRot(yaw);
        paunch.place = pos.immutable();
        if (!level.addFreshEntity(paunch)) return null;
        all.set(pos, true);
        return paunch;
    }

    /** Whether one that is alive is this near. Nothing on the reactor answers for as long as it is. */
    public static boolean on(ServerLevel level, BlockPos pos) {
        return !level.getEntitiesOfClass(Paunch.class, new AABB(pos).inflate(40, 20, 40), Paunch::isAlive).isEmpty();
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
        builder.define(LEFT, -1);
        builder.define(KIND, 0);
        builder.define(REACH, 10f);
        builder.define(DROP, -3f);
        builder.define(LONG, 30);
        builder.define(HELD, -1);
        builder.define(OUT, true);
        builder.define(LONG_ARM, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) clientStateAge = 0;
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    /** What is left of a sac, 1 to 0. */
    public float left(int sac) {
        return (entityData.get(LEFT) >>> sac * 8 & 255) / 255f;
    }

    /** Whether this one has gone. */
    public boolean open(int sac) {
        return left(sac) <= 0;
    }

    /** How many have. */
    public int broken() {
        int n = 0;
        for (int i = 0; i < SACS.length; i++) if (open(i)) n++;
        return n;
    }

    public Spit bringing() {
        return Spit.values()[entityData.get(KIND)];
    }

    /** For how many ticks it goes on, once it comes. */
    public int lasts() {
        return entityData.get(LONG);
    }

    /** How far out the sacs hang: 0 is under the skin, and 1 is all the way. */
    public float out(float partial) {
        return Mth.lerp(partial, outnessOld, outness);
    }

    /** Ticks until what it reaches for somebody with gets there. */
    public int reachTicks() {
        return entityData.get(LONG_ARM) ? FAR_REACHES : REACHES;
    }

    @Nullable
    public Entity held() {
        int id = entityData.get(HELD);
        return id < 0 ? null : level().getEntity(id);
    }

    public List<Slug> stream() {
        return stream;
    }

    private void enter(State state) {
        entityData.set(STATE, state.ordinal());
        stateTicks = 0;
    }

    private void tell() {
        int all = 0;
        for (int i = 0; i < left.length; i++) all |= (left[i] <= 0 ? 0 : Mth.clamp(Math.round(left[i] * 255), 1, 255)) << i * 8;
        entityData.set(LEFT, all);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Shown", shown);        for (int i = 0; i < left.length; i++) tag.putFloat("Sac" + i, left[i]);
        tag.putInt("Newest", newest);
        tag.putInt("Crowd", crowd);
        tag.putFloat("NextFit", nextFit);
        if (place != null) tag.put("Place", NbtUtils.writeBlockPos(place));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        shown = tag.getBoolean("Shown");
        for (int i = 0; i < left.length; i++) if (tag.contains("Sac" + i)) left[i] = tag.getFloat("Sac" + i);
        tell();
        newest = tag.getInt("Newest");
        if (tag.contains("Crowd")) crowd = tag.getInt("Crowd");
        if (tag.contains("NextFit")) nextFit = tag.getFloat("NextFit");
        if (getHealth() > 0 && getHealth() < least()) setHealth(least());
        NbtUtils.readBlockPos(tag, "Place").ifPresent(at -> place = at);
        for (State s : State.values()) if (s.name().equals(tag.getString("Pose"))) enter(s); // to look at it with NoAI
        if (tag.contains("Kind")) entityData.set(KIND, tag.getInt("Kind"));
    }

    @Override public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override public boolean isMultipartEntity() { return true; }
    @Override public PaunchPart[] getParts() { return parts; }

    // ------------------------------------------------------------------ where everything on it is

    /** A point given as left, up, forward. */
    public Vec3 toWorld(Vec3 p) {
        return position().add(p.yRot(-yBodyRot * Mth.DEG_TO_RAD));
    }

    public Vec3 toLocal(Vec3 world) {
        return world.subtract(position()).yRot(yBodyRot * Mth.DEG_TO_RAD);
    }

    public Vec3 sacAt(int sac) {
        return toWorld(SACS[sac]);
    }

    public Vec3 mouthAt() {
        return toWorld(MOUTH);
    }

    /** The way what comes out of its mouth goes at this moment. */
    public Vec3 jet() {
        double reach = entityData.get(REACH) - MOUTH.z, ticks = Mth.clamp(reach / 0.85, 7, 38);
        Vec3 from = mouthAt(), to = toWorld(new Vec3(0, MOUTH.y + entityData.get(DROP), entityData.get(REACH)));
        return Gob.way(from, to, ticks);
    }

    @Override
    public void tick() {
        super.tick();
        for (int i = 0; i < parts.length; i++) {
            PaunchPart part = parts[i];
            Vec3 old = part.position(), at = sacAt(i);
            part.setPos(at.x, at.y - SIZE[i] * 0.92, at.z);
            part.xo = part.xOld = old.x;
            part.yo = part.yOld = old.y;
            part.zo = part.zOld = old.z;
        }
        outnessOld = outness;
        outness = Mth.clamp(outness + (entityData.get(OUT) ? 0.12f : -0.12f), 0, 1);
        flow();
        if (!level().isClientSide) return;
        if (state() == State.GRAB && clientStateAge > reachTicks() && held() instanceof Player p && p.isLocalPlayer()) reel(p); // people move themselves
        clientStateAge++;
        clientFlinchAge++;
        com.halcyon.client.Spatter.paunch(this);
    }

    /** It is tied to every wall there is. */
    @Override
    public void travel(Vec3 input) {
        setDeltaMovement(Vec3.ZERO);
    }

    @Override
    protected float tickHeadTurn(float yaw, float step) {
        yBodyRot = yHeadRot = getYRot();
        return step;
    }

    // ------------------------------------------------------------------ what it brings up

    private boolean spewing() {
        int t = level().isClientSide ? clientStateAge : stateTicks;
        return isAlive() && !isNoAi() && state() == State.SPEW && t >= HEAVE && t < HEAVE + lasts();
    }

    /** Both sides know where it goes, and neither has to tell the other. */
    private void flow() {
        if (spewing()) stream.add(new Slug(mouthAt(), jet().add(random.nextGaussian() * 0.012, random.nextGaussian() * 0.012, random.nextGaussian() * 0.012), bringing(), tickCount));
        if (stream.isEmpty()) return;
        ServerLevel server = level() instanceof ServerLevel l ? l : null;
        for (Slug s : stream) {
            if (s.down) {
                s.age = 1000;
                continue;
            }
            s.was = s.at;
            if (s.age++ == 0 && s.born == tickCount) continue;
            Vec3 to = s.at.add(s.v);
            BlockHitResult wall = level().clip(new ClipContext(s.at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
            if (wall.getType() != HitResult.Type.MISS) {
                to = wall.getLocation();
                s.down = true;
            }
            if (server != null) for (ServerPlayer p : server.players()) {
                if (soaked.getOrDefault(p.getUUID(), 0) > tickCount || !Spit.prey(p) || p.getBoundingBox().inflate(0.35).clip(s.at, to).isEmpty()) continue;
                soaked.put(p.getUUID(), tickCount + 9);
                s.kind.hit(this, p, 1, s.v);
            }
            if (s.down) {
                if (server == null) com.halcyon.client.Spatter.land(to, s.v, s.kind, 0.6f);
                else {
                    if (s.born % 4 == 0) playSoundAt(server, to, ModSounds.SPIT_LAND.get(), 1.1f, 0.85f);
                    if (s.kind == Spit.BROOD ? s.born % 16 == 0 : s.born % 2 == 0) s.kind.settle(server, this, to, wall.getDirection(), s.kind == Spit.BROOD ? 1 : 0.55f);
                }
            }
            s.at = to;
            s.v = s.v.add(0, -Gob.FALL, 0);
        }
        stream.removeIf(s -> s.age > 90);
    }

    private void playSoundAt(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, getSoundSource(), volume, pitch * (0.94f + random.nextFloat() * 0.12f));
    }

    /** What it can bring up by now: what came loose last more often than the rest. */
    private Spit next() {
        List<Spit> all = new ArrayList<>();
        for (int i = 0; i < SACS.length; i++) if (left[i] <= 0) all.add(Spit.values()[i + 1]);
        if (all.isEmpty()) return Spit.BILE;
        if (random.nextInt(3) == 0) return Spit.values()[newest];
        all.add(Spit.BILE);
        return all.get(random.nextInt(all.size()));
    }

    // ------------------------------------------------------------------ what it does

    private boolean prey(@Nullable Entity e) {
        return e instanceof Player p && Spit.prey(p) && (Infection.get(p) < Infection.KIN || hostile.contains(p.getUUID()));
    }

    private List<ServerPlayer> about(double range, boolean seen) {
        List<ServerPlayer> all = new ArrayList<>();
        for (ServerPlayer p : ((ServerLevel) level()).players()) if (prey(p) && p.distanceToSqr(this) < range * range && (!seen || sees(p))) all.add(p);
        return all;
    }

    /** From over its mouth: it is in its own way less than its eyes would be. */
    private boolean sees(LivingEntity e) {
        Vec3 from = position().add(0, 5, 0);
        return level().clip(new ClipContext(from, e.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Somebody has made a noise somewhere. */
    public void hear(Vec3 pos, double radius, @Nullable Entity source) {
        if (state() == State.SLEEP && isAlive() && !isNoAi() && stateTicks > 20 && prey(source) && position().distanceTo(pos) < Math.min(20, radius * 1.4) && sees((LivingEntity) source)) wake((LivingEntity) source);
    }

    /** Those who came first have seen it wake. */
    private boolean shown;
    /** Ticks for which it was dead already and somebody was still at it. */
    private int late;

    private void wake(LivingEntity by) {
        if (Showing.busy(this)) return;
        setTarget(by);
        if (!shown && Showing.intro(Showing.Kind.PAUNCH_WAKES, this, position(), yBodyRot)) {
            shown = true;
            return;
        }
        shown = true;
        rouse();
    }

    @Override
    public void staged(Showing.Kind kind, int t, @Nullable ServerPlayer lead) {
        ServerLevel level = (ServerLevel) level();
        if (kind == Showing.Kind.PAUNCH_WAKES) {
            if (t == 8) playSound(ModSounds.PAUNCH_BREATHE.get(), 2.4f, 0.9f);
            if (t == Showing.OPENS) playSound(ModSounds.ENDING_SQUELCH.get(), 3, 0.6f);
            if (t == Showing.FINDS) playSound(ModSounds.PAUNCH_GROWL.get(), 2.6f, 0.8f);
            if (t >= Showing.HEAVES_UP && state() == State.SLEEP) rouse();
            return;
        }
        if (t < kind.falls) late = deathTime;
        Vec3 belly = toWorld(new Vec3(0, 1.45, 2.65)), out = Vec3.directionFromRotation(0, yBodyRot);
        if (t == 3) playSound(ModSounds.PAUNCH_GROWL.get(), 3, 0.7f);
        if (t == Showing.DIGS) heard(belly, ModSounds.GORE_GRAB.get(), 2, 0.7f);
        for (int i = 0; i < 3; i++) if (t == Showing.RIPS[i] - 2) {
            heard(belly, ModSounds.GORE_TEAR.get(), 2.4f, 0.9f - 0.12f * i);
            heard(belly, ModSounds.GORE_STRETCH.get(), 2.2f, 0.75f);
            Blood.burst(level, belly, out.scale(0.3 + 0.1 * i), 20 + 14 * i, Blood.Kind.RED);
            if (lead != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(lead, new com.halcyon.network.GorePayload(0.12f + 0.10f * i));
        }
        if (t == Showing.RIPS[2]) {
            playSound(ModSounds.PAUNCH_BURST.get(), 4, 0.8f);
            if (lead != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(lead, new com.halcyon.network.GorePayload(1));
        }
        if (t == kind.falls) playSound(getDeathSound(), 4, 1);
        if (t >= Showing.RIPS[2] && t < Showing.RIPS[2] + 34 && t % 2 == 0) {
            float k = 1 - (t - Showing.RIPS[2]) / 40f;
            Blood.burst(level, belly.add(0, random.nextDouble() * 0.7 - 0.3, 0), out.scale(0.75 * k).add(random.nextGaussian() * 0.06, 0.10, random.nextGaussian() * 0.06), (int) (26 * k) + 6, Blood.Kind.RED);
            if (t % 6 == 0) heard(belly, ModSounds.ENDING_SLOUGH.get(), 2.4f, 0.7f + random.nextFloat() * 0.2f);
        }
    }

    private void heard(Vec3 at, SoundEvent sound, float volume, float pitch) {
        level().playSound(null, at.x, at.y, at.z, sound, getSoundSource(), volume, pitch);
    }

    /** When it began to fall. */
    private int since() { return deathTime - late; }

    private void rouse() {
        enter(State.WAKE);
        playSound(ModSounds.PAUNCH_WAKE.get(), 4f, 1);
        alone = 0;
    }

    private void turn(@Nullable Entity to, float most) {
        if (to == null) return;
        Vec3 d = to.position().subtract(position());
        turnTo((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, most);
    }

    private void turnTo(float yaw, float most) {
        setYRot(Mth.approachDegrees(getYRot(), yaw, most));
        yBodyRot = yHeadRot = getYRot();
    }

    /** How far to one side of where it is facing somebody is, in degrees. */
    private float aside(Entity e) {
        Vec3 d = e.position().subtract(position());
        return Mth.degreesDifferenceAbs(getYRot(), (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90);
    }

    private void aim(@Nullable LivingEntity at, float slow) {
        if (at == null) return;
        Vec3 d = at.position().subtract(position());
        float reach = Mth.clamp((float) d.horizontalDistance(), 3.4f, 34), drop = (float) Mth.clamp(at.getY() + 0.9 - getY() - MOUTH.y, -9, 3);
        entityData.set(REACH, Mth.approach(entityData.get(REACH), reach, slow));
        entityData.set(DROP, Mth.approach(entityData.get(DROP), drop, slow));
    }

    @Override
    protected void registerGoals() {}

    @Override
    protected void customServerAiStep() {
        stateTicks++;
        if (!settled) { // no part of it moves out of the middle of the block it was put on
            settled = true;
            setPos(Mth.floor(getX()) + 0.5, getY(), Mth.floor(getZ()) + 0.5);
        }
        if (grabIn > 0) grabIn--;
        if (coughIn > 0) coughIn--;
        if (rainIn > 0) rainIn--;
        if (haulIn > 0) haulIn--;
        if (answerIn > 0) answerIn--;
        if (shy > 0) shy--;
        entityData.set(OUT, shy == 0 && (broken() == SACS.length || switch (state()) { case SLEEP, SPEW, LOB, COUGH, RAIN -> true; case GRAB -> entityData.get(LONG_ARM); default -> false; }));
        if (state() != State.SLEEP && state() != State.WAKE && state() != State.KILL) roots();
        LivingEntity target = prey(getTarget()) && getTarget().distanceTo(this) < SIGHT && getTarget().level() == level() ? getTarget() : null;
        switch (state()) {
            case SLEEP -> sleep();
            case WAKE -> {
                turn(target, 0.8f);
                if (stateTicks >= WAKE) watch(20);
            }
            case WATCH -> ponder(target);
            case SPEW -> spew(target);
            case LOB -> lob(target);
            case COUGH -> cough(target);
            case GRAB -> grab();
            case BURST -> convulse();
            case RAIN -> rain();
            case KILL -> {
                if (target == null && getTarget() instanceof Player dead) turn(dead, 2.5f);
                if (stateTicks > 110) watch(30);
            }
        }
    }

    private void watch(int pause) {
        enter(State.WATCH);
        wait = pause;
    }

    private void sleep() {
        if (stateTicks == 200) crowd(1);
        if (stateTicks % 20 == 0) {
            float most = getMaxHealth() * (1 - (SAC + RIPS) * broken());
            if (getHealth() < most) heal(getMaxHealth() * 0.01f);
            for (int i = 0; i < left.length; i++) if (left[i] > 0) left[i] = Math.min(1, left[i] + 0.02f);
            tell();
        }
        if (stateTicks % 96 == 10) playSound(ModSounds.PAUNCH_BREATHE.get(), 2.2f, 0.94f + random.nextFloat() * 0.1f);
        if (stateTicks < 40 || stateTicks % 5 != 0) return;
        for (ServerPlayer p : about(shown ? 9.4 : 14, true)) {
            wake(p);
            return;
        }
    }

    private void ponder(@Nullable LivingEntity target) {
        List<ServerPlayer> all = about(SIGHT, true);
        if (all.isEmpty()) {
            List<ServerPlayer> hiding = about(SIGHT, false);
            hiding.removeIf(p -> !hostile.contains(p.getUUID()));
            if (++alone > (hiding.isEmpty() ? 300 : 900)) {
                setTarget(null);
                enter(State.SLEEP);
            }
            return;
        }
        alone = 0;
        if (target == null || !all.contains(target) || stateTicks == 1 && random.nextInt(3) == 0) setTarget(target = all.get(random.nextInt(all.size())));
        if (stateTicks % 20 == 1 && all.size() > crowd) crowd(all.size());
        turn(target, 2f);
        aim(target, 1);
        if (stateTicks % 70 == 30) playSound(ModSounds.PAUNCH_GROWL.get(), 2.4f, 0.92f + random.nextFloat() * 0.14f);
        if (stateTicks < wait) return;
        if (grabIn == 0) for (ServerPlayer p : all) if (reaches(p) && Prompts.free(p) && !Prompts.frozen(p) && !p.isPassenger()) {
            take(p, false);
            return;
        }
        if (haulIn == 0) { // nobody gets to stand in a doorway and shoot
            ServerPlayer farthest = null;
            for (ServerPlayer p : all) if (p.distanceTo(this) > FAR && Prompts.free(p) && !Prompts.frozen(p) && !p.isPassenger() && (farthest == null || p.distanceToSqr(this) > farthest.distanceToSqr(this))) farthest = p;
            if (farthest != null) {
                take(farthest, true);
                return;
            }
        }
        int n = broken(), few = Cud.about(level(), position());
        if (coughIn == 0 && few < Math.min(Cud.MOST - 2, n == SACS.length ? 1 + all.size() : n / 2 + 2 * all.size())) {
            entityData.set(KIND, Spit.BROOD.ordinal());
            enter(State.COUGH);
            playSound(ModSounds.PAUNCH_HEAVE.get(), 3f, 1.12f);
            return;
        }
        if (n > 0 && rainIn == 0) {
            Spit kind = next();
            entityData.set(KIND, (kind == Spit.BROOD ? Spit.BILE : kind).ordinal());
            enter(State.RAIN);
            playSound(ModSounds.PAUNCH_HEAVE.get(), 3.6f, 0.82f);
            return;
        }
        boolean behind = aside(target) > 75;
        if (volleys < 2 && (behind || random.nextInt(5) < 2)) {
            volleys++;
            entityData.set(KIND, next().ordinal());
            enter(State.LOB);
            playSound(ModSounds.PAUNCH_HEAVE.get(), 2.4f, 1.25f);
        } else if (!behind || stateTicks > wait + 60) {
            volleys = 0;
            Spit kind = next();
            if (kind == Spit.BROOD && few >= (n == SACS.length ? 2 : 4)) kind = Spit.BILE;
            entityData.set(KIND, kind.ordinal());
            entityData.set(LONG, 44 + 11 * n);
            enter(State.SPEW);
            playSound(ModSounds.PAUNCH_HEAVE.get(), 3.4f, 0.97f + random.nextFloat() * 0.06f);
        }
    }

    /** How long it rests between two of them. */
    private int pause() {
        return broken() == SACS.length ? 26 + random.nextInt(10) : 30 - 6 * broken() + random.nextInt(12);
    }

    /** It can be seen coming, and then it can just be outrun, but only at a run. After the second sac it goes from one of them to another halfway. */
    private void spew(@Nullable LivingEntity target) {
        int t = stateTicks;
        if (t < HEAVE) {
            turn(target, 2.2f);
            aim(target, 1.2f);
        } else {
            if (t == HEAVE) playSound(ModSounds.PAUNCH_SPEW.get(), 4f, 1 - 0.02f * broken());
            if (t < HEAVE + lasts()) {
                if (broken() > 1 && t == HEAVE + lasts() / 2) {
                    List<ServerPlayer> others = about(SIGHT, true);
                    others.remove(target);
                    if (!others.isEmpty()) setTarget(others.get(random.nextInt(others.size())));
                }
                // as fast as somebody a little slower than a sprint, wherever they are
                double far = target == null ? 10 : Math.max(3, target.position().subtract(position()).horizontalDistance());
                turn(target, (float) Mth.clamp((4.5 + 0.22 * broken()) / 20 / far * Mth.RAD_TO_DEG, 0.9, 4));
                aim(target, 0.40f);
                int every = Math.max(10, 16 - 2 * broken());
                if (broken() > 1 && t % every == 0) {
                    List<ServerPlayer> all = about(SIGHT, true);
                    if (all.size() > 1) all.remove(target);
                    if (!all.isEmpty()) volley(all.get(random.nextInt(all.size())), all.size() == 1);
                }
            }
        }
        if (t > HEAVE + lasts() + 14) watch(pause());
    }

    private void lob(@Nullable LivingEntity target) {
        turn(target, 1.2f);
        int n = 4 + 2 * broken() + 2 * (crowd - 1), t = stateTicks - 12;
        if (t >= 0 && t % 4 == 0 && t / 4 < n) {
            List<ServerPlayer> all = about(SIGHT, true);
            LivingEntity at = all.isEmpty() ? target : all.get(random.nextInt(all.size()));
            if (at != null) volley(at, t % 8 == 0);
        }
        if (t > n * 4 + 12) watch(pause());
    }

    private void volley(LivingEntity at, boolean lead) {
        double ticks = Mth.clamp(at.distanceTo(this) * 1.25, 13, 34);
        Vec3 to = (lead ? com.halcyon.hunt.Pursuit.ahead(at, ticks * 0.85) : at.position()).add(random.nextGaussian() * 0.8, 0.2, random.nextGaussian() * 0.8);
        throwOne(to, ticks, bringing() == Spit.BROOD ? Spit.BILE : bringing(), 0.48f + random.nextFloat() * 0.25f);
    }

    /** All of it goes to the ceiling, and comes down where people are, and where they are about to be. */
    private void rain() {
        int t = stateTicks - HEAVE;
        if (t == 0) playSound(ModSounds.PAUNCH_SPEW.get(), 4f, 1.12f);
        if (t >= 0 && t < 26 && t % 3 == 0) Gob.toss((ServerLevel) level(), this, position().add(0, 5.4, 0), position().add(random.nextGaussian() * 3, 5.8, random.nextGaussian() * 3), 26, bringing(), 0.6f);
        if (t >= 16 && t < 16 + RAINS && t % 3 == 0) {
            int n = 1 + broken() / 2;
            for (ServerPlayer p : about(SIGHT, false)) for (int i = 0; i < n; i++) {
                Vec3 at = (i == 0 && t % 2 == 0 ? com.halcyon.hunt.Pursuit.ahead(p, 18) : p.position()).add(random.nextGaussian() * 2.1, 0, random.nextGaussian() * 2.1);
                Vec3 from = new Vec3(at.x, p.getEyeY(), at.z);
                BlockHitResult roof = level().clip(new ClipContext(from, from.add(0, 14, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                Vec3 top = roof.getLocation().add(0, -0.3, 0);
                if (top.y - at.y > 2.2) Gob.toss((ServerLevel) level(), this, top, new Vec3(at.x, at.y, at.z), 5 + Math.sqrt(2 * (top.y - at.y) / Gob.FALL) * 0.9, bringing(), 0.42f + random.nextFloat() * 0.3f);
            }
        }
        if (t < 16 + RAINS + 8) return;
        rainIn = 460 - 70 * broken() + random.nextInt(80);
        watch(pause());
    }

    // ---- what it has grown into the floor

    /** The rest of it goes on under them, whatever its mouth is doing. */
    private void roots() {
        if (--rootsIn > 0) return;
        int n = broken();
        List<ServerPlayer> all = about(SIGHT, false);
        all.removeIf(p -> Math.abs(p.getY() - getY()) > 9);
        for (ServerPlayer p : all) if (p != held) Root.under(this, p, volleysOfRoots % 2 == 0 ? p.position() : com.halcyon.hunt.Pursuit.ahead(p, Root.RISE * 0.8));
        if (++volleysOfRoots <= 1 + n / 2) rootsIn = 15 - n;
        else {
            volleysOfRoots = 0;
            rootsIn = n == SACS.length ? 130 : 200 - 26 * n + random.nextInt(50);
        }
    }

    private int volleysOfRoots;

    /** Somebody hurts it from where it cannot see them, or can hardly reach. It knows well enough where the floor is that they stand on. */
    private void answer(ServerPlayer p) {
        if (answerIn > 0 || p.distanceTo(this) > 90) return;
        answerIn = 34;
        Root.under(this, p, p.position());
    }

    /** The more of them there are, the more there is of it. */
    private void crowd(int n) {
        crowd = Mth.clamp(n, 1, 6);
        float part = getHealth() / getMaxHealth();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000 * (1 + 0.65 * (crowd - 1)));
        setHealth(getMaxHealth() * part);
    }

    private void throwOne(Vec3 to, double ticks, Spit kind, float size) {
        Gob.toss((ServerLevel) level(), this, mouthAt().add(random.nextGaussian() * 0.2, random.nextGaussian() * 0.1, random.nextGaussian() * 0.2), to, ticks, kind, size);
        playSound(ModSounds.PAUNCH_LOB.get(), 2.2f, 1.15f - 0.35f * size + random.nextFloat() * 0.1f);
    }

    private void cough(@Nullable LivingEntity target) {
        turn(target, 1.2f);
        int n = 1 + broken() / 2 + (open(3) ? 1 : 0) + (crowd - 1), t = stateTicks - 24;
        if (t >= 0 && t % 7 == 0 && t / 7 < n) throwOne(round(target), 24, Spit.BROOD, 0.95f);
        if (t <= n * 7 + 14) return;
        coughIn = 420 - 45 * broken() + random.nextInt(120);
        watch(pause());
    }

    /** For checks. */
    public void pit() {
        for (int i = 0; i < 6; i++) Cud.hatch((ServerLevel) level(), this, position().add(new Vec3(0, -3.9, 6).yRot(i * Mth.TWO_PI / 6 + 0.3f)));
    }

    /** Somewhere on the way round it, not on top of whoever it is after. */
    private Vec3 round(@Nullable Entity target) {
        double a = (getYRot() + (random.nextBoolean() ? 1 : -1) * (14 + random.nextFloat() * 40)) * Mth.DEG_TO_RAD;
        for (double d = 11.5; d > 4; d -= 1.5) {
            Vec3 at = position().add(-Math.sin(a) * d, 0.3, Math.cos(a) * d);
            if (level().clip(new ClipContext(mouthAt(), at.add(0, 0.8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS && !level().getBlockState(BlockPos.containing(at).below()).isAir()) return at;
        }
        return target == null ? position().add(0, 0, 6) : target.position();
    }

    // ---- the ones round its foot

    private boolean reaches(Entity p) {
        return p.position().subtract(position()).horizontalDistance() < NEAR && Math.abs(p.getY() - getY()) < 3.5;
    }

    private void take(ServerPlayer p, boolean far) {
        held = p;
        reachedAt = Vec3.ZERO;
        entityData.set(HELD, p.getId());
        entityData.set(LONG_ARM, far);
        enter(State.GRAB);
    }

    /** Nearer, through the air, over whatever is in the way. */
    private void reel(Player p) {
        Vec3 to = position().add(0, 1.3, 0).subtract(p.position()), flat = to.multiply(1, 0, 1);
        if (flat.length() < 4.6) return;
        double lift = flat.length() < 6 ? 0 : Mth.clamp((to.y + 0.4) * 0.2, -0.25, 0.25);
        p.setDeltaMovement(flat.normalize().scale(0.36).add(0, lift, 0));
        p.fallDistance = 0;
    }

    private void release() {
        if (held != null) Prompts.cancel(this, held);
        held = null;
        entityData.set(HELD, -1);
        if (entityData.get(LONG_ARM)) haulIn = 300 - 30 * broken() + random.nextInt(60);
        else grabIn = 170 - 18 * broken() + random.nextInt(50);
    }

    private void grab() {
        ServerPlayer p = held;
        boolean far = entityData.get(LONG_ARM);
        int reach = reachTicks();
        if (stateTicks == 9 && p != null) reachedAt = p.position();
        // the long ones go where somebody was; out of its sight, or a few steps on, there is nobody there
        if (p == null || !prey(p) || p.level() != level() || !far && (!reaches(p) && stateTicks <= reach || p.position().distanceTo(position()) > NEAR + 3)
                || far && (stateTicks == reach && (p.position().distanceTo(reachedAt) > 3.6 || !sees(p)) || p.position().distanceTo(position()) > SIGHT + 8)) {
            release();
            watch(12);
            return;
        }
        turn(p, 1.6f);
        if (far && stateTicks == 1) playSound(ModSounds.PAUNCH_GROWL.get(), 3.2f, 1.3f);
        if (stateTicks == 2) playSoundAt((ServerLevel) level(), p.position(), ModSounds.PAUNCH_GRAB.get(), 1.8f, 1);
        if (stateTicks < reach) return;
        if (stateTicks == reach) {
            grip = 0;
            facing = p.getYRot();
            p.stopRiding();
            p.playSound(ModSounds.GORE_GRAB.get(), 1.4f, 0.9f);
            Prompts.mashFrozen(p, this, Prompts.Action.JUMP, "paunch", () -> grip, () -> grip += 0.085f);
            return;
        }
        float swung = Mth.degreesDifferenceAbs(facing, p.getYRot());
        facing = p.getYRot();
        if (swung > 9) grip += Math.min(0.05f, swung / 900);
        grip = Math.max(0, grip - 0.003f);
        if (stateTicks % 12 == 0) p.playSound(ModSounds.GORE_STRETCH.get(), 0.9f, 1);
        Vec3 out = p.position().subtract(position()).multiply(1, 0, 1).normalize();
        if (grip >= 1) {
            release();
            p.setDeltaMovement(out.x * 0.5, 0.22, out.z * 0.5);
            p.hurtMarked = true;
            watch(8);
            return;
        }
        p.fallDistance = 0;
        if (stateTicks < reach + Prompts.unhurried(p, far ? 64 : 50)) return;
        Prompts.miss(this);
        release();
        if (p.getHealth() + p.getAbsorptionAmount() <= 8 && Spit.drown(this, p)) return;
        if (Spit.hurt(this, p, (float) getAttributeValue(Attributes.ATTACK_DAMAGE), 0.6f)) {
            Blood.hit(p, p.position().add(0, 1, 0), out, 14, Blood.Style.BURST);
            p.playSound(ModSounds.GORE_CRUNCH.get(), 1.4f, 0.9f);
        }
        p.setDeltaMovement(out.x * 1.05, 0.55, out.z * 1.05); // as far as the way round, mostly
        p.hurtMarked = true;
        watch(16);
    }

    // ---- when one goes

    public void burst(int sac) {
        left[sac] = 0;
        tell();
        newest = sac + 1;
        shy = CONVULSION + 30;
        if (held != null) release();
        Prompts.cancel(this);
        entityData.set(KIND, newest);
        enter(State.BURST);
        playSound(ModSounds.PAUNCH_BURST.get(), 4f, 1.04f - 0.04f * broken());
        ServerLevel level = (ServerLevel) level();
        Vec3 at = sacAt(sac), out = at.subtract(position().add(0, SACS[sac].y, 0)).normalize();
        for (int i = 0; i < 4; i++) Blood.burst(level, at, out.add(random.nextGaussian() * 0.4, 0.3, random.nextGaussian() * 0.4), 24, Blood.Kind.RED);
        Spit kind = Spit.values()[newest];
        for (int i = 0; i < 11; i++) { // everything that was in it, over whoever stands under it
            double a = Mth.atan2(out.x, out.z) + random.nextGaussian() * 0.5, d = 5.5 + random.nextDouble() * 6.5;
            Gob.toss(level, this, at, new Vec3(getX() + Math.sin(a) * d, getY() + 0.1, getZ() + Math.cos(a) * d), 13 + random.nextInt(9), kind == Spit.BROOD && i > 1 ? Spit.BILE : kind, kind == Spit.BROOD && i <= 1 ? 0.95f : 0.45f + random.nextFloat() * 0.25f);
        }
        Halcyon.LOGGER.info("CHECK paunch sac {} broken, health {}", sac, getHealth());
        invulnerableTime = 0;
        super.hurt(damageSources().generic(), getMaxHealth() * RIPS);
        if (broken() == SACS.length) nextFit = getHealth() / getMaxHealth() - PIECE;
        rootsIn = CONVULSION;
        rainIn = Math.min(rainIn, 160);
    }

    /** Less than this it cannot have yet, however much is shot into the fat of it. */
    private float least() {
        float all = LEAST;
        for (float l : left) if (l > 0) all += l * SAC + RIPS;
        return broken() == SACS.length ? 0 : all * getMaxHealth();
    }

    /** A piece of it is gone. It lets go of whoever it has, and draws in everything it has to lose. */
    private void smart() {
        shy = SHY + 6 * broken();
        wait = 0;
        rootsIn = Math.min(rootsIn, 12);
        playSound(ModSounds.PAUNCH_HURT.get(), 4f, 0.7f);
        playSound(ModSounds.GORE_STRETCH.get(), 3f, 0.6f);
        if (state() == State.GRAB) {
            release();
            watch(4);
        }
    }

    /** There is nothing left on it to break, and it throws itself about. */
    private void fit() {
        nextFit = getHealth() / getMaxHealth() - PIECE;
        if (held != null) release();
        shy = CONVULSION + 10;
        entityData.set(KIND, next().ordinal());
        enter(State.BURST);
        playSound(ModSounds.PAUNCH_DEATH.get(), 3.4f, 1.35f);
    }

    /** All round, whoever is there. */
    private void convulse() {
        int t = stateTicks;
        turnTo(getYRot() + 6 * Mth.sin(t * 0.33f), 5);
        if (t == 14) playSound(ModSounds.PAUNCH_DEATH.get(), 2.6f, 1.3f);
        Spit kind = bringing();
        if (t > 18 && t < 58) for (int i = t % 3 == 0 ? Math.min(1, broken() / 2) : 0; i >= 0 && t % 3 == 0; i--) {
            double a = getYRot() * Mth.DEG_TO_RAD + random.nextDouble() * Mth.TWO_PI, d = 5 + random.nextDouble() * 11;
            throwOne(position().add(-Math.sin(a) * d, 0.2, Math.cos(a) * d), 18 + random.nextInt(8), kind == Spit.BROOD ? Spit.BILE : kind, 0.4f + random.nextFloat() * 0.25f);
        }
        if (t >= CONVULSION) watch(14);
    }

    /** It has had this one. */
    void had(ServerPlayer p) {
        if (state() == State.GRAB || state() == State.BURST || held != null) release();
        setTarget(p);
        enter(State.KILL);
    }

    // ------------------------------------------------------------------ being hurt

    /** What a bullet gets, and how much of it counts: over 1 in a sac. */
    public float shot(Vec3 from, Vec3 dir) {
        Vec3 o = toLocal(from), d = dir.yRot(yBodyRot * Mth.DEG_TO_RAD);
        double body = Double.MAX_VALUE, best = Double.MAX_VALUE;
        for (Vec3[] b : BODY) body = Math.min(body, enters(o, d, b[0], b[1]));
        hitSac = -1;
        for (int i = 0; i < SACS.length; i++) {
            double t = left[i] <= 0 || outness < 0.45f ? Double.MAX_VALUE : enters(o, d, SACS[i], new Vec3(SIZE[i], SIZE[i] * 1.06, SIZE[i]).scale(1.05));
            if (t >= best) continue;
            best = t;
            hitSac = i;
        }
        if (best > body + 0.35) hitSac = -1;
        Vec3 at = hitSac >= 0 ? sacAt(hitSac) : body == Double.MAX_VALUE ? position().add(0, 2.5, 0) : from.add(dir.scale(body));
        Blood.aim(this, at, from, dir, hitSac >= 0 ? 1.2f : 0.5f);
        return hitSac >= 0 ? 1 : fat();
    }

    private float fat() {
        return !entityData.get(OUT) ? TIGHT : broken() == SACS.length ? OPEN : FAT;
    }

    /** How far along a line it gets into something round. */
    private static double enters(Vec3 o, Vec3 d, Vec3 middle, Vec3 half) {
        Vec3 p = new Vec3((o.x - middle.x) / half.x, (o.y - middle.y) / half.y, (o.z - middle.z) / half.z), v = new Vec3(d.x / half.x, d.y / half.y, d.z / half.z);
        double a = v.lengthSqr(), b = p.dot(v), c = p.lengthSqr() - 1, q = b * b - a * c;
        return q < 0 ? Double.MAX_VALUE : (-b - Math.sqrt(q)) / a;
    }

    private static boolean bullet(DamageSource source) {
        return source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("tacz")).orElse(false);
    }

    /** One of the sacs has been hit by something. What a bullet hit is known better already. */
    boolean struck(int sac, DamageSource source, float amount) {
        if (!bullet(source)) {
            hitSac = left[sac] > 0 && outness >= 0.45f ? sac : -1;
            if (hitSac < 0) amount *= fat();
        }
        return hurt(source, amount, true);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return hurt(source, amount, bullet(source));
    }

    private boolean hurt(DamageSource source, float amount, boolean known) {
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING) || source.getEntity() instanceof Paunch || source.getEntity() instanceof Cud) return false;
        boolean all = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        int sac = known && !all ? hitSac : -1;
        if (!level().isClientSide && !all && isAlive()) {
            if (!known) amount *= fat();
            if (source.getEntity() instanceof ServerPlayer p && prey2(p)) {
                hostile.add(p.getUUID());
                if (state() != State.SLEEP && (p.distanceTo(this) > SIGHT || !sees(p))) {
                    amount *= 0.1f;
                    answer(p);
                }
            }
            if (sac >= 0) amount = Math.min(amount, (left[sac] - piece(sac)) * getMaxHealth() * SAC + 0.05f);
            else if (broken() < SACS.length) amount = Math.min(amount, getHealth() - least());
            else amount = Math.min(amount, Math.max(getHealth() - nextFit * getMaxHealth(), 0) + 0.05f);
            if (amount <= 0) return false;
        }
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (!hit || level().isClientSide || !isAlive()) return hit;
        if (source.getEntity() instanceof Player p && prey2(p)) {
            hostile.add(p.getUUID());
            if (state() == State.SLEEP) wake(p);
            else if (getTarget() == null || random.nextInt(12) == 0) setTarget(p);
        }
        if (tickCount - flinches > 6) {
            flinches = tickCount;
            level().broadcastEntityEvent(this, EVENT_FLINCH);
        }
        if (sac >= 0 && left[sac] > 0) {
            float piece = piece(sac);
            left[sac] -= (before - getHealth()) / (getMaxHealth() * SAC);
            if (left[sac] <= 0.004f) burst(sac);
            else {
                tell();
                if (left[sac] <= piece + 0.002f) smart();
            }
        } else if (!all && broken() == SACS.length && state() != State.BURST && getHealth() <= nextFit * getMaxHealth() + 0.01f) fit();
        return hit;
    }

    /** How much of a sac is left once the piece that is being shot at has gone. */
    private float piece(int sac) {
        return Math.max(0, (Mth.ceil(left[sac] * PIECES - 0.02f) - 1) / (float) PIECES);
    }

    private static boolean prey2(Player p) {
        return Spit.prey(p);
    }

    @Override
    protected void playHurtSound(DamageSource source) {
        if (tickCount % 3 == 0 || hitSac >= 0) super.playHurtSound(source);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel server) {
            Prompts.cancel(this);
            if (held != null) release();
            if (place != null) Casts.paunches(server).set(place, false);
            for (Cud c : server.getEntitiesOfClass(Cud.class, getBoundingBox().inflate(40))) c.orphan();
        }
        boolean first = !dead;
        super.die(source);
        if (first && level() instanceof ServerLevel) Showing.finish(Showing.Kind.PAUNCH_ENDS, this, source, getDeathSound());
    }

    /** Peaceful difficulty takes it away, and does not kill it. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) Prompts.cancel(this);
        if (reason == RemovalReason.DISCARDED && place != null && level() instanceof ServerLevel server && isAlive()) Casts.paunches(server).remove(place);
        super.remove(reason);
    }

    /** Everything it still had in it, and then it lies there. Nobody is going to carry it away. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (level() instanceof ServerLevel server) {
            int deathTime = since();
            if (deathTime > 0 && deathTime < 100 && deathTime % 7 == 3) {
                Vec3 at = toWorld(new Vec3(random.nextGaussian() * 1.4, 1.5 + random.nextDouble() * 3.5, random.nextGaussian() * 1.4));
                Blood.burst(server, at, at.subtract(position().add(0, 2, 0)).normalize().add(0, 0.4, 0), 30, Blood.Kind.RED);
                playSound(ModSounds.SPIT_LAND.get(), 2.5f, 0.6f + random.nextFloat() * 0.3f);
            }
            if (deathTime == 70 || deathTime == 104) playSound(ModSounds.PAUNCH_BURST.get(), 3.5f, deathTime == 70 ? 0.8f : 0.65f);
            if (this.deathTime > 20 * 60 * 15 && !isRemoved()) remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FLINCH) clientFlinchAge = 0;
        else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------ the rest

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean canBeCollidedWith() { return isAlive(); }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public void push(double x, double y, double z) {}
    @Override public void knockback(double strength, double x, double z) {}
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override protected boolean isSunBurnTick() { return false; }
    @Override protected float getSoundVolume() { return 2.2f; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.PAUNCH_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.PAUNCH_DEATH.get(); }
    @Override public boolean canAttack(LivingEntity target) { return target instanceof Player && super.canAttack(target); }
    /** What holds it goes to every wall. */
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(20, 12, 20); }
}
