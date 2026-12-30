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
            SAFE = new Canvas.Look(ModBlocks.PLATING, ModBlocks.PLATING, ModBlocks.CONCRETE, ModBlocks.FLOOR, ModBlocks.FLOOR, ModBlocks.CEILING, 0);

    /** The stairs and slabs, which have no names of their own in the code. */
    static Supplier<Block> named(String name) {
        return () -> BuiltInRegistries.BLOCK.get(Halcyon.id(name));
    }

    private Looks() {}
}
