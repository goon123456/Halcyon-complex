package com.halcyon.compat;

import de.maxhenkel.corpse.entities.CorpseEntity;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * With the Corpse mod installed, someone who dies leaves a body of its own with all of their things in it. Where one of ours lies
 * there already, theirs goes under it, unseen, and still opens with a click: one body, and the things are in it. Nothing in here
 * ever touches the things themselves, and if ours goes away for any reason, theirs is seen again.
 * Without that mod every one of these does nothing. Only {@link Theirs} may refer to its classes.
 */
public final class Corpses {
    private static final boolean THERE = ModList.get().isLoaded("corpse");

    private Corpses() {}

    public static void register(IEventBus bus) {
        if (THERE) bus.addListener(Theirs::onTick);
    }

    /** What someone who has just died here left behind, or null. */
    @Nullable
    public static UUID of(Entity who) {
        return THERE && who.level() instanceof ServerLevel level ? Theirs.of(level, who) : null;
    }

    /**
     * Call this every tick for as long as our body is to be seen instead. at is where the middle of it lies, or null to leave it
     * where it is, and yaw the way it lies. False once there is nothing left to stand in for.
     */
    public static boolean cover(@Nullable UUID corpse, Entity body, @Nullable Vec3 at, float yaw) {
        return corpse != null && THERE && body.level() instanceof ServerLevel level && Theirs.cover(level, corpse, body, at, yaw);
    }

    /** Has lain there for so long that there are only bones left. */
    public static boolean bones(@Nullable UUID corpse, Entity body) {
        return corpse != null && THERE && body.level() instanceof ServerLevel level && Theirs.bones(level, corpse);
    }

    /** As if they had clicked on the other one. */
    public static InteractionResult open(@Nullable UUID corpse, Entity body, Player player, InteractionHand hand) {
        return corpse != null && THERE && body.level() instanceof ServerLevel level ? Theirs.open(level, corpse, player, hand) : InteractionResult.PASS;
    }

    /** On the client: whether one of ours lies there instead. */
    public static boolean hidden(Entity e) {
        return THERE && e.isInvisible() && Theirs.is(e);
    }

    private static final class Theirs {
        private static final String COVERED = "halcyon:covered";
        /** How long theirs waits for ours, for when only one of them has been loaded yet. */
        private static final int PATIENCE = 20;

        @Nullable
        static UUID of(ServerLevel level, Entity who) {
            CorpseEntity found = null;
            for (CorpseEntity c : level.getEntitiesOfClass(CorpseEntity.class, who.getBoundingBox().inflate(8)))
                if (c.tickCount < 20 && c.getCorpseUUID().filter(who.getUUID()::equals).isPresent() && (found == null || c.getId() > found.getId())) found = c;
            return found == null ? null : found.getUUID();
        }

        static boolean cover(ServerLevel level, UUID corpse, Entity body, @Nullable Vec3 at, float yaw) {
            if (!(level.getEntity(corpse) instanceof CorpseEntity c) || c.isRemoved()) return false;
            if (body.isInLava() || body.getY() < level.getMinBuildHeight()) return false; // theirs floats and ours does not
            c.getPersistentData().putLong(COVERED, level.getGameTime());
            c.setInvisible(true);
            c.setNoGravity(true);
            if (at != null && (c.position().distanceToSqr(at) > 1e-4 || Math.abs(c.getYRot() - yaw) > 0.1f)) {
                c.setDeltaMovement(Vec3.ZERO);
                c.setYRot(yaw);
                c.setPos(at);
            }
            return true;
        }

        static boolean bones(ServerLevel level, UUID corpse) {
            return level.getEntity(corpse) instanceof CorpseEntity c && c.isSkeleton();
        }

        static boolean is(Entity e) {
            return e instanceof CorpseEntity;
        }

        static InteractionResult open(ServerLevel level, UUID corpse, Player player, InteractionHand hand) {
            return level.getEntity(corpse) instanceof CorpseEntity c ? c.interact(player, hand) : InteractionResult.PASS;
        }

        static void onTick(EntityTickEvent.Post event) {
            if (!(event.getEntity() instanceof CorpseEntity c) || c.level().isClientSide || !c.getPersistentData().contains(COVERED)) return;
            long since = c.level().getGameTime() - c.getPersistentData().getLong(COVERED);
            if (since >= 0 && since <= PATIENCE || c.tickCount <= PATIENCE) return;
            c.getPersistentData().remove(COVERED);
            c.setInvisible(false);
            c.setNoGravity(false);
        }
    }
}
