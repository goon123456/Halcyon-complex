package com.halcyon.donor;

import com.halcyon.deco.Prop;
import com.halcyon.registry.ModBlocks;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** How full one of them is, whose arm is in it, and what the last blood was. The server's Donations changes it and whoever is near sees it. */
public class DonorEntity extends BlockEntity {
    /** In quarters of a health point of the right blood. */
    int blood, need = 48;
    boolean live = true, finished, bad;
    /** The last one's kind, or -1. */
    int card = -1;
    /** The entity whose arm is in it, or -1, and the kind of the bag on its hook, or -1. */
    int donor = -1, bag = -1;

    // ---- only on the server
    Player who;
    net.minecraft.server.level.ServerPlayer last;
    int ticks, bagTicks;
    long smelt;

    // ---- only in a player's game: since when things are as they are, and what client/Donors.java keeps with it
    public long donorAt, bagAt, badAt = -100000;
    public int lastDonor = -1;
    public Object view;

    public DonorEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DONOR.get(), pos, state);
    }

    public Direction facing() { return getBlockState().getValue(Prop.FACING); }
    public float full() { return finished ? 1 : Math.min(1, blood / (float) Math.max(1, need)); }
    public boolean finished() { return finished; }
    public boolean live() { return live; }
    public boolean bad() { return bad; }
    public int card() { return card; }
    public int donor() { return donor; }
    public int bag() { return bag; }

    /** Where the needle goes into the arm. */
    public Vec3 vein() {
        Direction f = facing();
        return Vec3.atCenterOf(worldPosition).add(f.getStepX() * .08, -.20, f.getStepZ() * .08);
    }

    void changed() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Blood", blood);
        tag.putInt("Need", need);
        tag.putInt("Card", card);
        tag.putBoolean("Finished", finished);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        blood = tag.getInt("Blood");
        need = tag.contains("Need") ? tag.getInt("Need") : 48;
        card = tag.contains("Card") ? tag.getInt("Card") : -1;
        finished = tag.getBoolean("Finished");
        if (!tag.contains("Donor")) return; // the rest is only sent
        long now = Util.getMillis();
        int whose = tag.getInt("Donor"), on = tag.getInt("Bag");
        if (whose != donor) { lastDonor = donor; donorAt = now; }
        if (on != bag) bagAt = now;
        donor = whose;
        bag = on;
        live = tag.getBoolean("Live");
        bad = tag.getBoolean("Bad");
        if (bad) badAt = now;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        tag.putInt("Donor", donor);
        tag.putInt("Bag", bag);
        tag.putBoolean("Live", live);
        tag.putBoolean("Bad", bad);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
