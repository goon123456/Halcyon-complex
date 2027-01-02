package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.halcyon.deco.AnnexSign;
import com.halcyon.deco.Duct;
import com.halcyon.deco.Fan;
import com.halcyon.deco.FanEntity;
import com.halcyon.deco.Fixture;
import com.halcyon.deco.Growth;
import com.halcyon.deco.Lamp;
import com.halcyon.deco.Pair;
import com.halcyon.deco.Pipe;
import com.halcyon.deco.Prop;
import com.halcyon.deco.Rime;
import com.halcyon.deco.Shaped;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.deco.SpecimenTank;
import com.halcyon.deco.Storage;
import com.halcyon.deco.StorageEntity;
import com.halcyon.deco.Terminal;
import com.halcyon.deco.TerminalEntity;
import com.halcyon.deco.VentCover;
import com.halcyon.lift.LiftPanel;
import com.halcyon.lift.LiftPanelEntity;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Annex's walls, doors and furniture. Textures and models are made by art/blocks, the rest of the files by tools/gen_deco_data.py. */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Halcyon.MODID);
    public static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Halcyon.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Halcyon.MODID);

    // ---- what they sound like underfoot
    private static final SoundType ON_HARD = walk(SoundType.STONE, ModSounds.STEP_HARD), ON_METAL = walk(SoundType.METAL, ModSounds.STEP_METAL), ON_WOOD = walk(SoundType.WOOD, ModSounds.STEP_WOOD), ON_FLESH = walk(SoundType.HONEY_BLOCK, ModSounds.STEP_FLESH);

    // ---- doors, and what opens them
    public static final DeferredBlock<SlidingDoor> LAB_DOOR = block("lab_door", p -> SlidingDoor.of(p, SlidingDoor.Kind.LAB), metal().strength(6, 12).noOcclusion());
    public static final DeferredBlock<SlidingDoor> BLAST_DOOR = block("blast_door", p -> SlidingDoor.of(p, SlidingDoor.Kind.BLAST), metal().strength(25, 1200).noOcclusion());
    public static final DeferredBlock<SlidingDoor> CELL_DOOR = block("cell_door", p -> SlidingDoor.of(p, SlidingDoor.Kind.CELL), metal().strength(6, 12).noOcclusion());
    public static final DeferredBlock<DoorBlock> ANNEX_DOOR = block("annex_door", p -> new DoorBlock(steelDoor(), p), metal().strength(4, 8).noOcclusion().pushReaction(PushReaction.DESTROY));
    public static final DeferredBlock<Terminal.Keypad> DOOR_TERMINAL = block("door_terminal", Terminal.Keypad::new, metal().noOcclusion().noCollission().lightLevel(s -> s.getValue(Terminal.SCREEN) == Terminal.Screen.DARK ? 0 : 4));
    public static final DeferredBlock<Terminal.Console> CONTROL_CONSOLE = block("control_console", p -> new Terminal.Console(p, Shapes.or(box(0, 0, .1, 1, .74, 1), box(0, .74, .45, 1, .98, 1))), metal().noOcclusion().lightLevel(s -> s.getValue(Terminal.SCREEN) == Terminal.Screen.DARK ? 0 : 6));

    public static final DeferredBlock<com.halcyon.lift.LiftSeat> LIFT_SEAT = block("lift_seat", p -> new com.halcyon.lift.LiftSeat(p, Shapes.or(box(.06, .2, .2, .94, .34, 1), box(.06, .34, .86, .94, 1, 1))), metal().noOcclusion());
    public static final DeferredBlock<LiftPanel> LIFT_PANEL = block("lift_panel", LiftPanel::new, metal().noOcclusion().noCollission().lightLevel(s -> 3));

    /** What the Frost leaves on a floor. */
    public static final DeferredBlock<Rime> RIME = block("rime", Rime::new, Properties.of().mapColor(MapColor.ICE).strength(.1f).sound(SoundType.GLASS).noCollission().replaceable().noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY));

    /** And what the Paunch does. */
    public static final DeferredBlock<com.halcyon.deco.Puddle> PUDDLE = block("puddle", com.halcyon.deco.Puddle::new, Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).strength(0.4f).sound(SoundType.SLIME_BLOCK).noCollission().replaceable().noOcclusion().noLootTable().lightLevel(s -> s.getValue(com.halcyon.deco.Puddle.ACID) ? 5 : 0).pushReaction(PushReaction.DESTROY));

    /** What comes down in the hallways in a lockdown. Nobody carries one, so it has no item. */
    public static final DeferredBlock<com.halcyon.deco.Shutter> SHUTTER = BLOCKS.registerBlock("shutter", com.halcyon.deco.Shutter::new, metal().strength(-1, 3600000).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK)
            .lightLevel(s -> s.getValue(com.halcyon.deco.Shutter.HEAD) == com.halcyon.deco.Shutter.Head.LAMP ? 7 : 0));
    /** A doorway that has grown shut. Nobody carries that either. */
    public static final DeferredBlock<com.halcyon.deco.BoneDoor> BONE_DOOR = BLOCKS.registerBlock("bone_door", com.halcyon.deco.BoneDoor::new, Properties.of().mapColor(MapColor.COLOR_RED).strength(-1, 3600000).sound(SoundType.HONEY_BLOCK).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
    /** What the Cast leaves on one. */
    public static final DeferredBlock<com.halcyon.deco.Slag> SLAG = block("slag", com.halcyon.deco.Slag::new, Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5f).sound(SoundType.BASALT).noCollission().replaceable().noOcclusion().noLootTable().lightLevel(s -> s.getValue(com.halcyon.deco.Slag.HOT) ? 11 : 0).pushReaction(PushReaction.DESTROY));

    /** Something somebody wrote, see com.halcyon.lore. Its item is ModItems.NOTE. */
    public static final DeferredBlock<com.halcyon.lore.NoteBlock> NOTE = BLOCKS.registerBlock("note", com.halcyon.lore.NoteBlock::new, Properties.of().mapColor(MapColor.WOOL).strength(0, 1200).sound(SoundType.WOOL).noCollission().noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY));

    // ---- terminals that are only there to be looked at
    public static final DeferredBlock<Prop> LAB_MONITOR = prop("lab_monitor", metal().lightLevel(s -> 6), Shapes.or(box(.12, 0, .04, .86, .05, .8), box(.14, .05, .32, .86, .7, .92)));
    /** What the floors of the Annex want worked before the way down opens, and the reactor's own console. */
    public static final DeferredBlock<com.halcyon.deco.Control> VALVE_WHEEL = block("valve_wheel", p -> new com.halcyon.deco.Control(p, box(.2, .2, .46, .8, .9, 1)), metal().noOcclusion()),
            LEVER_SWITCH = block("lever_switch", p -> new com.halcyon.deco.Control(p, box(.24, .12, .56, .76, .92, 1)), metal().noOcclusion().lightLevel(s -> 2));
    /** The coolant main, and what is worked on it, see com.halcyon.deco.Mains. The last is only a hole. */
    public static final DeferredBlock<com.halcyon.deco.Mains.Length> GLASS_MAIN = block("glass_main", com.halcyon.deco.Mains.Length::new, metal().sound(SoundType.GLASS).lightLevel(s -> s.getValue(com.halcyon.deco.Mains.Length.GLASS) == com.halcyon.deco.Mains.Glass.BROKEN ? 0 : 6).noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false));
    public static final DeferredBlock<com.halcyon.deco.Mains.Joint> MAIN_JOINT = block("main_joint", com.halcyon.deco.Mains.Joint::new, metal().noOcclusion());
    public static final DeferredBlock<com.halcyon.deco.Mains.Sluice> MAIN_SLUICE = block("main_sluice", com.halcyon.deco.Mains.Sluice::new, metal().noOcclusion().lightLevel(s -> 3));
    public static final DeferredBlock<com.halcyon.deco.Mains.Wheel> COOLANT_WHEEL = block("coolant_wheel", p -> new com.halcyon.deco.Mains.Wheel(p, box(.12, .05, .4, .88, .98, 1)), metal().noOcclusion());
    public static final DeferredBlock<Prop> DRAIN_PIPE = prop("drain_pipe", metal().noCollission(), box(.2, 0, .2, .8, .04, .8));
    /** Something to put right, see com.halcyon.repair. */
    public static final DeferredBlock<com.halcyon.repair.RepairPanel> REPAIR_PANEL = block("repair_panel", p -> new com.halcyon.repair.RepairPanel(p, box(0, 0, .86, 1, 1, 1)), metal().noOcclusion().lightLevel(s -> 3));
    /** One that runs on blood, and the card that says on whose, see com.halcyon.donor. */
    public static final DeferredBlock<com.halcyon.donor.DonorPanel> DONOR_PANEL = block("donor_panel", p -> new com.halcyon.donor.DonorPanel(p, Shapes.or(box(.05, 0, .90, .95, 1, 1), box(.32, .02, .30, .68, .16, .90))), metal().noOcclusion().lightLevel(s -> 3));
    public static final DeferredBlock<com.halcyon.donor.BloodCard> BLOOD_CARD = block("blood_card", p -> new com.halcyon.donor.BloodCard(p, box(.26, .16, .96, .74, .84, 1)), card().noOcclusion().noCollission());
    /** The puzzles as big as a room, see com.halcyon.puzzle: a live cable and its posts, a line that bodies are put together on, and a choir. */
    public static final DeferredBlock<com.halcyon.puzzle.PuzzlePart> CABLE_REEL = block("cable_reel", p -> new com.halcyon.puzzle.PuzzleHeart(p, box(.06, 0, .1, .94, 1, 1), com.halcyon.puzzle.PuzzlePart.Role.REEL, () -> ModBlocks.CABLE.get()), metal().noOcclusion().lightLevel(s -> 4)),
            CABLE_POST = block("cable_post", p -> new com.halcyon.puzzle.PuzzlePart(p, Shapes.or(box(.28, 0, .28, .72, .08, .72), box(.40, 0, .40, .60, 1, .60)), com.halcyon.puzzle.PuzzlePart.Role.POST), metal().noOcclusion().lightLevel(s -> 3)),
            BURNT_POST = block("burnt_cable_post", p -> new com.halcyon.puzzle.PuzzlePart(p, Shapes.or(box(.28, 0, .28, .72, .08, .72), box(.40, 0, .40, .60, 1, .60)), com.halcyon.puzzle.PuzzlePart.Role.BAD_POST), metal().noOcclusion()),
            CABLE_SOCKET = block("cable_socket", p -> new com.halcyon.puzzle.PuzzlePart(p, box(.1, .05, .62, .9, .95, 1), com.halcyon.puzzle.PuzzlePart.Role.SOCKET), metal().noOcclusion().lightLevel(s -> 4));
    public static final DeferredBlock<com.halcyon.puzzle.PuzzlePart> FITTING_CONSOLE = block("fitting_console", p -> new com.halcyon.puzzle.PuzzleHeart(p, box(.12, 0, .2, .88, 1, .88), com.halcyon.puzzle.PuzzlePart.Role.CONSOLE, () -> ModBlocks.FITTING.get()), metal().noOcclusion().lightLevel(s -> 3)),
            FITTING_CRANK = block("fitting_crank", p -> new com.halcyon.puzzle.PuzzlePart(p, box(.2, 0, .25, .8, .98, .85), com.halcyon.puzzle.PuzzlePart.Role.CRANK), metal().noOcclusion()),
            FITTING_BUTTON = block("fitting_button", p -> new com.halcyon.puzzle.PuzzlePart(p, box(.2, 0, .25, .8, .94, .85), com.halcyon.puzzle.PuzzlePart.Role.BUTTON), metal().noOcclusion()),
            FITTING_BELT = block("fitting_belt", p -> new com.halcyon.puzzle.PuzzlePart(p, box(0, 0, .02, 1, .62, .98), com.halcyon.puzzle.PuzzlePart.Role.BELT), metal().noOcclusion());
    public static final DeferredBlock<com.halcyon.puzzle.PuzzlePart> CHOIR_ORGAN = block("choir_organ", p -> new com.halcyon.puzzle.PuzzleHeart(p, box(.08, 0, .15, .92, 1, .9), com.halcyon.puzzle.PuzzlePart.Role.STAND, () -> ModBlocks.CHOIR.get()), metal().noOcclusion().lightLevel(s -> 3)),
            CHOIR_HEAD = block("choir_head", p -> new com.halcyon.puzzle.PuzzlePart(p, box(.14, .06, .3, .86, .98, 1), com.halcyon.puzzle.PuzzlePart.Role.HEAD), metal().noOcclusion().lightLevel(s -> 5));
    public static final DeferredBlock<Pair> REACTOR_CONSOLE = tall("reactor_console", metal().lightLevel(s -> 9), Shapes.or(box(0, 0, .22, 1, .72, 1), box(0, .64, .04, 1, .72, 1), box(0, .72, .58, 1, 1, 1)), box(0, 0, .58, 1, .98, 1));
    public static final DeferredBlock<Pair> SERVER_RACK = tall("server_rack", metal().lightLevel(s -> 3), box(.04, 0, .02, .96, 1, .98), box(.04, 0, .02, .96, .98, .98));

    // ---- things that hold things
    public static final DeferredBlock<Storage.Locker> LOCKER = block("locker", Storage.Locker::new, metal().noOcclusion());
    public static final DeferredBlock<Storage.Crate> SUPPLY_CRATE = crate("supply_crate", box(.03, 0, .09, .97, .745, .91), Storage.Kind.SUPPLY_CRATE);
    public static final DeferredBlock<Storage.Crate> SPECIMEN_CRATE = crate("specimen_crate", Shapes.block(), Storage.Kind.SPECIMEN_CRATE);
    public static final DeferredBlock<Storage.Crate> FILING_CABINET = crate("filing_cabinet", box(.12, 0, .1, .88, 1, .96), Storage.Kind.FILING_CABINET);

    /** At the way into flooded parts: a set of suit, tank and knife for whoever opens it, and somewhere to fill the tank again. */
    public static final DeferredBlock<com.halcyon.deco.DiveLocker> DIVE_LOCKER = block("dive_locker", p -> new com.halcyon.deco.DiveLocker(p, box(.04, 0, .1, .96, 1, .98), box(.04, 0, .1, .96, .98, .98)), metal().noOcclusion().lightLevel(s -> 3));
    public static final DeferredBlock<com.halcyon.deco.DiveRack> DIVE_RACK = block("dive_rack", p -> new com.halcyon.deco.DiveRack(p, box(.04, .08, .8, .96, 1, 1), box(.04, 0, .8, .96, .94, 1)), metal().noOcclusion());
    public static final DeferredBlock<com.halcyon.deco.Caul> CAUL = block("caul", com.halcyon.deco.Caul::new, Properties.of().mapColor(MapColor.COLOR_PINK).noCollission().forceSolidOn().noOcclusion().strength(30, 1200)
            .sound(SoundType.HONEY_BLOCK).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredBlock<com.halcyon.deco.AirStation> AIR_STATION = block("air_station", p -> new com.halcyon.deco.AirStation(p, box(.1, .05, .55, .9, .98, 1)), metal().noOcclusion().lightLevel(s -> 5));

    // ---- the cells
    public static final DeferredBlock<IronBarsBlock> CELL_BARS = block("cell_bars", IronBarsBlock::new, metal().noOcclusion());
    public static final DeferredBlock<Pair> PRISON_BUNK = flat("prison_bunk", metal(), Shapes.or(box(.06, 0, .04, .94, .55, 1), box(.06, .55, .04, .94, .67, .1)), box(.06, 0, 0, .94, .55, .96));
    public static final DeferredBlock<Prop> PRISON_TOILET = prop("prison_toilet", metal(), Shapes.or(box(.26, 0, .13, .74, .47, .7), box(.18, 0, .62, .82, 1, 1), box(.2, .78, .34, .8, .9, .62)));
    public static final DeferredBlock<Prop> SHACKLES = prop("shackles", metal().noCollission(), box(.2, .3, .85, .8, .95, 1));
    public static final DeferredBlock<Growth> SCRATCHED_TALLIES = growth("scratched_tallies", SoundType.STONE, MapColor.STONE);
    public static final DeferredBlock<Block> PADDED_WALL = cube("padded_wall", cloth()), CLAWED_PADDED_WALL = cube("clawed_padded_wall", cloth());

    // ---- walls, floors, ceilings
    public static final DeferredBlock<Block> TILES = cube("annex_tiles", stone()), GRIMY_TILES = cube("grimy_annex_tiles", stone()), BROKEN_TILES = cube("broken_annex_tiles", stone()), BLOODY_TILES = cube("bloody_annex_tiles", stone()),
            FLOOR = cube("annex_floor", stone()), BLOODY_FLOOR = cube("bloody_annex_floor", stone()), DRAIN = cube("floor_drain", stone()), BLOODY_DRAIN = cube("bloody_floor_drain", stone()),
            CONCRETE = cube("annex_concrete", stone()), STAINED_CONCRETE = cube("stained_annex_concrete", stone()), HAZARD_CONCRETE = cube("hazard_concrete", stone()),
            PLATING = cube("annex_plating", metal()), RUSTED_PLATING = cube("rusted_annex_plating", metal()), DENTED_PLATING = cube("dented_annex_plating", metal()), CEILING = cube("annex_ceiling", stone().strength(1)),
            ABYSS_ROCK = cube("abyss_rock", stone().mapColor(MapColor.COLOR_BLACK)); // drawn pure black, so no lamp shows where the hole ends
    public static final DeferredBlock<Shaped> GRATE = block("annex_grate", p -> new Shaped(p, box(0, .875, 0, 1, 1, 1)), metal().sound(walk(SoundType.METAL, ModSounds.STEP_GRATE)).noOcclusion());

    static {
        for (DeferredBlock<Block> of : java.util.List.of(TILES, GRIMY_TILES, CONCRETE, STAINED_CONCRETE, PLATING, RUSTED_PLATING)) {
            String name = of.getId().getPath();
            Supplier<Properties> like = of == PLATING || of == RUSTED_PLATING ? ModBlocks::metal : ModBlocks::stone;
            block(name + "_stairs", p -> new StairBlock(of.get().defaultBlockState(), p), like.get());
            block(name + "_slab", SlabBlock::new, like.get());
        }
    }

    // ---- pipes and lights
    public static final DeferredBlock<Pipe> STEEL_PIPE = block("steel_pipe", p -> new Pipe(p, Pipe.Kind.SOUND), metal().noOcclusion()), RUSTED_PIPE = block("rusted_pipe", p -> new Pipe(p, Pipe.Kind.DRIPPING), metal().noOcclusion()),
            BURST_PIPE = block("burst_pipe", p -> new Pipe(p, Pipe.Kind.BURST), metal().noOcclusion());
    public static final DeferredBlock<VentCover> VENT_COVER = block("vent_cover", p -> new VentCover(p, false), metal().noOcclusion());
    public static final DeferredBlock<Lamp> FLUORESCENT_LIGHT = lamp("fluorescent_light", box(0, 0, .3, 1, .15, .7), Lamp.Kind.STEADY, 15), FLICKERING_LIGHT = lamp("flickering_fluorescent_light", box(0, 0, .3, 1, .15, .7), Lamp.Kind.FLICKERING, 14),
            ALARM_LIGHT = lamp("alarm_light", box(.26, 0, .26, .74, .4, .74), Lamp.Kind.ALARM, 9);
    public static final DeferredBlock<com.halcyon.deco.Klaxon> KLAXON = block("klaxon", p -> new com.halcyon.deco.Klaxon(p, box(.22, 0, .1, .78, .5, .9)), metal().strength(1).noOcclusion().noCollission().lightLevel(s -> s.getValue(com.halcyon.deco.Klaxon.LIT) ? 11 : 0));
    public static final DeferredBlock<Fixture> BROKEN_LIGHT = block("broken_fluorescent_light", p -> new Fixture(p, box(0, 0, .3, 1, .15, .7), true), metal().noOcclusion().noCollission());

    // ---- air ducts, and what is fitted to them
    public static final DeferredBlock<Duct> VENT_DUCT = block("vent_duct", p -> new Duct(p, false), sheet().noOcclusion()), RUSTED_VENT_DUCT = block("rusted_vent_duct", p -> new Duct(p, false), sheet().noOcclusion()),
            TORN_VENT_DUCT = block("torn_vent_duct", p -> new Duct(p, true), sheet().noOcclusion());
    public static final DeferredBlock<Fan> VENT_FAN = block("vent_fan", p -> new Fan(p, box(0, 0, .01, 1, 1, 1)), metal().noOcclusion());
    public static final DeferredBlock<VentCover> BROKEN_VENT_COVER = block("broken_vent_cover", p -> new VentCover(p, true), metal().noOcclusion().noCollission());

    // ---- the store
    public static final DeferredBlock<Prop> WOODEN_PALLET = prop("wooden_pallet", wood(), box(0, 0, 0, 1, .16, 1)), PALLET_STACK = prop("pallet_stack", wood(), box(.02, 0, .02, .98, .98, .98)), LEANING_PALLET = prop("leaning_pallet", wood(), box(0, 0, .72, 1, 1, 1)),
            LOADED_PALLET = prop("loaded_pallet", wood(), box(.01, 0, .01, .99, .93, .99)), CARDBOARD_BOXES = prop("cardboard_boxes", card(), Shapes.or(box(.05, 0, .1, .96, .3, .94), box(.05, .3, .38, .6, .42, .94), box(.12, .42, .46, .52, .72, .86)));
    public static final DeferredBlock<Pair> METAL_SHELF = tall("metal_shelf", metal(), box(.02, 0, .16, .98, 1, .94), box(.02, 0, .16, .98, .96, .94)), GAS_CYLINDERS = tall("gas_cylinders", metal(), box(.08, 0, .08, .93, 1, .98), box(.08, 0, .1, .93, .6, .82));
    public static final DeferredBlock<Prop> CABLE_SPOOL = prop("cable_spool", wood(), box(.03, 0, .03, .97, .73, .97)), CONCRETE_BARRIER = prop("concrete_barrier", stone(), Shapes.or(box(0, 0, .1, 1, .2, .9), box(0, .2, .25, 1, .92, .75))),
            FUSE_BOX = prop("fuse_box", metal(), box(.2, .12, .78, .8, .94, 1)), TRASH_BAGS = prop("trash_bags", soft(), box(.05, 0, .05, .95, .6, .92)), WARNING_CONE = prop("warning_cone", Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(.4f).sound(SoundType.WOOL), Shapes.or(box(.22, 0, .22, .78, .04, .78), box(.36, .04, .36, .64, .7, .64)));

    // ---- the lab
    public static final DeferredBlock<SpecimenTank> SPECIMEN_TANK = block("specimen_tank", SpecimenTank::new, Properties.of().mapColor(MapColor.WARPED_WART_BLOCK).strength(2, 6).sound(SoundType.GLASS).requiresCorrectToolForDrops().noOcclusion().lightLevel(s -> 8));
    public static final DeferredBlock<Prop> STEEL_TABLE = prop("steel_table", metal(), Shapes.or(box(0, .88, 0, 1, .94, 1), box(.05, .26, .05, .95, .29, .95), box(.04, 0, .04, .1, .88, .1), box(.9, 0, .04, .96, .88, .1), box(.04, 0, .9, .1, .88, .96), box(.9, 0, .9, .96, .88, .96)));
    public static final DeferredBlock<Prop> LAB_GLASSWARE = prop("lab_glassware", Properties.of().strength(.3f).sound(SoundType.GLASS).pushReaction(PushReaction.DESTROY), box(.1, 0, .18, .97, .42, .86));
    public static final DeferredBlock<Prop> SURGICAL_TRAY = prop("surgical_tray", metal().strength(.6f), box(.08, 0, .2, .92, .07, .8));
    /** The Surgeon's. entity/Surgeon.java knows how high it is. */
    public static final DeferredBlock<Pair> OPERATING_TABLE = flat("operating_table", metal(), box(.1, 0, .06, .9, .88, 1), box(.1, 0, 0, .9, .88, .94));
    public static final DeferredBlock<Pair> WARD_BED = block("ward_bed", p -> new com.halcyon.deco.WardBed(p, box(.06, 0, .0, .94, .72, 1), box(.06, 0, 0, .94, .66, 1)), Properties.of().strength(-1, 3600000).noLootTable().noOcclusion().sound(ON_METAL));
    public static final DeferredBlock<Pair> GURNEY = flat("gurney", metal(), box(.1, .5, .06, .9, .8, 1), box(.1, .5, 0, .9, .8, .94));
    public static final DeferredBlock<com.halcyon.deco.DripStand> IV_STAND = block("iv_stand", p -> new com.halcyon.deco.DripStand(p, box(.25, 0, .25, .75, 1, .75), box(.25, 0, .4, .75, .88, .6)), metal().noOcclusion().noCollission());
    public static final DeferredBlock<Prop> WASTE_DRUM = prop("waste_drum", metal(), box(.14, 0, .14, .86, .93, .86));
    public static final DeferredBlock<AnnexSign> ANNEX_SIGN = block("annex_sign", AnnexSign::new, metal().strength(1).noOcclusion().noCollission());

    // ---- what was left of them
    public static final DeferredBlock<Growth> BLOOD_SPLATTER = growth("blood_splatter", SoundType.SLIME_BLOCK, MapColor.COLOR_RED), BLOODY_HANDPRINTS = growth("bloody_handprints", SoundType.SLIME_BLOCK, MapColor.COLOR_RED),
            FLESH_GROWTH = growth("flesh_growth", SoundType.HONEY_BLOCK, MapColor.COLOR_RED), LACQUER_GROWTH = growth("lacquer_growth", SoundType.HONEY_BLOCK, MapColor.COLOR_BLACK);
    public static final DeferredBlock<Block> FLESH_BLOCK = cube("flesh_block", soft().speedFactor(.65f).jumpFactor(.8f));
    public static final DeferredBlock<Prop> GUT_PILE = prop("gut_pile", soft().noCollission(), box(.12, 0, .12, .88, .28, .88)), BONE_PILE = prop("bone_pile", Properties.of().mapColor(MapColor.SAND).strength(.8f).sound(SoundType.BONE_BLOCK), box(.15, 0, .15, .85, .3, .85));
    public static final DeferredBlock<Pair> BODY_BAG = flat("body_bag", soft(), box(.18, 0, .08, .82, .28, 1), box(.2, 0, 0, .8, .26, .92));
    public static final DeferredBlock<Pair> HANGING_BODY_BAG = tall("hanging_body_bag", soft(), box(.22, .1, .27, .78, 1, .73), box(.28, 0, .3, .72, .55, .7));
    /** The Weavers' floor. The sac gives way when somebody walks past it, or breaks it. */
    public static final DeferredBlock<Growth> SPIDER_SILK = growth("spider_silk", SoundType.WOOL, MapColor.SNOW);
    public static final DeferredBlock<com.halcyon.deco.EggSac> EGG_SAC = block("egg_sac", p -> new com.halcyon.deco.EggSac(p, box(.2, 0, .2, .8, .62, .8)), soft().noOcclusion().noCollission());
    public static final DeferredBlock<Pair> COCOON = tall("cocoon", cloth().noCollission(), box(.26, .1, .28, .74, 1, .72), box(.32, 0, .32, .68, 1, .68));
    public static final DeferredBlock<Prop> MEAT_HOOK = prop("meat_hook", metal().noCollission(), box(.3, .15, .42, .55, 1, .58));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SlidingDoorEntity>> SLIDING_DOOR = ENTITIES.register("sliding_door", () -> BlockEntityType.Builder.of(SlidingDoorEntity::new, LAB_DOOR.get(), BLAST_DOOR.get(), CELL_DOOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TerminalEntity>> TERMINAL = ENTITIES.register("terminal", () -> BlockEntityType.Builder.of(TerminalEntity::new, DOOR_TERMINAL.get(), CONTROL_CONSOLE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageEntity>> STORAGE = ENTITIES.register("storage", () -> BlockEntityType.Builder.of(StorageEntity::new, LOCKER.get(), SUPPLY_CRATE.get(), SPECIMEN_CRATE.get(), FILING_CABINET.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LiftPanelEntity>> LIFT = ENTITIES.register("lift_panel", () -> BlockEntityType.Builder.of(LiftPanelEntity::new, LIFT_PANEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.halcyon.repair.RepairEntity>> REPAIR = ENTITIES.register("repair_panel", () -> BlockEntityType.Builder.of(com.halcyon.repair.RepairEntity::new, REPAIR_PANEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.halcyon.deco.BoneDoorEntity>> GROWN = ENTITIES.register("bone_door", () -> BlockEntityType.Builder.of(com.halcyon.deco.BoneDoorEntity::new, BONE_DOOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.halcyon.donor.DonorEntity>> DONOR = ENTITIES.register("donor_panel", () -> BlockEntityType.Builder.of(com.halcyon.donor.DonorEntity::new, DONOR_PANEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.halcyon.puzzle.CableEntity>> CABLE = ENTITIES.register("cable_reel", () -> BlockEntityType.Builder.of(com.halcyon.puzzle.CableEntity::new, CABLE_REEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.halcyon.puzzle.FittingEntity>> FITTING = ENTITIES.register("fitting_console", () -> BlockEntityType.Builder.of(com.halcyon.puzzle.FittingEntity::new, FITTING_CONSOLE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.halcyon.puzzle.ChoirEntity>> CHOIR = ENTITIES.register("choir_organ", () -> BlockEntityType.Builder.of(com.halcyon.puzzle.ChoirEntity::new, CHOIR_ORGAN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.halcyon.lore.NoteEntity>> NOTES = ENTITIES.register("note", () -> BlockEntityType.Builder.of(com.halcyon.lore.NoteEntity::new, NOTE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FanEntity>> FAN = ENTITIES.register("fan", () -> BlockEntityType.Builder.of(FanEntity::new, VENT_FAN.get()).build(null));

    /** Everything of ours stands in this one tab: first the things and spawn eggs, then every block that has an item, in the order above. */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("annex", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.halcyon.annex")).icon(() -> BLAST_DOOR.toStack())
            .displayItems((parameters, out) -> {
                ModItems.showAll(out);
                BLOCKS.getEntries().forEach(b -> { if (b.get().asItem() != net.minecraft.world.item.Items.AIR) out.accept(b.get()); });
            }).build());

    /** Opens by hand like the copper one. The sounds are named here, because blocks can be made before sounds are. */
    private static BlockSetType steelDoor() {
        BlockSetType like = BlockSetType.COPPER;
        return BlockSetType.register(new BlockSetType("halcyon_annex", like.canOpenByHand(), like.canOpenByWindCharge(), like.canButtonBeActivatedByArrows(), like.pressurePlateSensitivity(), ON_METAL,
                SoundEvent.createVariableRangeEvent(ModSounds.ANNEX_DOOR_CLOSE.getId()), SoundEvent.createVariableRangeEvent(ModSounds.ANNEX_DOOR_OPEN.getId()),
                like.trapdoorClose(), like.trapdoorOpen(), like.pressurePlateClickOff(), like.pressurePlateClickOn(), like.buttonClickOff(), like.buttonClickOn()));
    }

    /** Sounds like that Minecraft one, but with footsteps of its own. */
    private static SoundType walk(SoundType like, Supplier<SoundEvent> step) {
        return new net.neoforged.neoforge.common.util.DeferredSoundType(1, 1, like::getBreakSound, step, like::getPlaceSound, like::getHitSound, step);
    }

    /** Thin sheet that booms when somebody moves about in it. */
    private static Properties sheet() {
        return metal().sound(walk(SoundType.METAL, ModSounds.VENT_CRAWL));
    }

    private static Properties metal() {
        return Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(ON_METAL).requiresCorrectToolForDrops();
    }

    private static Properties stone() {
        return Properties.of().mapColor(MapColor.STONE).strength(1.8f, 6).sound(ON_HARD).requiresCorrectToolForDrops();
    }

    private static Properties cloth() {
        return Properties.of().mapColor(MapColor.SAND).strength(1).sound(SoundType.WOOL);
    }

    private static Properties wood() {
        return Properties.of().mapColor(MapColor.WOOD).strength(1.5f, 3).sound(ON_WOOD);
    }

    private static Properties card() {
        return Properties.of().mapColor(MapColor.WOOD).strength(.6f).sound(SoundType.WOOL);
    }

    private static Properties soft() {
        return Properties.of().mapColor(MapColor.COLOR_RED).strength(.8f).sound(ON_FLESH);
    }

    private static VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return Shapes.box(x0, y0, z0, x1, y1, z1);
    }

    private static <T extends Block> DeferredBlock<T> block(String name, Function<Properties, T> make, Properties properties) {
        DeferredBlock<T> block = BLOCKS.registerBlock(name, make, properties);
        ModItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredBlock<Block> cube(String name, Properties properties) {
        return block(name, Block::new, properties);
    }

    private static DeferredBlock<Prop> prop(String name, Properties properties, VoxelShape north) {
        return block(name, p -> new Prop(p, north), properties.noOcclusion());
    }

    private static DeferredBlock<Pair> tall(String name, Properties properties, VoxelShape bottom, VoxelShape top) {
        return block(name, p -> new Pair(p, true, bottom, top), properties.noOcclusion());
    }

    private static DeferredBlock<Pair> flat(String name, Properties properties, VoxelShape head, VoxelShape foot) {
        return block(name, p -> new Pair(p, false, head, foot), properties.noOcclusion());
    }

    private static DeferredBlock<Storage.Crate> crate(String name, VoxelShape north, Storage.Kind kind) {
        return block(name, p -> new Storage.Crate(p, north, kind), metal().noOcclusion());
    }

    private static DeferredBlock<Lamp> lamp(String name, VoxelShape onFloor, Lamp.Kind kind, int light) {
        return block(name, p -> new Lamp(p, onFloor, kind), metal().strength(1).noOcclusion().noCollission().lightLevel(s -> s.getValue(Lamp.LIT) ? light : 0));
    }

    private static DeferredBlock<Growth> growth(String name, SoundType sound, MapColor color) {
        return block(name, Growth::new, Properties.of().mapColor(color).strength(.2f).sound(sound).noCollission().replaceable().noOcclusion().pushReaction(PushReaction.DESTROY));
    }

    /** Hoppers of other mods reach into the lockers and crates like into a chest. */
    public static void onCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, STORAGE.get(), (storage, side) -> new InvWrapper(storage));
    }

    private ModBlocks() {}
}
