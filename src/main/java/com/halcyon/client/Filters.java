package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.lift.Lift;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.Set;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Mods > Halcyon Annex > Config > Phobia filters. What somebody cannot look at is something else on their own screen, and the same as ever on
 * everybody else's. All of it happens here: the server knows nothing about it. Water is still there to swim in and to drown in,
 * only not to be seen or heard. Webs and what hangs in them are exchanged for other blocks as they arrive from the server.
 */
public final class Filters {
    /** What the server has where something else stands here, by chunk and place. */
    private static final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<BlockState>> REAL = new Long2ObjectOpenHashMap<>();
    private static final Set<ParticleType<?>> DROPS = Set.of(ParticleTypes.BUBBLE, ParticleTypes.BUBBLE_COLUMN_UP, ParticleTypes.BUBBLE_POP, ParticleTypes.CURRENT_DOWN, ParticleTypes.SPLASH, ParticleTypes.FISHING,
            ParticleTypes.UNDERWATER, ParticleTypes.DRIPPING_WATER, ParticleTypes.FALLING_WATER, ParticleTypes.DRIPPING_DRIPSTONE_WATER, ParticleTypes.FALLING_DRIPSTONE_WATER, ParticleTypes.RAIN);
    private static boolean water, spiders;
    /** Read by the threads that build the picture of the blocks. */
    private static volatile boolean hiding;

    private Filters() {}

    private static boolean on(net.neoforged.neoforge.common.ModConfigSpec.BooleanValue which) {
        return PhobiaConfig.SPEC.isLoaded() && which.get();
    }

    public static boolean water() { return on(PhobiaConfig.NO_WATER); }
    public static boolean spiders() { return on(PhobiaConfig.NO_SPIDERS); }
    public static boolean vomit() { return on(PhobiaConfig.NO_VOMIT); }

    // ------------------------------------------------------------------ blocks

    /** What stands there on this player's screen. It never matters to how they move, except that a web is a wall and not a net. */
    private static BlockState instead(BlockState state) {
        Block b = state.getBlock();
        if (water()) {
            if (b == Blocks.KELP || b == Blocks.KELP_PLANT || b == Blocks.SEAGRASS || b == Blocks.TALL_SEAGRASS) return Blocks.WATER.defaultBlockState(); // it would wave about in nothing
            if (b == Blocks.WATER_CAULDRON) return Blocks.CAULDRON.defaultBlockState();
        }
        if (spiders()) {
            if (b == ModBlocks.SPIDER_SILK.get()) return state.getFluidState().createLegacyBlock();
            if (b == ModBlocks.EGG_SAC.get()) return ModBlocks.GUT_PILE.get().withPropertiesOf(state); // still something to keep away from
            if (b == ModBlocks.COCOON.get()) return ModBlocks.HANGING_BODY_BAG.get().withPropertiesOf(state);
            if (b == Blocks.COBWEB) return ModBlocks.FLESH_BLOCK.get().defaultBlockState(); // it holds a door shut until it is burnt away
        }
        return state;
    }

    /** A block that changes. See mixin/ClientBlocksMixin.java. */
    public static BlockState swap(Level level, BlockPos pos, BlockState state) {
        if (!water() && !spiders() && REAL.isEmpty() || !Lift.below(level)) return state;
        BlockState now = instead(state);
        long chunk = ChunkPos.asLong(pos);
        Long2ObjectOpenHashMap<BlockState> there = REAL.get(chunk);
        if (now != state) {
            if (there == null) REAL.put(chunk, there = new Long2ObjectOpenHashMap<>());
            there.put(pos.asLong(), state);
        } else if (there != null) there.remove(pos.asLong());
        return now;
    }

    private static void go(ClientLevel level, LevelChunk chunk) {
        if (!water() && !spiders() || !Lift.below(level)) return;
        Long2ObjectOpenHashMap<BlockState> real = new Long2ObjectOpenHashMap<>();
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            LevelChunkSection section = chunk.getSection(i);
            if (section.hasOnlyAir() || !section.maybeHas(s -> instead(s) != s)) continue;
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState was = section.getBlockState(x, y, z), now = instead(was);
                if (was == now) continue;
                section.setBlockState(x, y, z, now, false);
                real.put(BlockPos.asLong(chunk.getPos().getBlockX(x), y0 + y, chunk.getPos().getBlockZ(z)), was);
            }
        }
        if (!real.isEmpty()) REAL.put(chunk.getPos().toLong(), real);
    }

    private static void undo(LevelChunk chunk) {
        Long2ObjectOpenHashMap<BlockState> real = REAL.remove(chunk.getPos().toLong());
        if (real != null) real.long2ObjectEntrySet().forEach(e -> {
            BlockPos at = BlockPos.of(e.getLongKey());
            chunk.getSection(chunk.getSectionIndex(at.getY())).setBlockState(at.getX() & 15, at.getY() & 15, at.getZ() & 15, e.getValue(), false);
        });
    }

    static void onChunk(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ClientLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        REAL.remove(chunk.getPos().toLong());
        hiding = water() && Lift.below(level); // before anything of it is drawn
        go(level, chunk);
    }

    static void onChunkGone(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) REAL.remove(event.getChunk().getPos().toLong());
    }

    /** Somebody has turned one on or off: what is already there changes too. */
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        hiding = water() && Lift.below(mc.level);
        if (mc.level == null || water == water() && spiders == spiders()) return;
        water = water();
        spiders = spiders();
        if (!Lift.below(mc.level) || mc.player == null) return;
        ChunkPos at = mc.player.chunkPosition();
        int far = mc.options.getEffectiveRenderDistance() + 3;
        for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
            LevelChunk chunk = mc.level.getChunkSource().getChunk(at.x + x, at.z + z, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            undo(chunk);
            go(mc.level, chunk);
        }
        mc.levelRenderer.allChanged();
    }

    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        REAL.clear();
    }

    // ------------------------------------------------------------------ water that nobody sees: mixin/HiddenWater*.java

    /** Whether water is there and not drawn. */
    public static boolean hides(FluidState fluid) {
        return hiding && fluid.is(FluidTags.WATER);
    }

    public static boolean hidesWater() {
        return hiding;
    }

    public static boolean hides(ParticleOptions particle) {
        return hiding && DROPS.contains(particle.getType());
    }

    static void onOverlay(RenderBlockScreenEffectEvent event) {
        if (hiding && event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.WATER) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ sounds

    static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound == null) return;
        ResourceLocation id = sound.getLocation();
        String path = id.getPath();
        if (id.getNamespace().equals(Halcyon.MODID)) {
            if (vomit()) {
                if (path.equals("stomach.vomit")) event.setSound(null);
                else if (path.equals("fit.vomit") || path.equals("fit.vomit_blood")) event.setSound(at(ModSounds.FIT_COUGH.get(), sound));
                else if (path.equals("fit.retch")) event.setSound(null);
            }
        } else if (hiding && id.getNamespace().equals("minecraft") && (path.contains("splash") || path.contains("swim") || path.contains("underwater") || path.startsWith("block.water") || path.startsWith("block.bubble_column")))
            event.setSound(null);
    }

    private static SoundInstance at(SoundEvent instead, SoundInstance was) {
        return new SimpleSoundInstance(instead, was.getSource(), 0.9f, 1, SoundInstance.createUnseededRandom(), was.getX(), was.getY(), was.getZ());
    }

    static void register() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(Filters::onChunk);
        bus.addListener(Filters::onChunkGone);
        bus.addListener(Filters::onSound);
        bus.addListener(Filters::onOverlay);
        bus.addListener(Filters::onTick);
        bus.addListener(Filters::onLeave);
    }
}
