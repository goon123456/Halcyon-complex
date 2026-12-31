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
        if (now % 20 == 0) for (ServerLevel level : event.getServer().getAllLevels()) if (!level.players().isEmpty()) tells(level, level.getGameTime());
        answers();
        PEEKS.removeIf(p -> {
            if (!p.over(p.level.getGameTime())) return false;
            p.locker.peek(false);
            if (!p.locker.isRemoved() && !p.locker.busy()) sound(p.level, Vec3.atCenterOf(p.locker.getBlockPos().above()), ModSounds.LODGER_DOOR.get(), 0.8f, p.level.random);
            return true;
        });
        if (now % 100 != 50 || !Config.LODGERS.get() || !event.getServer().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        QUIET.removeIf(q -> event.getServer().getLevel(q.level.dimension()) != q.level || q.level.getGameTime() > q.until);
        Set<Annex.Zone> done = new LinkedHashSet<>();
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator() || player.level().getDifficulty() == Difficulty.PEACEFUL) continue;
            Annex.Zone zone = Annex.zone(player.level(), player.blockPosition());
            if (zone != null && done.add(zone)) settle(zone, player);
        }
    }

    /** What there is to notice, for those who look and listen before they open one. Once a second. */
    private static void tells(ServerLevel level, long now) {
        Set<StorageEntity> all = new LinkedHashSet<>();
        for (ServerPlayer p : level.players()) if (p.isAlive() && !p.isSpectator()) for (StorageEntity s : near(level, p.blockPosition(), 18)) if (s.lodged() && !s.busy()) all.add(s);
        RandomSource random = level.random;
        for (StorageEntity s : all) {
            Vec3 at = Vec3.atCenterOf(s.getBlockPos().above());
            long beat = now / 20 + (s.getBlockPos().asLong() & 0xFF);
            boolean breathes = beat % 4 == 0;
            s.tell(breathes); // its eyes, what runs out under the door, and its breath: client/LodgerPeek
            if (breathes) sound(level, at, ModSounds.LODGER_BREATH.get(), 0.75f, random);
            else if (random.nextInt(9) == 0) {
                s.twitch();
                sound(level, at, ModSounds.LODGER_KNOCK.get(), 0.85f, random);
            } else if (random.nextInt(16) == 0 && PEEKS.stream().noneMatch(p -> p.locker == s) && watcher(level, s, 4.5, 15) != null && watcher(level, s, 0, 4.5) == null) {
                lookOut(level, s);
            }
        }
    }

    public static void lookOut(ServerLevel level, StorageEntity s) {
        PEEKS.removeIf(p -> p.locker == s);
        s.peek(true);
        sound(level, Vec3.atCenterOf(s.getBlockPos().above()), ModSounds.LODGER_CREAK.get(), 0.8f, level.random);
        PEEKS.add(new Peek(s, level, level.getGameTime() + 80 + level.random.nextInt(60)));
    }

    private static void sound(ServerLevel level, Vec3 at, net.minecraft.sounds.SoundEvent sound, float loud, RandomSource random) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, loud, 0.92f + random.nextFloat() * 0.16f);
    }

    /** It looks out of the door, until somebody comes too near or looks back. */
    private static final class Peek {
        final StorageEntity locker;
        final ServerLevel level;
        final long until;
        int stared;

        Peek(StorageEntity locker, ServerLevel level, long until) {
            this.locker = locker;
            this.level = level;
            this.until = until;
        }

        boolean over(long now) {
            if (locker.isRemoved() || !locker.lodged() || locker.busy()) return true;
            if (now >= until || watcher(level, locker, 0, 3.6) != null) return true;
            Vec3 at = Vec3.atCenterOf(locker.getBlockPos().above());
            boolean looked = false;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.getEyePosition().closerThan(at, 24) && p.getLookAngle().dot(at.subtract(p.getEyePosition()).normalize()) > 0.985 && sees(level, p, locker)) looked = true;
            return looked && ++stared > 26;
        }
    }

    private static final List<Peek> PEEKS = new ArrayList<>();

    private static boolean sees(ServerLevel level, ServerPlayer p, StorageEntity s) {
        Vec3 front = Vec3.atCenterOf(s.getBlockPos().relative(s.getBlockState().getValue(Prop.FACING)).above());
        return level.clip(new ClipContext(p.getEyePosition(), front, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    /** Somebody that far from its door who could see it, or null. */
    @javax.annotation.Nullable
    private static ServerPlayer watcher(ServerLevel level, StorageEntity s, double from, double to) {
        Vec3 at = Vec3.atCenterOf(s.getBlockPos().above());
        for (ServerPlayer p : level.players()) {
            double d = p.getEyePosition().distanceTo(at);
            if (p.isAlive() && !p.isSpectator() && d >= from && d < to && sees(level, p, s)) return p;
        }
        return null;
    }

    // ---- knocking

    private record Answer(StorageEntity locker, ServerLevel level, long at, int left) {}

    private static final List<Answer> ANSWERS = new ArrayList<>();

    /** An empty one rings. One that is not does not, and then there is an answer. */
    public static void rap(ServerLevel level, StorageEntity s) {
        Vec3 at = Vec3.atCenterOf(s.getBlockPos().above());
        boolean full = s.lodged() && !s.busy();
        level.playSound(null, at.x, at.y, at.z, full || s.hider() != null ? ModSounds.LOCKER_FULL.get() : ModSounds.LOCKER_HOLLOW.get(), SoundSource.BLOCKS, 0.9f, 0.95f + level.random.nextFloat() * 0.1f);
        if (full && ANSWERS.stream().noneMatch(a -> a.locker == s)) ANSWERS.add(new Answer(s, level, level.getGameTime() + 22 + level.random.nextInt(14), 3));
    }

    private static void answers() {
        for (Answer a : List.copyOf(ANSWERS)) {
            if (a.level.getGameTime() < a.at) continue;
            ANSWERS.remove(a);
            if (a.locker.isRemoved() || !a.locker.lodged() || a.locker.busy()) continue;
            a.locker.jolt();
            sound(a.level, Vec3.atCenterOf(a.locker.getBlockPos().above()), ModSounds.LODGER_ANSWER.get(), 1.1f, a.level.random);
            if (a.left > 1) ANSWERS.add(new Answer(a.locker, a.level, a.at + (a.left == 3 ? 11 : 7), a.left - 1));
        }
    }

    public static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        PEEKS.clear();
        ANSWERS.clear();
        QUIET.clear();
    }

    private static void settle(Annex.Zone zone, ServerPlayer player) {
        if (zone instanceof Annex.Place place && Theme.of(place.floor()).trials()) return; // people have to hide in those
        ServerLevel level = zone.level();
        for (Quiet q : QUIET) if (q.level == level && q.at.closerThan(player.blockPosition(), 64) && Math.abs(q.at.getY() - player.getBlockY()) < 12) return;
        List<StorageEntity> all = near(level, player.blockPosition(), RANGE), free = new ArrayList<>(), lodged = new ArrayList<>();
        for (StorageEntity s : all) {
            if (s.lodged()) lodged.add(s);
            else if (s.hider() == null && !zone.safe(s.getBlockPos()) && zone.equals(Annex.zone(level, s.getBlockPos())) && unseen(level, s)) free.add(s);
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
        if (Halcyon.CHECKING) Halcyon.LOGGER.info("A Lodger moves into the locker at {}, one of {}", to.getBlockPos(), all.size());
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
        StorageEntity knocked = event.getEntity().isSecondaryUseActive() && !event.getItemStack().is(ModItems.LODGER_EGG) && !(event.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem) ? at(event.getLevel(), event.getPos()) : null;
        if (knocked != null) {
            event.setCanceled(true);
            event.setCancellationResult(event.getHand() == InteractionHand.MAIN_HAND ? InteractionResult.sidedSuccess(event.getLevel().isClientSide) : InteractionResult.PASS);
            if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer p && !p.isSpectator() && p.serverLevel().getGameTime() >= p.getPersistentData().getLong("HalcyonKnocks")) {
                p.getPersistentData().putLong("HalcyonKnocks", p.serverLevel().getGameTime() + 12);
                rap(p.serverLevel(), knocked);
            }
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
