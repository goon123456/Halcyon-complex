package com.halcyon.puzzle;

import com.halcyon.Halcyon;
import com.halcyon.deco.Prop;
import com.halcyon.facility.Tasks;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What all the puzzles have in common: whether they have power, whether they are done, and where things are as seen from the one block that keeps track. */
public abstract class PuzzleEntity extends BlockEntity {
    /** What a puzzle is for. Tasks has the ones of the Annex. */
    public interface Owner {
        boolean live();
        boolean finished();
        void done(ServerPlayer player);
    }

    protected boolean live = true, finished;
    /** When it was solved, in the level's time. */
    protected long finishedAt;
    /** Only in a player's game: what client/Puzzles.java keeps with it. */
    public Object view;

    protected PuzzleEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public Direction facing() { return getBlockState().getValue(Prop.FACING); }
    public boolean live() { return live; }
    public boolean finished() { return finished; }
    public long finishedAt() { return finishedAt; }

    /** Somewhere in the room: to the right of whoever stands in front of this and looks at it, up from its floor, and out towards them. */
    public Vec3 at(double right, double up, double out) {
        Direction f = facing(), r = f.getCounterClockWise();
        return Vec3.atBottomCenterOf(worldPosition).add(r.getStepX() * right + f.getStepX() * out, up, r.getStepZ() * right + f.getStepZ() * out);
    }

    /** And the other way round: right, up and out of a place in the world. */
    public Vec3 local(Vec3 at) {
        Direction f = facing(), r = f.getCounterClockWise();
        Vec3 d = at.subtract(Vec3.atBottomCenterOf(worldPosition));
        return new Vec3(d.x * r.getStepX() + d.z * r.getStepZ(), d.y, d.x * f.getStepX() + d.z * f.getStepZ());
    }

    /** The nearest one of a kind in the same room. */
    @Nullable
    static PuzzleEntity of(ServerLevel level, BlockPos from, PuzzlePart.Role heart) {
        PuzzleEntity best = null;
        for (int cx = from.getX() - 20 >> 4; cx <= from.getX() + 20 >> 4; cx++) for (int cz = from.getZ() - 20 >> 4; cz <= from.getZ() + 20 >> 4; cz++) {
            if (!level.hasChunk(cx, cz)) continue;
            for (BlockEntity any : level.getChunk(cx, cz).getBlockEntities().values())
                if (any instanceof PuzzleEntity p && !p.isRemoved() && p.getBlockState().getBlock() instanceof PuzzlePart part && part.role == heart && Math.abs(p.worldPosition.getY() - from.getY()) < 4
                        && p.worldPosition.closerThan(from, 24) && (best == null || p.worldPosition.distSqr(from) < best.worldPosition.distSqr(from))) best = p;
        }
        return best;
    }

    private Owner owner(ServerLevel level) {
        Owner task = Tasks.puzzle(level, worldPosition);
        if (task != null) return task;
        return new Owner() { // one that a player put up themselves
            @Override public boolean live() { return true; }
            @Override public boolean finished() { return finished; }
            @Override public void done(ServerPlayer player) {}
        };
    }

    void serverTick(ServerLevel level) {
        if (level.getGameTime() % 10 == 0) {
            Owner owner = owner(level);
            if (live != owner.live() || finished != owner.finished()) {
                live = owner.live();
                if (finished != owner.finished()) finishedAt = level.getGameTime() - 100000;
                finished = owner.finished();
                if (!live) stopped(level);
                changed();
            }
        }
        if (!auto.isEmpty() && live && !finished && level.getNearestPlayer(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), 28, p -> p instanceof Player q && com.halcyon.hunt.Down.up(q)) instanceof ServerPlayer player) work(level, player, auto.equals("right"));
        tick(level);
    }

    void used(ServerPlayer player, BlockPos part, PuzzlePart.Role role) {
        if (!com.halcyon.hunt.Down.up(player) || finished) return;
        if (!live) {
            sound(Vec3.atCenterOf(part), ModSounds.LAMP_TICK.get(), 1, .5f);
            return;
        }
        use((ServerLevel) level, player, part, role);
    }

    /** For the checks: stands somewhere in the room of the nearest one and looks somewhere else in it. "RIGHT UP OUT RIGHT UP OUT". */
    public static int go(ServerPlayer player, String where) {
        double[] n = java.util.Arrays.stream(where.trim().split(" +")).mapToDouble(Double::parseDouble).toArray();
        PuzzleEntity best = null;
        for (PuzzlePart.Role role : new PuzzlePart.Role[] {PuzzlePart.Role.REEL, PuzzlePart.Role.CONSOLE, PuzzlePart.Role.STAND}) {
            PuzzleEntity one = of(player.serverLevel(), player.blockPosition(), role);
            if (one != null && (best == null || one.worldPosition.distSqr(player.blockPosition()) < best.worldPosition.distSqr(player.blockPosition()))) best = one;
        }
        if (best == null || n.length < 6) return 0;
        Vec3 feet = best.at(n[0], n[1], n[2]), look = best.at(n[3], n[4], n[5]).subtract(feet.add(0, 1.62, 0));
        player.teleportTo(player.serverLevel(), feet.x, feet.y, feet.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
        return 1;
    }

    /** For the checks: "right" or "wrong" if whoever is there does it by themselves, and otherwise nothing. */
    public static String auto = "";
    /** One tick of that. */
    protected abstract void work(ServerLevel level, ServerPlayer player, boolean right);

    protected abstract void tick(ServerLevel level);
    protected abstract void use(ServerLevel level, ServerPlayer player, BlockPos part, PuzzlePart.Role role);
    /** The power has gone. */
    protected void stopped(ServerLevel level) {}
    /** @param sent whether it goes to the players, who also see what is not kept */
    protected abstract void write(CompoundTag tag, boolean sent);
    protected abstract void read(CompoundTag tag, boolean sent);

    protected void solved(ServerLevel level, @Nullable ServerPlayer player) {
        finished = true;
        finishedAt = level.getGameTime();
        Halcyon.LOGGER.info("CHECK puzzle {} at {} solved by {}", getClass().getSimpleName(), worldPosition, player == null ? "nobody" : player.getScoreboardName());
        owner(level).done(player);
        changed();
    }

    protected void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    protected void sound(Vec3 at, SoundEvent sound, float loud, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, loud, pitch);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Finished", finished);
        tag.putLong("FinishedAt", finishedAt);
        write(tag, false);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        finished = tag.getBoolean("Finished");
        finishedAt = tag.getLong("FinishedAt");
        boolean sent = tag.contains("Live");
        if (sent) live = tag.getBoolean("Live");
        read(tag, sent);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        tag.putBoolean("Live", live);
        write(tag, true);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
