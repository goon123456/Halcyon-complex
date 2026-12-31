package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModBlocks;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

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


    private static Supplier<Block> v(Block block) { return () -> block; }
    /** The floors that came later, each with a face of its own. */
    static final Canvas.Look MESS_HALL = new Canvas.Look(ModBlocks.TILES, ModBlocks.GRIMY_TILES, v(Blocks.LIGHT_BLUE_TERRACOTTA), ModBlocks.FLOOR, ModBlocks.GRIMY_TILES, ModBlocks.CEILING, .2f),
            MAZE = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, null, ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.STAINED_CONCRETE, .5f),
            STORES_HALL = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, v(Blocks.YELLOW_TERRACOTTA), ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, ModBlocks.PLATING, .3f),
            WARD = new Canvas.Look(v(Blocks.WHITE_CONCRETE), ModBlocks.GRIMY_TILES, v(Blocks.LIME_TERRACOTTA), ModBlocks.TILES, ModBlocks.BLOODY_TILES, ModBlocks.CEILING, .2f),
            SPECIMEN_HALL = new Canvas.Look(v(Blocks.CYAN_TERRACOTTA), ModBlocks.GRIMY_TILES, ModBlocks.PLATING, v(Blocks.POLISHED_DEEPSLATE), ModBlocks.GRIMY_TILES, ModBlocks.PLATING, .25f),
            ARCHIVE = new Canvas.Look(v(Blocks.DARK_OAK_PLANKS), v(Blocks.SPRUCE_PLANKS), v(Blocks.STRIPPED_DARK_OAK_WOOD), v(Blocks.SPRUCE_PLANKS), v(Blocks.DARK_OAK_PLANKS), ModBlocks.CEILING, .3f),
            SURGERY = new Canvas.Look(v(Blocks.DARK_PRISMARINE), ModBlocks.GRIMY_TILES, v(Blocks.PRISMARINE_BRICKS), ModBlocks.TILES, ModBlocks.BLOODY_TILES, ModBlocks.CEILING, .3f),
            CONTAINMENT = new Canvas.Look(ModBlocks.PLATING, ModBlocks.DENTED_PLATING, ModBlocks.HAZARD_CONCRETE, ModBlocks.PLATING, ModBlocks.DENTED_PLATING, ModBlocks.PLATING, .3f),
            INTAKE = new Canvas.Look(ModBlocks.CONCRETE, ModBlocks.STAINED_CONCRETE, v(Blocks.ORANGE_TERRACOTTA), ModBlocks.FLOOR, ModBlocks.STAINED_CONCRETE, ModBlocks.CONCRETE, .3f),
            SOLITARY = new Canvas.Look(v(Blocks.DEEPSLATE_BRICKS), v(Blocks.CRACKED_DEEPSLATE_BRICKS), null, ModBlocks.STAINED_CONCRETE, ModBlocks.BLOODY_FLOOR, v(Blocks.DEEPSLATE_BRICKS), .45f),
            MORGUE = new Canvas.Look(v(Blocks.POLISHED_DEEPSLATE), ModBlocks.GRIMY_TILES, v(Blocks.IRON_BLOCK), ModBlocks.TILES, ModBlocks.BLOODY_TILES, v(Blocks.POLISHED_DEEPSLATE), .35f),
            KENNELS = new Canvas.Look(ModBlocks.STAINED_CONCRETE, ModBlocks.RUSTED_PLATING, v(Blocks.BROWN_TERRACOTTA), ModBlocks.GRATE, ModBlocks.STAINED_CONCRETE, ModBlocks.STAINED_CONCRETE, .45f),
            WATERWORKS = new Canvas.Look(v(Blocks.PRISMARINE_BRICKS), v(Blocks.PRISMARINE), null, ModBlocks.GRIMY_TILES, v(Blocks.PRISMARINE), v(Blocks.DARK_PRISMARINE), .45f),
            TURBINES = new Canvas.Look(ModBlocks.PLATING, ModBlocks.RUSTED_PLATING, v(Blocks.WAXED_EXPOSED_CUT_COPPER), ModBlocks.GRATE, ModBlocks.PLATING, ModBlocks.PLATING, .3f),
            FOUNDRY = new Canvas.Look(v(Blocks.POLISHED_BLACKSTONE_BRICKS), v(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), v(Blocks.BRICKS), v(Blocks.BLACKSTONE), v(Blocks.SMOOTH_BASALT), v(Blocks.POLISHED_BLACKSTONE_BRICKS), .4f),
            COOLANT = new Canvas.Look(v(Blocks.LIGHT_BLUE_CONCRETE), ModBlocks.RUSTED_PLATING, ModBlocks.PLATING, ModBlocks.PLATING, v(Blocks.PACKED_ICE), ModBlocks.PLATING, .3f),
            EXCAVATION = new Canvas.Look(v(Blocks.DEEPSLATE), v(Blocks.COBBLED_DEEPSLATE), v(Blocks.STRIPPED_SPRUCE_WOOD), v(Blocks.TUFF), v(Blocks.COBBLED_DEEPSLATE), v(Blocks.DEEPSLATE), .5f),
            WEBS = new Canvas.Look(ModBlocks.STAINED_CONCRETE, v(Blocks.WHITE_WOOL), null, ModBlocks.STAINED_CONCRETE, v(Blocks.WHITE_WOOL), ModBlocks.STAINED_CONCRETE, .3f),
            NURSERY = new Canvas.Look(ModBlocks.PADDED_WALL, ModBlocks.FLESH_BLOCK, v(Blocks.PINK_TERRACOTTA), ModBlocks.FLOOR, ModBlocks.FLESH_BLOCK, ModBlocks.PADDED_WALL, .35f),
            DEEP = new Canvas.Look(v(Blocks.DEEPSLATE), ModBlocks.FLESH_BLOCK, null, v(Blocks.DEEPSLATE), ModBlocks.FLESH_BLOCK, v(Blocks.DEEPSLATE), .45f);

    /** The stairs and slabs, which have no names of their own in the code. */
    static Supplier<Block> named(String name) {
        return () -> BuiltInRegistries.BLOCK.get(Halcyon.id(name));
    }

    private Looks() {}
}
