package com.halcyon.facility;

import com.halcyon.deco.Fixture;
import com.halcyon.lore.Notes;
import com.halcyon.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.properties.AttachFace;

/** Puts the notes of com.halcyon.lore on their floors. It draws its own numbers, so that nothing else in a layout moves because of them. */
final class Writings {
    static void put(Underground u, long seed) {
        java.util.Random random = new java.util.Random(seed ^ 0x4C4F5245);
        for (Notes note : Notes.values()) {
            if (!note.written()) continue;
            List<Floor.Piece> named = new ArrayList<>(), others = new ArrayList<>();
            for (Floor.Piece p : u.floors.get(note.floor).pieces()) {
                if (p.room() != null && p.room().kind != Floor.Kind.OPEN) continue;
                if (p.name().equals(note.room)) named.add(p);
                else if (p.room() != null) others.add(p);
            }
            Collections.shuffle(named, random);
            Collections.shuffle(others, random);
            named.addAll(others); // only where its own room has no place left for it
            for (Floor.Piece p : named) if (note.card() ? drop(u, p, note) : note.lies && lay(u, p, note, random) || hang(u, p, note, random)) break;
        }
    }

    private static boolean hang(Underground u, Floor.Piece p, Notes note, java.util.Random random) {
        List<int[]> walls = Jobs.walls(p.canvas());
        if (walls.isEmpty()) return false;
        int[] at = walls.get(random.nextInt(walls.size()));
        set(u, p, note, new BlockPos(at[0], 1, at[1]), AttachFace.WALL, Direction.from2DDataValue(at[2]));
        return true;
    }

    /** On the floor, just inside a doorway that is open and to one side of it. */
    private static boolean drop(Underground u, Floor.Piece p, Notes note) {
        Canvas c = p.canvas();
        for (Canvas.Way way : c.ways) {
            int[] door = c.on(way.side(), way.along(), -1);
            if (!(c.at(door[0], 0, door[1]) instanceof net.minecraft.world.level.block.state.BlockState s) || s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue; // walled up
            for (int off = 0; off < 2; off++) for (int beside : new int[] {-2, 2, -1, 1}) {
                int[] at = c.on(way.side(), way.along() + beside, off);
                if (!c.free(at[0], 0, at[1]) || !(c.at(at[0], -1, at[1]) instanceof net.minecraft.world.level.block.state.BlockState under) || !under.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue;
                set(u, p, note, new BlockPos(at[0], 0, at[1]), AttachFace.FLOOR, way.side());
                return true;
            }
        }
        return false;
    }

    /** On a table that somebody can stand at, turned to be read from there. */
    private static boolean lay(Underground u, Floor.Piece p, Notes note, java.util.Random random) {
        Canvas c = p.canvas();
        Set<Long> walked = Jobs.walked(c);
        List<Runnable> all = new ArrayList<>();
        for (int z = 0; z < c.d; z++) for (int x = 0; x < c.w; x++) {
            if (!c.at(x, 0, z).is(ModBlocks.STEEL_TABLE.get()) || !c.free(x, 1, z)) continue;
            BlockPos at = new BlockPos(x, 1, z);
            for (Direction side : Direction.Plane.HORIZONTAL) if (walked.contains(BlockPos.asLong(x + side.getStepX(), 0, z + side.getStepZ()))) all.add(() -> set(u, p, note, at, AttachFace.FLOOR, side));
        }
        if (all.isEmpty()) return false;
        all.get(random.nextInt(all.size())).run();
        return true;
    }

    private static void set(Underground u, Floor.Piece p, Notes note, BlockPos local, AttachFace face, Direction facing) {
        p.canvas().put(local.getX(), local.getY(), local.getZ(), ModBlocks.NOTE.get().defaultBlockState().setValue(Fixture.FACE, face).setValue(Fixture.FACING, facing));
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "halcyon:note");
        tag.putString("Note", note.id());
        BlockPos at = p.at(local);
        u.things.data.put(at.asLong(), tag);
        u.things.notes.add(at);
    }

    private Writings() {}
}
