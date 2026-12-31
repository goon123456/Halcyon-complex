package com.halcyon.limb;

import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What the doors of a lift have taken off somebody, or something. It lies in the car, comes along with it, and takes a while to be still. */
public class Severed extends Entity {
    private static final int LASTS = 20 * 60 * 5;
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Severed.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> RIGHT = SynchedEntityData.defineId(Severed.class, EntityDataSerializers.BOOLEAN);
    /** Whose it was, by the name of its mesh. Empty for a person's. */
    private static final EntityDataAccessor<String> LIMB = SynchedEntityData.defineId(Severed.class, EntityDataSerializers.STRING);
    /** How long it has been off, for how much it still moves. */
    private static final EntityDataAccessor<Integer> SINCE = SynchedEntityData.defineId(Severed.class, EntityDataSerializers.INT);

    private int age;

    public Severed(EntityType<? extends Severed> type, Level level) {
        super(type, level);
    }

    public static void drop(ServerLevel level, Vec3 at, float yaw, Optional<Arms.Owner> of, String limb) {
        Severed s = new Severed(ModEntities.SEVERED.get(), level);
        s.moveTo(at.x, at.y, at.z, yaw, 0);
        s.entityData.set(OWNER, of.map(Arms.Owner::id));
        s.entityData.set(RIGHT, of.map(Arms.Owner::right).orElse(false));
        s.entityData.set(LIMB, limb);
        level.addFreshEntity(s);
    }

    public Optional<UUID> owner() { return entityData.get(OWNER); }
    public boolean right() { return entityData.get(RIGHT); }
    public String limb() { return entityData.get(LIMB); }
    public int since() { return entityData.get(SINCE) + tickCount; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, Optional.empty());
        builder.define(RIGHT, false);
        builder.define(LIMB, "");
        builder.define(SINCE, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        boolean was = onGround();
        if (!was) {
            setDeltaMovement(0, Math.max(-0.7, getDeltaMovement().y - 0.06), 0);
            move(MoverType.SELF, getDeltaMovement());
            if (onGround() && age < 40) playSound(ModSounds.GORE_DROP.get(), 1.1f, 1.15f);
        }
        if (++age > LASTS) discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(OWNER, tag.hasUUID("Owner") ? Optional.of(tag.getUUID("Owner")) : Optional.empty());
        entityData.set(RIGHT, tag.getBoolean("Right"));
        entityData.set(LIMB, tag.getString("Limb"));
        entityData.set(SINCE, age = tag.getInt("Age"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        owner().ifPresent(id -> tag.putUUID("Owner", id));
        tag.putBoolean("Right", right());
        tag.putString("Limb", limb());
        tag.putInt("Age", age);
    }
}
