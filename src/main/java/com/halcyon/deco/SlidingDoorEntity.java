package com.halcyon.deco;

import com.halcyon.facility.Annex;
import com.halcyon.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/** Where the leaves of a sliding door are. The server and each player's game move them on their own, and are told only which way. */
public class SlidingDoorEntity extends BlockEntity {
    private boolean opening, powered, lift;
    /** What somebody has to bring before a terminal opens it: "", "power", or the name of a keycard. */
    private String needs = "";
    private int moved, before; // ticks from shut

    public SlidingDoorEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SLIDING_DOOR.get(), pos, state);
    }

    public SlidingDoor door() {
        return (SlidingDoor) getBlockState().getBlock();
    }

    /** 0 shut, 1 open. */
    public float open(float partial) {
        return Mth.lerp(partial, before, moved) / door().kind.time;
    }

    public boolean moving() {
        return opening ? moved < door().kind.time : moved > 0;
    }

    /** Ticks until somebody can walk through, if they open. */
    public int passable() {
        return Math.max(0, (int) (door().kind.time * 0.6f) + 1 - moved);
    }

    public boolean opening() {
        return opening;
    }

    public Vec3 middle() {
        SlidingDoor.Kind kind = door().kind;
        Vec3 right = Vec3.atLowerCornerOf(getBlockState().getValue(Big.FACING).getClockWise().getNormal());
        return Vec3.atCenterOf(worldPosition).add(right.scale((kind.width - 1) / 2.0)).add(0, (kind.height - 1) / 2.0, 0);
    }

    /** It now belongs to a lift, and nothing else opens it. */
    public void hang() {
        lift = true;
        setChanged();
    }

    public boolean lift() {
        return lift;
    }

    public String needs() {
        return needs;
    }

    public void set(boolean open) {
        if (!lift) hold(open);
    }

    /** Like {@link #set}, for the lift itself. */
    public void hold(boolean open) {
        if (level == null || level.isClientSide || open == opening || !open && !lift && Annex.open(level, worldPosition)) return;
        opening = open;
        sound((open ? door().kind.opening : door().kind.closing).get());
        level.gameEvent(null, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, worldPosition);
        changed();
    }

    void power(boolean now) {
        if (now == powered) return;
        powered = now;
        setChanged();
        if (needs.isEmpty()) set(now);
    }

    void tick() {
        before = moved;
        if (!moving()) return;
        SlidingDoor door = door();
        int gap = (int) (door.kind.time * 0.6f);
        if (!level.isClientSide) {
            if (opening && moved == gap) door.setOpen(level, worldPosition, getBlockState(), true);
            if (!opening && moved == gap + 1 && getBlockState().getValue(SlidingDoor.OPEN)) {
                if (door.blocked(level, worldPosition, getBlockState())) { // it will not shut on anyone
                    hold(true);
                    return;
                }
                door.setOpen(level, worldPosition, getBlockState(), false);
            }
        }
        moved += opening ? 1 : -1;
        if (!level.isClientSide) {
            setChanged();
            if (!moving() && door.kind.stop != null) sound(door.kind.stop.get());
        }
    }

    private void sound(SoundEvent sound) {
        Vec3 at = middle();
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, door().kind == SlidingDoor.Kind.BLAST ? 2f : 0.9f, 1);
    }

    private void changed() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Opening", opening);
        tag.putBoolean("Powered", powered);
        tag.putBoolean("Lift", lift);
        if (!needs.isEmpty()) tag.putString("Needs", needs);
        tag.putInt("Moved", moved);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        opening = tag.getBoolean("Opening");
        powered = tag.getBoolean("Powered");
        lift = tag.getBoolean("Lift");
        needs = tag.getString("Needs");
        moved = Mth.clamp(tag.getInt("Moved"), 0, door().kind.time);
        if (level == null) before = moved;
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
