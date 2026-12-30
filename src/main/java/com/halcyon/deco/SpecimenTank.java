package com.halcyon.deco;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;

/** A glowing tank. An empty hand changes what floats in it: Lacquer, what is left of someone, or nothing. */
public class SpecimenTank extends Pair {
    public static final IntegerProperty CONTENT = IntegerProperty.create("content", 0, 2);

    public SpecimenTank(Properties properties) {
        super(properties, true, Shapes.box(.02, 0, .02, .98, 1, .98), Shapes.box(.02, 0, .02, .98, 1, .98));
        registerDefaultState(defaultBlockState().setValue(CONTENT, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONTENT);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.mayBuild()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            BlockPos origin = origin(state, pos);
            for (BlockPos at : new BlockPos[] {origin, origin.above()}) {
                if (level.getBlockState(at).is(this)) level.setBlock(at, level.getBlockState(at).cycle(CONTENT), 2);
            }
            level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.6f, 0.6f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
