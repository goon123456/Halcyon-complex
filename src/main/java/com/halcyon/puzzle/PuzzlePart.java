package com.halcyon.puzzle;

import com.halcyon.deco.Prop;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Something that belongs to one of the puzzles as big as a room. It passes on that somebody used it to the one block of the room that keeps track of it all. */
public class PuzzlePart extends Prop {
    /** What it is there for. The first three are the ones that keep track. */
    public enum Role {
        REEL, STAND, CONSOLE, POST, BAD_POST, SOCKET, CRANK, BUTTON, BELT, HEAD;

        /** The one that it belongs to. */
        Role heart() {
            return switch (this) {
                case REEL, POST, BAD_POST, SOCKET -> REEL;
                case STAND, HEAD -> STAND;
                default -> CONSOLE;
            };
        }
    }

    public final Role role;
    private final boolean fence;

    public PuzzlePart(Properties properties, VoxelShape north, Role role) {
        super(properties, north);
        this.role = role;
        fence = role == Role.POST || role == Role.BAD_POST;
    }

    /** Nobody jumps over a post with a cable on it. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return fence ? net.minecraft.world.phys.shapes.Shapes.box(.36, 0, .36, .64, 1.5, .64) : super.getCollisionShape(state, level, pos, context);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (role == Role.BELT || fence) return InteractionResult.PASS;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer who) {
            PuzzleEntity heart = PuzzleEntity.of(server, pos, role.heart());
            if (heart != null) heart.used(who, pos, role);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
