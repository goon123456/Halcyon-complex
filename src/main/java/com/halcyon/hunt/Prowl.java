package com.halcyon.hunt;

import com.halcyon.entity.Prowler;
import com.halcyon.facility.Annex;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * How creatures get about indoors. The game's own way of walking takes everything for as wide as whole blocks, cuts corners
 * without looking whether its shoulders fit, and gives up looking for a way round after a few rooms. This one looks further, goes
 * straight at whatever it can really reach, keeps off walls and furniture, draws itself in for gaps, and does something about it
 * when it does not get on.
 */
public class Prowl extends GroundPathNavigation {
    /** How far a way round may be, in blocks, and how many times as long as the game would it looks for one. */
    private static final float FAR = 140;
    private static final float PATIENCE = 6;
    /** How many blocks of its path it looks ahead for a straight line. */
    private static final int AHEAD = 6;
    /** What a block costs, on top of the one that every block costs. */
    private static final float BESIDE_WALL = 0.35f, BESIDE_WALL_WIDE = 1.2f, SNAGGED = 12, TAKEN = 3;
    /** Ticks it throws itself against a shut door for. */
    private static final int BASH = 16;

    private final Prowler prowler;
    /** Where it did not get on, and until when it stays away from there. */
    private final Long2LongOpenHashMap snags = new Long2LongOpenHashMap();
    private long planned = -1000;
    @Nullable private BlockPos wanted;
    private boolean failed;
    private int thin, held, bash;
    private Vec3 before = Vec3.ZERO;

    public Prowl(Prowler mob, Level level) {
        super(mob, level);
        prowler = mob;
        setMaxVisitedNodesMultiplier(PATIENCE);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new Sense();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    // ------------------------------------------------------------------ choosing a way

    @Nullable
    @Override
    protected Path createPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy, float range) {
        if (!canUpdatePath()) return null; // in the air. It asks again once it has landed
        if (targets.size() != 1) return super.createPath(targets, regionOffset, offsetUpward, accuracy, FAR);
        BlockPos to = targets.iterator().next();
        long since = level.getGameTime() - planned;
        double far = Math.sqrt(to.distSqr(mob.blockPosition()));
        boolean same = wanted != null && Math.sqrt(wanted.distSqr(to)) < Math.max(1.5, far * 0.2);
        // a long way does not change much from one moment to the next, and neither does there being none
        if (same && since >= 0 && since < (failed ? 30 : Mth.clamp((int) far, 5, 30))) {
            if (!isDone()) return path;
            if (failed) return null;
        }
        planned = level.getGameTime();
        wanted = to;
        Path found = super.createPath(targets, regionOffset, offsetUpward, accuracy, FAR);
        failed = found == null || !found.canReach();
        return found;
    }

    /** The game's own steps, with what things really look like. */
    private final class Sense extends WalkNodeEvaluator {
        private final LongOpenHashSet taken = new LongOpenHashSet();
        private long now;

        @Override
        public void prepare(PathNavigationRegion region, Mob walker) {
            super.prepare(region, walker);
            entityWidth = entityDepth = 1; // the rest of it is drawn in where it has to be
            entityHeight = Math.min(entityHeight, 2);
            setCanOpenDoors(Annex.forces(level, walker.blockPosition()));
            now = level.getGameTime();
            snags.values().removeIf(until -> until < now || until > now + 1000);
            taken.clear();
            if (!(prowler instanceof Prowler me) || me.getTarget() == null) return;
            LivingEntity target = me.getTarget();
            for (Prowler other : level.getEntitiesOfClass(Prowler.class, walker.getBoundingBox().inflate(24, 6, 24), me::huntsWith)) {
                Path way = other.getNavigation().getPath();
                if (way == null || other.distanceToSqr(target) > me.distanceToSqr(target)) continue; // whoever is nearer goes the short way
                for (int i = way.getNextNodeIndex(); i < Math.min(way.getNodeCount(), way.getNextNodeIndex() + 24); i++) {
                    BlockPos at = way.getNodePos(i);
                    if (at.closerToCenterThan(target.position(), 5)) break;
                    for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) taken.add(BlockPos.asLong(at.getX() + x, at.getY(), at.getZ() + z));
                }
            }
        }

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            if (prowler.goesRound(context.getBlockState(new BlockPos(x, y - 1, z)))) return PathType.BLOCKED;
            if (!prowler.mayGo(new BlockPos(x, y, z))) return PathType.BLOCKED;
            PathType type = super.getPathType(context, x, y, z);
            if (type == PathType.DOOR_WOOD_CLOSED || type == PathType.DOOR_IRON_CLOSED) return prowler.ignoresDoors() ? PathType.DOOR_OPEN : type;
            if (type != PathType.BLOCKED && type != PathType.OPEN && type != PathType.WALKABLE) return type;
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = context.getBlockState(pos);
            if (state.isAir()) return type;
            VoxelShape shape = state.getCollisionShape(context.level(), pos);
            if (type != PathType.BLOCKED) return inTheWay(shape) ? PathType.BLOCKED : type;
            if (!shape.isEmpty() || !state.getFluidState().isEmpty()) return type;
            // there is something there, but nothing to bump into
            PathType under = context.getPathTypeFromState(x, y - 1, z);
            return under == PathType.OPEN || under == PathType.WATER || under == PathType.LAVA ? PathType.OPEN : PathType.WALKABLE;
        }

        @Override
        public int getNeighbors(Node[] out, Node from) {
            int n = super.getNeighbors(out, from);
            for (int i = 0; i < n; i++) {
                Node node = out[i];
                if (node.costMalus < 0) continue;
                float cost = 0;
                for (Direction side : Direction.Plane.HORIZONTAL)
                    if (getCachedPathType(node.x + side.getStepX(), node.y, node.z + side.getStepZ()) == PathType.BLOCKED) cost = prowler.body(false).getXsize() > 1 ? BESIDE_WALL_WIDE : BESIDE_WALL;
                long at = BlockPos.asLong(node.x, node.y, node.z);
                if (taken.contains(at)) cost += TAKEN;
                if (snags.containsKey(at)) cost += SNAGGED;
                node.costMalus = Math.max(node.costMalus, cost);
            }
            return n;
        }
    }

    private static final VoxelShape CORE = Shapes.box(0.25, 0, 0.25, 0.75, 1, 0.75);

    /** Whether something stands where even a thin body has to go, and is too high to walk over. */
    private static boolean inTheWay(VoxelShape shape) {
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.6 && Shapes.joinIsNotEmpty(shape, CORE, BooleanOp.AND);
    }

    // ------------------------------------------------------------------ going

    @Override
    public void tick() {
        tick++;
        if (hasDelayedRecomputation) recomputePath();
        if (isDone()) {
            held = bash = 0;
            before = mob.position();
            relax();
            return;
        }
        if (canUpdatePath()) {
            pass();
            if (isDone()) return;
            if (door()) return;
        }
        Vec3 to = spot(path.getNextNodeIndex());
        boolean flat = Math.abs(to.y - mob.getY()) < 0.6;
        boolean fits = flat ? clear(mob.position(), to, false) : level.noCollision(mob, prowler.body(false).move(to.subtract(mob.position())).deflate(0.01));
        if (!fits) {
            thin = 8;
            prowler.squeeze(true);
            // round a corner that even its middle would catch on, it goes back to where it can see past it
            if (flat && path.getNextNodeIndex() > 0 && !clear(mob.position(), to, true)) {
                Vec3 back = spot(path.getNextNodeIndex() - 1);
                if (back.subtract(mob.position()).horizontalDistanceSqr() > 0.02 && Math.abs(back.y - mob.getY()) < 0.6 && clear(mob.position(), back, true)) to = back;
            }
        } else relax();
        mob.getMoveControl().setWantedPosition(to.x, to.y, to.z, speedModifier);
        getOn();
    }

    /** Where it stands when it is on that block of its path. */
    private Vec3 spot(int index) {
        BlockPos at = path.getNodePos(index);
        return new Vec3(at.getX() + 0.5, getGroundY(Vec3.atBottomCenterOf(at)), at.getZ() + 0.5);
    }

    /** Goes on to the furthest block of the path that it can get to in a straight line. */
    private void pass() {
        int next = path.getNextNodeIndex(), last = path.getNodeCount() - 1;
        Vec3 here = mob.position();
        while (next <= last) {
            Vec3 at = spot(next);
            if (at.subtract(here).horizontalDistanceSqr() > 0.16 || Math.abs(at.y - here.y) > 1.3) break;
            next++;
        }
        if (next <= last && Math.abs(spot(next).y - here.y) < 0.6)
            for (int far = Math.min(last, next + AHEAD); far > next; far--) {
                boolean plain = true;
                for (int i = next; i <= far && plain; i++) plain = path.getNode(i).y == path.getNode(next).y && path.getNode(i).type != PathType.WALKABLE_DOOR && path.getNode(i).type != PathType.DOOR_OPEN;
                if (plain && clear(here, spot(far), false)) {
                    next = far;
                    break;
                }
            }
        path.setNextNodeIndex(next);
    }

    /** Whether it could walk from one place to another without touching anything, and without falling off. Low things it just steps over. */
    private boolean clear(Vec3 from, Vec3 to, boolean asThin) {
        AABB body = prowler.body(asThin).move(from.subtract(mob.position())).deflate(0.01);
        AABB legs = new AABB(body.minX, body.minY - 0.7, body.minZ, body.maxX, body.minY + 0.1, body.maxZ);
        if (body.getYsize() > 0.75) body = body.setMinY(body.minY + 0.6);
        Vec3 way = to.subtract(from);
        int steps = Math.max(1, Mth.ceil(way.horizontalDistance() / 0.3));
        for (int i = 1; i <= steps; i++) {
            Vec3 by = way.scale(i / (double) steps);
            if (!level.noBlockCollision(mob, body.move(by)) || level.noBlockCollision(mob, legs.move(by))) return false;
        }
        return true;
    }

    /** Back to its full size as soon as there is room for it. */
    private void relax() {
        if (thin > 0) thin--;
        else if (prowler.squeezed() && level.noCollision(mob, prowler.body(false).deflate(0.01))) prowler.squeeze(false);
    }

    /** Up against a shut door that it means to go through: twice against it with all its weight, and it is open. */
    private boolean door() {
        for (int i = path.getNextNodeIndex(); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 2); i++) {
            BlockPos at = path.getNodePos(i);
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof DoorBlock door) || state.getValue(DoorBlock.OPEN) || prowler.ignoresDoors() || !Annex.forces(level, at)) continue;
            if (Vec3.atBottomCenterOf(at).subtract(mob.position()).horizontalDistance() > 1.3 + mob.getBbWidth() / 2) continue;
            held = 0;
            mob.getLookControl().setLookAt(Vec3.atCenterOf(at));
            if (bash % 8 == 2) level.playSound(null, at, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, mob.getSoundSource(), 1.1f, 0.6f + mob.getRandom().nextFloat() * 0.15f);
            if (++bash < BASH) return true;
            bash = 0;
            door.setOpen(mob, level, state, at, true);
            return false;
        }
        bash = 0;
        return false;
    }

    /** Looks twice a second whether it is getting anywhere. */
    private void getOn() {
        if (tick % 10 != 0) return;
        double moved = mob.position().subtract(before).horizontalDistance();
        before = mob.position();
        if (moved > 0.4 || mob.isPassenger() || speedModifier <= 0) {
            held = 0;
            return;
        }
        held++;
        thin = 20;
        prowler.squeeze(true);
        if (held < 2) return;
        // not this way, then
        long until = level.getGameTime() + 160;
        for (int i = path.getNextNodeIndex(); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 2); i++) snags.put(path.getNodePos(i).asLong(), until);
        if (held % 2 == 0 && mob.onGround()) mob.getJumpControl().jump();
        path = null;
        planned = -1000;
    }
}
