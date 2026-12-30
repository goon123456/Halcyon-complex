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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The timed prompts of a fight. A creature asks, the player's screen shows it, and the creature is told how it went.
 * The server decides; the client only says which key was pressed and how long the prompt had been up by then.
 * A player has one prompt at a time. One that is replaced or called off never answers, so nothing may wait for it.
 */
public final class Prompts {
    /** PRESS: before the time runs out. TIMING: when the hand is in the marked part. MASH: over and over. */
    public enum Kind { PRESS, TIMING, MASH }

    public enum Action { LEFT, RIGHT, FORWARD, BACK, JUMP, SNEAK, ATTACK, USE }

    public enum Outcome { GONE, GOOD, BAD }

    /** Presses this soon were meant for something else. */
    private static final int REFLEX = 4;

    private static final class Open {
        final int id = ++lastId;
        Entity owner;
        Kind kind;
        Action action;
        int ticks, asked;
        float from, to = 1;
        boolean strict;
        BooleanConsumer done = ok -> {};
        Runnable push = () -> {};
        @Nullable Supplier<Float> loose;
        float shown;
        int lastPush;
    }

    private static final Map<ServerPlayer, Open> OPEN = new WeakHashMap<>();
    private static int lastId;

    private Prompts() {}

    public static <E extends Enum<E>> StreamCodec<ByteBuf, E> codec(E[] values) {
        return ByteBufCodecs.VAR_INT.map(i -> values[Mth.clamp(i, 0, values.length - 1)], Enum::ordinal);
    }

    private static int lag(ServerPlayer player) {
        return Math.min(8, player.connection.latency() / 50);
    }

    /** How long someone gets for something that takes this many ticks on normal difficulty with a good connection. */
    public static int window(LivingEntity who, int ticks) {
        float scale = switch (who.level().getDifficulty()) {
            case PEACEFUL, EASY -> 1.35f;
            case NORMAL -> 1f;
            case HARD -> 0.85f;
        };
        return Math.round(ticks * scale * Config.REACTION_TIME.get().floatValue()) + (who instanceof ServerPlayer p ? lag(p) : 0);
    }

    /** Whether someone can be asked something without taking another prompt away from them. */
    public static boolean free(LivingEntity who) {
        return who instanceof ServerPlayer player && !OPEN.containsKey(player);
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

    private static void open(ServerPlayer player, Entity owner, Open o, Action action, int ticks, String caption) {
        o.owner = owner;
        o.action = action;
        o.ticks = ticks;
        o.asked = player.tickCount;
        OPEN.put(player, o);
        PacketDistributor.sendToPlayer(player, new PromptPayload(o.id, new PromptPayload.Look(o.kind, action, caption), ticks, o.from, o.to));
    }

    /** Takes back whatever this creature is asking of anyone. */
    public static void cancel(Entity owner) {
        end(owner, Outcome.GONE);
    }

    /** Takes back what this creature is asking of one of them. */
    public static void cancel(Entity owner, ServerPlayer player) {
        Open o = OPEN.get(player);
        if (o == null || o.owner != owner) return;
        OPEN.remove(player);
        PacketDistributor.sendToPlayer(player, new PromptEndPayload(o.id, Outcome.GONE));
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
            OPEN.remove(player);
            boolean free = o.loose != null && o.loose.get() >= 0.99f; // it let go because it had to
            PacketDistributor.sendToPlayer(player, new PromptEndPayload(o.id, free ? Outcome.GOOD : outcome));
        }
    }

    private static void finish(ServerPlayer player, Open o, boolean ok) {
        OPEN.remove(player);
        PacketDistributor.sendToPlayer(player, new PromptEndPayload(o.id, ok ? Outcome.GOOD : Outcome.BAD));
        o.done.accept(ok);
    }

    public static void onPress(PressPayload press, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isAlive()) return;
            Open o = OPEN.get(player);
            if (o == null || o.id != press.id() || !Float.isFinite(press.age())) return;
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
        if (!player.isAlive() || o.owner.isRemoved() || o.owner instanceof LivingEntity l && !l.isAlive()) {
            OPEN.remove(player);
            PacketDistributor.sendToPlayer(player, new PromptEndPayload(o.id, Outcome.GONE));
        } else if (o.loose != null) {
            float loose = Mth.clamp(o.loose.get(), 0, 1);
            if (Math.abs(loose - o.shown) < 0.01f) return;
            o.shown = loose;
            PacketDistributor.sendToPlayer(player, new GripPayload(loose));
        } else if (player.tickCount - o.asked > o.ticks + 3 + lag(player)) finish(player, o, false);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) OPEN.remove(player);
    }
}
