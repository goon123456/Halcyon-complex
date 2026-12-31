package com.halcyon.deco;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.blood.BloodPayload;
import com.halcyon.facility.Grown;
import com.halcyon.hunt.Noise;
import com.halcyon.network.GorePayload;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What a doorway grown shut feels. Three bones hold it, and each has to be sawn through by hand with a bone saw. It bleeds, it screams so that
 * everything near comes to look, and once nobody saws it for a second the cuts close again. With all three through it tears open for good.
 * It also lets go by itself while people have to get out: the reactor's overload and the weekly reset.
 */
public class BoneDoorEntity extends BlockEntity {
    /** Where each bone is sawn: across to the side of the first cell, up, and out from the middle of the wall. The same as in art/creatures/bone_door.py. */
    public static final float[][] BONES = {{-.13f, .58f, .235f}, {.10f, 1.32f, .235f}, {-.06f, 2.30f, .235f}};
    /** Ticks of sawing for one bone, until the cuts begin to close, and for one to close all the way. */
    private static final int THROUGH = 70, PATIENCE = 20, CLOSES = 240;
    private static final float REACH = .52f;

    private final float[] cut = new float[3];
    private int idle = PATIENCE, cries, hush, age;

    // for the client
    private final float[] shown = new float[3], before = new float[3];
    /** Ticks since it began to scream, and since it tore. */
    private int crying = 1000, torn = -1;
    private boolean seenShut;

    public BoneDoorEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.GROWN.get(), pos, state);
    }

    public boolean open() { return getBlockState().getValue(BoneDoor.OPEN); }
    public Direction facing() { return getBlockState().getValue(BoneDoor.FACING); }

    /** The middle of the doorway's floor. */
    public Vec3 middle() {
        return Vec3.atBottomCenterOf(BoneDoor.step(worldPosition, facing(), 1, 0, 0));
    }

    /** A place on it, seen from the hallway: right, up and towards whoever stands there. */
    public Vec3 point(float x, float y, float z) {
        Direction out = facing(), side = out.getCounterClockWise();
        return middle().add(side.getStepX() * x + out.getStepX() * z, y, side.getStepZ() * x + out.getStepZ() * z);
    }

    public Vec3 bone(int i) { return point(BONES[i][0], BONES[i][1], BONES[i][2] + .19f); }
    public float cut(int i) { return cut[i]; }
    public float cut(int i, float partial) { return Mth.lerp(partial, before[i], shown[i]); }
    /** 0 to 1, how loud it is being right now. */
    public float cry(float partial) {
        float t = crying + partial;
        return t > 44 ? 0 : Math.min(1, t / 3) * Math.min(1, (44 - t) / 14);
    }
    /** 0 shut, 1 torn all the way. */
    public float torn(float partial) {
        if (!open()) return 0;
        float t = torn < 0 ? 1 : Math.min(1, (torn + partial) / 13);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    // ---- time
    void tick() {
        if (level == null) return;
        age++;
        if (!(level instanceof ServerLevel server)) {
            for (int i = 0; i < 3; i++) {
                before[i] = shown[i];
                shown[i] += Mth.clamp(cut[i] - shown[i], -.08f, .08f);
            }
            crying++;
            if (!open()) seenShut = true;
            else if (seenShut && torn < 100) torn++;
            return;
        }
        if (open()) return;
        if (hush > 0) hush--;
        if (age % 10 == 0 && Grown.freed(server, worldPosition)) {
            tear(server);
            return;
        }
        if (++idle <= PATIENCE) return;
        boolean hurt = false;
        for (int i = 0; i < 3; i++) if (cut[i] > 0) {
            cut[i] = Math.max(0, cut[i] - 1f / CLOSES);
            hurt = true;
        }
        if (!hurt) return;
        if (idle % 34 == 0) sound(ModSounds.BONE_DOOR_GROW.get(), middle().add(0, 1.4, 0), .9f, 1);
        if (idle % 4 == 0) changed();
        else setChanged();
    }

    // ---- what is done to it
    /** One tick of somebody's saw at a point on it. hard: 1, or more for whoever puts their arm into it. */
    public void saw(ServerPlayer player, Vec3 at, float hard) {
        if (!(level instanceof ServerLevel server) || open()) return;
        int bone = -1;
        for (int i = 0; i < 3; i++) if (cut[i] < 1 && Math.abs(at.y - bone(i).y) < REACH && (bone < 0 || Math.abs(at.y - bone(i).y) < Math.abs(at.y - bone(bone).y))) bone = i;
        Vec3 out = Vec3.atLowerCornerOf(facing().getNormal());
        int beat = player.tickCount % 6;
        if (beat == 0) {
            sound((bone < 0 ? ModSounds.GORE_STRETCH : ModSounds.BONE_DOOR_SAW).get(), at, .9f, bone < 0 ? 1.2f : .95f + .25f * cut[bone]);
            Vec3 spot = bone < 0 ? at.add(out.scale(.1)) : bone(bone).add(0, (level.random.nextFloat() - .5) * .1, 0);
            bleed(server, spot, out.add((level.random.nextFloat() - .5) * .9, .25 + level.random.nextFloat() * .5, (level.random.nextFloat() - .5) * .9), 5 + (bone < 0 ? 0 : 5 * cut[bone]));
            if (player.tickCount % 12 == 0) Blood.burst(server, spot, player.getEyePosition().subtract(spot).normalize().scale(.55).add((level.random.nextFloat() - .5) * .5, .25, (level.random.nextFloat() - .5) * .5), 6, Blood.Kind.RED);
        }
        cry(server, player, 1);
        if (bone < 0) return; // that is only meat
        idle = 0;
        cut[bone] = Math.min(1, cut[bone] + hard / THROUGH);
        if (cut[bone] >= 1) {
            sound(ModSounds.BONE_DOOR_SNAP.get(), bone(bone), 1.4f, 1);
            for (int i = 0; i < 2; i++) Blood.burst(server, bone(bone), out.scale(.7).add(0, .2, 0), 9, Blood.Kind.RED);
            PacketDistributor.sendToPlayer(player, new GorePayload(.22f));
            Halcyon.LOGGER.info("CHECK bone door: bone {} is through", bone);
            if (cut[0] >= 1 && cut[1] >= 1 && cut[2] >= 1) {
                tear(server);
                return;
            }
            changed();
        } else if (beat % 3 == 0) changed();
        else setChanged();
    }

    /** Shot, or struck: it feels that, and it does not help. */
    public void hurt(@Nullable Entity by) {
        if (level instanceof ServerLevel server && !open()) cry(server, by, .8f);
    }

    void touched() {
        if (open() || hush > 0) return;
        hush = 30;
        sound(ModSounds.BONE_DOOR_MOAN.get(), middle().add(0, 1.6, 0), .8f, 1);
    }

    private void cry(ServerLevel server, @Nullable Entity by, float volume) {
        if (hush > 0) return;
        hush = 46 + level.random.nextInt(8);
        cries++;
        Vec3 at = middle().add(0, 1.6, 0);
        sound(ModSounds.BONE_DOOR_SCREAM.get(), at, 2.2f * volume, 1);
        if (by != null) Noise.emit(server, at, 34, by);
        changed();
    }

    private void bleed(ServerLevel server, Vec3 at, Vec3 dir, float amount) {
        PacketDistributor.sendToPlayersNear(server, null, at.x, at.y, at.z, 48, new BloodPayload(-1, at, dir.normalize(), amount, Blood.Kind.RED, Blood.Style.CUT));
    }

    /** It gives way, for good. */
    public void tear(ServerLevel server) {
        if (open()) return;
        cries++;
        BlockState state = getBlockState();
        for (int i = 0; i < 9; i++) {
            BlockPos at = BoneDoor.step(worldPosition, facing(), i % 3, i / 3, 0);
            if (server.getBlockState(at).is(state.getBlock())) server.setBlock(at, server.getBlockState(at).setValue(BoneDoor.OPEN, true), 3);
        }
        Vec3 at = middle(), out = Vec3.atLowerCornerOf(facing().getNormal());
        for (int i = 0; i < 6; i++) Blood.burst(server, at.add(0, .5 + i * .38, 0).add(out.scale(.15)), out.scale(i % 2 == 0 ? .8 : -.8).add((level.random.nextFloat() - .5) * .8, .1, (level.random.nextFloat() - .5) * .8), 11, Blood.Kind.RED);
        sound(ModSounds.BONE_DOOR_TEAR.get(), at.add(0, 1.4, 0), 2.2f, 1);
        for (ServerPlayer player : server.getPlayers(p -> p.position().distanceToSqr(at) < 7)) PacketDistributor.sendToPlayer(player, new GorePayload(.5f));
        Halcyon.LOGGER.info("CHECK bone door torn open at {}", worldPosition);
        changed();
    }

    /** For the checks. */
    public void set(float to) {
        java.util.Arrays.fill(cut, to);
        idle = 0;
        changed();
    }

    private void sound(SoundEvent sound, Vec3 at, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch * (.94f + level.random.nextFloat() * .12f));
    }

    // ---- kept and told
    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        for (int i = 0; i < 3; i++) tag.putFloat("Cut" + i, cut[i]);
        tag.putInt("Cries", cries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int i = 0; i < 3; i++) cut[i] = tag.getFloat("Cut" + i);
        int now = tag.getInt("Cries");
        if (now > cries && age > 0) crying = 0;
        cries = now;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
