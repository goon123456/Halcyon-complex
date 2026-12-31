package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.compat.Maps;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModSounds;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Something without a skin, that borrows them. It stands among the cows as a cow, or in a village as one of the people there, and comes
 * nearer whenever nobody is looking. Close enough, it comes out. Whoever it kills is what it looks like next.
 * It can be told: real animals keep away from it, its voice is too low, it never grazes, and its head turns after you.
 */
public class Guise extends Butcher implements Maps.Disguised {
    public static final ResourceKey<DamageType> FLAYED = damage("flayed");
    public static final int REVEAL_TICKS = 30, DRESS_TICKS = 44;
    /** What it wears, when nobody is around to be copied. */
    private static final List<String> COMMON = List.of("minecraft:cow", "minecraft:pig", "minecraft:sheep");
    private static final Map<EntityType<?>, SoundEvent> VOICES = Map.of(EntityType.COW, SoundEvents.COW_AMBIENT, EntityType.MOOSHROOM, SoundEvents.COW_AMBIENT, EntityType.PIG, SoundEvents.PIG_AMBIENT,
            EntityType.SHEEP, SoundEvents.SHEEP_AMBIENT, EntityType.GOAT, SoundEvents.GOAT_AMBIENT, EntityType.HORSE, SoundEvents.HORSE_AMBIENT, EntityType.VILLAGER, SoundEvents.VILLAGER_AMBIENT);
    /** What makes one of them look different from the next. */
    private static final List<String> KEPT = List.of("Color", "Sheared", "Variant", "variant", "VillagerData", "Type", "HasLeftHorn", "HasRightHorn");

    private static final EntityDataAccessor<CompoundTag> LOOK = SynchedEntityData.defineId(Guise.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Boolean> DISGUISED = SynchedEntityData.defineId(Guise.class, EntityDataSerializers.BOOLEAN);

    private int near;
    private boolean away;
    @Nullable private Ending ending;

    /** On the client: what it is drawn as while it is disguised, and everything client/GuiseRenderer.java knows about the hide. */
    @Nullable public LivingEntity clientLook;
    public Object clientHide;
    @Nullable public Vec3 clientShed;

    public Guise(EntityType<? extends Guise> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 310).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    /** In the open, by day as well as by night, where the animals are. */
    public static boolean canSpawnInTheOpen(EntityType<? extends Guise> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        if (MobSpawnType.isSpawner(reason)) return true;
        return Mob.checkMobSpawnRules(type, level, reason, pos, random) && level.canSeeSky(pos)
                && level.getLevel().getEntitiesOfClass(Guise.class, new AABB(pos).inflate(96)).isEmpty();
    }

    /** Other monsters shun the light, and the game will not spawn them where they shun to be. This one is out by day like any cow. */
    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) {
        return 0;
    }

    // ------------------------------------------------------------------ what it looks like

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, new CompoundTag());
        builder.define(DISGUISED, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        refreshDimensions();
    }

    /** What it is wearing, or wore last: "id" is a kind of mob, or minecraft:player with "Owner" and "Name". */
    public CompoundTag look() {
        return entityData.get(LOOK);
    }

    /** Whether it still passes for that. Also true while it is coming out. */
    public boolean disguised() {
        return entityData.get(DISGUISED);
    }

    /** For maps: what should be shown in its place, on the client, or null once it has shown itself. */
    @Override
    @Nullable
    public Entity mapLook() {
        return disguised() && state() != State.REVEAL ? clientLook : null;
    }

    @Override
    public boolean hidden() {
        return disguised() && state() != State.REVEAL;
    }

    public EntityType<?> lookType() {
        return EntityType.byString(look().getString("id")).orElse(EntityType.COW);
    }

    private boolean person() {
        return lookType() == EntityType.PLAYER || lookType() == EntityType.VILLAGER;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return disguised() && state() != State.REVEAL ? lookType().getDimensions() : super.getDefaultDimensions(pose);
    }

    @Override
    protected Component getTypeName() {
        if (!disguised()) return super.getTypeName();
        return look().contains("Name") ? Component.literal(look().getString("Name")) : lookType().getDescription();
    }

    private void wear(CompoundTag look) {
        entityData.set(LOOK, look);
    }

    /** The nearest thing it could pass for, down to the colour of the wool. */
    private CompoundTag choose() {
        Mob best = null;
        for (Mob m : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(32, 12, 32), m -> m.isAlive() && !m.isBaby() && VOICES.containsKey(m.getType())))
            if (best == null || distanceToSqr(m) < distanceToSqr(best)) best = m;
        CompoundTag look = new CompoundTag();
        if (best != null) {
            CompoundTag all = best.saveWithoutId(new CompoundTag());
            for (String key : KEPT) {
                Tag value = all.get(key);
                if (value != null) look.put(key, value.copy());
            }
            look.putString("id", EntityType.getKey(best.getType()).toString());
        } else look.putString("id", level() instanceof ServerLevel server && server.isVillage(blockPosition()) ? "minecraft:villager" : COMMON.get(random.nextInt(COMMON.size())));
        return look;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Look", look().copy());
        tag.putBoolean("Bare", !disguised());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Look")) wear(tag.getCompound("Look").copy());
        entityData.set(DISGUISED, !look().isEmpty() && !tag.getBoolean("Bare"));
        begun = tag.getBoolean("Bare");
        super.readAdditionalSaveData(tag);
    }

    private boolean begun;

    @Override
    public void tick() {
        if (!level().isClientSide && !begun) {
            begun = true;
            if (look().isEmpty()) wear(choose());
            entityData.set(DISGUISED, true);
        }
        super.tick();
        if (level().isClientSide) com.halcyon.client.GuiseRenderer.tick(this);
        else if (disguised() && !isNoAi() && tickCount % 20 == 0) // they know
            for (Animal a : level().getEntitiesOfClass(Animal.class, getBoundingBox().inflate(6), a -> a.getNavigation().isDone() && !a.isLeashed())) {
                Vec3 to = DefaultRandomPos.getPosAway(a, 9, 4, position());
                if (to != null) a.getNavigation().moveTo(to.x, to.y, to.z, 1.15);
            }
    }

    // ------------------------------------------------------------------ what it does

    @Nullable @Override public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return 16; }
    @Override protected int strikeLands() { return 7; }
    @Override protected double strikeReach() { return 1.45; }
    @Override protected ResourceKey<DamageType> death() { return FLAYED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.GUISE_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.GUISE_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.GUISE_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.GUISE_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.GUISE_DEATH.get(); }

    /** It cannot do anything to anyone from inside the hide. It has to come out first. */
    @Override
    protected void enter(State state) {
        if (state() == State.REVEAL && state != State.REVEAL && disguised()) entityData.set(DISGUISED, false);
        if (disguised()) switch (state) {
            case SEARCH, CHASE, STRIKE, SNATCH, DAZED -> state = State.REVEAL;
            default -> {}
        }
        if (state == State.REVEAL) {
            playSound(ModSounds.GUISE_REVEAL.get(), 2.6f, 0.97f + random.nextFloat() * 0.06f);
            away = false;
            near = 0;
        }
        super.enter(state);
        refreshDimensions();
    }

    @Override
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (!disguised()) super.hear(pos, loudness, source);
        else if (state() == State.ROAM && sated == 0 && !isNoAi() && source instanceof Player p && prey(p)) { // it only starts to wander that way
            setTarget(p);
            enter(State.STALK);
        }
    }

    @Override
    protected void roam() {
        if (!disguised()) {
            Player p = sated > 0 || stateTicks % 5 != 0 ? null : nearest(30, true);
            if (p != null) {
                setTarget(p);
                enter(State.CHASE);
            } else if (stateTicks > 50 && sated == 0) {
                wear(choose());
                enter(State.DRESS);
            } else wander(0.7);
            return;
        }
        wander(0.55);
        if (sated > 0 || stateTicks % 10 != 0) return;
        Player p = nearest(30, false);
        if (p == null) return;
        setTarget(p);
        enter(State.STALK);
    }

    @Override
    protected void special(State state, @Nullable Player p) {
        switch (state) {
            case STALK -> {
                if (p == null) enter(State.ROAM);
                else stalk(p);
            }
            case REVEAL -> reveal(p);
            case DRESS -> {
                getNavigation().stop();
                if (stateTicks == 1) playSound(ModSounds.GUISE_DRESS.get(), 1.6f, 1);
                if (stateTicks < DRESS_TICKS) return;
                entityData.set(DISGUISED, true);
                enter(State.ROAM);
            }
            default -> enter(State.CHASE);
        }
    }

    private void stalk(Player p) {
        double d = distanceTo(p), gap = gap(p);
        boolean seen = hasLineOfSight(p), watched = watchedBy(p);
        if (d < 24 && seen) getLookControl().setLookAt(p, 12, 30);
        if (d > 46 || stateTicks > 2400) {
            setTarget(null);
            enter(State.ROAM);
            return;
        }
        near = seen && gap < 5 ? near + 1 : Math.max(0, near - 1);
        // close enough to touch, or close for long enough. With its back turned to it, nobody gets that long
        if (seen && Math.abs(p.getY() - getY()) < 2 && (gap < 1.7 || near > (watched ? 90 : 25))) {
            enter(State.REVEAL);
            return;
        }
        if (person() || !watched) go(p.position(), Pursuit.pace(this, p, d > 12 ? 6 : 4.8)); // faster than anyone walks. People walk up to each other. A cow has to be more careful
        else if (d > 9) wander(0.6);
        else getNavigation().stop();
    }

    private void reveal(@Nullable Player p) {
        getNavigation().stop();
        int t = stateTicks;
        if (p != null) face(p.position(), 12);
        if (level() instanceof ServerLevel server && (t == 4 || t == 9 || t == 14)) {
            Vec3 at = position().add(0, lookType().getHeight() * 0.8, 0);
            Blood.burst(server, at, new Vec3(0, 0.9, 0), 18, Blood.Kind.RED);
            for (int s = -1; s <= 1; s += 2) Blood.burst(server, at, new Vec3(s * 0.7, 0.35, 0).yRot(-yBodyRot * Mth.DEG_TO_RAD), 12, Blood.Kind.RED);
        }
        if (t == 5 && p != null) {
            gore(p, 0.12f);
        }
        if (p != null && t == Math.max(6, REVEAL_TICKS - 1 - Prompts.window(p, 18)) && Prompts.free(p) && distanceTo(p) < 5)
            Prompts.press(p, this, Prompts.Action.BACK, REVEAL_TICKS - 1 - t, false, "away", ok -> away = ok);
        if (t < REVEAL_TICKS) return;
        if (p != null && !away && prey(p) && gap(p) < 2.6 && hasLineOfSight(p)) { // the first swing comes with it
            wound(p);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false, true), this);
        } else if (p != null && away) {
            Vec3 off = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            p.push(off.x * 0.6, 0.15, off.z * 0.6);
            p.hurtMarked = true;
            strikeCooldown = 20;
        }
        enter(State.CHASE);
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        go(Pursuit.cutOff(this, target, 7.6), Pursuit.pace(this, target, 7.6));
    }

    /** Leading it, feeding it, milking it or asking what it sells. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!disguised() || state() == State.REVEAL || !prey(player)) return super.mobInteract(player, hand);
        if (!level().isClientSide && !isNoAi()) {
            sated = 0;
            setTarget(player);
            enter(State.REVEAL);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ------------------------------------------------------------------ the end of it

    @Override
    protected void finish() {
        getNavigation().stop();
        if (stateTicks == 1) {
            Player p = getTarget() instanceof Player held && held.isAlive() && held.getVehicle() == this ? held : null;
            letGo();
            if (p == null) {
                enter(State.CHASE);
                return;
            }
            Vec3 at = toWorld(0, 0, 0.78);
            p.moveTo(at.x, getY() + 0.05, at.z);
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(death(), this), Float.MAX_VALUE);
            if (p.isAlive()) { // a totem, or something else that would not have it
                throwOff(p);
                return;
            }
            CompoundTag look = new CompoundTag();
            look.putString("id", "minecraft:player");
            look.putUUID("Owner", p.getUUID());
            look.putString("Name", p.getGameProfile().getName());
            look.put("Items", Worn.last(p)); // and in what they had on
            wear(look);
            ending = Ending.begin(Ending.Kind.FLAY, this, p);
            setTarget(null);
        }
        if (ending != null && !ending.over()) return;
        ending = null;
        sated = 400;
        trail = null;
        setTarget(null);
        enter(State.DRESS);
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    protected Vec3 head() {
        return switch (state()) {
            case CHASE -> new Vec3(0, 1.86, 0.66);
            case STRIKE, SNATCH -> new Vec3(0, 1.98, 0.42);
            default -> new Vec3(0, 2.02, 0.40);
        };
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        if (disguised() && state() != State.REVEAL) {
            Blood.aim(this, getBoundingBox().getCenter(), from, dir, 1);
            return 0.85f;
        }
        boolean head = miss(headAt(), from, dir) < 0.20;
        Blood.aim(this, head ? headAt() : chestAt(), from, dir, 1);
        return head ? 1.01f : 0.85f;
    }

    /** It may come out under a low roof. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || super.isInvulnerableTo(source);
    }

    @Override
    public void die(DamageSource source) {
        entityData.set(DISGUISED, false);
        super.die(source);
    }

    // ------------------------------------------------------------------ the rest

    @Override
    public SoundSource getSoundSource() {
        return disguised() ? SoundSource.NEUTRAL : super.getSoundSource();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (disguised()) return state() == State.REVEAL ? null : VOICES.get(lookType());
        return super.getAmbientSound();
    }

    /** Nearly right. */
    @Override
    public float getVoicePitch() {
        return disguised() ? 0.74f + random.nextFloat() * 0.08f : super.getVoicePitch();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        if (!disguised()) super.playStepSound(pos, block);
        else {
            SoundType sound = block.getSoundType(level(), pos, this);
            playSound(sound.getStepSound(), sound.getVolume() * 0.15f, sound.getPitch());
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = super.getBoundingBoxForCulling();
        return clientShed == null ? box : box.minmax(AABB.ofSize(clientShed, 3, 2, 3));
    }
}
