package com.halcyon.facility;

import com.halcyon.deco.Control;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import com.halcyon.repair.RepairEntity;
import com.halcyon.repair.RepairPanel;
import com.halcyon.repair.Repairs;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * What each floor asks for, besides its power, before the way down opens: valves in the Gardens, a sample in Research, levers in the Cells,
 * pumps in the Works, and two keys for the reactor in the Core. Furnishing picks which of the places that the rooms offer are the ones.
 */
public final class Tasks {
    private Tasks() {}

    /** The machine that a kind of task is worked on, or null for those that are done with one use. Any floor can ask for some: its Theme names the kind. */
    @javax.annotation.Nullable
    private static Repairs.Game game(String kind) {
        return switch (kind) {
            case "valve", "pipes" -> Repairs.Game.PIPES;
            case "pump", "pressure" -> Repairs.Game.PRESSURE;
            case "lever", "breakers" -> Repairs.Game.BREAKERS;
            case "analyser", "signal" -> Repairs.Game.SIGNAL;
            default -> null;
        };
    }

    /** Whether it runs on the floor's power, and so waits for that. */
    private static boolean wired(String kind) {
        return !kind.equals("valve") && !kind.equals("lever") && !kind.equals("tank") && !kind.equals("pipes") && !kind.equals("breakers");
    }

    /** A machine that belongs to a floor's task: how hard it is, and what comes of it. */
    public record Machine(int hard, Repairs.Owner owner) {}

    /** The one at this place in the world, or null if it is nobody's. */
    @javax.annotation.Nullable
    public static Machine machine(ServerLevel level, BlockPos at) {
        Annex.Place here = Annex.place(level, at);
        Furnishing.Task task = here == null ? null : here.plan().things.tasks.get(here.plan(at).asLong());
        if (task == null || game(task.kind()) == null) return null;
        Annex.Place place = new Annex.Place(level, here.id(), here.epoch(), task.floor());
        Furnishing things = here.plan().things;
        int bit = task.kind().equals("analyser") ? 0 : task.bit(), all = Furnishing.TASKS[task.floor()];
        return new Machine(Repairs.hard(place.depth(), bit), new Repairs.Owner() {
            @Override public int live() {
                if (Theme.of(task.floor()).mode != Theme.Mode.POWER && wired(task.kind()) && !place.powered()) return RepairEntity.DEAD;
                return !task.kind().equals("analyser") || finished() || level.players().stream().anyMatch(p -> p.blockPosition().closerThan(at, 6) && p.getInventory().contains(new ItemStack(ModItems.TISSUE_SAMPLE.get()))) ? RepairEntity.WORKS : RepairEntity.WANTS;
            }
            @Override public boolean finished() { return place.finished() || (place.done() >> bit & 1) != 0; }
            @Override public int number() { return Theme.of(task.floor()).mode == Theme.Mode.ORDER ? bit + 1 : 0; }
            @Override public int lamps() { return all > 1 ? all : 0; }
            @Override public int lit() { return Integer.bitCount(place.done()); }
            @Override public boolean touched(ServerPlayer player) {
                if (Theme.of(task.floor()).mode != Theme.Mode.ORDER || things.orders[task.floor()][Integer.bitCount(place.done())] == bit) return true;
                place.mark(0); // out of turn: they all stop again
                for (Furnishing.Task other : things.jobs) if (other.floor() == task.floor()) turn(place, other.at(), false);
                sound(place, at, SoundEvents.IRON_DOOR_CLOSE, .5f);
                return false;
            }
            @Override public void done(ServerPlayer player) {
                com.halcyon.Halcyon.LOGGER.info("CHECK task {} {} on floor {} done", task.kind(), bit, task.floor());
                if (task.kind().equals("analyser") && !take(player, ModItems.TISSUE_SAMPLE.get())) // or whoever stands by and has it
                    for (ServerPlayer other : level.players()) if (other.blockPosition().closerThan(at, 6) && take(other, ModItems.TISSUE_SAMPLE.get())) break;
                place.mark(place.done() | 1 << bit); // others may have done some meanwhile
                turn(place, task.at(), true);
                sound(place, at, task.kind().equals("valve") ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.LEVER_CLICK, .6f);
                if (place.finished()) finish(place, at);
                Maze.stir(place, at);
            }
        });
    }

    /** The kind of task that is done with blood. */
    static final String VEIN = "vein";

    /** The same for a machine that runs on blood. */
    @javax.annotation.Nullable
    public static com.halcyon.donor.Donations.Owner vein(ServerLevel level, BlockPos at) {
        Annex.Place here = Annex.place(level, at);
        Furnishing.Task task = here == null ? null : here.plan().things.tasks.get(here.plan(at).asLong());
        if (task == null || !task.kind().equals(VEIN)) return null;
        Annex.Place place = new Annex.Place(level, here.id(), here.epoch(), task.floor());
        Theme theme = Theme.of(task.floor());
        return new com.halcyon.donor.Donations.Owner() {
            @Override public boolean live() { return !theme.wired || place.powered(); }
            @Override public boolean finished() { return place.finished() || (place.done() >> task.bit() & 1) != 0; }
            @Override public int wanted() { return here.plan().things.bloods[task.floor()]; }
            @Override public int need() { return theme.many == 1 ? 48 : 32; }
            @Override public void done(ServerPlayer player) {
                com.halcyon.Halcyon.LOGGER.info("CHECK task {} {} on floor {} done", task.kind(), task.bit(), task.floor());
                place.mark(place.done() | 1 << task.bit());
                if (place.finished()) finish(place, at);
            }
            @Override public void smell(ServerPlayer player) { Residents.smell(place, player); }
        };
    }

    /** The kinds that are a whole room, see com.halcyon.puzzle. */
    static final java.util.Set<String> PUZZLES = java.util.Set.of("cable", "fitting", "choir");

    /** And for one of those. */
    @javax.annotation.Nullable
    public static com.halcyon.puzzle.PuzzleEntity.Owner puzzle(ServerLevel level, BlockPos at) {
        Annex.Place here = Annex.place(level, at);
        Furnishing.Task task = here == null ? null : here.plan().things.tasks.get(here.plan(at).asLong());
        if (task == null || !PUZZLES.contains(task.kind())) return null;
        Annex.Place place = new Annex.Place(level, here.id(), here.epoch(), task.floor());
        return new com.halcyon.puzzle.PuzzleEntity.Owner() {
            @Override public boolean live() { return !Theme.of(task.floor()).wired || place.powered(); }
            @Override public boolean finished() { return place.finished() || (place.done() >> task.bit() & 1) != 0; }
            @Override public void done(ServerPlayer player) {
                com.halcyon.Halcyon.LOGGER.info("CHECK task {} {} on floor {} done", task.kind(), task.bit(), task.floor());
                place.mark(place.done() | 1 << task.bit());
                if (place.finished()) finish(place, at);
            }
        };
    }

    /** A room that offers a place for one. */
    static Function<RandomSource, Canvas> with(String kind, Function<RandomSource, Canvas> painter) {
        return r -> {
            Canvas c = painter.apply(r);
            switch (kind) {
                case "tank" -> find(c, ModBlocks.SPECIMEN_TANK, kind);
                default -> hang(c, kind, r);
            }
            return c;
        };
    }

    private static boolean stand(Canvas c, int x, int y, int z) {
        return c.free(x, y, z) && c.free(x, y + 1, z) && c.at(x, y - 1, z) instanceof BlockState floor && floor.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /**
     * A machine on a wall at chest height, with room to stand in front. The best places are away from the doors with room on both sides, so that it can be
     * as large as it is. If the room has none, there may be something low under it or a door closer by, and in the end it may be a small one. People have to
     * be able to walk there from a door, and not only see it through a window; only where all of the floor is on other levels is that not looked at.
     */
    private static void hang(Canvas c, String kind, RandomSource r) {
        java.util.Set<Long> walked = Jobs.walked(c);
        for (int pass = 0; pass < 8; pass++) {
            List<int[]> all = new ArrayList<>();
            for (Direction side : Direction.Plane.HORIZONTAL) for (int along = 1; along < c.length(side) - 1; along++) {
                boolean picky = pass % 2 == 0, wide = pass % 4 < 2, door = false;
                for (Canvas.Way way : c.ways) door |= way.side() == side && Math.abs(way.along() - along) < (picky ? 4 : 3);
                int[] p = c.on(side, along, 0), front = c.on(side, along, 1), back = c.on(side, along, 2);
                if (door || !clear(c, side, along) || wide && !(clear(c, side, along - 1) && clear(c, side, along + 1))) continue;
                if (picky ? !c.free(p[0], 0, p[1]) || !stand(c, front[0], 0, front[1]) : !stand(c, front[0], 0, front[1]) && !(stand(c, back[0], 0, back[1]) && c.free(front[0], 1, front[1]))) continue;
                if (pass < 4 && !walked.contains(BlockPos.asLong(front[0], 0, front[1])) && !walked.contains(BlockPos.asLong(back[0], 0, back[1]))) continue;
                all.add(new int[] {p[0], p[1], side.getOpposite().get2DDataValue()});
            }
            if (all.isEmpty()) continue;
            int[] p = all.get(r.nextInt(all.size()));
            Direction out = Direction.from2DDataValue(p[2]);
            c.put(p[0], 1, p[1], kind.equals(VEIN) ? Canvas.facing(ModBlocks.DONOR_PANEL, out) : Canvas.facing(ModBlocks.REPAIR_PANEL, out).setValue(RepairPanel.GAME, game(kind)));
            c.marks.add(new Canvas.Mark(kind, new BlockPos(p[0], 1, p[1])));
            return;
        }
    }

    /** Nothing at chest and head height there, and a wall behind. */
    private static boolean clear(Canvas c, Direction side, int along) {
        int[] p = c.on(side, along, 0), wall = c.on(side, along, -1);
        return c.free(p[0], 1, p[1]) && c.free(p[0], 2, p[1]) && c.at(wall[0], 1, wall[1]) instanceof BlockState behind && behind.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** One of those that the room already has, if someone can get to it. */
    private static void find(Canvas c, Supplier<? extends Block> block, String kind) {
        for (int y = 0; y <= 1; y++) for (int z = 0; z < c.d; z++) for (int x = 0; x < c.w; x++) {
            BlockState state = c.at(x, y, z);
            if (state == null || !state.is(block.get()) || state.hasProperty(com.halcyon.deco.Pair.CELL) && state.getValue(com.halcyon.deco.Pair.CELL) != 0) continue;
            for (Direction side : Direction.Plane.HORIZONTAL) for (int down = 0; down <= y; down++) if (stand(c, x + side.getStepX(), y - down, z + side.getStepZ())) {
                c.marks.add(new Canvas.Mark(kind, new BlockPos(x, y, z)));
                return;
            }
        }
    }

    // ---- what people do with them
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Annex.Place place = Annex.place(level, event.getPos());
        if (place == null) return;
        Underground plan = place.plan();
        Furnishing.Task task = plan.things.tasks.get(place.plan(event.getPos()).asLong());
        if (task == null || game(task.kind()) != null || task.kind().equals(VEIN) || PUZZLES.contains(task.kind())) return; // machines are worked by their parts, see machine()
        place = new Annex.Place(level, place.id(), place.epoch(), task.floor());
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (Jobs.mine(task.kind())) Jobs.use(event.getEntity(), place, plan.things, task, event.getPos()); // the deeper floors' own
        else use(event.getEntity(), place, plan.things, task, event.getPos());
    }

    private static void say(Player player, String key, Object... with) {
        // nothing on the screen: what a thing wants is for them to find out. The sounds and the lamps say whether it worked
    }

    private static void sound(Annex.Place place, BlockPos at, SoundEvent sound, float pitch) {
        place.level().playSound(null, at, sound, SoundSource.BLOCKS, 1.6f, pitch);
    }

    private static boolean take(Player player, Item item) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (player.getInventory().getItem(i).is(item)) {
            if (!player.isCreative()) player.getInventory().getItem(i).shrink(1);
            return true;
        }
        return false;
    }

    private static void use(Player player, Annex.Place place, Furnishing things, Furnishing.Task task, BlockPos at) {
        int all = Furnishing.TASKS[task.floor()], done = place.done(), count = Integer.bitCount(done);
        com.halcyon.Halcyon.LOGGER.info("CHECK task {} {} on floor {} used, done before: {}", task.kind(), task.bit(), task.floor(), Integer.toBinaryString(done));
        if (wired(task.kind()) && !place.powered()) {
            if (!Lockdown.dark(place) && !Ruin.dark(place)) say(player, "halcyon.terminal.dead");
            sound(place, at, ModSounds.LAMP_TICK.get(), .5f);
            return;
        }
        switch (task.kind()) {
            case "tank" -> {
                if (place.finished() || player.getInventory().contains(new ItemStack(ModItems.TISSUE_SAMPLE.get()))) { say(player, "halcyon.task.tank_have"); return; }
                player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.TISSUE_SAMPLE.get()));
                sound(place, at, SoundEvents.BOTTLE_FILL, .7f);
                say(player, "halcyon.task.tank");
            }
            case "reactor" -> {
                if (com.halcyon.entity.Paunch.on(place.level(), at)) { sound(place, at, ModSounds.LAMP_TICK.get(), .4f); return; } // nothing on it answers with that sitting on it
                if (place.finished()) { Ruin.overload(player, place); return; }
                if (!take(player, ModItems.REACTOR_KEY.get())) { say(player, "halcyon.task.keys", count, all); sound(place, at, ModSounds.LAMP_TICK.get(), .5f); return; }
                place.mark(done | 1 << count);
                sound(place, at, ModSounds.SWITCH.get(), .8f);
                say(player, place.finished() ? "halcyon.task.armed" : "halcyon.task.key", count + 1, all);
            }
            default -> {}
        }
    }

    private static void turn(Annex.Place place, BlockPos local, boolean on) {
        BlockPos at = place.real(local);
        if (place.level().isLoaded(at) && place.level().getBlockState(at).getBlock() instanceof Control) place.level().setBlock(at, place.level().getBlockState(at).setValue(Control.ON, on), 3);
    }

    /** Everybody on the floor hears that the way down is open. */
    private static void finish(Annex.Place place, BlockPos at) {
        sound(place, at, ModSounds.LIFT_START.get(), 1.1f);
        if (Theme.of(place.floor()).kind.equals("valve")) sound(place, at, SoundEvents.BUCKET_EMPTY, .5f);
            }

    /** What a locked door says of them, or null if this floor's are done. */
    static Component missing(Annex.Place place) {
        return place.finished() ? null : Component.translatable("halcyon.task.locked", Integer.bitCount(place.done()), Furnishing.TASKS[place.floor()]);
    }

    /** The order the pumps want, counted from 1. */
    static Component order(Underground plan) {
        int[] o = plan.things.order;
        return Component.translatable("halcyon.task.order", o[0] + 1, o[1] + 1, o[2] + 1);
    }
}
