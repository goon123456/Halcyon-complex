package com.halcyon.graft;

import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModItems;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;

/**
 * What the bosses leave of themselves, and what it is good for in somebody else. Each does something when its owner wants it to, and something
 * all the time that nobody wants. What they do is in {@link Grafts}, and how they look in client/GraftRenderer.java.
 */
public enum Graft {
    NONE(0, null),
    /** Of the Long Man: a third arm, folded on the back. Takes hold of things a long way off. Their hands are not only theirs any more, so they shake. */
    LONG_ARM(16, ModEntities.LONG_MAN),
    /** Of the Paunch: spits what it is full of. Everything can smell it. */
    BILE_SAC(46, ModEntities.PAUNCH),
    /** Of the Frost: breathe out, and it freezes. There is less in them to run with, and they cannot stand fire. */
    FROST_LUNGS(150, ModEntities.FROST),
    /** Of the Cast: some of every blow stops in it, and nearly all of it when they stand and take it. It weighs what it weighs. */
    LIVING_IRON(420, ModEntities.CAST),
    /** Of the Brood Mother: something small comes out of it that everything goes to look at. It grows out of whoever wears it. */
    BROOD_POUCH(260, ModEntities.BROOD_MOTHER),
    /** Of the Surgeon: four small hands that sew up whoever is in front of them, or the one they grow on. Nothing heals by itself around them. */
    SEWING_HANDS(900, ModEntities.SURGEON),
    /** Of the Ward: somebody. They tear loose, crawl to the nearest thing and hold on to its legs. Until then they moan, and another has to grow. */
    SEWN_PATIENT(700, ModEntities.WARD),
    /** Of the Molt: step out of it, whatever has hold of it, and it stays standing there for something else to find. What is under it is raw. */
    SHED_SKIN(1200, ModEntities.MOLT),
    /** Of the Litter: it bites whatever is in front. It growls at what comes near, whoever is hiding, and somebody has to feed it. */
    HOUND_HEAD(34, ModEntities.LITTER);

    public static final Codec<Graft> CODEC = Codec.STRING.xmap(Graft::of, Graft::id);
    public static final StreamCodec<ByteBuf, Graft> STREAM = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Graft::ordinal);

    /** Ticks until it can be done again. */
    public final int rest;
    @Nullable private final Supplier<? extends EntityType<?>> from;

    Graft(int rest, @Nullable Supplier<? extends EntityType<?>> from) {
        this.rest = rest;
        this.from = from;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Graft of(String id) {
        for (Graft g : values()) if (g.id().equals(id)) return g;
        return NONE;
    }

    /** What this one leaves when it dies. */
    public static Graft of(EntityType<?> boss) {
        for (Graft g : values()) if (g.from != null && g.from.get() == boss) return g;
        return NONE;
    }

    public ItemStack item() {
        return this == NONE ? ItemStack.EMPTY : new ItemStack(ModItems.GRAFTS.get(this).get());
    }

    public static Graft of(ItemStack stack) {
        return stack.getItem() instanceof GraftItem item ? item.kind : NONE;
    }
}
