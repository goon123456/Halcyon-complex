package com.halcyon.facility;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * Where what is made elsewhere in the mod comes into the floors, without the floors knowing it: rooms that others paint, who lives on a floor,
 * something done to every room of a floor, and those who are kept at a marked place (the merchant in the safe rooms, the Surgeon at his table,
 * the Brood Mother in her ward). Whoever has something for a floor puts it in here when the mod starts; a floor that finds nothing makes do.
 */
public final class Guests {
    private Guests() {}

    /** Now and then, for everybody who is down there: whoever is kept at a mark near them is seen to. */
    static void tick(net.minecraft.server.MinecraftServer server) {
        if (server.getTickCount() % 100 != 7 || KEEPERS.isEmpty()) return;
        for (net.minecraft.server.level.ServerPlayer player : server.getPlayerList().getPlayers()) {
            Annex.Place place = Annex.place(player.level(), player.blockPosition());
            if (place == null) continue;
            for (Floor.Piece p : place.plan().floors.get(place.floor()).pieces()) for (Canvas.Mark mark : p.canvas().marks) {
                Keeper keeper = KEEPERS.get(mark.kind());
                if (keeper == null) continue;
                BlockPos at = place.real(p.at(mark.at()));
                if (at.closerThan(player.blockPosition(), 64) && place.level().isLoaded(at)) keeper.keep(place.level(), at, p.turn().rotate(Direction.NORTH), place.depth());
            }
        }
    }

    /** Keeps someone at a place: called whenever the chunk with the mark is made or loaded, and may be called as often as it likes. */
    public interface Keeper { void keep(ServerLevel level, BlockPos at, Direction facing, float depth); }

    /** Rooms by name. A floor that asks for one that is not here takes its own instead. */
    public static final Map<String, Function<RandomSource, Canvas>> ROOMS = new ConcurrentHashMap<>();
    /** Who lives on a floor, by the floor's name, in place of its own. The first is the one it is known for. */
    public static final Map<String, List<Supplier<? extends EntityType<? extends Mob>>>> RESIDENTS = new ConcurrentHashMap<>();
    /** Done to every room of a floor once it is painted, by the floor's name: webs, water. The hallways come with the name "halls". */
    public static final Map<String, BiConsumer<String, Canvas>> DRESS = new ConcurrentHashMap<>();
    /** By the floor's name: how far its rooms lie under its elevators. Such a floor brings rooms "arrival@NAME" and "elevator@NAME", each with a mark "elevator". */
    public static final Map<String, Integer> SUNK = new ConcurrentHashMap<>();
    /** By the kind of mark: "merchant", "operating_table", "nest", "cast", "paunch". */
    public static final Map<String, Keeper> KEEPERS = new ConcurrentHashMap<>();
    /** When a layout is given up for a new one, for those who remember where they were. */
    public static final List<java.util.function.Consumer<ServerLevel>> FORGET = new java.util.concurrent.CopyOnWriteArrayList<>();

    static Function<RandomSource, Canvas> room(String name, Function<RandomSource, Canvas> own) { return ROOMS.getOrDefault(name, own); }

    static List<Supplier<? extends EntityType<? extends Mob>>> residents(int floor) {
        Theme theme = Theme.of(floor);
        return RESIDENTS.getOrDefault(theme.name, theme.residents);
    }

    static { // the Core's, on what is left of the reactor
        KEEPERS.put("paunch", (level, at, facing, depth) -> com.halcyon.entity.Paunch.keep(level, at, facing.toYRot()));
    }

    static { // the Foundry's. It looks at the way in, and a new layout is far enough from the old one for it to be there again
        KEEPERS.put("cast", (level, at, facing, depth) -> com.halcyon.entity.Cast.keep(level, at, facing.getOpposite().toYRot()));
    }

    static { // where people are put to sleep
        ROOMS.put("arrival@The trials", TrialRooms::all);
    }

    static { // those on every fifth floor above it
        Ordeals.join();
    }

    static { // what has been joined on from elsewhere says so itself, if it is there
        try {
            Class.forName("com.halcyon.facility.Joined");
        } catch (ClassNotFoundException e) {
            // nothing has
        }
    }
}
