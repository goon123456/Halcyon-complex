package com.halcyon.entity;

import com.halcyon.Config;
import com.halcyon.blood.Blood;
import com.halcyon.compat.Maps;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pursuit;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * It is somebody you know: their skin, their name, what they are wearing and holding now, things they have said. It only dares while
 * the real one is more than 30 blocks away from it and from everyone who could see the two side by side. If they come back it cannot
 * keep the shape. Playing alone, there is nobody to copy but you.
 * It can be told: something moves under the skin, it drips, it breathes, and it crouches a moment after you do.
 */
public class Likeness extends Butcher implements Maps.Disguised {
    public static final ResourceKey<DamageType> DEFACED = damage("defaced");
    /** How far away the real one has to be, in blocks. */
    public static final double APART = 30;
    private static final int REVEAL_TICKS = Guise.REVEAL_TICKS, DRESS_TICKS = Guise.DRESS_TICKS;
    /** Below this it spawns. Until the Annex itself is there, the deep dark places under the world stand in for it. */
    private static final int DEEP = 40;

    private static final EntityDataAccessor<CompoundTag> LOOK = SynchedEntityData.defineId(Likeness.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Boolean> DISGUISED = SynchedEntityData.defineId(Likeness.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CROUCHING = SynchedEntityData.defineId(Likeness.class, EntityDataSerializers.BOOLEAN);

    private int near, answer, spoke = 200;
    private boolean away, begun;
    @Nullable private Ending ending;

    /** On the client: who it is drawn as, and everything client/LikenessRenderer.java knows about the skin. */
    @Nullable public LivingEntity clientLook;
    public Object clientHide;
    @Nullable public Vec3 clientShed;

    public Likeness(EntityType<? extends Likeness> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 250).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    public static boolean canSpawnBelow(EntityType<? extends Likeness> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        return Butcher.canSpawn(type, level, reason, pos, random) && (MobSpawnType.isSpawner(reason) || pos.getY() < DEEP);
    }

    // ------------------------------------------------------------------ what people say

    private static final Map<UUID, List<String>> SAID = new ConcurrentHashMap<>();
    private static final int REMEMBERS = 8, LONGEST = 60;

    /** Only what was said to everyone, only the last few lines, and only for as long as they are playing. Nothing is saved. */
    public static void onChat(ServerChatEvent event) {
        if (event.isCanceled() || event.getRawText().length() > LONGEST || event.getRawText().isBlank()) return;
        List<String> lines = SAID.computeIfAbsent(event.getPlayer().getUUID(), id -> new ArrayList<>());
        synchronized (lines) {
            lines.add(event.getRawText());
            if (lines.size() > REMEMBERS) lines.remove(0);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SAID.remove(event.getEntity().getUUID());
    }

    /** In their name, to the one it is after and nobody else. */
    private void speak(Player to) {
        List<String> lines = owner() == null || !Config.LIKENESS_TALKS.get() || to.getUUID().equals(owner()) ? null : SAID.get(owner());
        if (lines == null || !(to instanceof ServerPlayer player)) return;
        String line;
        synchronized (lines) {
            if (lines.isEmpty()) return;
            line = lines.get(random.nextInt(lines.size()));
        }
        player.sendSystemMessage(Component.translatable("chat.type.text", look().getString("Name"), line));
        spoke = 900 + random.nextInt(900);
    }

    // ------------------------------------------------------------------ who it is

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, new CompoundTag());
        builder.define(DISGUISED, false);
        builder.define(CROUCHING, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        refreshDimensions();
    }

    /** "Owner" and "Name" of whoever it is, or was last, and in "Items" what they had on. */
    public CompoundTag look() {
        return entityData.get(LOOK);
    }

    @Nullable
    private UUID owner() {
        return look().hasUUID("Owner") ? look().getUUID("Owner") : null;
    }

    /** Whether it still passes for them. Also true while it is coming out. */
    public boolean disguised() {
        return entityData.get(DISGUISED);
    }

    @Override
    public boolean hidden() {
        return disguised() && state() != State.REVEAL;
    }

    public boolean crouching() {
        return hidden() && entityData.get(CROUCHING);
    }

    /** A map shows one more of them. */
    @Override
    @Nullable
    public Entity mapLook() {
        return hidden() ? clientLook : null;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return hidden() ? EntityType.PLAYER.getDimensions() : super.getDefaultDimensions(pose);
    }

    @Override
    protected Component getTypeName() {
        return hidden() && look().contains("Name") ? Component.literal(look().getString("Name")) : super.getTypeName();
    }

    private void wear(ServerPlayer who) {
        CompoundTag look = new CompoundTag(), items = new CompoundTag();
        look.putUUID("Owner", who.getUUID());
        look.putString("Name", who.getGameProfile().getName());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = who.getItemBySlot(slot);
            if (!stack.isEmpty()) items.put(slot.getName(), stack.save(registryAccess()));
        }
        look.put("Items", items);
        if (!look.equals(look())) entityData.set(LOOK, look);
    }

    /** With nobody else in the game it makes do with whoever is there. */
    private boolean alone() {
        return level().getServer() != null && level().getServer().getPlayerList().getPlayerCount() == 1;
    }

    /** Whether it can be this person here and now, without anybody seeing both. */
    private boolean canBe(ServerPlayer who) {
        if (!who.isAlive() || who.isSpectator() || who.level() != level()) return false;
        if (alone()) return true;
        if (who.distanceToSqr(this) <= APART * APART) return false;
        for (Player p : level().players())
            if (p != who && !p.isSpectator() && p.distanceToSqr(this) < 64 * 64 && p.distanceToSqr(who) <= APART * APART) return false;
        return true;
    }

    @Nullable
    private ServerPlayer choose() {
        ServerPlayer best = null;
        if (level() instanceof ServerLevel server) for (ServerPlayer p : server.players())
            if (canBe(p) && (best == null || distanceToSqr(p) < distanceToSqr(best))) best = p;
        return best;
    }

    /** Twice a second: whether it can go on being them, and what they have in their hands by now. */
    private void keepUp(ServerLevel server) {
        if (owner() == null || !(server.getServer().getPlayerList().getPlayer(owner()) instanceof ServerPlayer who) || !who.isAlive() || who.level() != level()) return; // nobody can tell
        if (canBe(who)) {
            if (tickCount % 40 == 0) wear(who);
            return;
        }
        Player seen = nearest(APART, true);
        if (seen != null) {
            setTarget(seen);
            enter(State.REVEAL);
        } else {
            entityData.set(DISGUISED, false);
            setTarget(null);
            enter(State.ROAM);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Look", look().copy());
        tag.putBoolean("Bare", !disguised());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Look")) entityData.set(LOOK, tag.getCompound("Look").copy());
        entityData.set(DISGUISED, owner() != null && !tag.getBoolean("Bare"));
        begun = tag.getBoolean("Bare");
        super.readAdditionalSaveData(tag);
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel server) {
            if (!begun) {
                begun = true;
                ServerPlayer who = owner() == null ? choose() : null;
                if (who != null) wear(who);
                entityData.set(DISGUISED, owner() != null);
            }
            if (hidden() && !isNoAi() && isAlive()) {
                if (tickCount % 10 == 0) keepUp(server);
                if (random.nextInt(90) == 0) Blood.burst(server, position().add(0, 0.9, 0), new Vec3(0, -0.2, 0), 1.5f, Blood.Kind.RED);
            }
        }
        super.tick();
        if (level().isClientSide) com.halcyon.client.LikenessRenderer.tick(this);
    }

    // ------------------------------------------------------------------ what it does

    @Nullable @Override public Tearing tearing() { return null; }
    @Override protected int strikeTicks() { return 16; }
    @Override protected int strikeLands() { return 7; }
    @Override protected double strikeReach() { return 1.45; }
    @Override protected ResourceKey<DamageType> death() { return DEFACED; }
    @Override protected SoundEvent strikeSound() { return ModSounds.LIKENESS_STRIKE.get(); }
    @Override protected SoundEvent growl() { return ModSounds.LIKENESS_GROWL.get(); }
    @Override protected SoundEvent step() { return ModSounds.LIKENESS_STEP.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.LIKENESS_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.LIKENESS_DEATH.get(); }

    /** It has to come out before it can do anything to anyone. */
    @Override
    protected void enter(State state) {
        if (state() == State.REVEAL && state != State.REVEAL && disguised()) entityData.set(DISGUISED, false);
        if (disguised()) switch (state) {
            case SEARCH, CHASE, STRIKE, SNATCH, DAZED -> state = State.REVEAL;
            default -> {}
        }
        if (state == State.REVEAL) {
            playSound(ModSounds.LIKENESS_REVEAL.get(), 2.6f, 0.97f + random.nextFloat() * 0.06f);
            away = false;
        }
        if (state != State.STALK) entityData.set(CROUCHING, false);
        near = 0;
        super.enter(state);
        refreshDimensions();
    }

    @Override
    public void hear(Vec3 pos, float loudness, @Nullable Entity source) {
        if (!disguised()) super.hear(pos, loudness, source);
        else if (state() == State.ROAM && sated == 0 && !isNoAi() && source instanceof Player p && prey(p)) {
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
            } else if (stateTicks > 50 && stateTicks % 20 == 0 && sated == 0 && choose() instanceof ServerPlayer who) {
                wear(who);
                enter(State.DRESS);
            } else wander(0.7);
            return;
        }
        wander(0.6);
        if (sated > 0 || stateTicks % 10 != 0) return;
        Player p = nearest(36, false);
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
                if (stateTicks == 1) playSound(ModSounds.LIKENESS_DRESS.get(), 1.6f, 1);
                if (stateTicks < DRESS_TICKS) return;
                entityData.set(DISGUISED, true);
                enter(State.ROAM);
            }
            default -> enter(State.CHASE);
        }
    }

    /** Coming over to you, the way a friend would who had been looking for you. */
    private void stalk(Player p) {
        double d = distanceTo(p), gap = gap(p);
        boolean seen = hasLineOfSight(p), watched = watchedBy(p);
        if (seen) getLookControl().setLookAt(p, 20, 40);
        if (d > 52 || stateTicks > 2400) {
            setTarget(null);
            enter(State.ROAM);
            return;
        }
        if (spoke > 0) spoke--;
        else if (seen && d < 26) speak(p);
        // it does what you do, but it has to see it first
        answer = Mth.clamp(answer + (seen && d < 16 && p.isCrouching() ? 1 : -1), 0, 14);
        entityData.set(CROUCHING, answer > 9 || crouching() && answer > 3);
        if (watched && d < 10 && random.nextInt(70) == 0) swing(InteractionHand.MAIN_HAND, true);
        near = seen && gap < 5 ? near + 1 : Math.max(0, near - 1);
        // with your back turned to it you do not get as long
        if (seen && Math.abs(p.getY() - getY()) < 2 && (gap < 1.5 || near > (watched ? 100 : 28))) {
            enter(State.REVEAL);
            return;
        }
        if (crouching() || watched && gap < 3.2) getNavigation().stop(); // and stands there
        else go(p.position(), Pursuit.pace(this, p, d > 14 ? 5.6 : 4.8));
    }

    private void reveal(@Nullable Player p) {
        getNavigation().stop();
        int t = stateTicks;
        if (p != null) face(p.position(), 12);
        if (level() instanceof ServerLevel server) {
            Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
            if (t == 6 || t == 9) Blood.burst(server, position().add(0, 1.65, 0).add(ahead.scale(0.25)), ahead.scale(0.6).add(0, 0.6, 0), 18, Blood.Kind.RED);
            if (t == 12 || t == 15) {
                Vec3 chest = position().add(0, 1.2, 0).add(ahead.scale(0.25));
                Blood.burst(server, chest, ahead.scale(0.9).add(0, 0.2, 0), 22, Blood.Kind.RED);
                for (int s = -1; s <= 1; s += 2) Blood.burst(server, chest, new Vec3(s * 0.7, 0.3, 0.2).yRot(-yBodyRot * Mth.DEG_TO_RAD), 10, Blood.Kind.RED);
            }
        }
        if (t == 6 && p != null && distanceTo(p) < 5) {
            gore(p, 0.12f);
        }
        if (p != null && t == Math.max(7, REVEAL_TICKS - 1 - Prompts.window(p, 18)) && Prompts.free(p) && distanceTo(p) < 5)
            Prompts.press(p, this, Prompts.Action.BACK, REVEAL_TICKS - 1 - t, false, "away", ok -> away = ok);
        if (t < REVEAL_TICKS) return;
        if (p != null && !away && prey(p) && gap(p) < 2.6 && hasLineOfSight(p)) {
            wound(p);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false, true), this);
        } else if (p != null && away) {
            Vec3 off = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            p.push(off.x * 0.6, 0.15, off.z * 0.6);
            p.hurtMarked = true;
            strikeCooldown = 20;
        }
        enter(p == null ? State.ROAM : State.CHASE);
    }

    @Override
    protected void hunt(Player target, double gap, boolean seen) {
        go(Pursuit.cutOff(this, target, 7.6), Pursuit.pace(this, target, 7.6));
    }

    /** Handing it something, or trying to see what it has. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!hidden() || !prey(player)) return super.mobInteract(player, hand);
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
            ServerPlayer p = getTarget() instanceof ServerPlayer held && held.isAlive() && held.getVehicle() == this ? held : null;
            letGo();
            if (p == null) {
                enter(State.CHASE);
                return;
            }
            wear(p); // while they still have it all on
            Vec3 at = toWorld(0, 0, 0.80);
            p.moveTo(at.x, getY() + 0.05, at.z);
            p.invulnerableTime = 0;
            p.hurt(InnerHarm.of(death(), this), Float.MAX_VALUE);
            if (p.isAlive()) { // a totem, or something else that would not have it
                throwOff(p);
                return;
            }
            ending = Ending.begin(Ending.Kind.FACE, this, p);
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
            case CHASE -> new Vec3(0, 1.90, 0.60);
            case STRIKE, SNATCH -> new Vec3(0, 1.96, 0.42);
            default -> new Vec3(0, 1.99, 0.40);
        };
    }

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        if (hidden()) {
            Blood.aim(this, getBoundingBox().getCenter(), from, dir, 1);
            return 0.85f;
        }
        boolean head = miss(headAt(), from, dir) < 0.20;
        Blood.aim(this, head ? headAt() : chestAt(), from, dir, 1);
        return head ? 1.01f : 0.85f;
    }

    /** It may stand up under a low roof. */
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
        return hidden() ? SoundSource.PLAYERS : super.getSoundSource();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return state() == State.REVEAL ? null : disguised() ? ModSounds.LIKENESS_BREATH.get() : super.getAmbientSound();
    }

    @Override
    protected float getSoundVolume() {
        return hidden() ? 0.45f : super.getSoundVolume();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        if (!hidden()) super.playStepSound(pos, block);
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
