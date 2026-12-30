package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Things with 27 slots and a part that opens: see {@link StorageEntity} and the client's StorageRenderer. */
public interface Storage extends EntityBlock {
    enum Kind {
        LOCKER("door", SoundEvents.IRON_TRAPDOOR_OPEN, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.7f),
        SUPPLY_CRATE("lid", SoundEvents.IRON_TRAPDOOR_OPEN, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.55f),
        SPECIMEN_CRATE("lid", SoundEvents.IRON_DOOR_OPEN, SoundEvents.IRON_DOOR_CLOSE, 0.55f),
        FILING_CABINET("drawer", SoundEvents.BARREL_OPEN, SoundEvents.IRON_TRAPDOOR_CLOSE, 1.2f);

        public final String part;
        final SoundEvent open, close;
        final float pitch;

        Kind(String part, SoundEvent open, SoundEvent close, float pitch) {
            this.part = part;
            this.open = open;
            this.close = close;
            this.pitch = pitch;
        }
    }

    Kind kind();

    private static <T extends BlockEntity> BlockEntityTicker<T> lids(Level level, BlockEntityType<T> type) {
        return level.isClientSide && type == ModBlocks.STORAGE.get() ? (l, p, s, e) -> ((StorageEntity) e).move() : null;
    }

    private static InteractionResult open(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof StorageEntity storage && !storage.answers(player)) player.openMenu(storage);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    class Crate extends Prop implements Storage {
        private final Kind kind;

        public Crate(Properties properties, VoxelShape north, Kind kind) {
            super(properties, north);
            this.kind = kind;
        }

        @Override
        public Kind kind() {
            return kind;
        }

        @Nullable
        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new StorageEntity(pos, state);
        }

        @Nullable
        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return lids(level, type);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            return open(level, pos, player);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            Containers.dropContentsOnDestroy(state, newState, level, pos);
            super.onRemove(state, level, pos, newState, moved);
        }

        @Override
        protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
            if (level.getBlockEntity(pos) instanceof StorageEntity storage) storage.recheck();
        }

        @Override
        protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int value) {
            BlockEntity entity = level.getBlockEntity(pos);
            return entity != null && entity.triggerEvent(id, value);
        }

        @Override
        protected boolean hasAnalogOutputSignal(BlockState state) {
            return true;
        }

        @Override
        protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
            return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
        }
    }

    class Locker extends Pair implements Storage {
        public Locker(Properties properties) {
            super(properties, true, Shapes3.box(0.04, 0, 0.04, 0.96, 1, 0.98), Shapes3.box(0.04, 0, 0.04, 0.96, 0.98, 0.98));
        }

        @Override
        public Kind kind() {
            return Kind.LOCKER;
        }

        @Nullable
        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return state.getValue(CELL) == 0 ? new StorageEntity(pos, state) : null;
        }

        @Nullable
        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return lids(level, type);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            return open(level, origin(state, pos), player);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            Containers.dropContentsOnDestroy(state, newState, level, pos);
            super.onRemove(state, level, pos, newState, moved);
        }

        @Override
        protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
            if (level.getBlockEntity(pos) instanceof StorageEntity storage) storage.recheck();
        }

        @Override
        protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int value) {
            BlockEntity entity = level.getBlockEntity(pos);
            return entity != null && entity.triggerEvent(id, value);
        }

        @Override
        protected boolean hasAnalogOutputSignal(BlockState state) {
            return true;
        }

        @Override
        protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
            return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(origin(state, pos)));
        }
    }
}
