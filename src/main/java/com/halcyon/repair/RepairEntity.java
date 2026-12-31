package com.halcyon.repair;

import com.halcyon.deco.Prop;
import com.halcyon.registry.ModBlocks;
import java.util.Arrays;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What everybody sees of a machine. The server's Repairs knows how it really stands and writes it here, and it goes to whoever is near. */
public class RepairEntity extends BlockEntity {
    /** What head() holds, one number each. */
    public static final int HARD = 0, LIVE = 1, FINISHED = 2, NUMBER = 3, LAMPS = 4, LIT = 5, WRONGS = 6, GAME = 7;
    /** For LIVE: without power, working, and waiting for something that nobody here has. */
    public static final int DEAD = 0, WORKS = 1, WANTS = 2;
    private static final int[] NONE = {};
    private int[] head = new int[8], puzzle = new int[0];
    /** On the server: whether somebody is near, looked up now and then. */
    boolean near;
    /** In a player's game: what it showed before, since when it has not, when it last went wrong, and what client/Machines.java keeps with it. */
    public int[] was = puzzle;
    public long arrived, wrongAt = -10000;
    public Object view;

    public RepairEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.REPAIR.get(), pos, state);
    }

    public Repairs.Game game() { return getBlockState().getValue(RepairPanel.GAME); }
    public int head(int which) { return head[which]; }
    /**
     * Laid out as each of the puzzles says. Empty until somebody has come near for the first time, and for the moment in which
     * the block has already changed to another kind and this has not. */
    public int[] puzzle() { return head[GAME] == game().ordinal() ? puzzle : NONE; }
    public boolean finished() { return head[FINISHED] != 0; }
    public Direction facing() { return getBlockState().getValue(Prop.FACING); }

    /** Whether there is room for all of it, about two blocks by one and a half. If not it is half as large. */
    public boolean wide() {
        Direction side = facing().getClockWise();
        for (int i = -1; i <= 1; i++) for (int y = 0; y <= 1; y++) if ((i != 0 || y != 0) && !level.getBlockState(worldPosition.relative(side, i).above(y)).isAir()) return false;
        return true;
    }

    public float size() { return wide() ? 1 : .5f; }

    /** The middle of it, on the wall. */
    public Vec3 middle() {
        Direction f = facing();
        return Vec3.atCenterOf(worldPosition).add(f.getStepX() * -.5, wide() ? .12 : 0, f.getStepZ() * -.5);
    }

    void show(int[] head, int[] puzzle) {
        if (Arrays.equals(head, this.head) && Arrays.equals(puzzle, this.puzzle)) return;
        this.head = head;
        this.puzzle = puzzle;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putIntArray("Head", head);
        tag.putIntArray("Puzzle", puzzle);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] now = tag.getIntArray("Puzzle");
        int before = head[WRONGS];
        int game = head[GAME];
        boolean known = puzzle.length > 0;
        head = Arrays.copyOf(tag.getIntArray("Head"), 8);
        was = puzzle.length == now.length && head[GAME] == game ? puzzle : now;
        puzzle = now;
        arrived = Util.getMillis();
        if (known && head[WRONGS] > before) wrongAt = arrived;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
