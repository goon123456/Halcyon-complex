package com.halcyon.deco;

import com.halcyon.dive.Diving;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A filling point on a wall: every air tank its user carries is full again. It works in air and under water. */
public class AirStation extends Prop {
    public AirStation(Properties properties, VoxelShape north) {
        super(properties, north);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!Diving.fill(player)) return InteractionResult.CONSUME; // it only hisses when it has something to fill
        level.playSound(null, pos, ModSounds.DIVE_FILL.get(), SoundSource.BLOCKS, 1f, 0.95f + level.random.nextFloat() * 0.1f);
        Direction out = state.getValue(FACING);
        ((ServerLevel) level).sendParticles(state.getValue(Wet.IN) ? ParticleTypes.BUBBLE_COLUMN_UP : ParticleTypes.CLOUD, pos.getX() + 0.5 + out.getStepX() * 0.3, pos.getY() + 0.6, pos.getZ() + 0.5 + out.getStepZ() * 0.3, 14, 0.15, 0.15, 0.15, 0.02);
        return InteractionResult.CONSUME;
    }
}
