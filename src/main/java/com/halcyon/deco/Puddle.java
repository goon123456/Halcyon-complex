package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What the Paunch has brought up, on a floor. One kind burns, the other holds on to feet. It is gone after a while. */
public class Puddle extends Block {
    public static final BooleanProperty ACID = BooleanProperty.create("acid");
    public static final ResourceKey<DamageType> DISSOLVING = ResourceKey.create(Registries.DAMAGE_TYPE, com.halcyon.Halcyon.id("stomach_acid"));
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);
    private static final Vec3 GLUE = new Vec3(0.42, 0.6, 0.42);

    public Puddle(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ACID, true));
    }

    /** On one place of a floor, or a step above or below it. Only ever takes the place of air, or of the other kind. */
    public static void spill(ServerLevel level, BlockPos at, boolean acid) {
        BlockState puddle = ModBlocks.PUDDLE.get().defaultBlockState().setValue(ACID, acid);
        for (int dy : new int[] {0, -1, 1}) {
            BlockPos pos = at.above(dy);
            BlockState was = level.getBlockState(pos);
            if (!was.isAir() && !was.is(puddle.getBlock()) || !puddle.canSurvive(level, pos)) continue;
            if (!was.equals(puddle)) level.setBlockAndUpdate(pos, puddle);
            return;
        }
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (state.getValue(ACID) && entity instanceof net.minecraft.world.entity.Mob m && !(m instanceof com.halcyon.entity.Paunch) && !(m instanceof com.halcyon.entity.Cud)) {
            if (level instanceof ServerLevel server && m.tickCount % 10 == 0) m.hurt(new DamageSource(server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DISSOLVING)), 2);
            return;
        }
        if (!(entity instanceof Player p) || p.isSpectator() || p.isCreative() || p.getY() > pos.getY() + 0.2) return;
        if (!state.getValue(ACID)) p.makeStuckInBlock(state, GLUE);
        else if (level instanceof ServerLevel server && p.tickCount % 15 == 0 && p.getHealth() > 2)
            p.hurt(new DamageSource(server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(com.halcyon.hunt.Venom.SOURCE)), 1);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, state.getValue(ACID) ? 300 + level.random.nextInt(160) : 300 + level.random.nextInt(140));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.removeBlock(pos, false);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACID);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction from, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return from == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, from, other, level, pos, otherPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return MapCodec.unit(this);
    }
}
