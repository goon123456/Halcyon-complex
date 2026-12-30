package com.halcyon.facility;

import com.halcyon.entity.Frost;
import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Solid rock, with an underground cut out of it wherever a lift may come down. */
public final class AnnexGenerator extends FlatLevelSource {
    public static final MapCodec<AnnexGenerator> CODEC = FlatLevelGeneratorSettings.CODEC.fieldOf("settings").xmap(AnnexGenerator::new, FlatLevelSource::settings);

    public AnnexGenerator(FlatLevelGeneratorSettings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Nullable
    private static Underground here(ChunkAccess chunk) {
        int x = chunk.getPos().getMiddleBlockX(), z = chunk.getPos().getMiddleBlockZ(), id = Underground.id(x), epoch = Underground.epoch(z);
        if (id < 0 || epoch < 0 || Math.abs(x - Underground.middleX(id)) > 720 || Math.abs(z - Underground.middleZ(epoch)) > 720) return null;
        return Underground.of(ServerLifecycleHooks.getCurrentServer().getWorldData().worldGenOptions().seed(), id, epoch);
    }

    private static int cornerX(ChunkAccess chunk) { return chunk.getPos().getMinBlockX() - Underground.middleX(Underground.id(chunk.getPos().getMiddleBlockX())); }
    private static int cornerZ(ChunkAccess chunk) { return chunk.getPos().getMinBlockZ() - Underground.middleZ(Underground.epoch(chunk.getPos().getMiddleBlockZ())); }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structures, ChunkAccess chunk) {
        return super.fillFromNoise(blender, randomState, structures, chunk).thenApply(c -> {
            Underground u = here(c);
            if (u == null) return c;
            int dx = c.getPos().getMinBlockX() - cornerX(c), dz = c.getPos().getMinBlockZ() - cornerZ(c);
            u.paint(cornerX(c), cornerZ(c), (at, state) -> {
                BlockPos pos = at.offset(dx, 0, dz);
                if (c.getBlockState(pos).hasBlockEntity()) c.removeBlockEntity(pos);
                c.setBlockState(pos, state, false);
                if (!(state.getBlock() instanceof EntityBlock block) || block.newBlockEntity(pos, state) == null) return;
                CompoundTag known = u.things.data.get(at.asLong()), tag = known == null ? new CompoundTag() : known.copy(); // made for real when the chunk is
                tag.putInt("x", pos.getX());
                tag.putInt("y", pos.getY());
                tag.putInt("z", pos.getZ());
                if (known == null) tag.putString("id", "DUMMY");
                c.setBlockEntityNbt(tag);
            });
            return c;
        });
    }

    /** By now the chunks round this one are there to be joined to. */
    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        Underground u = here(chunk);
        if (u == null) return;
        int dx = chunk.getPos().getMinBlockX() - cornerX(chunk), dz = chunk.getPos().getMinBlockZ() - cornerZ(chunk);
        for (Floor.Piece p : u.pieces) if (p.name().equals("freezer")) {
            BlockPos middle = new BlockPos(p.canvas().w / 2, 0, p.canvas().d / 2).rotate(p.turn()).offset(p.x() + dx, p.y(), p.z() + dz);
            if (new net.minecraft.world.level.ChunkPos(middle).equals(chunk.getPos())) Frost.sleepAt(level, middle, p.turn().ordinal() * 90);
        }
        u.paint(cornerX(chunk), cornerZ(chunk), (at, painted) -> {
            if (!Underground.joined(painted)) return;
            BlockPos pos = at.offset(dx, 0, dz);
            BlockState state = level.getBlockState(pos);
            if (Underground.joined(state)) level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
    }
}
