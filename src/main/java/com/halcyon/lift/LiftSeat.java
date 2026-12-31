package com.halcyon.lift;

import com.halcyon.deco.Prop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A fold-down seat on a wall. It faces the way whoever sits on it looks. In the lift everyone is sat down when the button is pressed. */
public class LiftSeat extends Prop {
    public LiftSeat(Properties properties, VoxelShape north) {
        super(properties, north);
    }

    /** Where someone on this seat sits, and whether it is free. */
    public static Vec3 spot(BlockPos pos, Direction facing) {
        return Vec3.atBottomCenterOf(pos).add(facing.getStepX() * -.24, 0, facing.getStepZ() * -.24); // any further back, and to the game their eyes are in the wall
    }

    public static boolean taken(Level level, BlockPos pos) {
        return !level.getEntitiesOfClass(Seat.class, new AABB(pos).inflate(.2, .5, .2)).isEmpty();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (taken(level, pos) || player.isPassenger() || !(player instanceof ServerPlayer one)) return InteractionResult.CONSUME;
        Direction facing = state.getValue(FACING);
        Seat.sit(one, spot(pos, facing), facing.toYRot(), false);
        return InteractionResult.CONSUME;
    }
}
