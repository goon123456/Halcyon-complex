package com.halcyon.facility;

import com.halcyon.Halcyon;
import com.halcyon.deco.Lamp;
import com.halcyon.entity.Frost;
import com.halcyon.entity.Guise;
import com.halcyon.entity.Hollow;
import com.halcyon.entity.Likeness;
import com.halcyon.entity.Proctor;
import com.halcyon.entity.Prowler;
import com.halcyon.entity.Stray;
import com.halcyon.entity.VentRat;
import com.halcyon.hunt.Down;
import com.halcyon.hunt.Noise;
import com.halcyon.lift.Lift;
import com.halcyon.lift.Lifts;
import com.halcyon.lift.Purge;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * The doors of the safe rooms. While something is close by they are bolted, from both sides, and one that stands open slams shut: nobody
 * shoots out of a room that nothing can come into. A red lamp turns over the door on both sides of it for as long as that lasts, and
 * whoever tries it hears the bolt. Nothing is said about it on the screen.
 * It never holds when the reactor goes, when the week is over, or when something is in the room with them.
 */
@EventBusSubscriber(modid = Halcyon.MODID)
public final class Refuge {
    /** How far on foot something is close. How far it is when it is after somebody and sees the door, and how far when it is being shot at. */
    private static final int STEPS = 16, SEES = 24, SHOT = 48;
    /** Ticks: how often it is looked at, how long an open door gives people to get through, how much longer it waits for someone who is down, how long it stays bolted after. */
    private static final int EVERY = 5, GRACE = 25, CARRY = 160, AFTER = 60;
    /** After so long whoever is inside can open it for a moment all the same, so that nothing can keep them there for good. And when what waits outside gets bored. */
    private static final int ENOUGH = 2400, MOMENT = 120, BORED = 600;
    private static final int ROUSED = 200, NEAR = 40;

    /** The lower half of a door, and which way out of the room it is. */
    private record Way(int floor, BlockPos at, Direction out) {}
    private record Key(ServerLevel level, BlockPos at) {}
    private static final class Door {
        /** When it was bolted, 0 if it is not, and when there was last a reason to. */
        long since, last;
        /** Until when it may stand open in spite of that. */
        long until;
        long asked, rattled;
    }

    private static final Map<Underground, List<Way>> WAYS = new WeakHashMap<>();
    private static final Map<Key, Door> DOORS = new HashMap<>();
    /** When somebody last hurt them. */
    private static final Map<Mob, Long> HURT = new WeakHashMap<>();

    private Refuge() {}

    static void forget() {
        WAYS.clear();
        DOORS.clear();
        HURT.clear();
    }

    private static List<Way> ways(Underground plan) {
        return WAYS.computeIfAbsent(plan, u -> {
            List<Way> all = new ArrayList<>();
            for (Floor.Piece p : u.pieces) if (Bunks.safe(p.name())) {
                Canvas c = p.canvas();
                for (int x = -1; x <= c.w; x++) for (int z = -1; z <= c.d; z++) {
                    BlockState state = c.at(x, 0, z);
                    if (state != null && state.is(ModBlocks.ANNEX_DOOR.get()) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
                        all.add(new Way(p.floor(), p.at(new BlockPos(x, 0, z)), p.turn().rotate(state.getValue(DoorBlock.FACING)).getOpposite()));
                }
            }
            return all;
        });
    }

    // ---- what it is about
    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Monster mob && !mob.level().isClientSide && event.getSource().getEntity() instanceof Player && Lift.below(mob.level())) HURT.put(mob, mob.level().getGameTime());
    }

    private static boolean shot(Mob mob) {
        Long when = HURT.get(mob);
        return when != null && mob.level().getGameTime() - when < ROUSED;
    }

    private static boolean roused(Mob mob) {
        return mob.getTarget() instanceof Player || shot(mob);
    }

    /** What a door shuts for. Not for rats, and not for what only lies in wait or sleeps: that would give it away, and it may never leave. */
    private static boolean counts(Mob mob) {
        if (!(mob instanceof Monster) || !mob.isAlive() || mob.isNoAi() || mob instanceof VentRat || mob instanceof Proctor || !BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace().equals(Halcyon.MODID)) return false;
        if (roused(mob)) return true;
        return switch (mob) {
            case Guise guise -> !guise.disguised();
            case Hollow hollow -> !hollow.idle();
            case Likeness l -> false;
            case Stray s -> false;
            case Frost f -> false;
            case com.halcyon.entity.Cast c -> false;
            case com.halcyon.entity.Surgeon s -> false;
            case com.halcyon.entity.BroodMother b -> false;
            default -> mob instanceof Prowler;
        };
    }

    private static boolean inside(Annex.Place place, LivingEntity who) {
        return Bunks.safe(place.plan().room(place.plan(who.blockPosition())));
    }

    /** Whether nobody may be kept in, or out, whatever is about. */
    private static boolean free(Annex.Place place) {
        Purge purge = Lifts.get(place.level().getServer()).purge(place.id());
        return Ruin.dark(place) || purge != null && purge.running();
    }

    /** Those that are a reason to bolt it. None if one of them is in there already: then the door has to open. */
    private static List<Mob> threats(Annex.Place place, BlockPos door, Direction out) {
        ServerLevel level = place.level();
        List<Mob> near = level.getEntitiesOfClass(Mob.class, new AABB(door).inflate(SHOT, 12, SHOT), Refuge::counts), found = new ArrayList<>();
        if (near.isEmpty()) return near;
        for (Mob mob : near) if (mob.distanceToSqr(Vec3.atCenterOf(door)) < NEAR * NEAR && inside(place, mob)) return List.of();
        LongOpenHashSet floor = null;
        for (Mob mob : near) {
            double far = Math.sqrt(mob.distanceToSqr(Vec3.atCenterOf(door)));
            if (far < STEPS + 4) {
                if (floor == null) floor = around(level, door.relative(out));
                if (stands(mob, floor)) { found.add(mob); continue; }
            }
            if (far < (shot(mob) ? SHOT : SEES) && roused(mob) && sees(level, door, out, mob)) found.add(mob);
        }
        return found;
    }

    /** Every place that can be reached on foot from in front of it. Through shut doors nothing can. */
    private static LongOpenHashSet around(ServerLevel level, BlockPos from) {
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> edge = new ArrayDeque<>();
        seen.add(from.asLong());
        edge.add(from);
        for (int step = 0; step < STEPS && !edge.isEmpty(); step++) for (int n = edge.size(); n > 0; n--) {
            BlockPos at = edge.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) for (int up : new int[] {0, 1, -1}) {
                BlockPos next = at.relative(side).above(up);
                if (seen.contains(next.asLong())) break;
                if (!level.isLoaded(next) || !open(level, next) || !open(level, next.above()) || up == 0 && open(level, next.below()) && open(level, next.below(2))) continue;
                seen.add(next.asLong());
                edge.add(next);
                break;
            }
        }
        return seen;
    }

    private static boolean open(ServerLevel level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        if (state.getBlock() instanceof DoorBlock) return state.getValue(DoorBlock.OPEN);
        return state.getCollisionShape(level, at).isEmpty();
    }

    private static boolean stands(Mob mob, LongOpenHashSet floor) {
        AABB box = mob.getBoundingBox().inflate(1, 0, 1);
        int y = mob.blockPosition().getY();
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(box.minX, y - 1, box.minZ), BlockPos.containing(box.maxX, y + 1, box.maxZ))) if (floor.contains(at.asLong())) return true;
        return false;
    }

    private static boolean sees(ServerLevel level, BlockPos door, Direction out, Mob mob) {
        Direction side = out.getClockWise();
        for (int i = -1; i <= 1; i++) {
            Vec3 eye = Vec3.atBottomCenterOf(door.relative(out).relative(side, i)).add(0, 1.5, 0);
            for (Vec3 to : new Vec3[] {mob.getEyePosition(), mob.getBoundingBox().getCenter()})
                if (level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    // ---- the doors
    static void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || !Lift.below(player.level())) continue;
            Annex.Place place = Annex.place(player.level(), player.blockPosition());
            if (place == null) continue;
            for (Way way : ways(place.plan())) {
                if (way.floor != place.floor()) continue;
                BlockPos at = place.real(way.at);
                if (!at.closerThan(player.blockPosition(), NEAR) || !place.level().isPositionEntityTicking(at) || !place.level().getBlockState(at).is(ModBlocks.ANNEX_DOOR.get())) continue;
                Door door = DOORS.computeIfAbsent(new Key(place.level(), at), k -> new Door());
                if (door.asked == server.getTickCount()) continue; // for somebody else
                door.asked = server.getTickCount();
                look(place, at, way.out, door);
            }
        }
        DOORS.entrySet().removeIf(e -> server.getTickCount() - e.getValue().asked > 1200);
    }

    private static void look(Annex.Place place, BlockPos at, Direction out, Door door) {
        ServerLevel level = place.level();
        long now = level.getGameTime();
        boolean free = free(place);
        List<Mob> threats = free ? List.of() : threats(place, at, out);
        if (!threats.isEmpty()) {
            door.last = now;
            if (door.since == 0) {
                door.since = now;
                sound(level, at, ModSounds.TRIAL_LOCK.get(), 1.4f, .8f);
                Halcyon.LOGGER.info("CHECK safe room at {} bolted for {}", at.toShortString(), threats.getFirst().getType().toShortString());
            }
        } else if (door.since != 0 && (free || now - door.last >= AFTER || threatInside(place, at))) {
            door.since = door.until = 0;
            sound(level, at, ModSounds.TRIAL_UNLOCK.get(), 1.2f, .8f);
            Halcyon.LOGGER.info("CHECK safe room at {} free again", at.toShortString());
        }
        boolean bolted = door.since != 0;
        lamp(level, at.above(2).relative(out), out, bolted);
        lamp(level, at.above(2).relative(out.getOpposite()), out.getOpposite(), bolted);
        if (!bolted) return;
        BlockState state = level.getBlockState(at);
        if (state.getValue(DoorBlock.OPEN) && now - door.since >= GRACE && now >= door.until && !(now - door.since < CARRY && carried(level, at))) shut(level, at, state, out);
        if (now - door.since > BORED && now % 200 < EVERY) for (Mob mob : threats) if (mob.getTarget() == null) { // nobody to be had here
            Vec3 off = mob.position().subtract(Vec3.atBottomCenterOf(at)).multiply(1, 0, 1);
            Director.away(mob, mob.position().add(off.normalize().scale(10)));
        }
    }

    private static boolean threatInside(Annex.Place place, BlockPos at) {
        return !place.level().getEntitiesOfClass(Mob.class, new AABB(at).inflate(16, 6, 16), mob -> counts(mob) && inside(place, mob)).isEmpty();
    }

    /** Whether somebody who cannot walk, or has their hands full with one who cannot, is just coming through. */
    private static boolean carried(ServerLevel level, BlockPos at) {
        return level.players().stream().anyMatch(p -> p.isAlive() && p.distanceToSqr(Vec3.atBottomCenterOf(at)) < 25 && (Down.is(p) || Down.held(p) != null));
    }

    private static void shut(ServerLevel level, BlockPos at, BlockState state, Direction out) {
        ((DoorBlock) state.getBlock()).setOpen(null, level, state, at, false);
        sound(level, at, ModSounds.SHUTTER_SLAM.get(), 1.3f, 1.35f);
        BlockState now = level.getBlockState(at);
        if (now.getCollisionShape(level, at).isEmpty()) return;
        AABB leaf = now.getCollisionShape(level, at).bounds().move(at).expandTowards(0, 1, 0);
        for (LivingEntity who : level.getEntitiesOfClass(LivingEntity.class, leaf, e -> !e.isSpectator() && !e.isPassenger())) { // to whichever side more of them is on
            double past = (who.getX() - leaf.getCenter().x) * out.getStepX() + (who.getZ() - leaf.getCenter().z) * out.getStepZ();
            double thick = out.getAxis() == Direction.Axis.X ? leaf.getXsize() : leaf.getZsize(), by = (past > 0 ? 1 : -1) * (thick / 2 + who.getBbWidth() / 2 + .02) - past;
            who.teleportTo(who.getX() + out.getStepX() * by, who.getY(), who.getZ() + out.getStepZ() * by);
        }
        Halcyon.LOGGER.info("CHECK safe room at {} slammed", at.toShortString());
    }

    /** It hangs there from when somebody first comes near, and is dark until it is needed. */
    private static void lamp(ServerLevel level, BlockPos at, Direction facing, boolean on) {
        BlockState state = level.getBlockState(at);
        if (state.isAir()) {
            state = ModBlocks.ALARM_LIGHT.get().defaultBlockState().setValue(Lamp.FACE, AttachFace.WALL).setValue(Lamp.FACING, facing).setValue(Lamp.DEAD, true).setValue(Lamp.LIT, false);
            level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (!state.is(ModBlocks.ALARM_LIGHT.get()) || state.getValue(Lamp.DEAD) != on) return;
        if (on) Lamp.revive(level, at);
        else Lamp.kill(level, at);
    }

    private static void sound(ServerLevel level, BlockPos at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.above(), sound, SoundSource.BLOCKS, volume, pitch + level.random.nextFloat() * .08f);
    }

    // ---- whoever tries it
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (!state.is(ModBlocks.ANNEX_DOOR.get()) || state.getValue(DoorBlock.OPEN) || !Lift.below(event.getLevel())) return;
        BlockPos at = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? event.getPos() : event.getPos().below();
        if (event.getLevel() instanceof ServerLevel level ? opens(level, at, event.getEntity(), event.getHand()) : !warns(event, at, state)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
    }

    /** Their own game goes by the lamp, so that the door does not jump open for a moment. */
    private static boolean warns(PlayerInteractEvent.RightClickBlock event, BlockPos at, BlockState state) {
        BlockState lamp = event.getLevel().getBlockState(at.above(2).relative(state.getValue(DoorBlock.FACING).getOpposite()));
        return lamp.is(ModBlocks.ALARM_LIGHT.get()) && !lamp.getValue(Lamp.DEAD);
    }

    private static boolean opens(ServerLevel level, BlockPos at, Player player, InteractionHand hand) {
        Annex.Place place = Annex.place(level, at);
        Way way = place == null ? null : way(place, at);
        if (way == null) return true;
        Door door = DOORS.computeIfAbsent(new Key(level, at), k -> new Door());
        door.asked = level.getServer().getTickCount();
        look(place, at, way.out, door); // as it is now, not as it was a moment ago
        if (door.since == 0) return true;
        long now = level.getGameTime();
        if (now < door.until) return true;
        if (now - door.since > ENOUGH && player instanceof LivingEntity who && inside(place, who)) {
            door.until = now + MOMENT;
            door.since = now;
            return true;
        }
        if (hand == InteractionHand.MAIN_HAND && now - door.rattled >= 8) {
            door.rattled = now;
            sound(level, at, ModSounds.SHUTTER_CRANK.get(), .8f, 1.4f);
            Noise.emit(level, Vec3.atCenterOf(at), 10, player);
            Halcyon.LOGGER.info("CHECK safe room at {} does not open", at.toShortString());
        }
        return false;
    }

    @Nullable
    private static Way way(Annex.Place place, BlockPos at) {
        BlockPos local = place.plan(at);
        for (Way way : ways(place.plan())) if (way.floor == place.floor() && way.at.equals(local)) return way;
        return null;
    }
}
