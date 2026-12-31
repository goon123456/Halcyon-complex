package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What the two terminals that work doors share. {@link TerminalEntity} finds the door. */
public interface Terminal extends EntityBlock {
    enum Screen implements StringRepresentable {
        IDLE, LOCKED, OPEN,
        /** No power at all, not even that of a battery. */
        DARK;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    EnumProperty<Screen> SCREEN = EnumProperty.create("screen", Screen.class);

    @Nullable
    @Override
    default BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TerminalEntity(pos, state);
    }

    @Nullable
    @Override
    default <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide && type == ModBlocks.TERMINAL.get() ? (l, p, s, e) -> ((TerminalEntity) e).tick() : null;
    }

    static InteractionResult use(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TerminalEntity terminal) terminal.use(player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The keypad, on a wall, a floor or a ceiling. */
    class Keypad extends Fixture implements Terminal {
        public Keypad(Properties properties) {
            super(properties, Shapes3.box(0.2, 0, 0.1, 0.8, 0.14, 0.9), false);
            registerDefaultState(defaultBlockState().setValue(SCREEN, Screen.IDLE));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(SCREEN);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            return Terminal.use(level, pos, player);
        }
    }

    /** The desk. */
    class Console extends Prop implements Terminal {
        public Console(Properties properties, VoxelShape north) {
            super(properties, north);
            registerDefaultState(defaultBlockState().setValue(SCREEN, Screen.IDLE));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(SCREEN);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            return Terminal.use(level, pos, player);
        }
    }
}
