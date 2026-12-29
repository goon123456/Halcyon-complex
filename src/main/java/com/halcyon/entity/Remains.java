package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One half of someone, lying where it was dropped. */
public class Remains extends Entity {
    private static final int LASTS = 20 * 60 * 5;
    /** From the floor to the middle of a body that lies on it. */
    private static final double THICK = 0.125;
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> UPPER = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Quaternionf> FELL = SynchedEntityData.defineId(Remains.class, EntityDataSerializers.QUATERNION);

    private int age, landed;

    public Remains(EntityType<? extends Remains> type, Level level) {
        super(type, level);
    }

    static void drop(Entity by, UUID owner, boolean upper, Tearing.Frame from) {
        Remains r = new Remains(ModEntities.REMAINS.get(), by.level());
        r.setPos(from.at().subtract(0, THICK, 0));
        r.entityData.set(OWNER, Optional.of(owner));
        r.entityData.set(UPPER, upper);
        r.entityData.set(FELL, new Quaternionf(from.turn()));
        Vec3 out = from.at().subtract(by.position()).multiply(1, 0, 1).normalize();
        double push = by instanceof Butcher b && b.tearing() == Tearing.BITE ? 0.11 : 0.05; // the one is dropped, the other flung out of a mouth
        r.setDeltaMovement(out.x * push, 0.02, out.z * push);
        by.level().addFreshEntity(r);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, Optional.empty());
        builder.define(UPPER, true);
        builder.define(FELL, new Quaternionf());
    }

    @Nullable
    public UUID owner() {
        return entityData.get(OWNER).orElse(null);
    }

    public boolean upper() {
        return entityData.get(UPPER);
    }

    /** Where it is now: the way it was dropped, turning over in the air until it lies on its back. */
    public Tearing.Frame frame(float partial) {
        Quaternionf start = entityData.get(FELL);
        Vector3f along = start.transform(new Vector3f(0, 1, 0));
        along.y = 0;
        if (along.lengthSquared() < 0.01f) along.set(0, 0, 1);
        along.normalize();
        Vector3f front = new Vector3f(0, 1, 0), left = along.cross(front, new Vector3f());
        Quaternionf flat = new Quaternionf().setFromNormalized(new Matrix3f(left, along, front));
        return new Tearing.Frame(getPosition(partial).add(0, THICK, 0), new Quaternionf(start).slerp(flat, Tearing.ramp(tickCount - 1 + partial, 0, 9)));
    }

    @Override
    public void tick() {
        super.tick();
        boolean was = onGround();
        double fall = getDeltaMovement().y;
        if (!level().isClientSide) {
            setDeltaMovement(getDeltaMovement().multiply(was ? 0.5 : 0.98, 1, was ? 0.5 : 0.98).add(0, isInWater() ? -0.01 : -0.06, 0));
            move(MoverType.SELF, getDeltaMovement());
        }
        if (!(level() instanceof ServerLevel server)) return;
        if (onGround() && !was) {
            if (landed == 0) {
                playSound(ModSounds.GORE_DROP.get(), 1.2f, upper() ? 0.95f : 1.1f);
                Blood.burst(server, position().add(0, 0.15, 0), new Vec3(0, 0.5, 0), (float) Math.min(16, 5 - fall * 18), Blood.Kind.RED);
            }
            landed = 1;
        }
        if (landed > 0 && ++landed < 90 && landed % 12 == 0) Blood.burst(server, position().add(0, 0.12, 0), new Vec3(0, 0.1, 0), 3, Blood.Kind.RED);
        if (++age > LASTS) discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.8, 1, 1.8);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        landed = 100;
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        entityData.set(UPPER, tag.getBoolean("Upper"));
        if (tag.contains("Fell")) {
            var q = tag.getList("Fell", 5);
            entityData.set(FELL, new Quaternionf(q.getFloat(0), q.getFloat(1), q.getFloat(2), q.getFloat(3)));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        if (owner() != null) tag.putUUID("Owner", owner());
        tag.putBoolean("Upper", upper());
        Quaternionf q = entityData.get(FELL);
        tag.put("Fell", newFloatList(q.x, q.y, q.z, q.w));
    }
}
