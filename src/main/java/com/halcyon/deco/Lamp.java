package com.halcyon.deco;

import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A light. It is on by itself, and a redstone signal cuts it. In the Annex those of a floor without power are DEAD until it is back. */
public class Lamp extends Fixture {
    public enum Kind { STEADY, FLICKERING, ALARM }

    public static final BooleanProperty LIT = BlockStateProperties.LIT, POWERED = BlockStateProperties.POWERED, DEAD = BooleanProperty.create("dead");
    private final Kind kind;

    public Lamp(Properties properties, VoxelShape onFloor, Kind kind) {
        super(properties, onFloor, false);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(LIT, true).setValue(POWERED, false).setValue(DEAD, false));
    }

    public Kind kind() {
        return kind;
    }

    /** The power is back. */
    public static void revive(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Lamp lamp) || !state.getValue(DEAD)) return;
        level.setBlock(pos, state.setValue(DEAD, false).setValue(LIT, !state.getValue(POWERED)), 2);
        if (lamp.kind != Kind.STEADY) level.scheduleTick(pos, lamp, 10);
    }

    /** And gone again. */
    public static void kill(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof Lamp && !state.getValue(DEAD)) level.setBlock(pos, state.setValue(DEAD, true).setValue(LIT, false), 2);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT, POWERED, DEAD);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        boolean powered = context.getLevel().hasNeighborSignal(context.getClickedPos());
        return state == null ? null : state.setValue(POWERED, powered).setValue(LIT, !powered);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this) && kind != Kind.STEADY) level.scheduleTick(pos, this, 10);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        boolean powered = level.hasNeighborSignal(pos);
        if (level.isClientSide || powered == state.getValue(POWERED)) return;
        level.setBlock(pos, state.setValue(POWERED, powered).setValue(LIT, !powered && !state.getValue(DEAD)), 3);
        if (!powered && kind != Kind.STEADY) level.scheduleTick(pos, this, 10);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (kind == Kind.STEADY || state.getValue(POWERED) || state.getValue(DEAD)) return;
        boolean lit = !state.getValue(LIT);
        level.setBlock(pos, state.setValue(LIT, lit), 2);
        int wait = 14;
        if (kind == Kind.FLICKERING) { // mostly on, then a stutter, and now and then a real blackout
            wait = lit ? random.nextInt(100) < 45 ? 2 + random.nextInt(4) : 20 + random.nextInt(110) : random.nextInt(100) < 88 ? 2 + random.nextInt(3) : 16 + random.nextInt(40);
            if (random.nextInt(3) == 0) level.playSound(null, pos, ModSounds.LAMP_TICK.get(), SoundSource.BLOCKS, 0.35f, 0.9f + random.nextFloat() * 0.4f);
        }
        level.scheduleTick(pos, this, wait);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (kind != Kind.ALARM && state.getValue(LIT) && random.nextInt(24) == 0) level.playLocalSound(pos, ModSounds.LAMP_HUM.get(), SoundSource.BLOCKS, 0.22f, 0.97f + random.nextFloat() * 0.06f, false);
    }
}
