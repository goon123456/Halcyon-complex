package com.halcyon.deco;

import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A sheet metal air duct, a block wide and hollow. Joined sides and the ends of a line are open, and people fit through on their bellies: see Crawl. */
public class Duct extends Pipe {
    /** How thick the sheet is. */
    public static final double SHEET = 0.06;
    private static final double HOLE = 0.12;
    private final VoxelShape[] hollow = new VoxelShape[64];
    private final boolean torn;

    public Duct(Properties properties, boolean torn) {
        super(properties, Kind.SOUND);
        this.torn = torn;
        for (int i = 0; i < 64; i++) hollow[i] = hollow(i, torn);
    }

    private static VoxelShape hollow(int open, boolean torn) {
        double t = SHEET, u = 1 - t;
        VoxelShape s = Shapes.empty();
        for (double a : new double[] {0, u}) for (double b : new double[] {0, u}) // the frame that is left where a side is open
            s = Shapes.or(s, Shapes.box(0, a, b, 1, a + t, b + t), Shapes.box(a, 0, b, a + t, 1, b + t), Shapes.box(a, b, 0, a + t, b + t, 1));
        for (Direction d : Direction.values()) {
            if ((open >> d.get3DDataValue() & 1) != 0) continue;
            s = Shapes.or(s, switch (d) {
                case DOWN -> torn ? Shapes.or(Shapes.box(0, 0, 0, 1, t, HOLE), Shapes.box(0, 0, 1 - HOLE, 1, t, 1), Shapes.box(0, 0, 0, HOLE, t, 1), Shapes.box(1 - HOLE, 0, 0, 1, t, 1)) : Shapes.box(0, 0, 0, 1, t, 1);
                case UP -> Shapes.box(0, u, 0, 1, 1, 1);
                case NORTH -> Shapes.box(0, 0, 0, 1, 1, t);
                case SOUTH -> Shapes.box(0, 0, u, 1, 1, 1);
                case WEST -> Shapes.box(0, 0, 0, t, 1, 1);
                case EAST -> Shapes.box(u, 0, 0, 1, 1, 1);
            });
        }
        return s.optimize();
    }

    /** Whether one can pass between this duct and what is on that side of it. The hole in a torn one is not counted. */
    public static boolean open(BlockState state, Direction side) {
        return state.getBlock() instanceof Duct && state.getValue(PROPERTY_BY_DIRECTION.get(side));
    }

    /** The torn hole underneath, which nobody can brace themselves over. */
    public static boolean hole(BlockState state) {
        return state.getBlock() instanceof Duct duct && duct.torn && !state.getValue(DOWN);
    }

    @Override
    protected boolean joins(BlockState other, Direction side) {
        return other.getBlock() instanceof Duct || other.getBlock() instanceof VentCover && VentCover.out(other) == side
                || other.getBlock() instanceof Fan && other.getValue(Fan.FACING).getAxis() == side.getAxis();
    }

    private VoxelShape hollow(BlockState state) {
        int open = 0;
        for (Direction d : Direction.values()) if (state.getValue(PROPERTY_BY_DIRECTION.get(d))) open |= 1 << d.get3DDataValue();
        return hollow[open];
    }

    /** From outside it is a block to click on, open or not. From inside it must not be in the way of what is further along. */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext e && e.getEntity() instanceof Player player && !Crawl.duct(level, BlockPos.containing(player.getEyePosition()))) return Shapes.block();
        return hollow(state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return hollow(state);
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return hollow(state);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    /** What is in the hand may be meant to go against the duct. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return stack.getItem() instanceof BlockItem ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return Crawl.climbIn(level, pos, hit.getDirection(), player) ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(20000) == 0 && state.getFluidState().isEmpty()) level.playLocalSound(pos, ModSounds.VENT_SCUTTLE.get(), SoundSource.BLOCKS, 0.25f, 0.85f + random.nextFloat() * 0.3f, false); // something is in there
        if (hole(state) && random.nextInt(7) == 0) level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.REDSTONE_BLOCK.defaultBlockState()), pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.6, pos.getY() - 0.05, pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.6, 0, 0, 0);
    }
}
