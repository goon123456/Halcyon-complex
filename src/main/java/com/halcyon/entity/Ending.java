package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.compat.Corpses;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * How someone's death goes on after the blow that killed them, and what lies there afterwards. They are already dead when it
 * begins, so nothing in it can save them and nothing is lost if it is cut short. The server keeps the one that did it in its
 * place, bleeds and makes the noise; where everything is at each moment is in client/LastMoments.java, which has the same times.
 */
public class Ending extends Entity {
    /** length: ticks until it is over. far: from the middle of the body to the middle of the one that did it. */
    public enum Kind {
        /** The Seeper: skin, then flesh, then what held it together. */
        MELT(186, 0.52),
        /** The Viper: round all of them, tighter with every breath, until everything in there gives way. */
        CRUSH(164, Viper.WRAPPED),
        /** The Echo: one blow, and their head goes on seeing for a while. */
        BEHEAD(114, 1.75),
        /** The Inkhound: an arm, the throat, a leg. */
        MAUL(160, 1.45),
        /** Whatever swallowed them: skin first, their face last, and then what is left comes up again. */
        DIGEST(246, 2),
        /** The Guise: down the back, and then off over the front, like a shirt. */
        FLAY(172, 0.78),
        /** The Likeness: their face goes in between the doors of its chest, and stays there. */
        FACE(166, 0.80),
        /** The infection itself: on their knees, and then it is out of them. */
        BIRTH(274, 1.25),
        /** The Frost: the breath out of them, then the warmth, and then it turns round once. */
        SHATTER(190, 1.18),
        /** The Lodger: folded up, behind a shut door, until there is room for it to stay. There is not. */
        FOLD(196, LOCKER - Lodger.AHEAD),
        /** The Weaver's eggs: on their back, and out through the middle of them, all at once. */
        HATCH(204, -0.10),
        /** The Brood Mother, or one of hers: laid down with care, filled, and opened again from the inside. */
        BROOD(224, HELD),
        /** The Cast: their head tipped back, and metal poured in until it runs over. They are left standing. */
        POUR(210, UNDER_IT),
        /** The Paunch, or somebody it has filled: on their knees, under all of it, until it has eaten its way through. */
        DROWNED(216, 1.30),
        /** The Long Man: feet first, into a pipe as wide as his hand. */
        PIPED(214, 2.2),
        /** The Ward: sewn on, and then in, until only their face is left. */
        SEWN(236, 1.15),
        /** The Molt: the same as the Guise does, but this one puts it on. */
        WORN(236, 0.80),
        /** The Litter: every head has hold of something else. */
        QUARTERED(214, 2.35),
        /** The Hollow: it has them on. There is no room in it for two skins, and the other one comes out at the back. */
        EMPTIED(210, 0);

        public final int length;
        private final double far;

        Kind(int length, double far) {
            this.length = length;
            this.far = far;
        }

        private double far(int age) {
            if (this == SHATTER) return far + 0.62 * Tearing.ramp(age, FROZEN + 4, SWING + 4) - 0.72 * Tearing.ramp(age, SMASH + 12, PICK - 4);
            if (this == POUR) return far + 0.42 * Tearing.ramp(age, LETS_GO + 6, LETS_GO + 34);
            if (this == BROOD) return far + 0.22 * Tearing.ramp(age, 60, LAID);
            if (this == BIRTH) return age < BURST + 6 ? 0.12 : 0.12 + (far - 0.12) * Math.min(1, (age - BURST - 6) / 60.0);
            return this == MELT ? age < 54 ? 0.95 : far : this != MAUL ? far : age < 52 ? far : age < 70 ? 1.2 : age < 112 ? 2.0 : 2.0 + 0.7 * Math.min(1, (age - 112) / 20.0);
        }
    }

    // FOLD: how far off the middle of the locker is; the door shuts, each fold, the door opens, they reach the floor, the door shuts for good
    public static final double LOCKER = 1.15;
    public static final int DOOR_SHUT = 26, SEEN = 84, DOOR_OPEN = 128, TIPPED = 134, LANDED = 150, DOOR_LAST = 174;
    public static final int[] FOLDS = {38, 54, 70};

    // CRUSH: when it tightens, when the back breaks, when it lets go, and when they reach the floor
    public static final int[] SQUEEZES = {6, 28, 50, 70};
    public static final int SNAP = 92, UNWIND = 114, SLUMPED = 134;
    // MAUL: the arm, the throat, taking hold of the leg, the leg
    public static final int ARM_BITE = 6, ARM = 34, THROAT = 62, LEG_BITE = 74, LEG = 102;
    // BEHEAD: the body going down, and what it does to the body
    public static final int KNEES = 28, DOWN = 56, AGAIN = 62;
    // MELT: when the skin and the flesh start to go, and when nothing joins the bones any more
    public static final int SKIN = 14, FLESH = 74, LOOSE = 134;

    // DIGEST: when they go under, when the view leaves the stomach, and when it brings up the bones
    public static final int UNDER = 128, OUT = 150, VOMIT = 190;
    /** In the Anaconda: the arm, a leg, the ribs, the back, the neck. */
    public static final int[] CRACKS = {12, 36, 62, 90, 118};
    // FLAY: the claws go in at the neck, it starts to come away, it is off, and what is left reaches the floor. art/creatures/guise.py has the same
    public static final int SLIT = 14, PEEL = 44, OFF = 92, DROPPED = 104;

    // FACE: the doors shut on them, twice more, the face comes off, the rest reaches the floor, and it tries the face on. art/creatures/likeness.py has the same
    public static final int SHUT = 18, CHEW = 36, CHEW_AGAIN = 54, FACE_OFF = 78, FACE_DOWN = 94, TRY_ON = 118;

    // BIRTH: on the floor on their knees, when it comes up, the scream, when it opens them, when it takes their head and arms, and what is left going over
    public static final int KNELT = 16, HOWL = 92, BURST = 130, TAKE = 180, TOPPLE = 176, FLAT = 198;
    public static final int[][] SURGES = {{26, 48}, {60, 86}};
    public static final int[] PIECES = {28, 33, 38, 43, 62, 65, 68, 72, 76, 80, 84};

    // SHATTER: they are ice, it begins to turn, the tails arrive, it picks up a piece, and puts it with the others. art/creatures/frost.py has the same
    public static final int FROZEN = 60, SWING = 78, SMASH = 94, PICK = 126, STUCK = 158;

    // HATCH: on their back, it shows, a hand on it, they are out, and nothing moves but them
    public static final int LAIN = 20, WRITHE = 58, EGGS_OUT = 98, EGGS_STILL = 134;
    private static final int[] YOUNG = {0, 3, 7, 12, 18, 25, 33, 42};
    // BROOD: how far she holds them from her; they are on the floor, nothing of them moves any more, and they open. art/creatures/brood.py has the same
    public static final double HELD = 1.18;
    public static final int LAID = 84, STILL = 104, HATCHED = 150;
    /** When each of the small ones is on them, and when it is in. */
    public static final int[][] CLIMBS = {{16, 78}, {30, 92}, {44, 104}};

    // POUR: how far they stand from it; their face is up, it opens, it pours, it stops, and it lets go of them. art/creatures/cast.py has the same
    public static final double UNDER_IT = 1.02;
    public static final int FACE_UP = 22, POURS = 44, STOPS = 104, LETS_GO = 128;

    // DROWNED: it reaches them, and it stops; and by how much later than in the gel everything goes
    public static final int DRENCH = 20, DRENCHED = 88, LATER = 28;

    // PIPED: it has hold of them, when it pulls, how far down they are after each, when a hand comes for the face, and nothing is left up here
    public static final int[] PULLS = {15, 37, 60, 84, 110, 136, 160, 184};
    public static final float[] DOWN_BY = {0.30f, 0.58f, 0.86f, 1.06f, 1.26f, 1.46f, 1.86f, 2.45f};
    public static final int FACE_HELD = 124, GONE = 189;

    /** When the Molt begins to get into them. */
    public static final int DRESSES = 134;

    public static boolean flays(Kind kind) {
        return kind == Kind.FLAY || kind == Kind.WORN;
    }

    /** QUARTERED: when an arm, a leg, the other arm and the other leg go, when they let go of those, and which limb each head has. */
    public static final int[] PARTED = {74, 50, 96, 124};
    public static final int GIVES = 160;

    // SEWN: every time a needle goes through them, how far out its skin is, when they begin to go in, and when there is only a face
    public static final int[] STITCHES = {12, 24, 35, 46, 57, 88, 101, 114, 126, 138};
    public static final float SKIN_AT = 0.42f;
    public static final int GOES_IN = 112, ONLY_FACE = 204;

    /** How far down they are. */
    public static float sunk(float t) {
        float d = 0;
        for (int i = 0; i < PULLS.length; i++) d += (DOWN_BY[i] - (i == 0 ? 0 : DOWN_BY[i - 1])) * (Tearing.ramp(t, PULLS[i], PULLS[i] + 3) * 1.12f - 0.12f * Tearing.ramp(t, PULLS[i] + 3, PULLS[i] + 9));
        return d;
    }

    // EMPTIED: every time it draws tight, their skin begins to come out, it is out, and it goes for a walk
    public static final int[] WRUNG = {18, 34, 58, 74};
    public static final int SLIPS = 88, SLIPPED = 138, WALKS = 154;

    private static final int LASTS = 20 * 60 * 5;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Ending.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BY = SynchedEntityData.defineId(Ending.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> AGE = SynchedEntityData.defineId(Ending.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HELD_UP = SynchedEntityData.defineId(Ending.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Ending.class, EntityDataSerializers.OPTIONAL_UUID);
    /** What they had on, see Worn. */
    private static final EntityDataAccessor<CompoundTag> WORN = SynchedEntityData.defineId(Ending.class, EntityDataSerializers.COMPOUND_TAG);

    private int age;
    @Nullable private Mob by;
    @Nullable private ServerPlayer who;
    /** The body the Corpse mod left, with their things in it, for as long as it lies under this one. */
    @Nullable private UUID corpse;

    /** On the client: ticks since it began, and everything client/LastMoments.java knows about it. */
    public int clock = -1;
    public Object clientScene;

    public Ending(EntityType<? extends Ending> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    /**
     * An ordinary blow from any of them leaves someone half a heart, so that what kills them is always the part that can be seen.
     * They ask for that much themselves, but Hard difficulty and other mods add to it afterwards, so this has the last word.
     */
    public static void onBlow(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player p) || !event.getSource().is(DamageTypes.MOB_ATTACK) || !(event.getSource().getEntity() instanceof Mob by) || by instanceof Weaverling) return;
        if (!BuiltInRegistries.ENTITY_TYPE.getKey(by.getType()).getNamespace().equals(Halcyon.MODID) || p.isPassenger() && !(by instanceof Butcher)) return; // nothing else can be done to someone in a boat
        event.setNewDamage(Math.min(event.getNewDamage(), Math.max(0, p.getHealth() + p.getAbsorptionAmount() - 1)));
    }

    /** Call this right after the blow. Gives null if they are not dead after all. */
    @Nullable
    static Ending begin(Kind kind, Mob by, @Nullable Entity victim) {
        if (!(victim instanceof ServerPlayer who) || who.isAlive() || !(by.level() instanceof ServerLevel level)) return null;
        Ending e = new Ending(ModEntities.ENDING.get(), level);
        Vec3 from = who.position().add(0, 0.3, 0);
        HitResult floor = level.clip(new ClipContext(from, from.add(0, -4.3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by));
        Vec3 at = floor.getType() == HitResult.Type.MISS ? who.position() : floor.getLocation(), to = by.position().subtract(at);
        float yaw = kind == Kind.BIRTH || kind == Kind.HATCH ? who.getYRot() : kind == Kind.EMPTIED ? by.getYRot() : to.horizontalDistanceSqr() < 0.01 ? by.getYRot() + 180 : (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
        e.moveTo(at.x, at.y, at.z, yaw, 0);
        e.entityData.set(KIND, kind.ordinal());
        e.entityData.set(BY, by.getId());
        e.entityData.set(OWNER, Optional.of(who.getUUID()));
        e.entityData.set(HELD_UP, by instanceof BroodMother);
        e.entityData.set(WORN, Worn.last(who));
        e.by = by;
        e.who = who;
        e.corpse = Corpses.of(who);
        e.cover();
        level.addFreshEntity(e);
        return e;
    }

    /** They are on their back already. */
    void lie() {
        age = LAIN;
        entityData.set(AGE, age);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, 0);
        builder.define(BY, -1);
        builder.define(AGE, 0);
        builder.define(OWNER, Optional.empty());
        builder.define(HELD_UP, false);
        builder.define(WORN, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (AGE.equals(key) && level().isClientSide && (clock < 0 || Math.abs(clock - entityData.get(AGE)) > 6)) clock = entityData.get(AGE);
    }

    public Kind kind() {
        return Kind.values()[Mth.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
    }

    @Nullable
    public UUID owner() {
        return entityData.get(OWNER).orElse(null);
    }

    /** What they had on when they died. Only to look at. */
    public CompoundTag worn() {
        return entityData.get(WORN);
    }

    /** The id of the one that did it. */
    public int by() {
        return entityData.get(BY);
    }

    /** On the server: how far it is, for the one that did it. */
    int age() {
        return age;
    }

    /** Nothing left for the one that did it to do here. Whoever it was may also have had enough and gone. */
    boolean over() {
        return age >= kind().length || who == null || isRemoved();
    }

    /** A point given as left, up, forward from where they stood. Forward is where the one that did it is. */
    public Vec3 out(double x, double y, double z) {
        return position().add(new Vec3(x, y, z).yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            clock++;
            return;
        }
        age++;
        if (age % 20 == 0 && age < kind().length + 60) entityData.set(AGE, age);
        if (who != null) {
            if (who.isRemoved() || who.isAlive()) who = null;
            else who.deathTime = Math.min(who.deathTime, 8); // the game takes the dead away after a second, and everything they can see with them
        }
        if (by != null && (over() || !by.isAlive() || by.isRemoved())) by = null;
        if (by != null) keep();
        if (age <= kind().length + 20) switch (kind()) {
            case MELT -> melt(server);
            case CRUSH -> crush(server);
            case BEHEAD -> behead(server);
            case MAUL -> maul(server);
            case DIGEST -> digest(server);
            case FLAY, WORN -> flay(server);
            case FACE -> face(server);
            case BIRTH -> birth(server);
            case SHATTER -> shatter(server);
            case FOLD -> fold(server);
            case HATCH -> hatch(server);
            case BROOD -> brood(server);
            case POUR -> pour(server);
            case DROWNED -> drowned(server);
            case PIPED -> piped(server);
            case SEWN -> sewn(server);
            case QUARTERED -> quartered(server);
            case EMPTIED -> emptied(server);
        }
        cover();
        if (age > LASTS && (corpse == null || Corpses.bones(corpse, this))) discard();
    }

    /** One body, and it lasts for as long as their things are in it. */
    private void cover() {
        if (!Corpses.cover(corpse, this, out(0, 0, middle()), getYRot())) corpse = null;
    }

    /** Whether they lie still, and nothing is busy with them any more. */
    boolean done() {
        return age > kind().length + 20 && kind() != Kind.MELT && kind() != Kind.SHATTER && kind() != Kind.DIGEST && kind() != Kind.POUR && kind() != Kind.DROWNED && kind() != Kind.PIPED && kind() != Kind.SEWN; // there has to be something left
    }

    /** How far from where they stood the middle of what is left of them lies. */
    double middle() {
        return switch (kind()) {
            case MELT -> 0.27;
            case CRUSH -> -0.42;
            case BEHEAD -> 0.18;
            case MAUL -> 0.5;
            case DIGEST -> 0.27;
            case FLAY, WORN -> -0.35;
            case FACE -> -0.62;
            case BIRTH -> -0.45;
            case SHATTER -> -0.40;
            case FOLD -> 0.05;
            case HATCH -> 0;
            case BROOD -> -0.25;
            case POUR -> 0;
            case DROWNED -> 0.27;
            case PIPED -> 0;
            case SEWN -> 0.4;
            case QUARTERED -> 0;
            case EMPTIED -> -0.95;
        };
    }

    /** Holds it where it has to be. */
    private void keep() {
        if (by instanceof Lodger || by instanceof Crawler || by instanceof Paunch || by instanceof LongMan || by instanceof Hollow) return; // it is where its locker is, or already in them
        if (kind() == Kind.HATCH) { // in there until it is time, and then it stays to eat
            if (age < EGGS_OUT) {
                Vec3 in = out(0, 0.12, -0.12);
                by.setDeltaMovement(Vec3.ZERO);
                by.setPos(in.x, in.y, in.z);
            }
            return;
        }
        Vec3 at = out(0, 0, by instanceof Swallower s ? s.reach() : by instanceof Molt m ? m.reach() : kind().far(age));
        by.getNavigation().stop();
        double most = kind() == Kind.MELT ? 0.05 : 0.22;
        by.setDeltaMovement(Mth.clamp(at.x - by.getX(), -most, most), Math.min(0, by.getDeltaMovement().y), Mth.clamp(at.z - by.getZ(), -most, most));
        by.setYRot(getYRot() + (kind() == Kind.BIRTH ? 0 : 180));
        by.setYBodyRot(by.getYRot());
        by.setYHeadRot(by.getYRot());
        by.setXRot(0);
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        playSound(sound, volume, pitch * (0.97f + random.nextFloat() * 0.06f));
    }

    /** Their voice. They only have the one, so whatever it was in the middle of stops. */
    static void voice(Entity from, SoundEvent sound, float volume, float pitch) {
        if (!(from.level() instanceof ServerLevel server)) return;
        for (DeferredHolder<SoundEvent, SoundEvent> old : List.of(ModSounds.ENDING_SCREAM, ModSounds.ENDING_DROWN, ModSounds.ENDING_SQUEEZED, ModSounds.ENDING_CHOKE, ModSounds.ENDING_BREATH, ModSounds.STOMACH_SCREAM, ModSounds.ENDING_DIGEST, ModSounds.FIT_SCREAM))
            for (ServerPlayer p : server.players()) if (p.distanceToSqr(from) < 48 * 48) p.connection.send(new ClientboundStopSoundPacket(old.getId(), SoundSource.PLAYERS));
        server.playSound(null, from.getX(), from.getY() + 1, from.getZ(), sound, SoundSource.PLAYERS, volume, pitch * (0.97f + from.getRandom().nextFloat() * 0.06f));
    }

    private void gore(float amount) {
        if (who != null) PacketDistributor.sendToPlayer(who, new GorePayload(amount));
    }

    private void bleed(ServerLevel server, Vec3 at, double x, double y, double z, float amount) {
        Blood.burst(server, at, new Vec3(x, y, z).yRot(-getYRot() * Mth.DEG_TO_RAD), amount, Blood.Kind.RED);
    }

    private void melt(ServerLevel server) {
        if (age == 2) sound(ModSounds.ENDING_MELT.get(), 1.5f, 1);
        if (age == 8) voice(this, ModSounds.ENDING_DROWN.get(), 2.2f, 1);
        if (age == 96) voice(this, ModSounds.ENDING_BREATH.get(), 1.6f, 0.9f);
        if (age == 26 || age == 58 || age == 90 || age == 126) sound(ModSounds.ENDING_SQUELCH.get(), 1.3f, 0.85f);
        if (age == 40 || age == 78 || age == 112) sound(ModSounds.ENDING_SLOUGH.get(), 1.4f, age == 112 ? 0.8f : 1);
        if (age == LOOSE + 26) sound(ModSounds.ENDING_BONES.get(), 1.3f, 1);
    }

    private void drowned(ServerLevel server) {
        if (age == 2) voice(this, ModSounds.ENDING_SCREAM.get(), 2.3f, 1);
        if (age == 1) sound(by instanceof Paunch ? ModSounds.PAUNCH_HEAVE.get() : ModSounds.CUD_SPIT.get(), 3f, 1);
        if (age == 9) sound(ModSounds.GORE_DROP.get(), 0.9f, 1.3f);
        if (age == DRENCH - 3) sound(ModSounds.PAUNCH_SPEW.get(), by instanceof Paunch ? 3.5f : 1.6f, by instanceof Paunch ? 1 : 1.35f);
        if (age == DRENCH + 6) voice(this, ModSounds.ENDING_DROWN.get(), 2.4f, 1);
        if (age == DRENCH || age == DRENCH + 22 || age == DRENCH + 46) gore(0.25f);
        if (age > DRENCH && age < DRENCHED && age % 13 == 0) sound(ModSounds.SPIT_LAND.get(), 1.4f, 0.8f);
        if (age == DRENCH + 26 || age == DRENCHED - 8) sound(ModSounds.SPIT_HISS.get(), 1.6f, 0.9f);
        int in = age - LATER;
        if (in == 40 || in == 78 || in == 112) sound(ModSounds.ENDING_SLOUGH.get(), 1.4f, in == 112 ? 0.8f : 1);
        if (in == 58 || in == 90 || in == 126) sound(ModSounds.ENDING_SQUELCH.get(), 1.3f, 0.85f);
        if (in == 88) voice(this, ModSounds.ENDING_BREATH.get(), 1.7f, 0.85f);
        if (in > 30 && in < LOOSE && in % 9 == 0) bleed(server, out(random.nextGaussian() * 0.15, 0.9, random.nextGaussian() * 0.15), random.nextGaussian() * 0.2, 0, random.nextGaussian() * 0.2, 4);
        if (in == LOOSE + 26) sound(ModSounds.ENDING_BONES.get(), 1.5f, 1);
    }

    private void sewn(ServerLevel server) {
        if (age == 2) voice(this, ModSounds.ENDING_SCREAM.get(), 2.3f, 1);
        for (int i = 0; i < STITCHES.length; i++) {
            if (age != STITCHES[i]) continue;
            sound(ModSounds.WARD_STITCH.get(), 1.8f, 1.05f - 0.02f * i);
            if (i % 3 == 1) sound(ModSounds.GORE_STRETCH.get(), 1.5f, 0.9f);
            if (i == 3 || i == 6) voice(this, ModSounds.ENDING_SCREAM.get(), 2.5f, 1.12f);
            if (i == 8) voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1);
            Vec3 at = out(random.nextGaussian() * 0.2, 2.9 + random.nextGaussian() * 0.25, 0.2);
            bleed(server, at, random.nextGaussian() * 0.2, 0.15, -0.4, 5);
            gore(0.10f);
        }
        if (age > GOES_IN && age < ONLY_FACE) {
            if (age % 24 == 0) sound(ModSounds.ENDING_SQUELCH.get(), 1.6f, 0.8f);
            if (age % 17 == 0) sound(ModSounds.GORE_STRETCH.get(), 1.2f, 0.7f);
            if (age % 6 == 0) bleed(server, out(0.25 * random.nextGaussian(), 2.6, 0.35), 0, -0.1, -0.15, 3);
        }
        if (age == ONLY_FACE + 6) voice(this, ModSounds.ENDING_BREATH.get(), 1.8f, 1);
    }

    private void quartered(ServerLevel server) {
        if (age == 2) voice(this, ModSounds.ENDING_SCREAM.get(), 2.3f, 1);
        if (age == 14 || age == 30 || age == 44) {
            sound(ModSounds.GORE_STRETCH.get(), 1.8f, 0.9f + age * 0.004f);
            if (by != null) by.playSound(ModSounds.DOG_GROWL.get(), 2, 0.75f);
        }
        if (age == 32) voice(this, ModSounds.ENDING_SCREAM.get(), 2.7f, 1.12f);
        double[][] at = {{0.12, 1.45, 0.15}, {-0.28, 2.05, 0.15}, {0.28, 2.05, 0.15}, {-0.12, 1.45, 0.15}};
        for (int i = 0; i < 4; i++) {
            if (age > PARTED[i] - 9 && age < PARTED[i] && age % 3 == 0) bleed(server, out(at[i][0], at[i][1], at[i][2]), random.nextGaussian() * 0.2, 0.2, 0.2, 4);
            if (age == PARTED[i]) {
                sound(ModSounds.GORE_TEAR.get(), 2.3f, 1.05f - 0.04f * i);
                sound(ModSounds.GORE_CRUNCH.get(), 1.7f, 1.1f);
                bleed(server, out(at[i][0], at[i][1], at[i][2]), at[i][0] * 2.4, 0.3, 0.5, 34);
                gore(0.3f);
                if (i == 1) voice(this, ModSounds.ENDING_SCREAM.get(), 2.8f, 1.2f);
                if (i == 0) voice(this, ModSounds.ENDING_CHOKE.get(), 2.3f, 1.05f);
            }
            if (age > PARTED[i] && age < PARTED[3] && age % 4 == i) bleed(server, out(at[i][0], at[i][1], at[i][2]), at[i][0], 0.1, 0.1, 6);
        }
        if (age == PARTED[3] + 12) {
            sound(ModSounds.GORE_DROP.get(), 1.8f, 0.9f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.7f, 0.85f);
            bleed(server, out(0, 0.2, 0), 0, 0.3, 0, 24);
        }
        if (age > PARTED[3] + 16 && age < GIVES && age % 11 == 0) sound(ModSounds.GORE_CRUNCH.get(), 1.2f, 1.15f); // they are not only holding on
        if (age == GIVES + 10) sound(ModSounds.GORE_DROP.get(), 1.4f, 1.1f);
    }

    private void emptied(ServerLevel server) {
        if (age == 1) voice(this, ModSounds.ENDING_DROWN.get(), 2.2f, 1.05f); // through somebody else's mouth
        for (int i = 0; i < WRUNG.length; i++) {
            if (age == WRUNG[i] - 6) sound(ModSounds.GORE_STRETCH.get(), 1.7f, 0.95f - 0.05f * i);
            if (age != WRUNG[i]) continue;
            sound(ModSounds.ENDING_SNAP.get(), 1.5f + 0.15f * i, 1.1f - 0.07f * i);
            if (i > 0) sound(ModSounds.GORE_CRUNCH.get(), 1.4f, 0.85f);
            if (i == 1) voice(this, ModSounds.ENDING_SQUEEZED.get(), 2.3f, 1.05f);
            if (i == 2) voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1);
            gore(0.12f + 0.08f * i);
            for (int s = -1; s <= 1; s++) bleed(server, out(s * 0.08, s == 0 ? 1.50 : 1.66, 0.22), s * 0.15, s == 0 ? 0.05 : 0.12, 0.45, 5 + 4 * i); // out of its eyes, and its mouth
        }
        if (age > WRUNG[1] && age < SLIPS && age % 5 == 0) bleed(server, out(0, 1.0 + random.nextFloat() * 0.6, -0.16), random.nextGaussian() * 0.1, 0, -0.2, 4);
        if (age == SLIPS - 2) {
            sound(ModSounds.ENDING_UNZIP.get(), 1.7f, 0.8f);
            sound(ModSounds.GORE_TEAR.get(), 1.5f, 0.9f);
            bleed(server, out(0, 1.45, -0.2), 0, 0.15, -0.6, 28);
        }
        if (age == SLIPS + 4 || age == SLIPS + 26) sound(ModSounds.ENDING_PEEL.get(), 1.8f, age == SLIPS + 4 ? 0.95f : 0.85f);
        if (age > SLIPS && age < SLIPPED && age % 6 == 0) bleed(server, out(random.nextGaussian() * 0.08, 1.2, -0.22), random.nextGaussian() * 0.1, 0, -0.25, 6);
        if (age == SLIPPED - 2) {
            sound(ModSounds.ENDING_SLOUGH.get(), 1.8f, 0.9f);
            sound(ModSounds.GORE_DROP.get(), 0.8f, 1.3f);
            bleed(server, out(0, 0.15, -0.9), 0, 0.2, -0.1, 14);
        }
        if (age == SLIPPED + 8) sound(ModSounds.GORE_STRETCH.get(), 1.2f, 1.15f);
        if (age == WALKS - 4) sound(ModSounds.HOLLOW_BREATH.get(), 1.8f, 0.85f);
    }

    private void piped(ServerLevel server) {
        if (age == 1) sound(ModSounds.LONGMAN_ARM.get(), 1.6f, 0.9f);
        if (age == 3) voice(this, ModSounds.ENDING_SCREAM.get(), 2.3f, 1.05f);
        for (int i = 0; i < PULLS.length; i++) {
            if (age != PULLS[i]) continue;
            sound(ModSounds.LONGMAN_CRACK.get(), 1.5f + 0.1f * i, 1.1f - 0.04f * i);
            sound(i % 2 == 0 ? ModSounds.GORE_STRETCH.get() : ModSounds.ENDING_SQUELCH.get(), 1.6f, 0.85f);
            if (i == 1) voice(this, ModSounds.ENDING_SCREAM.get(), 2.7f, 1.15f);
            if (i == 3) voice(this, ModSounds.ENDING_SQUEEZED.get(), 2.3f, 1);
            if (i == 4) voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1);
            if (i == 6) sound(ModSounds.GORE_CRUNCH.get(), 2.2f, 0.75f); // that was their head
            gore(0.08f + 0.04f * i);
            if (i > 0) for (int k = 0; k < 5; k++) {
                double a = k * 1.257 + i;
                bleed(server, out(0.16 * Math.sin(a), 0.06, 0.16 * Math.cos(a)), 0.35 * Math.sin(a), 0.25 + 0.08 * i, 0.35 * Math.cos(a), 3 + 2 * i);
            }
        }
        if (age == FACE_HELD - 8) sound(ModSounds.LONGMAN_ARM.get(), 1.4f, 1.1f);
        if (age > PULLS[1] && age < GONE && age % 11 == 0) sound(ModSounds.LONGMAN_CRACK.get(), 0.7f, 1.35f);
        if (age > PULLS[2] && age < GONE && age % 5 == 0) bleed(server, out(0.12, 0.05, 0.05), random.nextGaussian() * 0.3, 0.3, random.nextGaussian() * 0.3, 3);
        if (age == GONE + 4) sound(ModSounds.LONGMAN_SLIDE.get(), 1.4f, 0.85f);
        if (age == GONE + 15) sound(ModSounds.LONGMAN_KNOCK.get(), 0.9f, 0.8f);
    }

    private void digest(ServerLevel server) {
        if (age == 1) voice(by == null ? this : by, ModSounds.ENDING_DIGEST.get(), 2.4f, 1);
        if (age == 10 || age == 46 || age == 84 || age == 118 || age == 160) sound(ModSounds.STOMACH_GURGLE.get(), 1.9f, 1);
        if (by instanceof Anaconda) {
            for (int i = 0; i < CRACKS.length; i++) {
                if (age == CRACKS[i] - 5) sound(ModSounds.VIPER_CRUSH.get(), 1.4f, 0.9f);
                if (age != CRACKS[i]) continue;
                sound(ModSounds.ENDING_SNAP.get(), 1.3f + 0.15f * i, 1.2f - 0.09f * i);
                if (i > 1) sound(ModSounds.GORE_CRUNCH.get(), 1.2f, 0.85f);
                gore(0.08f);
            }
        } else if (by instanceof Gullet) {
            if (age > 6 && age < OUT && age % 9 == 0) sound(ModSounds.GORE_CRUNCH.get(), 1.0f + 0.5f * random.nextFloat(), 0.75f + 0.3f * random.nextFloat());
            if (age == 26 || age == 62 || age == 100 || age == 132) {
                sound(ModSounds.GORE_TEAR.get(), 1.7f, 1.1f - 0.002f * age);
                gore(0.12f);
            }
            if (age > 20 && age < OUT && age % 24 == 0) bleed(server, out(0, 1.9, by.position().subtract(position()).horizontalDistance() - 0.4), 0, 0.15, -0.5, 7); // it does not keep its mouth shut
            if (age == VOMIT) bleed(server, out(0, 1.2, 1.4), 0, 0.2, -0.8, 30);
        } else {
            if (age == 6 || age == 30 || age == 56 || age == 92) sound(ModSounds.GORE_STRETCH.get(), 1.4f, 0.8f + 0.002f * age);
            if (age == 40 || age == 78 || age == 122) sound(ModSounds.ENDING_BREATH.get(), 1.2f, 0.62f + 0.001f * age); // the others
        }
        if (age == 34 || age == 72 || age == 108) sound(ModSounds.ENDING_SLOUGH.get(), 1.3f, age == 108 ? 0.8f : 1);
        if (age == 24 || age == 60 || age == 96 || age == 134) sound(ModSounds.ENDING_SQUELCH.get(), 1.3f, 0.8f);
        if (age == 12 || age == 40) gore(0.12f);
        if (age == 172) sound(ModSounds.STOMACH_BELCH.get(), 2f, 1);
        if (age == VOMIT - Swallower.RETCH) sound(ModSounds.STOMACH_VOMIT.get(), 2f, 1);
        if (age == VOMIT + 13) sound(ModSounds.ENDING_BONES.get(), 1.4f, 1);
    }

    private void crush(ServerLevel server) {
        for (int i = 0; i < SQUEEZES.length; i++) if (age == SQUEEZES[i]) {
            sound(ModSounds.VIPER_CRUSH.get(), 1.5f, 1 + 0.04f * i);
            if (i < 3) voice(this, ModSounds.ENDING_SQUEEZED.get(), 2f, 1.08f - 0.09f * i);
            else sound(ModSounds.ENDING_GASP.get(), 1.3f, 0.85f);
            sound(ModSounds.ENDING_SQUELCH.get(), 0.7f + 0.2f * i, 0.8f);
            gore(0.05f);
        }
        for (int i = 1; i < SQUEEZES.length; i++) if (age == SQUEEZES[i] + 3) sound(ModSounds.ENDING_SNAP.get(), 0.8f + 0.2f * i, 1.35f - 0.1f * i); // ribs
        if (age == 1) sound(ModSounds.VIPER_WRAP.get(), 1.6f, 1.1f);
        if (age == SQUEEZES[3] + 4) bleed(server, out(0, 1.72, 0.28), 0, 0.1, 0.5, 6);
        if (age == SNAP) {
            sound(ModSounds.ENDING_SNAP.get(), 2f, 0.9f);
            sound(ModSounds.GORE_CRUNCH.get(), 1.8f, 0.8f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.9f, 0.75f);
            voice(this, ModSounds.ENDING_CHOKE.get(), 2f, 0.95f);
            bleed(server, out(0, 1.72, 0.28), 0, 0.35, 0.8, 22);
            bleed(server, out(0.3, 1.1, 0), 0.6, 0.1, 0, 8);
            bleed(server, out(-0.3, 1.1, 0), -0.6, 0.1, 0, 8);
        }
        if (age > SNAP && age < UNWIND && age % 5 == 0) bleed(server, out(0.05, 1.6, 0.28), 0, -0.1, 0.15, 3);
        if (age == UNWIND) sound(ModSounds.VIPER_SLIDE.get(), 1.2f, 0.9f);
        if (age == SLUMPED) sound(ModSounds.GORE_DROP.get(), 1.0f, 1.1f);
    }

    private void behead(ServerLevel server) {
        Vec3 neck = out(0, 1.42, 0);
        if (age == 1) {
            sound(ModSounds.ENDING_SLICE.get(), 2f, 1);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.6f, 1.1f);
            bleed(server, neck, -0.7, 0.5, -0.2, 26);
            bleed(server, neck, 0.3, 0.9, 0, 16);
            gore(0.35f);
        }
        if (age > 1 && age < KNEES + 6 && age % 2 == 0) { // for as long as the heart does not know
            float beat = 0.4f + 0.6f * Math.abs(Mth.sin(age * 0.42f)), left = 1 - age / (float) (KNEES + 10);
            bleed(server, age < KNEES ? neck : out(0, Mth.lerp((age - KNEES) / 8f, 1.42f, 1.05f), 0), random.nextGaussian() * 0.12, 0.95, random.nextGaussian() * 0.12 + 0.1, 11 * beat * left + 1);
        }
        if (age == 7) voice(this, ModSounds.ENDING_BREATH.get(), 1.8f, 1.15f); // what is left in the neck
        if (age == KNEES + 9) sound(ModSounds.GORE_DROP.get(), 0.9f, 1.25f);
        if (age == DOWN) {
            sound(ModSounds.GORE_DROP.get(), 1.3f, 0.95f);
            bleed(server, out(0, 0.15, 0.85), 0, 0.3, 0.6, 10);
        }
        if (age == AGAIN + 7 || age == AGAIN + 29) {
            sound(ModSounds.GORE_CRUNCH.get(), 1.2f, 1.1f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.7f, 1);
            bleed(server, out(0, 0.25, 0.45), random.nextGaussian() * 0.4, 0.8, -0.4, 14);
        }
    }

    private void maul(ServerLevel server) {
        if (age == ARM_BITE) {
            sound(ModSounds.BITE.get(), 1.7f, 0.85f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.4f, 1.05f);
            voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, 0.95f);
            bleed(server, out(0.3, 0.7, 0.35), 0, 0.4, 0, 9);
            gore(0.14f);
        }
        if (age == ARM_BITE + 6 || age == LEG_BITE + 8) sound(ModSounds.GORE_STRETCH.get(), 1.5f, 1.1f);
        if (age > ARM_BITE + 8 && age < ARM && age % 4 == 0) bleed(server, out(0.30, 0.35, -0.1), 0.2, 0.4, 0.2, 3);
        if (age == ARM) {
            sound(ModSounds.GORE_TEAR.get(), 2f, 1.1f);
            voice(this, ModSounds.ENDING_SCREAM.get(), 2.6f, 1.1f);
            bleed(server, out(0.30, 0.35, -0.2), 0.3, 0.7, 0.5, 28);
            gore(0.2f);
        }
        if (age > ARM && age < THROAT && age % 4 == 0) bleed(server, out(0.30, 0.25, -0.2), 0.7, 0.35, 0.1, 9 - (age - ARM) * 0.2f);
        if (age == THROAT) {
            sound(ModSounds.GORE_CRUNCH.get(), 2f, 0.9f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.9f);
            voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1);
            bleed(server, out(0, 0.30, -0.34), 0, 0.8, 0.3, 30);
            gore(0.62f);
        }
        if (age > THROAT && age < LEG && age % 5 == 0) bleed(server, out(0, 0.28, -0.34), random.nextGaussian() * 0.2, 0.5, 0.2, 5);
        if (age == LEG_BITE + 14 || age == LEG + 1 || age == LEG + 18 || age == LEG + 30) sound(ModSounds.ENDING_SQUELCH.get(), 1.5f, 0.9f);
        if (age == LEG_BITE) {
            sound(ModSounds.BITE.get(), 1.6f, 0.8f);
            bleed(server, out(-0.12, 0.3, 0.75), 0, 0.5, 0.2, 10);
        }
        if (age == LEG) {
            sound(ModSounds.GORE_TEAR.get(), 2.2f, 0.95f);
            bleed(server, out(-0.12, 0.25, 0.55), 0, 0.5, 0.9, 36);
        }
        if (age > LEG && age < kind().length && age % 6 == 0) bleed(server, out(-0.12, 0.15, 0.50), 0, 0.15, 0.5, 4);
        if (age == kind().length - 30) sound(ModSounds.GROWL.get(), 1.4f, 0.85f);
    }

    private void flay(ServerLevel server) {
        if (age == 3) voice(this, ModSounds.ENDING_SCREAM.get(), 1.8f, 0.95f);
        if (age == SLIT) {
            sound(ModSounds.ENDING_UNZIP.get(), 2f, 1);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.4f, 1.1f);
            voice(this, ModSounds.ENDING_SCREAM.get(), 2.5f, 1.12f);
            bleed(server, out(0, 1.70, -0.14), 0, 0.3, -0.7, 14);
            gore(0.4f);
        }
        if (age > SLIT && age < PEEL && age % 3 == 0) bleed(server, out(0, Mth.lerp((age - SLIT) / (float) (PEEL - SLIT), 1.65f, 0.95f), -0.14), random.nextGaussian() * 0.15, 0.1, -0.45, 6);
        if (age == PEEL) {
            sound(ModSounds.ENDING_PEEL.get(), 2.2f, 1);
            voice(this, ModSounds.ENDING_SCREAM.get(), 2.8f, 1.2f);
            gore(0.6f);
        }
        if (age > PEEL && age < OFF && age % 4 == 0) { // from wherever it is coming away
            float y = Mth.lerp((age - PEEL) / (float) (OFF - PEEL), 2.0f, 0.4f);
            for (int s = -1; s <= 1; s += 2) bleed(server, out(s * 0.22, y, 0.02), s * 0.35, -0.2, 0.15, 5);
        }
        if (age == PEEL + 16 || age == PEEL + 32) sound(ModSounds.GORE_STRETCH.get(), 1.5f, 1.15f);
        if (age == OFF) {
            sound(ModSounds.GORE_TEAR.get(), 1.9f, 1.15f);
            voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1.05f);
            bleed(server, out(0, 1.1, 0.12), 0, 0.2, 0.6, 24);
        }
        if (age == DROPPED) {
            sound(ModSounds.GORE_DROP.get(), 1.4f, 0.95f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.7f, 0.85f);
            bleed(server, out(0, 0.2, -0.3), 0, 0.3, -0.2, 20);
        }
        if (age == DROPPED + 16) voice(this, ModSounds.ENDING_BREATH.get(), 1.7f, 1.05f); // they are not as dead as they should be
        if (age == DROPPED + 24 && kind() == Kind.FLAY) sound(ModSounds.GUISE_CALL.get(), 1.5f, 1);
        if (kind() == Kind.WORN && by != null) {
            if (age == DRESSES || age == DRESSES + 14 || age == DRESSES + 29) by.playSound(ModSounds.MOLT_PEEL.get(), 2, 0.85f);
            if (age == DRESSES + 8) by.playSound(ModSounds.GORE_STRETCH.get(), 1.6f, 0.8f);
            if (age == DRESSES + 52) voice(by, ModSounds.ENDING_BREATH.get(), 2, 0.85f); // it tries their voice as well
        }
    }

    private void face(ServerLevel server) {
        if (age == 2) voice(this, ModSounds.ENDING_SCREAM.get(), 2.4f, 1.05f);
        if (age == 4) sound(ModSounds.LIKENESS_BREATH.get(), 2f, 0.8f);
        if (age == SHUT || age == CHEW || age == CHEW_AGAIN) {
            sound(ModSounds.GORE_CRUNCH.get(), 2f, age == SHUT ? 1 : 0.88f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.85f);
            if (age != CHEW_AGAIN) voice(this, ModSounds.ENDING_SQUEEZED.get(), 2.2f, age == SHUT ? 1.12f : 0.95f); // from inside
            for (int s = -1; s <= 1; s += 2) bleed(server, out(s * 0.27, 1.45, 0.48), s * 0.45, 0.25, -0.35, age == SHUT ? 16 : 10);
            gore(age == SHUT ? 0.6f : 0.1f);
        }
        if (age > SHUT && age < FACE_OFF && age % 5 == 0) bleed(server, out(random.nextGaussian() * 0.1, 1.25, 0.5), 0, -0.3, -0.05, 4);
        if (age == CHEW_AGAIN + 6) sound(ModSounds.GORE_STRETCH.get(), 1.8f, 1.05f);
        if (age == FACE_OFF - 12) sound(ModSounds.ENDING_PEEL.get(), 1.8f, 1.15f);
        if (age == FACE_OFF) {
            sound(ModSounds.GORE_TEAR.get(), 2.2f, 1.1f);
            voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1);
            bleed(server, out(0, 1.45, 0.45), 0, 0.3, -0.7, 30);
        }
        if (age == FACE_DOWN) {
            sound(ModSounds.GORE_DROP.get(), 1.3f, 1);
            bleed(server, out(0, 0.35, -1.1), 0, 0.4, 0, 14);
        }
        if (age > FACE_DOWN && age < TRY_ON + 20 && age % 7 == 0) bleed(server, out(0, 0.35, -1.1), random.nextGaussian() * 0.12, 0.3, random.nextGaussian() * 0.12, 4);
        if (age == FACE_DOWN + 10) voice(this, ModSounds.ENDING_BREATH.get(), 1.7f, 0.95f);
        if (age == TRY_ON) sound(ModSounds.LIKENESS_DRESS.get(), 1.6f, 1.1f);
        if (age == TRY_ON + 14) sound(ModSounds.LIKENESS_CALL.get(), 1.8f, 1);
    }

    private void shatter(ServerLevel server) {
        if (age == 1) sound(ModSounds.FROST_INHALE.get(), 2.4f, 1.25f);
        if (age == 3) voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, 1);
        if (age == 8) sound(ModSounds.FROST_FREEZE.get(), 2.2f, 1);
        if (age == 26) voice(this, ModSounds.ENDING_CHOKE.get(), 2f, 1.05f); // there is nothing left to do it with
        if (age > 8 && age < FROZEN && age % 2 == 0) { // out of them, and into it
            Vec3 lips = out(0, 1.58, 0.28), way = out(0, 1.92, 0.62).subtract(lips).normalize();
            for (int i = 0; i < 3; i++) server.sendParticles(age < 44 ? ModParticles.BREATH.get() : ModParticles.FLAKE.get(), lips.x + random.nextGaussian() * 0.04, lips.y, lips.z + random.nextGaussian() * 0.04, 0, way.x, way.y, way.z, 0.12);
        }
        if (age == FROZEN - 8 || age == FROZEN + 2) sound(ModSounds.FROST_CHIP.get(), 1.4f, 0.8f);
        if (age == SWING) sound(ModSounds.FROST_SWEEP.get(), 2.4f, 0.9f);
        if (age == SMASH) {
            sound(ModSounds.FROST_SHATTER.get(), 3f, 1);
            sound(ModSounds.GORE_CRUNCH.get(), 1.6f, 0.8f);
            for (int i = 0; i < 4; i++) {
                Vec3 at = out(0, 0.5 + i * 0.4, 0);
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.RIME.get().defaultBlockState()), at.x, at.y, at.z, 16, 0.18, 0.2, 0.18, 0.25);
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), at.x, at.y, at.z, 7, 0.15, 0.2, 0.15, 0.25);
                bleed(server, at, 0.6, 0.2, -0.5, 5); // not all of it was frozen yet
            }
        }
        if (age == SMASH + 9 || age == SMASH + 13 || age == SMASH + 19) sound(ModSounds.FROST_CHIP.get(), 1.5f, age == SMASH + 9 ? 0.9f : 1.2f);
        if (age == SMASH + 30) sound(ModSounds.FROST_CHIP.get(), 1.2f, 0.75f); // the leg that was still standing
        if (age == PICK) sound(ModSounds.FROST_CHIP.get(), 1.1f, 1.1f);
        if (age == PICK + 10) sound(ModSounds.FROST_GROWL.get(), 1.5f, 1.1f);
        if (age == STUCK) {
            sound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.8f);
            sound(ModSounds.GORE_STRETCH.get(), 1.4f, 0.9f);
        }
        if (age == STUCK + 16) sound(ModSounds.FROST_FREEZE.get(), 1.3f, 1.3f);
    }

    private void pour(ServerLevel server) {
        if (age == 1) sound(ModSounds.CAST_GROWL.get(), 1.8f, 0.75f);
        if (age == 6) voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, 1);
        if (age == FACE_UP + 6) voice(this, ModSounds.ENDING_CHOKE.get(), 1.8f, 1.1f); // with a hand under the jaw
        if (age == POURS - 4) sound(ModSounds.CAST_FILL.get(), 2.8f, 1);
        if (age == POURS + 3) voice(this, ModSounds.ENDING_DROWN.get(), 2.2f, 0.95f);
        if (age > POURS && age < STOPS && age % 2 == 0) server.sendParticles(ModParticles.EMBER.get(), out(0, 1.72, 0.12).x, getY() + 1.72, out(0, 1.72, 0.12).z, 3, 0.10, 0.05, 0.10, 0.09);
        if (age > POURS + 40 && age < STOPS + 14 && age % 9 == 0) com.halcyon.deco.Slag.spill(server, blockPosition().offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1));
        if (age == STOPS + 6 || age == STOPS + 58) sound(ModSounds.CAST_SET.get(), 1.8f, age == STOPS + 6 ? 1 : 0.85f);
        if (age == LETS_GO + 2) sound(ModSounds.CAST_CHIP.get(), 1.2f, 0.7f);
        if (age == LETS_GO + 34) sound(ModSounds.CAST_GROWL.get(), 1.4f, 0.9f);
        if (age > STOPS && age < STOPS + 60 && age % 7 == 0) server.sendParticles(ModParticles.STEAM.get(), getX(), getY() + 1.4, getZ(), 1, 0.2, 0.4, 0.2, 0.01);
    }

    private void fold(ServerLevel server) {
        if (age == 1) sound(ModSounds.LODGER_GROAN.get(), 1.8f, 0.8f);
        if (age == 6) voice(this, ModSounds.ENDING_SCREAM.get(), 1.8f, 0.92f);
        if (age == DOOR_SHUT + 2) sound(ModSounds.LODGER_DOOR.get(), 2.2f, 0.8f);
        for (int i = 0; i < FOLDS.length; i++) {
            if (age == FOLDS[i] - 8) sound(ModSounds.GORE_STRETCH.get(), 1.2f, 0.9f);
            if (age != FOLDS[i]) continue;
            sound(ModSounds.ENDING_SNAP.get(), 1.8f, 1.05f - 0.12f * i);
            sound(ModSounds.GORE_CRUNCH.get(), 1.5f, 0.9f - 0.08f * i);
            voice(this, i < 2 ? ModSounds.ENDING_SQUEEZED.get() : ModSounds.ENDING_CHOKE.get(), 1.7f, 1 - 0.06f * i);
            rattle();
            gore(0.35f);
        }
        if (age > FOLDS[0] && age < DOOR_OPEN && age % 4 == 0) bleed(server, out(random.nextGaussian() * 0.14, 0.06, LOCKER - 0.55), random.nextGaussian() * 0.08, 0.04, -0.30, 5); // under the door
        if (age == SEEN + 6 || age == SEEN + 17 || age == SEEN + 31) {
            rattle();
            sound(ModSounds.LODGER_KNOCK.get(), 1.8f, 0.8f);
            sound(age == SEEN + 17 ? ModSounds.ENDING_SNAP.get() : ModSounds.GORE_CRUNCH.get(), 1.3f, 0.75f);
        }
        if (age == DOOR_OPEN) sound(ModSounds.LODGER_DOOR.get(), 1.6f, 1);
        if (age == TIPPED + 2) bleed(server, out(0, 0.9, LOCKER - 0.6), 0, 0.15, -0.6, 26);
        if (age == LANDED) {
            sound(ModSounds.GORE_DROP.get(), 1.5f, 0.9f);
            sound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.8f);
            sound(ModSounds.ENDING_BONES.get(), 0.9f, 1.1f);
            bleed(server, out(0, 0.2, 0.1), 0, 0.3, -0.3, 22);
        }
        if (age == LANDED + 8) sound(ModSounds.LODGER_BREATH.get(), 1.6f, 0.9f);
        if (age == DOOR_LAST + 3) sound(ModSounds.LODGER_DOOR.get(), 2f, 0.85f);
    }

    /** The whole locker shakes. */
    private void rattle() {
        com.halcyon.deco.StorageEntity locker = by instanceof Lodger l ? l.locker() : null;
        if (locker != null) locker.twitch();
    }

    private void hatch(ServerLevel server) {
        if (age == 1) voice(this, ModSounds.ENDING_GASP.get(), 1.9f, 1.05f);
        if (age == LAIN - 1) sound(ModSounds.GORE_DROP.get(), 1.1f, 1.1f);
        if (age == LAIN + 4 || age == LAIN + 26 || age == WRITHE + 10 || age == WRITHE + 24) sound(ModSounds.EGGS_SQUIRM.get(), 2.2f, 0.95f + 0.003f * age);
        if (age == LAIN + 6) voice(this, ModSounds.ENDING_SCREAM.get(), 2.4f, 1);
        if (age == WRITHE - 6 || age == WRITHE + 18) sound(ModSounds.GORE_STRETCH.get(), 1.8f, 1.1f);
        if (age == WRITHE) voice(this, ModSounds.FIT_SCREAM.get(), 2.8f, 1.06f);
        if (age == WRITHE + 20 || age == WRITHE + 31) sound(ModSounds.ENDING_SNAP.get(), 1.4f, 1.15f);
        if (age > LAIN && age < EGGS_OUT && age % 19 == 0) gore(0.2f);
        if (age > WRITHE + 16 && age < EGGS_OUT && age % 6 == 0) bleed(server, out(0, 0.32, -0.12), random.nextGaussian() * 0.2, 0.3, random.nextGaussian() * 0.2, 5);
        if (age == EGGS_OUT) {
            sound(ModSounds.EGGS_HATCH.get(), 3f, 1);
            sound(ModSounds.GORE_TEAR.get(), 2.2f, 1.05f);
            for (int s = -1; s <= 1; s++) bleed(server, out(s * 0.08, 0.34, -0.12), s * 0.5, 0.95, s * 0.2 - 0.1, 30);
            gore(0.8f);
            if (by instanceof Weaverling w) w.out();
        }
        for (int i = 0; i < YOUNG.length; i++) if (age == EGGS_OUT + YOUNG[i]) {
            double a = i * 2.4 + 0.6, far = 0.10 + 0.05 * random.nextFloat();
            Vec3 at = out(Math.cos(a) * 0.06, 0.36, -0.12 + Math.sin(a) * 0.08), way = out(Math.cos(a) * far, 0.22 + 0.10 * random.nextFloat(), Math.sin(a) * far).subtract(position());
            Weaverling.spawn(server, at, way);
        }
        if (age > EGGS_OUT && age < EGGS_OUT + 48 && age % 4 == 0) bleed(server, out(random.nextGaussian() * 0.06, 0.30, -0.12), random.nextGaussian() * 0.3, 0.3, random.nextGaussian() * 0.3, 7);
        if (age == EGGS_OUT + 8) voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1.05f);
        if (age == EGGS_OUT + 14 || age == EGGS_OUT + 34 || age == EGGS_OUT + 60) sound(ModSounds.ENDING_SLOUGH.get(), 1.5f, 1.1f);
        if (age == EGGS_STILL + 12) voice(this, ModSounds.ENDING_BREATH.get(), 1.5f, 0.9f);
    }

    private void brood(ServerLevel server) {
        if (age == 1) {
            Host.use(this); // they are full already
        }
        boolean held = entityData.get(HELD_UP);
        if (age == 2) voice(this, ModSounds.ENDING_SCREAM.get(), 2.2f, 1.05f);
        if (age == 4 && held) sound(ModSounds.BROOD_GROWL.get(), 1.6f, 1.15f);
        for (int i = 0; i < CLIMBS.length; i++) {
            int on = CLIMBS[i][0], in = CLIMBS[i][1];
            if (age == on - 10) sound(ModSounds.CRAWLER_CHITTER.get(), 1.4f, 0.95f + 0.08f * i);
            if (age == on) {
                sound(ModSounds.CRAWLER_BITE.get(), 1.5f, 1);
                gore(0.2f);
            }
            if (age == on + 5 && i > 0) voice(this, i == 1 ? ModSounds.ENDING_SCREAM.get() : ModSounds.ENDING_CHOKE.get(), 2.3f, 1.12f);
            if (age > on && age < in && age % 6 == i) bleed(server, out(0.12 * (i - 1), lying(age, held) + 0.25, 0.15), random.nextGaussian() * 0.3, 0.3, random.nextGaussian() * 0.3, 5);
            if (age == in - 14) sound(ModSounds.CRAWLER_BURROW.get(), 1.7f, 0.95f);
            if (age == in) sound(ModSounds.ENDING_SQUELCH.get(), 1.6f, 0.85f);
        }
        if (age == (held ? LAID : 34)) sound(ModSounds.GORE_DROP.get(), held ? 0.5f : 1.1f, 1.1f);
        if (age == STILL) voice(this, ModSounds.ENDING_BREATH.get(), 1.7f, 0.9f);
        if (age == STILL + 8 || age == STILL + 26) sound(ModSounds.HOST_SWELL.get(), 1.8f, 1);
        if (age == STILL + 20 || age == STILL + 36) sound(ModSounds.GORE_STRETCH.get(), 1.7f, 1);
        if (age == HATCHED - 5) sound(ModSounds.ENDING_SNAP.get(), 1.5f, 1.1f);
        if (age == HATCHED) {
            sound(ModSounds.HOST_BURST.get(), 2.6f, 0.95f);
            sound(ModSounds.GORE_TEAR.get(), 1.8f, 1);
            Vec3 at = out(0, 0.35, -0.5);
            for (int i = 0; i < 5; i++) bleed(server, at, random.nextGaussian() * 0.5, 0.8, random.nextGaussian() * 0.5, 22);
            for (int i = 0; i < 3 && Crawler.room(server, at); i++) {
                Vec3 way = new Vec3(1, 0, 0).yRot(i * Mth.TWO_PI / 3 + 0.5f);
                Crawler.hatch(server, at.add(way.scale(0.12)), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, way.scale(0.15).add(0, 0.17, 0));
            }
        }
        if (age > HATCHED && age < HATCHED + 30 && age % 5 == 0) bleed(server, out(0, 0.3, -0.5), random.nextGaussian() * 0.2, 0.3, random.nextGaussian() * 0.2, 6);
        if (age == HATCHED + 26 && held) sound(ModSounds.BROOD_SLEEP.get(), 1.8f, 1.15f);
    }

    /** How high up the middle of them is. client/LastMoments.java has the same. */
    public static float lying(float t, boolean held) {
        return held ? Mth.lerp(Tearing.ramp(t, 58, LAID), 1.42f, 0.135f) : Mth.lerp(Tearing.ramp(t, 8, 34), 0.9375f, 0.135f);
    }

    /** Whether she is there to hold them. One of the small ones can do it alone, but not standing up. */
    public boolean heldUp() {
        return entityData.get(HELD_UP);
    }

    private void birth(ServerLevel server) {
        if (age == 1) voice(this, ModSounds.ENDING_GASP.get(), 1.8f, 1);
        if (age == KNELT - 2) sound(ModSounds.GORE_DROP.get(), 0.9f, 1.3f);
        if (age == KNELT) sound(ModSounds.FIT_RETCH.get(), 1.8f, 1);
        for (int[] s : SURGES) if (age == s[0] - 2) {
            sound(ModSounds.FIT_VOMIT_BLOOD.get(), 2.2f, s == SURGES[0] ? 1 : 0.9f);
            gore(0.2f);
        }
        if (age == 70 || age == 104 || age == 118) sound(ModSounds.STOMACH_GURGLE.get(), 1.8f, 1.1f);
        if (age == HOWL) voice(this, ModSounds.FIT_SCREAM.get(), 3f, 1);
        if (age == HOWL + 14 || age == HOWL + 26) sound(ModSounds.GORE_STRETCH.get(), 1.7f, 1);
        if (age == HOWL + 22 || age == HOWL + 32) sound(ModSounds.ENDING_SNAP.get(), 1.4f, 1.1f); // ribs
        if (age == BURST) {
            sound(ModSounds.OUTGROWTH_BURST.get(), 3f, 1);
            sound(ModSounds.GORE_TEAR.get(), 2f, 0.9f);
            for (int s = -1; s <= 1; s++) bleed(server, out(s * 0.10, 0.75, 0.05), s * 0.6, 0.45, 0.9, 30);
            gore(0.7f);
        }
        if (age > BURST && age < BURST + 44 && age % 4 == 0) bleed(server, out(random.nextGaussian() * 0.08, 0.70, 0.05), random.nextGaussian() * 0.3, 0.15, 0.45, 8);
        if (age == BURST + 14 || age == BURST + 30) sound(ModSounds.ENDING_SLOUGH.get(), 1.6f, 1);
        if (age == BURST + 10) voice(this, ModSounds.ENDING_CHOKE.get(), 2.2f, 1);
        if (age == BURST + 26) sound(ModSounds.OUTGROWTH_GROWL.get(), 2.2f, 1.1f);
        if (age == TAKE) {
            sound(ModSounds.GORE_TEAR.get(), 2.2f, 1.1f);
            sound(ModSounds.GORE_CRUNCH.get(), 2f, 0.95f);
            for (int s = -1; s <= 1; s++) bleed(server, out(s * 0.25, s == 0 ? 1.0 : 0.95, -0.25), s * 0.5, 0.7, 0.1, 18);
        }
        if (age == TAKE + 20) sound(ModSounds.ENDING_SQUELCH.get(), 1.8f, 0.8f);
        if (age == FLAT) sound(ModSounds.GORE_DROP.get(), 1.4f, 0.95f);
        if (age == BURST + 98) sound(ModSounds.OUTGROWTH_GROWL.get(), 2.6f, 0.85f);
    }

    /** Afterwards only a little haze shows that it is not for ever. */
    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.DISCARDED && level() instanceof ServerLevel server) server.sendParticles(ModParticles.HAZE.get(), getX(), getY() + 0.2, getZ(), 6, 0.4, 0.1, 0.4, 0.01);
        super.remove(reason);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(3, 2, 3);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(KIND, tag.getInt("Kind"));
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        if (tag.hasUUID("Corpse")) corpse = tag.getUUID("Corpse");
        entityData.set(WORN, tag.getCompound("Worn"));
        age = Math.max(tag.getInt("Age"), kind().length + 60); // whoever was watching is not any more
        entityData.set(AGE, age);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Kind", entityData.get(KIND));
        tag.putInt("Age", age);
        if (owner() != null) tag.putUUID("Owner", owner());
        if (corpse != null) tag.putUUID("Corpse", corpse);
        tag.put("Worn", worn());
    }
}
