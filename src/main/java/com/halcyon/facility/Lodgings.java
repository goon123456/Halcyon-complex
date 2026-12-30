package com.halcyon.facility;

import com.halcyon.Config;
import com.halcyon.Halcyon;
import com.halcyon.deco.Prop;
import com.halcyon.deco.Storage;
import com.halcyon.deco.StorageEntity;
import com.halcyon.entity.Lodger;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Which lockers have a Lodger in them. It moves in where nobody is looking, only in the facility, and now and then into another one. */
public final class Lodgings {
    private static final int RANGE = 48;

    private record Quiet(ServerLevel level, BlockPos at, long until) {}

    /** Where one has just been, and none comes for a while. */
    private static final List<Quiet> QUIET = new ArrayList<>();

    private Lodgings() {}

    public static void quiet(ServerLevel level, BlockPos at, int ticks) {
        QUIET.add(new Quiet(level, at, level.getGameTime() + ticks));
    }

    /** The locker this block is part of, or null. */
    @javax.annotation.Nullable
    public static StorageEntity at(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Storage.Locker)) return null;
        return level.getBlockEntity(state.getValue(Storage.Locker.CELL) == 0 ? pos : pos.below()) instanceof StorageEntity s ? s : null;
    }

    private static List<StorageEntity> near(ServerLevel level, BlockPos middle, int range) {
        List<StorageEntity> all = new ArrayList<>();
        int x0 = SectionPos.blockToSectionCoord(middle.getX() - range), x1 = SectionPos.blockToSectionCoord(middle.getX() + range);
        int z0 = SectionPos.blockToSectionCoord(middle.getZ() - range), z1 = SectionPos.blockToSectionCoord(middle.getZ() + range);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk == null) continue;
            for (BlockEntity e : chunk.getBlockEntities().values())
                if (e instanceof StorageEntity s && s.kind() == Storage.Kind.LOCKER && Math.abs(e.getBlockPos().getY() - middle.getY()) < 12 && e.getBlockPos().closerThan(middle, range)) all.add(s);
        }
        return all;
    }

    public static void onTick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        if (now % 20 == 0) for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) if (player.isAlive() && !player.isSpectator()) tells(player);
        if (now % 100 != 50 || !Config.LODGERS.get() || !event.getServer().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        QUIET.removeIf(q -> event.getServer().getLevel(q.level.dimension()) != q.level || q.level.getGameTime() > q.until);
        Set<Annex.Zone> done = new LinkedHashSet<>();
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator() || player.level().getDifficulty() == Difficulty.PEACEFUL) continue;
            Annex.Zone zone = Annex.zone(player.level(), player.blockPosition());
            if (zone != null && done.add(zone)) settle(zone, player);
        }
    }

    /** What there is to notice, for those who listen before they open one. */
    private static void tells(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        RandomSource random = level.random;
        for (StorageEntity s : near(level, player.blockPosition(), 8)) {
            if (!s.lodged() || s.busy() || random.nextInt(5) != 0) continue;
            Vec3 at = Vec3.atCenterOf(s.getBlockPos().above());
            if (random.nextInt(3) > 0) level.playSound(null, at.x, at.y, at.z, ModSounds.LODGER_BREATH.get(), SoundSource.HOSTILE, 0.5f, 0.9f + random.nextFloat() * 0.2f);
            else {
                s.twitch();
                level.playSound(null, at.x, at.y, at.z, ModSounds.LODGER_KNOCK.get(), SoundSource.HOSTILE, 0.45f, 0.9f + random.nextFloat() * 0.2f);
            }
        }
    }

    private static void settle(Annex.Zone zone, ServerPlayer player) {
        ServerLevel level = zone.level();
        for (Quiet q : QUIET) if (q.level == level && q.at.closerThan(player.blockPosition(), 64) && Math.abs(q.at.getY() - player.getBlockY()) < 12) return;
        List<StorageEntity> all = near(level, player.blockPosition(), RANGE), free = new ArrayList<>(), lodged = new ArrayList<>();
        for (StorageEntity s : all) {
            if (s.lodged()) lodged.add(s);
            else if (!zone.safe(s.getBlockPos()) && zone.equals(Annex.zone(level, s.getBlockPos())) && unseen(level, s)) free.add(s);
        }
        if (free.isEmpty()) return;
        int want = Math.min(3, 1 + all.size() / 12);
        if (lodged.size() >= want) { // it does not like to stay in one for long
            StorageEntity from = lodged.get(level.random.nextInt(lodged.size()));
            if (level.random.nextInt(10) > 0 || from.busy() || !unseen(level, from)) return;
            from.lodge(false);
        }
        StorageEntity to = free.get(level.random.nextInt(free.size()));
        to.lodge(true);
        Halcyon.LOGGER.info("A Lodger moves into the locker at {}, one of {}", to.getBlockPos(), all.size());
    }

    /** Nobody is near it or can see it, and there is room in front of it for what it does. */
    private static boolean unseen(ServerLevel level, StorageEntity s) {
        BlockPos front = s.getBlockPos().relative(s.getBlockState().getValue(Prop.FACING));
        if (!level.getBlockState(front).getCollisionShape(level, front).isEmpty() || !level.getBlockState(front.above()).getCollisionShape(level, front.above()).isEmpty()) return false;
        Vec3 at = Vec3.atCenterOf(front.above());
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            double d = p.getEyePosition().distanceTo(at);
            if (d < 10 || d < 90 && level.clip(new ClipContext(p.getEyePosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) return false;
        }
        return true;
    }

    // ---- what people do to it

    /** Its egg puts one in a locker, and nowhere else. */
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().getVehicle() instanceof Lodger) { // their hands are full
            event.setCanceled(true);
            return;
        }
        if (!event.getItemStack().is(ModItems.LODGER_EGG)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getLevel().isClientSide || event.getHand() != InteractionHand.MAIN_HAND && event.getEntity().getMainHandItem().is(ModItems.LODGER_EGG)) return;
        StorageEntity s = at(event.getLevel(), event.getPos());
        boolean can = s != null && !s.lodged() && !s.busy();
        if (can) {
            s.lodge(true);
            if (!event.getEntity().isCreative()) event.getItemStack().shrink(1);
        }
        event.getEntity().displayClientMessage(Component.translatable(can ? "halcyon.lodger.in" : s == null ? "halcyon.lodger.where" : "halcyon.lodger.taken"), true);
    }

    public static void onHit(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START && !event.getEntity().isCreative()) knock(event.getLevel(), event.getPos());
    }

    public static void onShot(com.tacz.guns.api.event.server.AmmoHitBlockEvent event) {
        knock(event.getLevel(), event.getHitResult().getBlockPos());
    }

    /** It comes out for a moment, for nobody, and can be shot. */
    private static void knock(Level level, BlockPos pos) {
        if (level.isClientSide) return;
        StorageEntity s = at(level, pos);
        if (s != null && s.lodged() && !s.busy()) Lodger.flush(s);
    }
}
