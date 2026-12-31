package com.halcyon.facility;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.entity.Airdrop;
import com.halcyon.hunt.Noise;
import com.halcyon.network.FlightPayload;
import com.halcyon.registry.ModEntities;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Every couple of days a plane goes over somebody who is out in the ordinary world and lets go of a crate, near enough to see where it comes down. */
public final class Airdrops {
    /** How far off it comes down, how high the plane is above that, how fast it goes and from how far away it comes. */
    private static final int NEAR = 44, FAR = 92, HIGH = 72;
    public static final float SPEED = 2.4f, COMES = 340;
    /** How often something got into the crate first, and how often at night something else is on its way to one. */
    private static final float WET = 0.2f, COMPANY = 0.5f;
    private static final TicketType<ChunkPos> FALLS = TicketType.create("halcyon_airdrop", Comparator.comparingLong(ChunkPos::toLong), 100);

    private record Due(ServerLevel level, long time, Vec3 from, boolean wet) {}
    private static final List<Due> DUE = new ArrayList<>();

    private Airdrops() {}

    public static void onStop(ServerStoppedEvent event) {
        DUE.clear();
    }

    public static void onTick(ServerTickEvent.Post event) {
        for (Due due : List.copyOf(DUE)) if (due.level.getGameTime() >= due.time) {
            DUE.remove(due);
            release(due.level, due.from, due.wet);
        }
        double days = Config.AIRDROP_DAYS.get();
        ServerLevel level = event.getServer().overworld();
        if (event.getServer().getTickCount() % 20 != 7 || days <= 0) return;
        List<ServerPlayer> out = level.players().stream().filter(p -> p.isAlive() && !p.isSpectator() && p.getY() > level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) - 8).toList();
        if (out.isEmpty()) return;
        Clock clock = Clock.get(level);
        clock.setDirty();
        if (clock.left < 0) clock.left = (int) (days * 1200 * Mth.nextDouble(level.random, 0.4, 0.9)); // the first one in a world comes sooner
        if (--clock.left > 0) return;
        ServerPlayer who = out.get(level.random.nextInt(out.size()));
        BlockPos at = spot(level, who.blockPosition(), NEAR, FAR, true);
        if (at == null) {
            clock.left = 10;
            return;
        }
        clock.left = (int) Math.max(60, days * 1200 * Mth.nextDouble(level.random, 0.6, 1.4));
        send(level, at, level.random.nextFloat() < WET);
    }

    /** Open ground that nobody made, or open water where there is none. Null if this time there was nothing. */
    @Nullable
    public static BlockPos spot(ServerLevel level, BlockPos round, int near, int far, boolean dry) {
        RandomSource random = level.random;
        far = Math.min(far, Math.max(near + 8, level.getServer().getPlayerList().getSimulationDistance() * 16 - 20)); // where it is seen to come down
        for (int i = 0; i < 48; i++) {
            float way = random.nextFloat() * Mth.TWO_PI, off = Mth.lerp(random.nextFloat(), near, far);
            int x = round.getX() + (int) (Mth.sin(way) * off), z = round.getZ() + (int) (Mth.cos(way) * off);
            if (!level.isLoaded(new BlockPos(x, 64, z)) || !level.hasChunk(x + 2 >> 4, z + 2 >> 4) || !level.hasChunk(x - 2 >> 4, z - 2 >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (good(level, x, y, z, !dry || i > 36) && Annex.zone(level, new BlockPos(x, y, z)) == null) return new BlockPos(x, y, z);
        }
        return null;
    }

    private static boolean good(ServerLevel level, int x, int y, int z, boolean water) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz);
            BlockState ground = level.getBlockState(new BlockPos(x + dx, top - 1, z + dz));
            boolean wild = ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.is(BlockTags.SNOW) || ground.is(BlockTags.TERRACOTTA) || ground.is(BlockTags.ICE) || ground.is(Blocks.GRAVEL);
            if (Math.abs(top - y) > 1 || !(wild || water && ground.getFluidState().is(FluidTags.WATER))) return false;
        }
        return true;
    }

    /** The plane is heard first. It lets go of the crate when it is over the place. */
    public static void send(ServerLevel level, BlockPos at, boolean wet) {
        Vec3 from = new Vec3(at.getX() + 0.5, Math.min(at.getY() + HIGH, level.getMaxBuildHeight() - 2), at.getZ() + 0.5);
        long now = level.getGameTime();
        PacketDistributor.sendToPlayersInDimension(level, new FlightPayload(from.add(0, 3, 0), level.random.nextFloat() * 360, now));
        DUE.add(new Due(level, now + (long) (COMES / SPEED), from, wet));
        if (Halcyon.CHECKING) Halcyon.LOGGER.info("AIRDROP on its way to {}", at.toShortString());
    }

    public static Airdrop release(ServerLevel level, Vec3 from, boolean wet) {
        keep(level, new ChunkPos(BlockPos.containing(from)));
        Airdrop drop = new Airdrop(ModEntities.AIRDROP.get(), level);
        drop.moveTo(from.x, from.y, from.z, level.random.nextFloat() * 360, 0);
        drop.born(level.getGameTime());
        drop.wet(wet);
        level.addFreshEntity(drop);
        return drop;
    }

    /** It goes on falling when whoever it was for has walked away. */
    public static void keep(ServerLevel level, ChunkPos chunk) {
        level.getChunkSource().addRegionTicket(FALLS, chunk, 3, chunk);
    }

    /** Everything heard it. At night there may be something that had nothing else to do. */
    public static void landed(ServerLevel level, Airdrop drop) {
        if (!level.isNight() || level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || level.random.nextFloat() > COMPANY) return;
        for (int i = 0; i < 6; i++) {
            BlockPos at = spot(level, drop.blockPosition(), 26, 40, true);
            if (at == null || level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), 26, false) != null) continue;
            Mob mob = ModEntities.INKHOUND.get().spawn(level, at, MobSpawnType.EVENT);
            if (mob != null) Noise.tell(mob, drop.position(), 1, null);
            return;
        }
    }

    // ---- what is in it: the table annex/airdrop, and trade/Gear puts the guns and the armour to it

    private static final ResourceKey<LootTable> TABLE = ResourceKey.create(Registries.LOOT_TABLE, Halcyon.id("annex/airdrop"));

    public static List<ItemStack> loot(ServerLevel level, Vec3 at, @Nullable Player player) {
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at).withOptionalParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.CHEST);
        List<ItemStack> all = new ArrayList<>();
        for (ItemStack stack : level.getServer().reloadableRegistries().getLootTable(TABLE).getRandomItems(params)) {
            for (ItemStack had : all) if (ItemStack.isSameItemSameComponents(had, stack)) {
                int more = Math.min(stack.getCount(), had.getMaxStackSize() - had.getCount());
                had.grow(more);
                stack.shrink(more);
            }
            if (!stack.isEmpty()) all.add(stack);
        }
        return all;
    }

    /** How long until the next one, in seconds that somebody spends up there. It is kept with the world. */
    private static final class Clock extends SavedData {
        int left = -1;

        static Clock get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Clock::new, (tag, registries) -> {
                Clock clock = new Clock();
                clock.left = tag.getInt("Left");
                return clock;
            }), "halcyon_airdrops");
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("Left", left);
            return tag;
        }
    }
}
