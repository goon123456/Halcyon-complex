package com.halcyon.lift;

import com.halcyon.Halcyon;
import com.halcyon.deco.AnnexSign;
import com.halcyon.deco.Big;
import com.halcyon.deco.Fixture;
import com.halcyon.deco.Lamp;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.registry.ModBlocks;
import java.util.Collection;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;

/**
 * One end of a lift: where its car stands, and how the car and the room in front of it are built.
 * Everything is measured from the middle of the car's floor: right, up and forward, as seen by someone looking out through the doors.
 * The two ends are the same to the block and face the same way, so that nobody can tell when they are moved from one to the other.
 */
public record Lift(ServerLevel level, BlockPos middle, Direction facing) {
    /** Every floor of the Annex is a dimension of its own, halcyon:annex_0 and so on down. */
    public static ResourceKey<Level> floor(int floor) {
        return ResourceKey.create(Registries.DIMENSION, Halcyon.id("annex_" + floor));
    }

    /** Which floor a dimension is, or -1 if it is none. */
    public static int index(@javax.annotation.Nullable Level level) {
        if (level == null) return -1;
        net.minecraft.resources.ResourceLocation name = level.dimension().location();
        if (!name.getNamespace().equals(Halcyon.MODID) || !name.getPath().startsWith("annex_")) return -1;
        try {
            return Integer.parseInt(name.getPath().substring(6));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Whether this is a floor of the Annex. Ask this, and never look at the dimension yourself: every floor has one of its own.
     */
    public static boolean below(@javax.annotation.Nullable Level level) {
        return index(level) >= 0;
    }
    /** How far the room in front reaches: the far face of its last wall. */
    static final int REACH = 13;
    private static final int[][] LAMPS = {{-2, -1}, {-2, 1}, {2, -1}, {2, 1}};

    /** Where people sit: right and forward of the middle. */
    static final int[][] SEATS = {{-2, -1}, {2, -1}, {-2, 0}, {2, 0}, {-2, 1}, {2, 1}, {-1, -2}, {1, -2}, {0, -2}};

    /** Whoever sits there looks to the middle of the car. */
    Direction seatFacing(int[] seat) {
        return seat[1] == -2 ? facing : seat[0] < 0 ? facing.getClockWise() : facing.getCounterClockWise();
    }

    BlockPos at(int right, int up, int forward) {
        return middle.relative(facing.getClockWise(), right).above(up).relative(facing, forward);
    }

    /** The space inside the car, and the doorway with it. */
    AABB inside() {
        return AABB.encapsulatingFullBlocks(at(-2, 0, -2), at(2, 3, 2)).minmax(AABB.encapsulatingFullBlocks(at(-1, 0, 3), at(1, 2, 3)));
    }

    boolean loaded() {
        for (int right : new int[] {-5, 5}) for (int forward : new int[] {-3, REACH})
            if (level.getChunkSource().getChunkNow(at(right, 0, forward).getX() >> 4, at(right, 0, forward).getZ() >> 4) == null) return false;
        return level.getChunkSource().getChunkNow(middle.getX() >> 4, middle.getZ() >> 4) != null;
    }

    @Nullable
    SlidingDoorEntity door() {
        return level.getBlockEntity(at(1, 0, 3)) instanceof SlidingDoorEntity door ? door : null;
    }

    BlockPos panel(boolean inside) {
        return inside ? at(2, 1, 2) : at(3, 1, 4);
    }

    private void put(int right, int up, int forward, BlockState state) {
        BlockPos pos = at(right, up, forward);
        if (level.getBlockState(pos) != state) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private void fill(int r0, int u0, int f0, int r1, int u1, int f1, BlockState state) {
        for (int u = u0; u <= u1; u++) for (int f = f0; f <= f1; f++) for (int r = r0; r <= r1; r++) put(r, u, f, state);
    }

    private static BlockState on(BlockState state, AttachFace face, Direction facing) {
        return state.setValue(Fixture.FACE, face).setValue(Fixture.FACING, facing);
    }

    /** The car. Done again before every arrival, so that whatever happened to it meanwhile, there is one to arrive in. */
    void car(int id, Collection<BlockPos> dents) {
        BlockState air = Blocks.AIR.defaultBlockState(), plate = ModBlocks.PLATING.get().defaultBlockState();
        for (int u = -2; u <= 4; u++) for (int f = -3; f <= 3; f++) for (int r = -3; r <= 3; r++) {
            boolean shell = Math.abs(r) == 3 || Math.abs(f) == 3 || u == 4;
            if (f == 3 && Math.abs(r) <= 1 && u >= 0 && u <= 2) continue; // the doors
            if (shell) put(r, u, f, u == 1 && f != 3 ? ModBlocks.HAZARD_CONCRETE.get().defaultBlockState() : u == 4 && dents.contains(new BlockPos(r, 0, f)) ? ModBlocks.DENTED_PLATING.get().defaultBlockState() : plate);
            else if (u == -2) put(r, u, f, ModBlocks.RUSTED_PLATING.get().defaultBlockState());
            else if (u == -1) put(r, u, f, ModBlocks.GRATE.get().defaultBlockState());
            else if (!level.getBlockState(at(r, u, f)).isAir() && !fitting(r, u, f)) put(r, u, f, air);
        }
        for (int[] l : LAMPS) put(l[0], 3, l[1], on(ModBlocks.FLUORESCENT_LIGHT.get().defaultBlockState(), AttachFace.CEILING, facing.getClockWise()));
        put(0, 3, 2, on(ModBlocks.ALARM_LIGHT.get().defaultBlockState(), AttachFace.WALL, facing.getOpposite()));
        put(-2, 1, 2, ModBlocks.ANNEX_SIGN.get().defaultBlockState().setValue(AnnexSign.FACING, facing.getOpposite()).setValue(AnnexSign.SIGN, 5));
        put(-2, 1, 0, ModBlocks.BLOODY_HANDPRINTS.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(facing.getCounterClockWise()), true));
        put(1, 0, 0, ModBlocks.BLOOD_SPLATTER.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true));
        for (int[] s : SEATS) put(s[0], 0, s[1], ModBlocks.LIFT_SEAT.get().defaultBlockState().setValue(com.halcyon.deco.Prop.FACING, seatFacing(s)));
        wire(true, id);
        if (door() == null) {
            Direction in = facing.getOpposite();
            for (int i = 0; i < 9; i++) put(1 - i % 3, i / 3, 3, ModBlocks.BLAST_DOOR.get().defaultBlockState().setValue(Big.FACING, in).setValue(SlidingDoor.Kind.BLAST.cell(), i));
        }
        if (door() != null) door().hang();
        lamps(false, false);
    }

    /** Where {@link #car} puts something that is not a wall. */
    private static boolean fitting(int r, int u, int f) {
        return u == 0 && (Math.abs(r) == 2 && Math.abs(f) <= 1 || f == -2 && Math.abs(r) <= 1) || u == 3 && (Math.abs(r) == 2 && Math.abs(f) == 1 || r == 0 && f == 2) || u == 1 && (Math.abs(r) == 2 && f == 2 || r == -2 && f == 0) || u == 0 && r == 1 && f == 0;
    }

    private void wire(boolean inside, int id) {
        BlockPos pos = panel(inside);
        BlockState state = on(ModBlocks.LIFT_PANEL.get().defaultBlockState(), AttachFace.WALL, inside ? facing.getOpposite() : facing);
        if (level.getBlockState(pos) != state) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (level.getBlockEntity(pos) instanceof LiftPanelEntity panel) panel.wire(id);
    }

    /** The car, and what is in front of its doors. Below that is the arrival, which came with the world; above it is a bare room until there is a facility. */
    void room(int id, boolean below) {
        if (below) {
            fill(-1, 0, 4, 1, 2, 5, Blocks.AIR.defaultBlockState());
            car(id, java.util.List.of());
            wire(false, id);
            return;
        }
        BlockState wall = ModBlocks.CONCRETE.get().defaultBlockState();
        fill(-5, -1, 3, 5, 5, REACH, wall);
        fill(-4, 1, REACH, 4, 1, REACH, ModBlocks.HAZARD_CONCRETE.get().defaultBlockState());
        fill(-4, 0, 4, 4, 4, REACH - 1, Blocks.AIR.defaultBlockState());
        fill(-4, -1, 4, 4, -1, REACH - 1, ModBlocks.FLOOR.get().defaultBlockState());
        fill(-4, 5, 4, 4, 5, REACH - 1, ModBlocks.CEILING.get().defaultBlockState());
        fill(-1, 0, REACH, 1, 2, REACH, Blocks.AIR.defaultBlockState());
        for (int r : new int[] {-2, 2}) for (int f : new int[] {5, 8, 11})
            put(r, 4, f, on(ModBlocks.FLUORESCENT_LIGHT.get().defaultBlockState(), AttachFace.CEILING, facing.getClockWise()));
        car(id, java.util.List.of());
        wire(false, id);
    }

    /** Everything in the car that gives light. The alarm only turns while the lift is busy. */
    void lamps(boolean lit, boolean alarm) {
        for (int[] l : LAMPS) lamp(at(l[0], 3, l[1]), lit);
        lamp(at(0, 3, 2), alarm);
    }

    /** Cut off is what a redstone signal does to a lamp, so that it stays out until it is let go. */
    private void lamp(BlockPos pos, boolean lit) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Lamp) || state.getValue(Lamp.POWERED) == !lit) return;
        level.setBlock(pos, state.setValue(Lamp.POWERED, !lit).setValue(Lamp.LIT, lit), Block.UPDATE_CLIENTS);
        if (lit) level.scheduleTick(pos, state.getBlock(), 10);
    }
}
