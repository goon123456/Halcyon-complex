package com.halcyon.entity;

import com.halcyon.hunt.Prompts;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The Weaver's silk, with somebody in it: a web round the legs, or all of them. They work themselves loose, and a friend is quicker. */
public class Cocoon extends Bound {
    private static final double REACH = 3.4;
    private static final EntityDataAccessor<Boolean> WHOLE = SynchedEntityData.defineId(Cocoon.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SILK = SynchedEntityData.defineId(Cocoon.class, EntityDataSerializers.FLOAT);
    private final Set<ServerPlayer> cutting = new HashSet<>();
    private float shown = 1, shownOld = 1;

    public Cocoon(EntityType<? extends Cocoon> type, Level level) {
        super(type, level);
    }

    /** Stuck where they stand. */
    public static void web(Player p) {
        if (!(p instanceof ServerPlayer) || p.isPassenger() && !(p.getVehicle() instanceof Cocoon)) return;
        if (p.getVehicle() instanceof Cocoon c) {
            c.entityData.set(SILK, 1f);
            return;
        }
        start(p, p.position(), p.getYRot(), false);
    }

    /** All of them, on the floor. */
    static void wrap(Player p, Vec3 at, float yaw) {
        start(p, at, yaw, true);
    }

    private static void start(Player p, Vec3 at, float yaw, boolean whole) {
        Cocoon c = ModEntities.COCOON.get().create(p.level());
        if (c == null) return;
        c.moveTo(at.x, at.y, at.z, yaw, 0);
        c.entityData.set(WHOLE, whole);
        p.level().addFreshEntity(c);
        p.stopUsingItem();
        p.startRiding(c, true);
        c.playSound(ModSounds.WEAVER_WRAP.get(), 1.2f, whole ? 0.9f : 1.2f);
    }

    /** Out of it, without a sound, because something else has them now. */
    static void free(Player p) {
        if (!(p.getVehicle() instanceof Cocoon c)) return;
        Prompts.cancel(c);
        Vec3 at = p.position();
        c.letGo();
        p.teleportTo(at.x, at.y, at.z);
        c.discard();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WHOLE, false);
        builder.define(SILK, 1f);
    }

    public boolean whole() {
        return entityData.get(WHOLE);
    }

    @Override
    public boolean lying() {
        return whole();
    }

    @Override
    protected boolean holds() {
        return entityData.get(SILK) > 0;
    }

    /** 1 to 0: how much of it is left. */
    public float silk(float partial) {
        return level().isClientSide ? Mth.lerp(partial, shownOld, shown) : entityData.get(SILK);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            shownOld = shown;
            shown += (entityData.get(SILK) - shown) * 0.4f;
            return;
        }
        if (!(occupant() instanceof ServerPlayer p) || !p.isAlive()) {
            done();
            return;
        }
        // it gives in the end, whatever they do
        tear(whole() ? 1 / 260f : 1 / 120f, false);
        if (Prompts.free(p)) Prompts.mash(p, this, Prompts.Action.JUMP, "silk", () -> 1 - entityData.get(SILK), () -> tear(whole() ? 0.034f : 0.075f, true));
        for (ServerPlayer friend : server.players()) {
            if (friend == p) continue;
            boolean can = reaches(friend);
            if (cutting.contains(friend)) {
                if (can) continue;
                cutting.remove(friend);
                Prompts.cancel(this, friend);
            } else if (can && Prompts.free(friend)) {
                cutting.add(friend);
                Prompts.mash(friend, this, Prompts.Action.USE, "cut", () -> 1 - entityData.get(SILK), () -> {
                    if (reaches(friend)) tear(0.075f, true);
                });
            }
        }
        if (entityData.get(SILK) > 0) return;
        playSound(ModSounds.SILK_TEAR.get(), 1.6f, 0.8f);
        done();
    }

    private boolean reaches(ServerPlayer friend) {
        if (!friend.isAlive() || friend.isSpectator() || friend.isPassenger()) return false;
        Vec3 to = belly().subtract(friend.getEyePosition());
        return to.length() < REACH && (to.length() < 1.2 || to.normalize().dot(friend.getViewVector(1)) > 0.6);
    }

    private void tear(float by, boolean hand) {
        entityData.set(SILK, Math.max(0, entityData.get(SILK) - by));
        if (!hand) return;
        if (random.nextInt(3) == 0) playSound(ModSounds.SILK_TEAR.get(), 0.9f, 1 + random.nextFloat() * 0.3f);
        Vec3 at = belly();
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()), at.x, at.y, at.z, 3, 0.25, 0.15, 0.25, 0.02);
    }

    private void done() {
        Prompts.cancel(this);
        letGo();
        discard();
    }

    @Override
    protected void left(Player p) {
        done();
    }
}
