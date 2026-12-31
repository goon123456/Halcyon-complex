package com.halcyon.deco;

import com.halcyon.entity.Weaverling;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Full. See hunt/Clutch.java for what makes it open by itself. */
public class EggSac extends Prop {
    public EggSac(Properties properties, VoxelShape north) {
        super(properties, north);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel server && !player.isCreative()) Weaverling.sac(server, pos);
        return super.playerWillDestroy(level, pos, state, player);
    }
}
