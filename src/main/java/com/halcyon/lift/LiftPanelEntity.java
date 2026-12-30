package com.halcyon.lift;

import com.halcyon.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Which lift a panel belongs to, and what its little window shows. */
public class LiftPanelEntity extends BlockEntity {
    private int id = -1, depth, way; // way: -1 going down, 1 going up

    public LiftPanelEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.LIFT.get(), pos, state);
    }

    int id() {
        return id;
    }

    public String text() {
        return id < 0 ? "" : (way < 0 ? "▼" : way > 0 ? "▲" : "") + (depth == 0 ? "0" : "-" + depth);
    }

    void wire(int id) {
        if (this.id == id) return;
        this.id = id;
        changed();
    }

    void show(int depth, int way) {
        if (this.depth == depth && this.way == way) return;
        this.depth = depth;
        this.way = way;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Lift", id);
        tag.putInt("Depth", depth);
        tag.putInt("Way", way);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        id = tag.contains("Lift") ? tag.getInt("Lift") : -1;
        depth = tag.getInt("Depth");
        way = tag.getInt("Way");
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
