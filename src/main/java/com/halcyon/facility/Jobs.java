package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.deco.Control;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * What the deeper floors want done before their elevator opens, beside the valves, levers, pumps and the tissue sample of {@link Tasks}:
 * heaters to switch on, gates to open in the right order, things that want something put into them, and dials that have to show
 * what is written somewhere on the floor. None of it is told on the screen; it is all there to be found and tried.
 */
public final class Jobs {
    private Jobs() {}

    /** The kinds that are worked here and not in Tasks. */
    private static final Set<String> MINE = Set.of("heater", "gate", "incubator", "battery", "chute", "charge", "web", "dial");

    static boolean mine(String kind) { return MINE.contains(kind); }

    /** A room that offers a place for its floor's task. */
    static Function<RandomSource, Canvas> with(Theme theme, Function<RandomSource, Canvas> painter) {
        if (!mine(theme.kind)) return Tasks.with(theme.kind, painter);
        return r -> {
            Canvas c = painter.apply(r);
            hang(c, theme.kind, r);
            return c;
        };
    }

    /** A room where one of the numbers for the dials is written on the wall. */
    static Function<RandomSource, Canvas> clue(Function<RandomSource, Canvas> painter) {
        return r -> {
            Canvas c = painter.apply(r);
            hang(c, "clue", r);
            return c;
        };
    }

    /** A room where a card hangs that shows what blood the machines of the floor want. */
    static Function<RandomSource, Canvas> card(Function<RandomSource, Canvas> painter) {
        return r -> {
            Canvas c = painter.apply(r);
            hang(c, "card", r);
            return c;
        };
    }

    private static boolean full(Canvas c, int x, int y, int z) {
        return c.at(x, y, z) instanceof BlockState s && s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** Where someone gets on the level of the doors, whichever of them turns out to be the one that is used. */
    static Set<Long> walked(Canvas c) {
        Set<Long> all = null;
        for (Canvas.Way way : c.ways) {
            Set<Long> been = new java.util.HashSet<>();
            java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>(List.of(c.on(way.side(), way.along(), 0)));
            while (!open.isEmpty()) {
                int[] at = open.poll();
                if (at[0] < 0 || at[0] >= c.w || at[1] < 0 || at[1] >= c.d || !passed(c, at[0], 0, at[1]) || !passed(c, at[0], 1, at[1]) || !been.add(BlockPos.asLong(at[0], 0, at[1]))) continue;
                for (Direction side : Direction.Plane.HORIZONTAL) open.add(new int[] {at[0] + side.getStepX(), at[1] + side.getStepZ()});
            }
            if (all == null) all = been; else all.retainAll(been);
        }
        return all == null ? Set.of() : all;
    }

    /** Air, or something that only lies there, like blood. Doors inside a room do not count: they may be locked. */
    private static boolean passed(Canvas c, int x, int y, int z) {
        return c.at(x, y, z) instanceof BlockState s && s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && s.getFluidState().isEmpty();
    }

    /** Every stretch of bare wall that people can walk up to: x, z, the way it looks, and the x and z of the wall itself. */
    static List<int[]> walls(Canvas c) {
        List<int[]> all = new ArrayList<>();
        Set<Long> walked = walked(c);
        for (Direction side : Direction.Plane.HORIZONTAL) for (int along = 2; along < c.length(side) - 2; along++) {
            boolean door = false;
            for (Canvas.Way way : c.ways) door |= way.side() == side && Math.abs(way.along() - along) < 4;
            int[] p = c.on(side, along, 0), front = c.on(side, along, 1), wall = c.on(side, along, -1);
            if (door || !c.free(p[0], 0, p[1]) || !c.free(p[0], 1, p[1]) || !c.free(p[0], 2, p[1]) || !c.free(front[0], 0, front[1]) || !c.free(front[0], 1, front[1]) || !full(c, front[0], -1, front[1])) continue;
            if (!full(c, wall[0], 0, wall[1]) || !full(c, wall[0], 1, wall[1]) || !full(c, wall[0], 2, wall[1]) || !walked.contains(BlockPos.asLong(front[0], 0, front[1]))) continue;
            all.add(new int[] {p[0], p[1], side.getOpposite().get2DDataValue(), wall[0], wall[1]});
        }
        return all;
    }

    /** On a wall at chest height, away from the doors, with room to stand in front, where people can walk to. */
    private static void hang(Canvas c, String kind, RandomSource r) {
        List<int[]> all = walls(c);
        if (all.isEmpty()) return;
        int[] p = all.get(r.nextInt(all.size()));
        Direction out = Direction.from2DDataValue(p[2]);
        BlockState sign = Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, out);
        switch (kind) {
            case "clue" -> c.put(p[0], 1, p[1], sign);
            case "card" -> c.put(p[0], 1, p[1], Canvas.facing(ModBlocks.BLOOD_CARD, out));
            case "dial" -> { c.put(p[0], 1, p[1], Canvas.facing(ModBlocks.LEVER_SWITCH, out)); c.put(p[0], 2, p[1], sign); }
            case "battery" -> c.put(p[0], 1, p[1], Canvas.facing(ModBlocks.FUSE_BOX, out));
            case "web" -> { for (int y = 0; y < 3; y++) c.put(p[0], y, p[1], Blocks.COBWEB.defaultBlockState()); }
            case "chute" -> { c.put(p[3], 1, p[4], Blocks.BLAST_FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out)); c.put(p[3], 2, p[4], ModBlocks.HAZARD_CONCRETE); }
            case "charge" -> { // a bore hole in a face of loose rock
                for (int y = 0; y < 3; y++) c.put(p[3], y, p[4], Blocks.COBBLED_DEEPSLATE.defaultBlockState());
                c.put(p[3], 1, p[4], Blocks.CHISELED_DEEPSLATE.defaultBlockState());
            }
            default -> c.put(p[0], 1, p[1], Canvas.facing(ModBlocks.LEVER_SWITCH, out));
        }
        boolean inWall = kind.equals("chute") || kind.equals("charge");
        c.marks.add(new Canvas.Mark(kind, new BlockPos(inWall ? p[3] : p[0], 1, inWall ? p[4] : p[1])));
    }

    /** What a sign holds when the world is made: one or two lines, white, and nobody can write on it. */
    static CompoundTag sign(String first, String second) {
        CompoundTag tag = new CompoundTag(), text = new CompoundTag();
        ListTag lines = new ListTag();
        for (String line : new String[] {"", first, second, ""}) lines.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(line), net.minecraft.core.RegistryAccess.EMPTY)));
        text.put("messages", lines);
        text.putString("color", "white");
        text.putBoolean("has_glowing_text", true);
        tag.put("front_text", text);
        tag.putBoolean("is_waxed", true);
        tag.putString("id", "minecraft:sign");
        return tag;
    }

    /** The letter a dial goes by. */
    static String letter(int bit) { return String.valueOf((char) ('A' + bit)); }

    /** How a number is written where it is to be found: plainly, or scratched as strokes in fives. */
    static String written(int digit, boolean strokes) {
        if (!strokes) return String.valueOf(digit);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digit; i++) { if (i == 5) out.append(' '); out.append('|'); }
        return out.toString();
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

    private static void turn(Annex.Place place, BlockPos local, boolean on) {
        BlockPos at = place.real(local);
        if (place.level().isLoaded(at) && place.level().getBlockState(at).getBlock() instanceof Control) place.level().setBlock(at, place.level().getBlockState(at).setValue(Control.ON, on), 3);
    }

    /** Someone uses one of them. */
    static void use(Player player, Annex.Place place, Furnishing things, Furnishing.Task task, BlockPos at) {
        Theme theme = Theme.of(task.floor());
        int done = place.done(), count = Integer.bitCount(done), bit = task.bit();
        ServerLevel level = place.level();
        Halcyon.LOGGER.info("CHECK task {} {} on floor {} used, done before: {}", task.kind(), bit, task.floor(), Integer.toBinaryString(done));
        if (theme.wired && !place.powered()) { sound(place, at, ModSounds.LAMP_TICK.get(), .5f); return; }
        if (place.finished()) return;
        switch (theme.mode) {
            case CODE -> {
                int digit = ((done >> 4 * bit & 15) + 1) % 10;
                place.mark(done & ~(15 << 4 * bit) | digit << 4 * bit);
                if (level.getBlockEntity(place.real(task.at()).above()) instanceof SignBlockEntity sign) sign.setText(sign.getFrontText().setMessage(2, Component.literal(String.valueOf(digit))), true);
                sound(place, at, SoundEvents.LEVER_CLICK, .5f + digit * .05f);
                if (place.finished()) finish(place, at);
            }
            case ORDER -> {
                if ((done >> bit & 1) != 0) return;
                if (things.orders[task.floor()][count] != bit) { // out of turn: they all go back
                    place.mark(0);
                    for (Furnishing.Task other : things.jobs) if (other.floor() == task.floor()) turn(place, other.at(), false);
                    sound(place, at, SoundEvents.IRON_DOOR_CLOSE, .5f);
                    return;
                }
                place.mark(done | 1 << bit);
                turn(place, task.at(), true);
                sound(place, at, SoundEvents.IRON_TRAPDOOR_OPEN, .6f);
                if (place.finished()) finish(place, at);
            }
            default -> {
                if ((done >> bit & 1) != 0) return;
                if (theme.wants != null && !take(player, BuiltInRegistries.ITEM.get(Halcyon.id(theme.wants)))) { sound(place, at, ModSounds.LAMP_TICK.get(), .5f); return; }
                place.mark(done | 1 << bit);
                turn(place, task.at(), true);
                worked(level, task.kind(), place.real(task.at()));
                if (place.finished()) finish(place, at);
            }
        }
    }

    /** What it looks and sounds like when one of them takes what it was given. */
    private static void worked(ServerLevel level, String kind, BlockPos at) {
        BlockState state = level.getBlockState(at);
        switch (kind) {
            case "chute" -> {
                if (state.hasProperty(BlockStateProperties.LIT)) level.setBlock(at, state.setValue(BlockStateProperties.LIT, true), 3);
                level.playSound(null, at, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.6f, .6f);
                level.sendParticles(ParticleTypes.FLAME, at.getX() + .5, at.getY() + .5, at.getZ() + .5, 30, .5, .4, .5, .02);
            }
            case "charge" -> { // the face comes down
                for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) if (level.getBlockState(p).is(Blocks.COBBLED_DEEPSLATE) || level.getBlockState(p).is(Blocks.CHISELED_DEEPSLATE)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                level.playSound(null, at, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3, .7f);
                level.sendParticles(ParticleTypes.EXPLOSION, at.getX() + .5, at.getY() + .5, at.getZ() + .5, 6, 1, 1, 1, 0);
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.getX() + .5, at.getY() + .5, at.getZ() + .5, 40, 1.2, 1, 1.2, .02);
            }
            case "web" -> {
                for (int y = -1; y <= 1; y++) if (level.getBlockState(at.above(y)).is(Blocks.COBWEB)) level.setBlock(at.above(y), Blocks.AIR.defaultBlockState(), 3);
                level.playSound(null, at, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.6f, .8f);
                level.sendParticles(ParticleTypes.FLAME, at.getX() + .5, at.getY() + .5, at.getZ() + .5, 40, .4, .9, .4, .03);
            }
            case "battery" -> level.playSound(null, at, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.6f, .7f);
            default -> level.playSound(null, at, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1.6f, .6f);
        }
    }

    /** Everybody on the floor hears that the way down is open. */
    private static void finish(Annex.Place place, BlockPos at) {
        sound(place, at, ModSounds.LIFT_START.get(), 1.1f);
    }
}
