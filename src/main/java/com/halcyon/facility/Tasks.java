package com.halcyon.facility;

import com.halcyon.deco.Control;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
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

    /** Kinds that are nothing but a panel to repair, on a wall like a valve. Any floor can ask for some: Tasks.with in the rooms, and a line in Furnishing. */
    static final java.util.Set<String> PANELS = java.util.Set.of("pipes", "pressure", "breakers", "signal");

    /** What has to be got right before a task counts as done, or null for those that are done with one use. */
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

    private static void repair(Player player, Annex.Place place, Furnishing.Task task, BlockPos at, Runnable done) {
        if (!(player instanceof ServerPlayer who)) return;
        java.util.function.BooleanSupplier still = () -> !place.finished() && (task.bit() < 0 || (place.done() >> task.bit() & 1) == 0) && (!wired(task.kind()) || place.powered());
        Repairs.open(who, at, game(task.kind()), Repairs.hard(place.floor() / (float) Math.max(1, Underground.HEIGHTS.length - 1), task.bit()), still, by -> done.run());
    }

    /** A room that offers a place for one. */
    static Function<RandomSource, Canvas> with(String kind, Function<RandomSource, Canvas> painter) {
        return r -> {
            Canvas c = painter.apply(r);
            switch (kind) {
                case "tank" -> find(c, ModBlocks.SPECIMEN_TANK, kind);
                case "analyser" -> find(c, ModBlocks.LAB_MONITOR, kind);
                default -> hang(c, kind, kind.equals("valve") ? ModBlocks.VALVE_WHEEL : PANELS.contains(kind) ? ModBlocks.REPAIR_PANEL : ModBlocks.LEVER_SWITCH, r);
            }
            return c;
        };
    }

    private static boolean stand(Canvas c, int x, int y, int z) {
        return c.free(x, y, z) && c.free(x, y + 1, z) && c.at(x, y - 1, z) instanceof BlockState floor && floor.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** On a wall at chest height, away from the doors, with room to stand in front. */
    private static void hang(Canvas c, String kind, Supplier<? extends Block> block, RandomSource r) {
        List<int[]> all = new ArrayList<>();
        for (Direction side : Direction.Plane.HORIZONTAL) for (int along = 1; along < c.length(side) - 1; along++) {
            boolean door = false;
            for (Canvas.Way way : c.ways) door |= way.side() == side && Math.abs(way.along() - along) < 4;
            int[] p = c.on(side, along, 0), front = c.on(side, along, 1), wall = c.on(side, along, -1);
            if (door || !c.free(p[0], 1, p[1]) || !c.free(p[0], 0, p[1]) || !c.free(p[0], 2, p[1]) || !stand(c, front[0], 0, front[1])) continue;
            if (!(c.at(wall[0], 1, wall[1]) instanceof BlockState behind) || !behind.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue;
            all.add(new int[] {p[0], p[1], side.getOpposite().get2DDataValue()});
        }
        if (all.isEmpty()) return;
        int[] p = all.get(r.nextInt(all.size()));
        c.put(p[0], 1, p[1], Canvas.facing(block, Direction.from2DDataValue(p[2])));
        c.marks.add(new Canvas.Mark(kind, new BlockPos(p[0], 1, p[1])));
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
        Furnishing.Task task = plan.things.tasks.get(event.getPos().offset(-Underground.middleX(place.id()), 0, -Underground.middleZ(place.epoch())).asLong());
        if (task == null) return;
        place = new Annex.Place(level, place.id(), place.epoch(), task.floor());
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() == InteractionHand.MAIN_HAND) use(event.getEntity(), place, plan.things, task, event.getPos());
    }

    private static void say(Player player, String key, Object... with) {
        player.displayClientMessage(Component.translatable(key, with), true);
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
            say(player, "halcyon.terminal.dead");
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
            case "analyser" -> {
                if (place.finished()) { say(player, "halcyon.task.already"); return; }
                if (!player.getInventory().contains(new ItemStack(ModItems.TISSUE_SAMPLE.get()))) { say(player, "halcyon.task.analyser_need"); sound(place, at, ModSounds.LAMP_TICK.get(), .5f); return; }
                repair(player, place, task, at, () -> {
                    take(player, ModItems.TISSUE_SAMPLE.get());
                    place.mark(1);
                    finish(place, at);
                });
            }
            case "reactor" -> {
                if (place.finished()) { Ruin.overload(player, place); return; }
                if (!take(player, ModItems.REACTOR_KEY.get())) { say(player, "halcyon.task.keys", count, all); sound(place, at, ModSounds.LAMP_TICK.get(), .5f); return; }
                place.mark(done | 1 << count);
                sound(place, at, SoundEvents.IRON_TRAPDOOR_CLOSE, .6f);
                say(player, place.finished() ? "halcyon.task.armed" : "halcyon.task.key", count + 1, all);
            }
            default -> {
                if ((done >> task.bit() & 1) != 0) { say(player, "halcyon.task.already"); return; }
                if (task.kind().equals("pump") && things.order[count] != task.bit()) { // out of turn: they all stop again
                    place.mark(0);
                    for (Furnishing.Task other : things.jobs) if (other.kind().equals("pump")) {
                        turn(place, other.at(), false);
                        Repairs.cancel(place.level(), place.real(other.at()));
                    }
                    sound(place, at, SoundEvents.IRON_DOOR_CLOSE, .5f);
                    say(player, "halcyon.task.pump_wrong", task.bit() + 1);
                    return;
                }
                repair(player, place, task, at, () -> {
                    place.mark(place.done() | 1 << task.bit()); // others may have done some meanwhile
                    int now = Integer.bitCount(place.done());
                    turn(place, task.at(), true);
                    sound(place, at, task.kind().equals("valve") ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.LEVER_CLICK, .6f);
                    if (place.finished()) finish(place, at);
                    else if (task.kind().equals("pump")) say(player, "halcyon.task.pump", task.bit() + 1, now, all);
                    else say(player, "halcyon.task." + task.kind(), now, all);
                });
            }
        }
    }

    private static void turn(Annex.Place place, BlockPos local, boolean on) {
        BlockPos at = place.real(local);
        if (place.level().isLoaded(at) && place.level().getBlockState(at).getBlock() instanceof Control) place.level().setBlock(at, place.level().getBlockState(at).setValue(Control.ON, on), 3);
    }

    /** Everybody on the floor hears that the way down is open. */
    private static void finish(Annex.Place place, BlockPos at) {
        sound(place, at, ModSounds.LIFT_START.get(), 1.1f);
        if (place.floor() == 1) sound(place, at, SoundEvents.BUCKET_EMPTY, .5f);
        for (net.minecraft.server.level.ServerPlayer p : place.level().getPlayers(p -> place.equals(Annex.place(p.level(), p.blockPosition())))) say(p, "halcyon.task.done" + place.floor());
    }

    /** What a locked door says of them, or null if this floor's are done. */
    static Component missing(Annex.Place place) {
        return place.finished() ? null : Component.translatable("halcyon.task.locked" + place.floor(), Integer.bitCount(place.done()), Furnishing.TASKS[place.floor()]);
    }

    /** The order the pumps want, counted from 1. */
    static Component order(Underground plan) {
        int[] o = plan.things.order;
        return Component.translatable("halcyon.task.order", o[0] + 1, o[1] + 1, o[2] + 1);
    }
}
