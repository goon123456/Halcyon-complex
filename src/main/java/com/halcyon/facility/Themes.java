package com.halcyon.facility;

import static com.halcyon.facility.Theme.Mode.*;
import static com.halcyon.facility.Theme.who;

import java.util.function.Function;
import net.minecraft.util.RandomSource;

/** The twenty-five floors, from the staff quarters under the lift down to the Core. */
final class Themes {
    private Themes() {}

    private static Function<RandomSource, Canvas> skin(Function<RandomSource, Canvas> painter, Canvas.Look from, Canvas.Look to) { return Depths.skin(painter, from, to); }
    private static Function<RandomSource, Canvas> guest(String name, Function<RandomSource, Canvas> own) { return r -> Guests.room(name, own).apply(r); }

    static final Theme[] ALL = {
        // 1
        new Theme("Quarters", "quarters", Looks.HALL, 2, "generators", 4, NONE, "", 0, null, false, "", "black_keycard", 0, who(Theme.INKHOUND, Theme.GUISE, Theme.ROSEMAW), (p, r) -> p
            .gate("decontamination", Looks.LAB, Research::decontamination, r)
            .open("atrium", Looks.LIVING, Quarters::atrium, r).open("cafeteria", Looks.LIVING, Quarters::cafeteria, r).open("generators", Looks.PLANT, Quarters::generators, r)
            .open(3, "dorms", Looks.LIVING, Quarters::dorms, r).open("pumps", Looks.PLANT, Quarters::pumps, r).open("kitchen", Looks.WET, Quarters::kitchen, r)
            .open(2, "washroom", Looks.WET, Quarters::washroom, r).open("store", Looks.PLANT, Quarters::store, r).hidden("store", Looks.PLANT, Quarters::store, r)
            .safe(r).hidden("nursery", Looks.PADDED, Quarters::nursery, r).hidden("hideout", Looks.PLANT, Quarters::hideout, r))
            .hide("flashlight", 1, "arrival").hide("id_tag", 1, "dorms"),
        // 2
        new Theme("Mess", "mess", Looks.MESS_HALL, 2, "generators", 4, COUNT, "cable", 1, null, true, "power+task", "black_keycard", 0, who(Theme.INKHOUND, Theme.GUISE, Theme.MOTH), (p, r) -> p
            .open("cable_room", Looks.PLANT, PuzzleRooms::cable, r)
            .open(2, "cafeteria", Looks.LIVING, Quarters::cafeteria, r).open(2, "kitchen", Looks.WET, Quarters::kitchen, r).open("freezer", Looks.COLD, Quarters::freezer, r)
            .open(2, "coldstore", Looks.COLD, Depths::coldstore, r).open("generators", Looks.PLANT, Quarters::generators, r).open("washroom", Looks.WET, Quarters::washroom, r)
            .open("pantry", Looks.COLD, skin(Quarters::store, Looks.PLANT, Looks.COLD), r).hidden("store", Looks.PLANT, Quarters::store, r).open("pumps", Looks.PLANT, Quarters::pumps, r)),
        // 3
        new Theme("Gardens", "gardens", Looks.GARDEN_HALL, 3, "switchroom", 5, COUNT, "valve", 3, null, false, "power+task", "black_keycard", 0, who(Theme.ROSEMAW, Theme.VIPER, Theme.MOTH, Theme.ANACONDA), (p, r) -> p
            .open("greenhouse", Looks.GARDEN, p.task(Gardens::greenhouse), r).open("orchard", Looks.GARDEN, p.task(Gardens::orchard), r).open(2, "racks", Looks.GARDEN, p.task(Gardens::racks), r)
            .open("fishery", Looks.WET, p.task(Gardens::fishery), r).open("cellar", Looks.PLANT, p.task(Gardens::cellar), r).open("compost", Looks.PLANT, p.task(Gardens::compost), r)
            .open("switchroom", Looks.PLANT, Gardens::switchroom, r).open("pumps", Looks.PLANT, p.task(Quarters::pumps), r).open("store", Looks.PLANT, Quarters::store, r)
            .hidden("store", Looks.PLANT, Quarters::store, r).safe(r).hidden("bower", Looks.GARDEN, Gardens::bower, r)),
        // 4
        new Theme("The maze", "stores", Looks.MAZE, 3, "switchroom", 1, POWER, "pipes+breakers+pressure", 3, null, false, "power", "black_keycard", 0, who(com.halcyon.registry.ModEntities.CALLUS), (p, r) -> p
            .open("switchroom", Looks.PLANT, Gardens::switchroom, r).open("cellar", Looks.PLANT, Tasks.with("pipes", Gardens::cellar), r).open("pumps", Looks.PLANT, Tasks.with("pressure", Quarters::pumps), r)
            .open("security", Looks.HALL, Tasks.with("breakers", Research::security), r).open(2, "store", Looks.PLANT, Quarters::store, r).open("washroom", Looks.WET, Quarters::washroom, r)
            .hidden("hideout", Looks.PLANT, Quarters::hideout, r).hidden("hideout", Looks.PLANT, Quarters::hideout, r).hidden("store", Looks.PLANT, Quarters::store, r)),
        // 5
        new Theme("Infirmary", "infirmary", Looks.WARD, 3, "servers", 5, CODE, "dial", 3, null, true, "power+task", "black_keycard", 1, who(Theme.OUTGROWTH, Theme.ROSEMAW, Theme.NOCTURNAL), (p, r) -> p
            .open("long_ward", Looks.LAB, Ordeals::longWard, r).open(2, "ward", Looks.LAB, Jobs.clue(Depths::ward), r).open(3, "medbay", Looks.LAB, Jobs.clue(Research::medbay), r).open("pharmacy", Looks.LAB, p.task(skin(Quarters::store, Looks.PLANT, Looks.LAB)), r)
            .open("showers", Looks.WET, Cells::showers, r).open("washroom", Looks.WET, Quarters::washroom, r).open("records", Looks.LIVING, p.task(Research::library), r)
            .open("servers", Looks.COLD, Research::servers, r).open("scrub_room", Looks.WET, p.task(Depths::scrubRoom), r).safe(r).hidden("study", Looks.SAFE, Research::study, r)),
        // 6
        new Theme("Laboratories", "research", Looks.LAB_HALL, 3, "servers", 5, SAMPLE, "", 1, null, true, "power+task", "black_keycard", 1, who(com.halcyon.registry.ModEntities.LIKENESS, Theme.MOTH, Theme.VIPER, Theme.GLUTTON), (p, r) -> p
            .open("specimens", Looks.LAB, Tasks.with("tank", Research::specimens), r).open("containment", Looks.PLANT, Tasks.with("tank", Research::containment), r)
            .open("library", Looks.LIVING, Tasks.with("analyser", Research::library), r).open(2, "medbay", Looks.LAB, Tasks.with("analyser", Research::medbay), r)
            .open("clean_room", Looks.LAB, Tasks.with("tank", Depths::cleanRoom), r).open("servers", Looks.COLD, Research::servers, r).open("security", Looks.HALL, Research::security, r)
            .open("washroom", Looks.WET, Quarters::washroom, r).open("store", Looks.PLANT, Quarters::store, r).hidden("store", Looks.PLANT, Quarters::store, r).safe(r)
            .hidden("study", Looks.SAFE, Research::study, r).hidden("listening", Looks.PADDED, Research::listening, r)),
        // 7
        new Theme("Specimen halls", "specimens", Looks.SPECIMEN_HALL, 3, "guardroom", 5, COUNT, "vein", 1, null, false, "red_keycard+task", "black_keycard", 1, who(Theme.SEEPER, Theme.MOTH, Theme.GLUTTON), (p, r) -> p
            .open(2, "tank_hall", Looks.LAB, p.task(Depths::tankHall), r).open(3, "specimens", Looks.LAB, Jobs.card(Research::specimens), r).open(2, "containment", Looks.PLANT, p.task(Research::containment), r)
            .open("security", Looks.HALL, Jobs.card(Research::security), r).open("guardroom", Looks.HALL, Cells::guardroom, r).open("store", Looks.PLANT, Quarters::store, r)
            .hidden("listening", Looks.PADDED, Research::listening, r))
            .hide("red_keycard", 1, "security"),
        // 8
        new Theme("Archive", "archive", Looks.ARCHIVE, 3, "servers", 5, COUNT, "signal", 1, null, true, "power+task", "black_keycard", 1, who(Theme.ECHO, Theme.VIPER, Theme.GUISE), (p, r) -> p
            .open(2, "stacks", Looks.ARCHIVE, p.task(Depths::stacks), r).open(3, "library", Looks.LIVING, p.task(Research::library), r).open(2, "study", Looks.SAFE, Research::study, r)
            .open(2, "servers", Looks.COLD, Research::servers, r).open("listening", Looks.PADDED, Research::listening, r).open("washroom", Looks.WET, Quarters::washroom, r)
            .hidden("store", Looks.PLANT, Quarters::store, r).safe(r)),
        // 9
        new Theme("Surgery", "surgery", Looks.SURGERY, 3, "generators", 5, COUNT, "fitting", 1, null, true, "surgical_pass+task", "black_keycard", 1, who(Theme.NOCTURNAL, Theme.OUTGROWTH, Theme.GLUTTON), (p, r) -> p
            .open("fitting_room", Looks.LAB, PuzzleRooms::fitting, r)
            .open("theatre", Looks.LAB, guest("surgeon_theatre", Research::theatre), r).open("theatre", Looks.LAB, Research::theatre, r).open(2, "medbay", Looks.LAB, Research::medbay, r).open(2, "scrub_room", Looks.WET, Depths::scrubRoom, r)
            .open("morgue", Looks.LAB, Cells::morgue, r).open("showers", Looks.WET, Cells::showers, r).open("ward", Looks.LAB, Depths::ward, r)
            .open("generators", Looks.PLANT, Quarters::generators, r).open("store", Looks.PLANT, Quarters::store, r))
            .hide("surgical_pass", 1, "scrub_room"),
        // 10
        new Theme("Containment", "containment", Looks.CONTAINMENT, 3, "servers", 5, COUNT, "pressure", 2, null, true, "power+task", "black_keycard", 2, who(Theme.MOTH, Theme.SEEPER, Theme.REEF), (p, r) -> p
            .open("molt_hall", Looks.CONTAINMENT, Ordeals::moltHall, r).open(2, "glass_cells", Looks.CONTAINMENT, p.task(Depths::glassCells), r).open(3, "containment", Looks.PLANT, p.task(Research::containment), r).open(2, "padded", Looks.CELL, Cells::padded, r)
            .open("security", Looks.HALL, Research::security, r).open("servers", Looks.COLD, Research::servers, r).open("specimens", Looks.LAB, p.task(Research::specimens), r)
            .hidden("store", Looks.PLANT, Quarters::store, r).safe(r)),
        // 11
        new Theme("Intake", "intake", Looks.INTAKE, 3, "guardroom", 5, COUNT, "vein", 1, null, false, "power+task", "black_keycard", 2, who(Theme.INKHOUND, Theme.GUISE, Theme.NOCTURNAL), (p, r) -> p
            .open(2, "processing", Looks.CELL, p.task(Depths::processing), r).open(2, "showers", Looks.WET, p.task(Cells::showers), r).open(2, "interrogation", Looks.CELL, p.task(Cells::interrogation), r)
            .open("washroom", Looks.WET, Jobs.card(Quarters::washroom), r).open("guardroom", Looks.HALL, Jobs.card(Cells::guardroom), r).open("store", Looks.PLANT, Jobs.card(Quarters::store), r)
            .open("dorms", Looks.CELL, Jobs.card(skin(Quarters::dorms, Looks.LIVING, Looks.CELL)), r).safe(r).hidden("burrow", Looks.CELL, Cells::burrow, r)),
        // 12
        new Theme("Cell block", "cells", Looks.CELL_HALL, 3, "guardroom", 5, COUNT, "choir", 1, null, true, "warden_keys+task", "black_keycard", 2, who(Theme.NOCTURNAL, Theme.INKHOUND, Theme.REEF), (p, r) -> p
            .open("choir_room", Looks.CELL, PuzzleRooms::choir, r)
            .open(3, "cellblock", Looks.CELL, Cells::cellblock, r).open("exercise", Looks.CELL, Cells::exercise, r).open("chapel", Looks.CELL, Cells::chapel, r)
            .open(2, "visiting", Looks.CELL, Depths::visiting, r).open("showers", Looks.WET, Cells::showers, r).open("guardroom", Looks.HALL, Cells::guardroom, r)
            .open("store", Looks.PLANT, Quarters::store, r).hidden("burrow", Looks.CELL, Cells::burrow, r))
            .hide("warden_keys", 1, "visiting").hide("reactor_key", 1, null),
        // 13
        new Theme("The trials", "trials", Looks.SOLITARY, 0, "", 0, TRIALS, "", Trials.STEPS, null, false, "power+task", "black_keycard", 2, who(), (p, r) -> p
            .open("medbay", Looks.LAB, Research::medbay, r).open("washroom", Looks.WET, Quarters::washroom, r).open("interrogation", Looks.CELL, Cells::interrogation, r)
            .open("guardroom", Looks.HALL, Cells::guardroom, r).open("store", Looks.PLANT, Quarters::store, r).safe(r).hidden("burrow", Looks.CELL, Cells::burrow, r)),
        // 14
        new Theme("Morgue", "morgue", Looks.MORGUE, 3, "switchroom", 5, FEED, "chute", 1, "fuel_can", false, "power+task", "black_keycard", 2, who(Theme.GLUTTON, Theme.NOCTURNAL, Theme.SEEPER), (p, r) -> p
            .open(2, "crematory", Looks.MORGUE, p.task(Depths::crematory), r).open(3, "morgue", Looks.LAB, Cells::morgue, r).open(2, "cold_room", Looks.COLD, Quarters::freezer, r)
            .open("chapel", Looks.CELL, Cells::chapel, r).open("showers", Looks.WET, Cells::showers, r).open("switchroom", Looks.PLANT, Gardens::switchroom, r)
            .open("store", Looks.PLANT, Quarters::store, r).hidden("shrine", Looks.WET, Works::shrine, r))
            .hide("fuel_can", 1, "store"),
        // 15
        new Theme("Kennels", "kennels", Looks.KENNELS, 3, "guardroom", 5, ORDER, "gate", 3, null, true, "power+task", "black_keycard", 2, who(Theme.VIPER, Theme.INKHOUND, Theme.ANACONDA), (p, r) -> p
            .open("dog_run", Looks.KENNELS, Ordeals::dogRun, r).open(4, "kennel", Looks.KENNELS, p.task(Depths::kennel), r).open(2, "exercise", Looks.CELL, Cells::exercise, r).open("compost", Looks.PLANT, Gardens::compost, r)
            .open("kitchen", Looks.WET, Quarters::kitchen, r).open("guardroom", Looks.HALL, Cells::guardroom, r).open("store", Looks.PLANT, Quarters::store, r).safe(r)
            .hidden("burrow", Looks.CELL, Cells::burrow, r)),
        // 16
        new Theme("Pump station", "works", Looks.WORKS_HALL, 3, "turbines", 5, ORDER, "pump", 3, null, true, "power+task", "blue_keycard", 2, who(Theme.GULLET, Theme.SEEPER, Theme.REEF), (p, r) -> p
            .open("turbines", Looks.PLANT, Works::turbines, r).open(2, "maze", Looks.WORKS, p.task(Works::maze), r).open(2, "tunnel", Looks.WORKS, p.task(Works::tunnel), r)
            .open(2, "valves", Looks.PLANT, p.task(Works::valves), r).open(2, "pumps", Looks.PLANT, p.task(Quarters::pumps), r).open("store", Looks.PLANT, Quarters::store, r).safe(r)
            .hidden("shrine", Looks.WET, Works::shrine, r)),
        // 17
        new Theme("Waterworks", "waterworks", Looks.WATERWORKS, 3, "turbines", 5, COUNT, "valve", 2, null, false, "power+task", "black_keycard", 0, who(Theme.SEEPER, Theme.ANACONDA, Theme.GULLET), (p, r) -> p
            .open("dive_station", Looks.WET, guest("dive_station", Cells::showers), r).open("surface_lock", Looks.WET, guest("surface_lock", Cells::showers), r)
            .open(2, "flooded_dorms", Looks.WET, p.task(guest("flooded_dorms", skin(Quarters::dorms, Looks.LIVING, Looks.WATERWORKS))), r).open(2, "flooded_lab", Looks.WET, p.task(guest("flooded_lab", skin(Research::medbay, Looks.LAB, Looks.WATERWORKS))), r)
            .open("flooded_store", Looks.WET, guest("flooded_store", skin(Quarters::store, Looks.PLANT, Looks.WATERWORKS)), r).open(2, "air_bell", Looks.WET, guest("air_bell", Quarters::washroom), r)
            .open("cistern", Looks.WET, p.task(guest("cistern", Gardens::fishery)), r).open("sump", Looks.WET, p.task(guest("sump", Quarters::pumps)), r).open("turbines", Looks.PLANT, Works::turbines, r)),
        // 18
        new Theme("Turbine hall", "turbines", Looks.TURBINES, 3, "turbines", 5, COUNT, "breakers", 3, null, false, "power+task", "blue_keycard", 2, who(Theme.REEF, Theme.ECHO, Theme.GULLET), (p, r) -> p
            .open(2, "generator_hall", Looks.TURBINES, p.task(Depths::generatorHall), r).open("turbines", Looks.PLANT, Works::turbines, r).open(2, "tunnel", Looks.WORKS, p.task(Works::tunnel), r)
            .open(2, "valves", Looks.PLANT, p.task(Works::valves), r).open("servers", Looks.COLD, p.task(Research::servers), r).open("store", Looks.PLANT, Quarters::store, r).safe(r)),
        // 19
        new Theme("Foundry", "foundry", Looks.FOUNDRY, 3, "generators", 5, COUNT, "valve", 2, null, false, "blue_keycard+task", "blue_keycard", 2, who(Theme.GLUTTON, Theme.REEF, Theme.NOCTURNAL), (p, r) -> p
            .open(2, "furnace_hall", Looks.FOUNDRY, p.task(Depths::furnaceHall), r).open(2, "generators", Looks.PLANT, p.task(Quarters::generators), r).open(2, "tunnel", Looks.WORKS, p.task(Works::tunnel), r)
            .open(2, "store", Looks.PLANT, Quarters::store, r).open("maze", Looks.WORKS, p.task(Works::maze), r).shut("vault", Looks.COLD, Works::vault, r))
            .hide("blue_keycard", 1, null),
        // 20
        new Theme("Coolant plant", "coolant", Looks.COOLANT, 3, "switchroom", 5, COUNT, "pipes", 2, null, false, "power+task", "blue_keycard", 2, who(Theme.ANACONDA, Theme.SEEPER, Theme.GULLET), (p, r) -> p
            .open("pipe_hall", Looks.COOLANT, Ordeals::pipeHall, r).open(2, "tank_farm", Looks.COOLANT, p.task(Depths::tankFarm), r).open(3, "valves", Looks.PLANT, p.task(Works::valves), r).open(2, "pumps", Looks.PLANT, p.task(Quarters::pumps), r)
            .open(2, "maze", Looks.WORKS, p.task(Works::maze), r).open("switchroom", Looks.PLANT, Gardens::switchroom, r).open("store", Looks.PLANT, Quarters::store, r).safe(r)),
        // 21
        new Theme("Excavation", "excavation", Looks.EXCAVATION, 3, "generators", 6, FEED, "charge", 2, "blast_charge", false, "power+task", "black_keycard", 3, who(Theme.ECHO, Theme.REEF, Theme.VIPER, Theme.INKHOUND), (p, r) -> p
            .open(3, "dig", Looks.EXCAVATION, Depths::dig, r).open(3, "tunnel", Looks.WORKS, p.task(Works::tunnel), r).open(2, "store", Looks.PLANT, p.task(Quarters::store), r)
            .open("generators", Looks.PLANT, Quarters::generators, r).open("maze", Looks.WORKS, p.task(Works::maze), r).safe(r).hidden("hideout", Looks.PLANT, Quarters::hideout, r))
            .hide("blast_charge", 2, "store"),
        // 22
        new Theme("The webs", "webs", Looks.WEBS, 3, "generators", 5, FEED, "web", 3, "fuel_can", false, "power+task", "black_keycard", 1, who(Theme.VIPER, Theme.MOTH, Theme.NOCTURNAL), (p, r) -> p
            .open("medbay", Looks.LAB, Research::medbay, r).open(2, "spinning_room", Looks.LIVING, p.task(guest("spinning_room", Quarters::atrium)), r).open(3, "dorms", Looks.LIVING, p.task(Quarters::dorms), r)
            .open("cafeteria", Looks.LIVING, p.task(Quarters::cafeteria), r).open(2, "washroom", Looks.WET, Quarters::washroom, r).open("generators", Looks.PLANT, Quarters::generators, r)
            .open(2, "store", Looks.PLANT, Quarters::store, r).open("library", Looks.LIVING, p.task(Research::library), r))
            .hide("fuel_can", 3, null),
        // 23
        new Theme("Nursery", "nursery", Looks.NURSERY, 3, "servers", 5, COUNT, "vein", 2, null, true, "power+task", "black_keycard", 3, who(Theme.OUTGROWTH, Theme.ROSEMAW, Theme.MOTH), (p, r) -> p
            .open("brood_ward", Looks.NURSERY, guest("brood_ward", Depths::broodWard), r).open(3, "nursery", Looks.PADDED, p.task(Quarters::nursery), r).open(2, "padded", Looks.CELL, Jobs.card(Cells::padded), r)
            .open("medbay", Looks.LAB, Jobs.card(Research::medbay), r).open("dorms", Looks.LIVING, Jobs.card(Quarters::dorms), r).open("servers", Looks.COLD, Research::servers, r)
            .open("washroom", Looks.WET, Quarters::washroom, r).safe(r)),
        // 24
        new Theme("Deep cavern", "cavern", Looks.DEEP, 3, "shelter", 6, NONE, "", 0, null, false, "power", "black_keycard", 3, who(Theme.GULLET, Theme.ANACONDA, Theme.REEF, Theme.GLUTTON, Theme.ECHO), (p, r) -> p
            .open("cavern", Looks.FLESH, Core::cavern, r).open(2, "pool", Looks.FLESH, Core::pool, r).shut("hoard", Looks.FLESH, Core::hoard, r).shut("hoard", Looks.FLESH, Core::hoard, r)
            .shut("hoard", Looks.FLESH, Core::hoard, r).open("dig", Looks.EXCAVATION, Depths::dig, r).open("shelter", Looks.SAFE, Works::shelter, r))
            .hide("black_keycard", 1, null).hide("reactor_key", 1, "shut"),
        // 25
        new Theme("Core", "core", Looks.FLESH, 2, "shelter", 6, KEYS, "reactor", 2, "reactor_key", true, "", "black_keycard", 3, who(Theme.GULLET, Theme.INKHOUND, Theme.NOCTURNAL, Theme.REEF, Theme.ECHO, Theme.GLUTTON), (p, r) -> p
            .open("cavern", Looks.FLESH, Core::cavern, r).open("reactor", Looks.PLANT, Works::reactor, r).open("pool", Looks.FLESH, Core::pool, r)
            .shut("hoard", Looks.FLESH, Core::hoard, r).shut("hoard", Looks.FLESH, Core::hoard, r).shut("hoard", Looks.FLESH, Core::hoard, r).open("shelter", Looks.SAFE, Works::shelter, r)),
    };
}
