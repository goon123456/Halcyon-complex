package com.halcyon.deco;

import com.halcyon.facility.Annex;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Works the nearest sliding door, or the one picked by using the terminal while sneaking. Its screen follows the door. */
public class TerminalEntity extends BlockEntity {
    public static final int REACH = 12;
    @Nullable private BlockPos picked;
    /** On the inner side of a locked door, so that nobody is ever shut in. */
    private boolean free;
    /** Not for doors: this is where a floor of the Annex gets its power back. */
    private boolean breaker;

    public TerminalEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.TERMINAL.get(), pos, state);
    }

    /** Every door in reach, the nearest first. */
    private List<SlidingDoorEntity> doors() {
        List<SlidingDoorEntity> found = new ArrayList<>();
        Vec3 here = Vec3.atCenterOf(worldPosition);
        for (int x = SectionPos.blockToSectionCoord(worldPosition.getX() - REACH - 3); x <= SectionPos.blockToSectionCoord(worldPosition.getX() + REACH + 3); x++) {
            for (int z = SectionPos.blockToSectionCoord(worldPosition.getZ() - REACH - 3); z <= SectionPos.blockToSectionCoord(worldPosition.getZ() + REACH + 3); z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity e : chunk.getBlockEntities().values()) {
                    if (e instanceof SlidingDoorEntity door && !door.isRemoved() && !door.lift() && door.middle().distanceTo(here) <= REACH) found.add(door);
                }
            }
        }
        found.sort(Comparator.comparingDouble(d -> d.middle().distanceToSqr(here)));
        return found;
    }

    @Nullable
    private SlidingDoorEntity door() {
        if (picked != null && level.isLoaded(picked)) {
            if (level.getBlockEntity(picked) instanceof SlidingDoorEntity door) return door;
            picked = null;
            setChanged();
        }
        List<SlidingDoorEntity> doors = doors();
        return doors.isEmpty() ? null : doors.getFirst();
    }

    void use(Player player) {
        if (breaker) {
            beep(Annex.fuse(player, worldPosition), 1);
            return;
        }
        if (player.isSecondaryUseActive()) {
            List<SlidingDoorEntity> doors = doors();
            if (!doors.isEmpty()) {
                SlidingDoorEntity now = door();
                int next = (doors.indexOf(now) + 1) % doors.size();
                picked = doors.get(next).getBlockPos();
                setChanged();
                player.displayClientMessage(Component.translatable("halcyon.terminal.picked", doors.get(next).getBlockState().getBlock().getName(), next + 1, doors.size()), true);
                beep(true, 1.4f);
                show();
                return;
            }
        }
        SlidingDoorEntity door = door();
        if (door == null) {
            player.displayClientMessage(Component.translatable("halcyon.terminal.none", REACH), true);
            beep(false, 1);
            return;
        }
        if (Annex.open(level, door.getBlockPos())) { // they all stand open, and nothing here has power
            beep(false, 1);
            return;
        }
        if (!door.needs().isEmpty() && !free) {
            Component wrong = Annex.locked(player, door);
            if (wrong != null) {

                beep(false, 1);
                return;
            }
        }
        if (door.needs().equals("exit")) com.halcyon.lift.Practice.gate(player, door);
        else door.set(!door.opening());
        beep(true, 1);
        show();
    }

    private void beep(boolean good, float pitch) {
        level.playSound(null, worldPosition, (good ? ModSounds.TERMINAL_YES : ModSounds.TERMINAL_NO).get(), SoundSource.BLOCKS, 0.6f, pitch);
    }

    void tick() {
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) show();
    }

    private void show() {
        SlidingDoorEntity door = breaker ? null : door();
        Terminal.Screen screen = Annex.open(level, worldPosition) ? Terminal.Screen.DARK : breaker ? Annex.powered(level, worldPosition) ? Terminal.Screen.OPEN : Terminal.Screen.LOCKED : door == null ? Terminal.Screen.IDLE : door.opening() ? Terminal.Screen.OPEN : Terminal.Screen.LOCKED;
        if (getBlockState().getValue(Terminal.SCREEN) != screen) level.setBlock(worldPosition, getBlockState().setValue(Terminal.SCREEN, screen), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (free) tag.putBoolean("Free", true);
        if (breaker) tag.putBoolean("Breaker", true);
        if (picked != null) tag.put("Door", NbtUtils.writeBlockPos(picked));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        free = tag.getBoolean("Free");
        breaker = tag.getBoolean("Breaker");
        picked = NbtUtils.readBlockPos(tag, "Door").orElse(null);
    }
}
