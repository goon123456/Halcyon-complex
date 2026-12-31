package com.halcyon.facility;

import com.halcyon.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * What makes one floor itself: its name and materials, its rooms, who lives there, where its power comes from and what it wants done before
 * the elevator down opens. There are twenty-five and no two are alike; only the elevators and the safe rooms come back.
 */
final class Theme {
    /** How a floor's task is done. */
    enum Mode {
        /** Nothing but the power. */
        NONE,
        /** Some things, each used once. */
        COUNT,
        /** The same, but in an order that is found by trying. */
        ORDER,
        /** Something drawn from a tank and brought to an analyser. */
        SAMPLE,
        /** Things that each want something put into them. */
        FEED,
        /** Three dials that have to show what is written somewhere on the floor. */
        CODE,
        /** The reactor and its keys. */
        KEYS,
        /** Machines of several kinds that have to run before the floor's main switch takes, which is what brings the power: see Maze. */
        POWER,
        /** What the Proctor has made of the way in: see Trials. */
        TRIALS
    }

    /** Something put into a box of the floor: in a room of that name, or anywhere people get without opening anything, or "shut" for behind a blast door. */
    record Hide(String item, int count, @Nullable String room) {}

    /** What others bring to a floor: see Guests. */
    interface Rooms { void add(Plan plan, RandomSource r); }

    /** The rooms of a floor while they are being chosen. */
    static final class Plan {
        final List<Floor.Room> rooms = new ArrayList<>();
        @Nullable Floor.Room gate;
        final Theme theme;

        Plan(Theme theme) { this.theme = theme; }

        private Floor.Room room(String name, Floor.Kind kind, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) {
            return new Floor.Room(name, kind, look, painter.apply(RandomSource.create(r.nextLong())));
        }
        Plan open(String name, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) { rooms.add(room(name, Floor.Kind.OPEN, look, painter, r)); return this; }
        Plan open(int many, String name, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) { for (int i = 0; i < many; i++) open(name, look, painter, r); return this; }
        Plan shut(String name, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) { rooms.add(room(name, Floor.Kind.SHUT, look, painter, r)); return this; }
        Plan hidden(String name, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) { rooms.add(room(name, Floor.Kind.HIDDEN, look, painter, r)); return this; }
        Plan gate(String name, Canvas.Look look, Function<RandomSource, Canvas> painter, RandomSource r) { gate = room(name, Floor.Kind.GATE, look, painter, r); return this; }
        /** The room with the bunk, on the floors that have one. */
        Plan safe(RandomSource r) { return open("safe_room", Looks.SAFE, Depths::safe, r); }
        /** A room that offers a place for this floor's task. */
        Function<RandomSource, Canvas> task(Function<RandomSource, Canvas> painter) { return Jobs.with(theme, painter); }
    }

    final String name, table, source;
    final Canvas.Look hall;
    final int fuses, atOnce;
    final Mode mode;
    /** What the rooms call the places for the task, how many of them there are, and what each of them wants put in. */
    final String kind;
    final int many;
    @Nullable final String wants;
    /** Whether the task waits for the floor's power. */
    final boolean wired;
    /** What the door of the elevator down wants, and that of the rooms behind blast doors. */
    final String door, vault;
    final List<Hide> hides = new ArrayList<>();
    /** The one the floor is known for first. */
    final List<Supplier<? extends EntityType<? extends Mob>>> residents;
    final Rooms rooms;
    /** How thickly the hallways are littered, 0 to 3. */
    final int litter;

    Theme(String name, String table, Canvas.Look hall, int fuses, String source, int atOnce, Mode mode, String kind, int many, @Nullable String wants, boolean wired, String door, String vault, int litter,
          List<Supplier<? extends EntityType<? extends Mob>>> residents, Rooms rooms) {
        this.name = name; this.table = table; this.hall = hall; this.fuses = fuses; this.source = source; this.atOnce = atOnce; this.mode = mode; this.kind = kind; this.many = many; this.wants = wants;
        this.wired = wired; this.door = door; this.vault = vault; this.litter = litter; this.residents = residents; this.rooms = rooms;
    }

    Theme hide(String item, int count, @Nullable String room) { hides.add(new Hide(item, count, room)); return this; }

    /** The kinds of places it asks for. Only POWER has more than one, one of each, with a plus between them. */
    String[] kinds() { return kind.split("\\+"); }

    /** Whether its hallways are a maze, and one thing lives in it that nothing hurts. */
    boolean maze() { return mode == Mode.POWER; }

    /** Whether whoever arrives there is put to sleep, and wakes up without their things. */
    boolean trials() { return mode == Mode.TRIALS; }

    /** What all of the task done looks like in the floor's number, where that is known beforehand. */
    int bits() {
        return switch (mode) { case NONE -> 0; case SAMPLE -> 1; case CODE -> -1; default -> (1 << many) - 1; };
    }

    /** How many things the task counts. */
    int steps() {
        return switch (mode) { case NONE -> 0; case SAMPLE -> 1; default -> many; };
    }

    @SafeVarargs
    static List<Supplier<? extends EntityType<? extends Mob>>> who(Supplier<? extends EntityType<? extends Mob>>... all) { return List.of(all); }

    static Theme of(int floor) { return Themes.ALL[floor]; }

    static final Supplier<? extends EntityType<? extends Mob>> INKHOUND = ModEntities.INKHOUND, GUISE = ModEntities.GUISE, ROSEMAW = ModEntities.ROSEMAW, VIPER = ModEntities.VIPER, ANACONDA = ModEntities.ANACONDA,
            MOTH = ModEntities.MOTH, NOCTURNAL = ModEntities.NOCTURNAL, GLUTTON = ModEntities.GLUTTON, REEF = ModEntities.REEF, SEEPER = ModEntities.SEEPER, ECHO = ModEntities.ECHO, GULLET = ModEntities.GULLET,
            OUTGROWTH = ModEntities.OUTGROWTH;
}
