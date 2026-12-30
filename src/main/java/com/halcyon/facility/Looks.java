package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModBlocks;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/** The materials of the floors and of rooms that have their own. */
final class Looks {
    static final Canvas.Look HALL = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.HAZARD_CONCRETE, ModBlocks.FLOOR, ModBlocks.BLOODY_FLOOR, ModBlocks.CEILING, .16f),
            LIVING = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, null, ModBlocks.FLOOR, ModBlocks.BLOODY_FLOOR, ModBlocks.CEILING, .18f),
            WET = new Canvas.Look(ModBlocks.TILES, ModBlocks.GRIMY_TILES, null, ModBlocks.GRIMY_TILES, ModBlocks.BLOODY_TILES, ModBlocks.CEILING, .34f),
            COLD = new Canvas.Look(ModBlocks.PLATING, ModBlocks.DENTED_PLATING, null, ModBlocks.TILES, ModBlocks.BLOODY_TILES, ModBlocks.PLATING, .14f),
            PLANT = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, ModBlocks.HAZARD_CONCRETE, ModBlocks.PLATING, ModBlocks.RUSTED_PLATING, ModBlocks.CONCRETE, .4f),
            SAFE = new Canvas.Look(ModBlocks.PLATING, ModBlocks.PLATING, ModBlocks.CONCRETE, ModBlocks.FLOOR, ModBlocks.FLOOR, ModBlocks.CEILING, 0),
            LAB = new Canvas.Look(ModBlocks.TILES, ModBlocks.GRIMY_TILES, null, ModBlocks.TILES, ModBlocks.BLOODY_TILES, ModBlocks.CEILING, .22f),
            LAB_HALL = new Canvas.Look(ModBlocks.TILES, ModBlocks.GRIMY_TILES, ModBlocks.PLATING, ModBlocks.TILES, ModBlocks.GRIMY_TILES, ModBlocks.CEILING, .26f),
            PADDED = new Canvas.Look(ModBlocks.PADDED_WALL, ModBlocks.CLAWED_PADDED_WALL, null, ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.PADDED_WALL, .3f),
            WORKS_HALL = new Canvas.Look(ModBlocks.PLATING, ModBlocks.RUSTED_PLATING, ModBlocks.HAZARD_CONCRETE, ModBlocks.GRATE, ModBlocks.RUSTED_PLATING, ModBlocks.STAINED_CONCRETE, .42f),
            WORKS = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.RUSTED_PLATING, null, ModBlocks.PLATING, ModBlocks.RUSTED_PLATING, ModBlocks.STAINED_CONCRETE, .36f),
            GARDEN = new Canvas.Look(ModBlocks.TILES, ModBlocks.GRIMY_TILES, null, ModBlocks.GRIMY_TILES, () -> net.minecraft.world.level.block.Blocks.MOSS_BLOCK, ModBlocks.CEILING, .34f),
            GARDEN_HALL = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.GRIMY_TILES, () -> net.minecraft.world.level.block.Blocks.GREEN_TERRACOTTA, ModBlocks.GRIMY_TILES, () -> net.minecraft.world.level.block.Blocks.MOSS_BLOCK, ModBlocks.CEILING, .34f),
            CELL = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, null, ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, .3f),
            CELL_HALL = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, ModBlocks.RUSTED_PLATING, ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, .35f),
            FLESH = new Canvas.Look(ModBlocks.FLESH_BLOCK, ModBlocks.STAINED_CONCRETE, null, ModBlocks.STAINED_CONCRETE, ModBlocks.FLESH_BLOCK, ModBlocks.FLESH_BLOCK, .4f);

    /** The stairs and slabs, which have no names of their own in the code. */
    static Supplier<Block> named(String name) {
        return () -> BuiltInRegistries.BLOCK.get(Halcyon.id(name));
    }

    private Looks() {}
}
