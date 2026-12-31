package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.facility.Airdrops;
import com.halcyon.hunt.Noise;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A crate that somebody still sends. It comes down under a parachute, smokes so that it can be found, and has to be pried open, which takes
 * a while and can be heard. What is in it lies in it, and is taken out one thing at a time. facility/Airdrops says when and where, client/AirdropRenderer draws it.
 */
public class Airdrop extends Entity {
    public enum State { FALL, DOWN, OPEN }

    /** Ticks until the parachute is out, how fast it sinks under it, and how much of the lid one pull is. */
    public static final int CHUTE = 24;
    private static final double SINK = 0.17, PULL = 1 / 17.0;
    private static final int SMOKES = 20 * 60 * 6, STAYS = 24000 * 3, EMPTY_STAYS = 6000;
    /** How many things lie in it side by side. */
    public static final int ACROSS = 5, ROOM = 15;

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Airdrop.class, EntityDataSerializers.INT);
    /** Whether the lid came off to the front, away from whoever stood behind it. */
    private static final EntityDataAccessor<Boolean> FRONT = SynchedEntityData.defineId(Airdrop.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> PRIED = SynchedEntityData.defineId(Airdrop.class, EntityDataSerializers.FLOAT);
    /** When it was let go of, and when the smoke has burnt out. */
    private static final EntityDataAccessor<Long> BORN = SynchedEntityData.defineId(Airdrop.class, EntityDataSerializers.LONG), SMOKE = SynchedEntityData.defineId(Airdrop.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<CompoundTag> HELD = SynchedEntityData.defineId(Airdrop.class, EntityDataSerializers.COMPOUND_TAG);

    private int pulled = -100, creaked = -100;
    private long emptied;
    private List<ItemStack> held;

    /** Only used on the client: ticks since it came down and since the lid came off, and which way the parachute fell. */
    public int downAge = 1000, openAge = 1000;
    public float chuteWay = Float.NaN;

    public Airdrop(EntityType<? extends Airdrop> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, 0).define(FRONT, false).define(PRIED, 0f).define(BORN, 0L).define(SMOKE, 0L).define(HELD, new CompoundTag());
    }

    public State state() { return State.values()[entityData.get(STATE)]; }
    public boolean front() { return entityData.get(FRONT); }
    public float pried() { return entityData.get(PRIED); }
    public void born(long time) { entityData.set(BORN, time); }
    /** Ticks since it was let go of. */
    public long age() { return level().getGameTime() - entityData.get(BORN); }
    public boolean smokes() { return state() == State.FALL || level().getGameTime() < entityData.get(SMOKE); }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HELD.equals(key)) held = null;
        if (STATE.equals(key) && level().isClientSide && tickCount > 1) {
            if (state() == State.DOWN) downAge = 0;
            if (state() == State.OPEN) openAge = 0;
        }
    }

    // ------------------------------------------------------------------ what is in it

    /** By place, with an empty stack where something was taken out. */
    public List<ItemStack> held() {
        if (held == null) {
            held = new ArrayList<>();
            for (Tag t : entityData.get(HELD).getList("Items", Tag.TAG_COMPOUND)) held.add(ItemStack.parseOptional(registryAccess(), (CompoundTag) t));
        }
        return held;
    }

    private void hold(List<ItemStack> items) {
        ListTag list = new ListTag();
        for (ItemStack s : items) list.add(s.saveOptional(registryAccess()));
        CompoundTag tag = new CompoundTag();
        tag.put("Items", list);
        entityData.set(HELD, tag);
        held = null;
    }

    /** Where the thing in that place lies, from the middle of its bottom, before it is turned. */
    public static Vec3 place(int i) {
        return new Vec3((i % ACROSS - 2) * 0.265 + (i * 37 % 7 - 3) * 0.008, 0.52 + (i * 53 % 5) * 0.018, (i / ACROSS - 1) * 0.30 + (i * 29 % 5 - 2) * 0.012);
    }

    /** The one that somebody looks at, or -1 if there is nothing left. */
    public int aimed(Player player) {
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
        int best = -1;
        double near = Double.MAX_VALUE;
        for (int i = 0; i < held().size(); i++) {
            if (held().get(i).isEmpty()) continue;
            Vec3 to = position().add(place(i).yRot(-getYRot() * Mth.DEG_TO_RAD)).subtract(eye);
            double d = to.subtract(look.scale(Math.max(0, to.dot(look)))).lengthSqr();
            if (d < near) { near = d; best = i; }
        }
        return best;
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            downAge++;
            openAge++;
        }
        Vec3 v = getDeltaMovement();
        double y;
        if (state() == State.FALL) y = age() < CHUTE ? Math.max(-0.75, v.y - 0.045) : Mth.lerp(0.12, v.y, -SINK);
        else if (isInWater()) y = v.y * 0.8 + (getFluidHeight(FluidTags.WATER) > 0.45 ? 0.022 : -0.012); // it floats, with its lid dry
        else y = onGround() ? -0.04 : Math.max(-1.5, v.y - 0.05);
        setDeltaMovement(0, y, 0);
        move(MoverType.SELF, getDeltaMovement());
        if (level() instanceof ServerLevel level) serve(level);
    }

    private void serve(ServerLevel level) {
        long now = level.getGameTime();
        switch (state()) {
            case FALL -> {
                if (tickCount % 40 == 1) Airdrops.keep(level, chunkPosition());
                if (age() == CHUTE) playSound(ModSounds.AIRDROP_CHUTE.get(), 7, 1);
                if (onGround() || isInWater()) land(level);
                else if (getY() < level.getMinBuildHeight() - 8) discard();
            }
            case DOWN -> {
                if (pried() > 0 && tickCount - pulled > 12) entityData.set(PRIED, Math.max(0, pried() - 0.02f)); // it springs back
                if (age() > STAYS && level.getNearestPlayer(this, 64) == null) discard();
            }
            case OPEN -> {
                if (emptied == 0 ? age() > STAYS && level.getNearestPlayer(this, 64) == null : now - emptied > EMPTY_STAYS && level.getNearestPlayer(this, 24) == null) discard();
            }
        }
    }

    private void land(ServerLevel level) {
        entityData.set(STATE, State.DOWN.ordinal());
        entityData.set(SMOKE, level.getGameTime() + SMOKES);
        if (isInWater()) playSound(net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, 3, 0.6f);
        else playSound(ModSounds.AIRDROP_LAND.get(), 5, 0.95f + random.nextFloat() * 0.1f);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(-0.1, 0.2, -0.1))) e.hurt(damageSources().fallingBlock(this), 14);
        Noise.emit(level, position(), 64, null);
        if (Halcyon.CHECKING) Halcyon.LOGGER.info("AIRDROP down at {} after {} ticks", blockPosition().toShortString(), age());
    }

    // ------------------------------------------------------------------ hands

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || state() == State.FALL) return InteractionResult.PASS;
        if (state() == State.OPEN && aimed(player) < 0) return InteractionResult.PASS;
        if (level() instanceof ServerLevel level) {
            if (state() == State.DOWN) pry(level, player);
            else if (tickCount - pulled < 14) pulled = tickCount; // still holding on from when it came open: first they see what there is
            else take(player);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void pry(ServerLevel level, Player player) {
        pulled = tickCount;
        float now = pried() + (float) PULL;
        entityData.set(PRIED, Math.min(1, now));
        if (tickCount - creaked > 13) {
            creaked = tickCount;
            playSound(ModSounds.AIRDROP_PRY.get(), 1, 0.85f + 0.3f * now);
            Noise.emit(level, position(), 18, player);
        }
        if (now >= 1) open(level, player);
    }

    private void open(ServerLevel level, Player player) {
        entityData.set(FRONT, player.position().subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD).z > 0);
        entityData.set(STATE, State.OPEN.ordinal());
        List<ItemStack> all = Airdrops.loot(level, position(), player);
        for (int i = ROOM; i < all.size(); i++) spawnAtLocation(all.get(i), 1.1f);
        hold(all.subList(0, Math.min(ROOM, all.size())));
        if (all.isEmpty()) emptied = level.getGameTime();
        playSound(ModSounds.AIRDROP_LID.get(), 1.4f, 1);
        Noise.emit(level, position(), 28, player);
        if (Halcyon.CHECKING) Halcyon.LOGGER.info("AIRDROP open, {} things: {}", all.size(), all.stream().map(s -> s.getCount() + " " + s.getHoverName().getString()).toList());
    }

    private void take(Player player) {
        int i = aimed(player);
        if (i < 0) return;
        List<ItemStack> all = new ArrayList<>(held());
        ItemStack stack = all.set(i, ItemStack.EMPTY).copy();
        hold(all);
        playSound(ModSounds.AIRDROP_TAKE.get(), 0.8f, 0.9f + random.nextFloat() * 0.2f);
        if (Halcyon.CHECKING) Halcyon.LOGGER.info("AIRDROP took {} {}", stack.getCount(), stack.getHoverName().getString());
        if (!player.getInventory().add(stack) || !stack.isEmpty()) player.drop(stack, false);
        if (all.stream().allMatch(ItemStack::isEmpty)) emptied = level().getGameTime();
    }

    // ------------------------------------------------------------------ what it is to everything else

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean canBeCollidedWith() { return state() != State.FALL; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) { return false; }
    @Override public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) { return true; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 320 * 320; }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(6, 0, 6).expandTowards(0, 10, 0);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("State", state().ordinal());
        tag.putBoolean("Front", front());
        tag.putLong("Born", entityData.get(BORN));
        tag.putLong("Smoke", entityData.get(SMOKE));
        tag.putLong("Emptied", emptied);
        tag.put("Held", entityData.get(HELD).copy());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(STATE, Mth.clamp(tag.getInt("State"), 0, 2));
        entityData.set(FRONT, tag.getBoolean("Front"));
        born(tag.contains("Born") ? tag.getLong("Born") : level().getGameTime());
        entityData.set(SMOKE, tag.getLong("Smoke"));
        emptied = tag.getLong("Emptied");
        entityData.set(HELD, tag.getCompound("Held").copy());
    }
}
