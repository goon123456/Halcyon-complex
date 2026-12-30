package com.halcyon.deco;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Outlines are written for a block that faces north, in blocks, and turned from there. */
final class Shapes3 {
    static VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return Shapes.box(x0, y0, z0, x1, y1, z1);
    }

    static VoxelShape turn(VoxelShape north, Direction to) {
        VoxelShape shape = north;
        for (int i = (to.get2DDataValue() + 2) % 4; i > 0; i--) {
            VoxelShape[] next = {Shapes.empty()};
            shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> next[0] = Shapes.or(next[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
            shape = next[0];
        }
        return shape;
    }

    static Map<Direction, VoxelShape> all(VoxelShape north) {
        Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
        for (Direction d : Direction.Plane.HORIZONTAL) map.put(d, turn(north, d));
        return map;
    }

    private Shapes3() {}
}
