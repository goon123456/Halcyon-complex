package com.halcyon.limb;

import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Where the Surgeon keeps an arm. It has not stopped moving, and whoever it belongs to feels every knock on the glass. */
public class ArmJar extends Entity {
    /** Ticks since the last knock, on the client. */
    public static final byte EVENT_KNOCK = 60;
    private static final int EVERY = 80, FEELS = 48;
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(ArmJar.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<String> NAME = SynchedEntityData.defineId(ArmJar.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> RIGHT = SynchedEntityData.defineId(ArmJar.class, EntityDataSerializers.BOOLEAN);

    public int clientKnock = 1000;

    public ArmJar(EntityType<? extends ArmJar> type, Level level) {
        super(type, level);
    }

    public static ArmJar put(ServerLevel level, Vec3 at, float yaw, Arms.Owner arm) {
        ArmJar jar = new ArmJar(ModEntities.ARM_JAR.get(), level);
        jar.moveTo(at.x, at.y, at.z, yaw, 0);
        jar.owner(arm);
        level.addFreshEntity(jar);
        jar.playSound(SoundEvents.GLASS_PLACE, 1, 0.7f);
        return jar;
    }

    private void owner(Arms.Owner arm) {
        entityData.set(OWNER, Optional.of(arm.id()));
        entityData.set(NAME, arm.name());
        entityData.set(RIGHT, arm.right());
    }

    @Nullable
    public Arms.Owner owner() {
        return entityData.get(OWNER).map(id -> new Arms.Owner(id, entityData.get(NAME), entityData.get(RIGHT))).orElse(null);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, Optional.empty());
        builder.define(NAME, "");
        builder.define(RIGHT, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            clientKnock++;
            return;
        }
        if (!onGround()) {
            setDeltaMovement(0, Math.max(-0.6, getDeltaMovement().y - 0.05), 0);
            move(MoverType.SELF, getDeltaMovement());
        }
        if (tickCount % EVERY == 20) knock((ServerLevel) level());
    }

    /** Everyone near hears it. Its owner does from much further off. */
    private void knock(ServerLevel level) {
        Arms.Owner owner = owner();
        ServerPlayer who = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner.id());
        if (who != null && !Arms.lost(who)) { // they died, and have both again
            shatter(level);
            return;
        }
        level.broadcastEntityEvent(this, EVENT_KNOCK);
        float pitch = 0.92f + random.nextFloat() * 0.16f;
        boolean mine = who != null && who.level() == level && who.distanceToSqr(this) < FEELS * FEELS;
        for (ServerPlayer p : level.players()) {
            double d = p.distanceToSqr(this);
            if (p == who ? !mine : d > 14 * 14) continue;
            p.connection.send(new ClientboundSoundPacket(ModSounds.ARM_KNOCK, SoundSource.HOSTILE, getX(), getY() + 0.5, getZ(), p == who ? 3 : 0.9f, pitch, random.nextLong()));
        }
    }

    private void shatter(ServerLevel level) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState()), getX(), getY() + 0.5, getZ(), 40, 0.2, 0.3, 0.2, 0.05);
        level.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1, 0.8f);
        discard();
    }

    private void open(@Nullable Player by) {
        if (!(level() instanceof ServerLevel level) || isRemoved()) return;
        Arms.Owner owner = owner();
        shatter(level);
        if (owner == null) return;
        ItemStack arm = owner.item();
        if (by == null || !by.getInventory().add(arm)) spawnAtLocation(arm, 0.4f);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        open(player);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Broken, it lets go of what is in it. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || source.getEntity() == null) return false;
        open(null);
        return true;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_KNOCK) clientKnock = 0;
        else super.handleEntityEvent(id);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Arm")) owner(Arms.Owner.load(tag.getCompound("Arm")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        Arms.Owner owner = owner();
        if (owner != null) tag.put("Arm", owner.save());
    }
}
