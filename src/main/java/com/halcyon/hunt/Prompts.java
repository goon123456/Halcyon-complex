package com.halcyon.hunt;

import com.halcyon.Config;
import com.halcyon.network.GripPayload;
import com.halcyon.network.PressPayload;
import com.halcyon.network.PromptEndPayload;
import com.halcyon.network.PromptPayload;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The timed prompts of a fight. A creature asks, the player's screen shows it, and the creature is told how it went.
 * The server decides; the client only says which key was pressed and how long the prompt had been up by then.
 * A player has one prompt at a time. One that is replaced or called off never answers, so nothing may wait for it.
 *
 * Whoever is asked to press something in time cannot walk, jump or fight until it is decided, so nobody gets out of one by ignoring it.
 * After a mistake that lasts until the blow would land. So ask as late as window() allows and let the blow land when the time is up, and
 * do not start on somebody who is frozen() already. While it lasts no other creature can hurt them, and another creature that asks
 * straight afterwards gets its prompt but not the freeze, so that a crowd cannot hold anyone still for good.
 */
public final class Prompts {
    /** PRESS: before the time runs out. TIMING: when the hand is in the marked part. MASH: over and over. HOLD: keep it down; whoever asks sees to that by themselves. */
    public enum Kind { PRESS, TIMING, MASH, HOLD }

    public enum Action { LEFT, RIGHT, FORWARD, BACK, JUMP, SNEAK, ATTACK, USE }

    public enum Outcome { GONE, GOOD, BAD }

    /** Presses this soon were meant for something else. */
    private static final int REFLEX = 4;
    /** Prompts leave this much of the time creatures ask for, but going faster than QUICKEST is not fair on anyone. */
    private static final float HASTE = 0.75f;
    private static final int QUICKEST = 13;
    /** Ticks somebody is stuck after a mistake, past the end of the prompt, and ticks before a different creature can freeze them. */
    private static final int STUCK = 6, RESPITE = 25;

    private static final class Open {
        final int id = ++lastId;
        Entity owner;
        Kind kind;
        Action action;
        int ticks, asked;
        float from, to = 1;
        boolean strict, freeze;
        BooleanConsumer done = ok -> {};
        Runnable push = () -> {};
        @Nullable Supplier<Float> loose;
        float shown;
        int lastPush;
    }

    /** Who is being kept still, for whom, and until when. It stays here afterwards, to know how long ago that was. */
    private record Frozen(int owner, int from, int until) {}

    private static final Map<ServerPlayer, Open> OPEN = new WeakHashMap<>();
    private static final Map<ServerPlayer, Frozen> FROZEN = new WeakHashMap<>();
    private static int lastId;

    private Prompts() {}

    public static <E extends Enum<E>> StreamCodec<ByteBuf, E> codec(E[] values) {
        return ByteBufCodecs.VAR_INT.map(i -> values[Mth.clamp(i, 0, values.length - 1)], Enum::ordinal);
    }

    private static int lag(ServerPlayer player) {
        return Math.min(8, player.connection.latency() / 50);
    }

    /** How long someone gets for a prompt of this many ticks. It comes out shorter: see HASTE. */
    public static int window(LivingEntity who, int ticks) {
        return unhurried(who, Math.max(Math.round(ticks * HASTE), Math.min(ticks, QUICKEST)));
    }

    /** The same without the hurry: for pressing over and over, and for a prompt that comes in the middle of that and wants another key. */
    public static int unhurried(LivingEntity who, int ticks) {
        float scale = switch (who.level().getDifficulty()) {
            case PEACEFUL, EASY -> 1.35f;
            case NORMAL -> 1f;
            case HARD -> 0.85f;
        };
        return Math.round(ticks * scale * Config.REACTION_TIME.get().floatValue()) + (who instanceof ServerPlayer p ? lag(p) : 0);
    }

    /** Whether someone can be asked something without taking another prompt away from them. */
    public static boolean free(LivingEntity who) {
        return who instanceof ServerPlayer player && !OPEN.containsKey(player) && !com.halcyon.entity.Showing.has(player);
    }

    /** Whether someone is being kept still by a prompt. Leave them alone until they are not. */
    public static boolean frozen(LivingEntity who) {
        return who instanceof ServerPlayer player && FROZEN.get(player) instanceof Frozen f && player.tickCount >= f.from && player.tickCount < f.until;
    }

    /** Whom somebody is being kept still for. */
    @Nullable
    public static Entity keeper(ServerPlayer player) {
        return FROZEN.get(player) instanceof Frozen f ? player.level().getEntity(f.owner) : null;
    }

    private static void freeze(ServerPlayer player, Open o) {
        Frozen last = FROZEN.get(player);
        o.freeze = last == null || last.owner == o.owner.getId() || player.tickCount < last.from || player.tickCount >= last.until + RESPITE;
        if (o.freeze) FROZEN.put(player, new Frozen(o.owner.getId(), player.tickCount, o.kind == Kind.MASH ? Integer.MAX_VALUE - RESPITE : player.tickCount + o.ticks + STUCK + lag(player)));
    }

    /** Lets them move again, now or in this many ticks. */
    private static void thaw(ServerPlayer player, Open o, int in) {
        if (o.freeze) FROZEN.computeIfPresent(player, (p, f) -> new Frozen(f.owner, f.from, p.tickCount + in));
    }

    /** Whether nothing has hold of a player or is about to. */
    public static boolean calm(ServerPlayer player) {
        return !OPEN.containsKey(player);
    }

    /** Press the key before the time is up. If strict, any other key is wrong. */
    public static void press(LivingEntity who, Entity owner, Action action, int ticks, boolean strict, String caption, BooleanConsumer done) {
        if (!(who instanceof ServerPlayer player)) return;
        Open o = new Open();
        o.kind = Kind.PRESS;
        o.strict = strict;
        o.done = done;
        open(player, owner, o, action, ticks, caption);
    }

    /** Press the key while the hand is between from and to, given as parts of the whole time. */
    public static void timing(LivingEntity who, Entity owner, Action action, int ticks, float from, float to, String caption, BooleanConsumer done) {
        if (!(who instanceof ServerPlayer player)) return;
        Open o = new Open();
        o.kind = Kind.TIMING;
        o.from = from;
        o.to = to;
        o.done = done;
        open(player, owner, o, action, ticks, caption);
    }

    /** Press the key again and again. It lasts until the owner calls it off; loose says how far along the player is. */
    public static void mash(LivingEntity who, Entity owner, Action action, String caption, Supplier<Float> loose, Runnable push) {
        if (!(who instanceof ServerPlayer player)) return;
        Open o = new Open();
        o.kind = Kind.MASH;
        o.loose = loose;
        o.push = push;
        open(player, owner, o, action, 0, caption);
    }

    /** Keep the key down until the owner calls it off. through says how much of that is over. It keeps nobody still. */
    public static void hold(LivingEntity who, Entity owner, Action action, String caption, Supplier<Float> through) {
        if (!(who instanceof ServerPlayer player)) return;
        Open o = new Open();
        o.kind = Kind.HOLD;
        o.loose = through;
        open(player, owner, o, action, 0, caption);
    }

    /** For something that clings to them without holding them: they stand still for it. The owner has to end it, and soon. */
    public static void mashFrozen(LivingEntity who, Entity owner, Action action, String caption, Supplier<Float> loose, Runnable push) {
        if (!(who instanceof ServerPlayer player)) return;
        Open o = new Open();
        o.kind = Kind.MASH;
        o.freeze = true;
        o.loose = loose;
        o.push = push;
        open(player, owner, o, action, 0, caption);
    }

    private static void open(ServerPlayer player, Entity owner, Open o, Action action, int ticks, String caption) {
        o.owner = owner;
        o.action = action;
        o.ticks = ticks;
        o.asked = player.tickCount;
        Open before = OPEN.put(player, o);
        if (before != null) thaw(player, before, 0);
        if (o.kind != Kind.MASH && o.kind != Kind.HOLD || o.freeze) freeze(player, o);
        PacketDistributor.sendToPlayer(player, new PromptPayload(o.id, new PromptPayload.Look(o.kind, action, caption), ticks, o.from, o.to, o.freeze));
    }

    /** Takes back whatever this creature is asking of anyone. */
    public static void cancel(Entity owner) {
        end(owner, Outcome.GONE);
    }

    /** Takes back what this creature is asking of one of them. */
    public static void cancel(Entity owner, ServerPlayer player) {
        Open o = OPEN.get(player);
        if (o == null || o.owner != owner) return;
        close(player, o, Outcome.GONE, 0);
    }

    /** Out of whatever has hold of them, as if they had fought it long enough. False if it is not something that can be fought. */
    public static boolean slip(ServerPlayer player) {
        Open o = OPEN.get(player);
        if (o == null || o.kind != Kind.MASH || o.loose == null) return false;
        for (int i = 0; i < 60 && OPEN.get(player) == o && o.loose.get() < 1; i++) o.push.run();
        return true;
    }

    /** For checks: a second player who is not really there presses what they are asked to. */
    public static void push(ServerPlayer player) {
        Open o = OPEN.get(player);
        if (o != null && o.kind == Kind.MASH) o.push.run();
    }

    /** Too late: what it was about has just happened. */
    public static void miss(Entity owner) {
        end(owner, Outcome.BAD);
    }

    private static void end(Entity owner, Outcome outcome) {
        for (ServerPlayer player : List.copyOf(OPEN.keySet())) {
            Open o = OPEN.get(player);
            if (o == null || o.owner != owner) continue;
            boolean free = o.loose != null && o.loose.get() >= 0.99f; // it let go because it had to
            close(player, o, free ? Outcome.GOOD : outcome, 0);
        }
    }

    private static void finish(ServerPlayer player, Open o, boolean ok) {
        close(player, o, ok ? Outcome.GOOD : Outcome.BAD, ok ? 0 : Math.max(0, o.asked + o.ticks + STUCK - player.tickCount));
        o.done.accept(ok);
    }

    private static void close(ServerPlayer player, Open o, Outcome outcome, int stuck) {
        OPEN.remove(player);
        thaw(player, o, stuck);
        PacketDistributor.sendToPlayer(player, new PromptEndPayload(o.id, outcome, o.freeze ? stuck : 0));
    }

    /** One thing at a time: while they are kept still for one creature, the others cannot hurt them. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !frozen(player) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (event.getSource().getEntity() instanceof LivingEntity by && !(by instanceof Player) && by.getId() != FROZEN.get(player).owner && by != player.getVehicle()) event.setCanceled(true);
    }

    public static void onPress(PressPayload press, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isAlive()) return;
            Open o = OPEN.get(player);
            if (o == null || o.id != press.id() || !Float.isFinite(press.age()) || o.kind == Kind.HOLD) return;
            if (o.kind == Kind.MASH) {
                if (press.action() != o.action || o.lastPush + 2 > player.tickCount) return;
                o.lastPush = Math.max(o.lastPush + 2, player.tickCount - 8); // a few late ones may arrive together
                o.push.run();
                return;
            }
            // Its own clock is believed only as far as the connection explains.
            int elapsed = player.tickCount - o.asked;
            float age = Mth.clamp(press.age(), elapsed - 3 - lag(player), elapsed + 1);
            if (press.action() != o.action) {
                if (o.strict && age >= REFLEX) finish(player, o, false);
                return;
            }
            if (o.kind == Kind.PRESS) finish(player, o, age <= o.ticks + 1);
            else if (age >= REFLEX) finish(player, o, age >= o.from * o.ticks - 0.5f && age <= o.to * o.ticks + 0.5f);
        });
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Open o = OPEN.get(player);
        if (o == null) return;
        if (!player.isAlive() || o.owner.isRemoved() || o.owner.level() != player.level() || o.owner instanceof LivingEntity l && !l.isAlive()) {
            close(player, o, Outcome.GONE, 0);
        } else if (o.loose != null) {
            float loose = Mth.clamp(o.loose.get(), 0, 1);
            if (Math.abs(loose - o.shown) < 0.01f) return;
            o.shown = loose;
            PacketDistributor.sendToPlayer(player, new GripPayload(loose));
        } else if (player.tickCount - o.asked > o.ticks + 3 + lag(player)) finish(player, o, false);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            OPEN.remove(player);
            FROZEN.remove(player);
        }
    }
}
