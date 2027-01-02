package com.halcyon.limb;

import com.halcyon.Halcyon;
import com.halcyon.registry.ModAttachments;
import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.EnumMap;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Which arms and legs somebody has. What is in the map is not as it was: empty for nothing there, or whose it is that has been sewn on instead.
 * ModAttachments.ARM_LOST goes with it, and says whether one of the arms is no use. The hand that is left is then the one that they use.
 */
public record Body(Map<Limb, Slot> slots) {
    /** What is in a place that has not got its own: nothing, or somebody else's. */
    public record Slot(@Nullable Arms.Owner other) {}

    public static final Body WHOLE = new Body(Map.of());
    public static final Codec<Body> CODEC = CompoundTag.CODEC.xmap(Body::load, Body::save);
    public static final StreamCodec<io.netty.buffer.ByteBuf, Body> STREAM = ByteBufCodecs.COMPOUND_TAG.map(Body::load, Body::save);
    private static final ResourceLocation LIMPS = Halcyon.id("limps"), CLIMBS = Halcyon.id("climbs");

    private static Body load(CompoundTag tag) {
        Map<Limb, Slot> slots = new EnumMap<>(Limb.class);
        for (Limb l : Limb.values()) if (tag.contains(l.part)) {
            CompoundTag in = tag.getCompound(l.part);
            slots.put(l, new Slot(in.hasUUID("Id") ? Arms.Owner.load(in) : null));
        }
        return slots.isEmpty() ? WHOLE : new Body(slots);
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        slots.forEach((l, s) -> tag.put(l.part, s.other == null ? new CompoundTag() : s.other.save()));
        return tag;
    }

    public static Body of(@Nullable LivingEntity who) {
        return who instanceof Player p ? p.getData(ModAttachments.BODY) : WHOLE;
    }

    /** Nothing is there. */
    public boolean gone(Limb l) {
        Slot s = slots.get(l);
        return s != null && s.other == null;
    }

    /** Whose is there, if it is not their own. */
    @Nullable
    public Arms.Owner other(Limb l) {
        Slot s = slots.get(l);
        return s == null ? null : s.other;
    }

    /** An arm where an arm should be. Whose does not matter. */
    public boolean works(Limb l) {
        Slot s = slots.get(l);
        return s == null || s.other != null && s.other.leg() == l.leg();
    }

    /** They have nothing to stand on. */
    public static boolean crawls(Player p) {
        Body b = of(p);
        return b != WHOLE && b.gone(Limb.LEG_L) && b.gone(Limb.LEG_R) && !p.isPassenger() && !p.isSleeping() && !p.getAbilities().flying && !p.isSpectator();
    }

    /** They hop, or worse. */
    public static boolean limps(Player p) {
        Body b = of(p);
        return b != WHOLE && (b.gone(Limb.LEG_L) || b.gone(Limb.LEG_R));
    }

    // ------------------------------------------------------------------ off, and on

    /** Off it comes, whosever it was. Null if there was nothing. */
    public static Arms.Owner take(Player p, Limb l) {
        Body b = of(p);
        Arms.Owner was = b.gone(l) ? null : b.other(l);
        if (was == null) was = new Arms.Owner(p.getUUID(), p.getGameProfile().getName(), l.right(), l.leg());
        set(p, l, new Slot(null));
        return was;
    }

    /** On it goes, whosever it is, and whether it belongs there or not. */
    public static void sew(Player p, Limb l, Arms.Owner what) {
        set(p, l, what.id().equals(p.getUUID()) && Limb.of(what) == l ? null : new Slot(what));
    }

    public static void heal(Player p, Limb l) {
        set(p, l, null);
    }

    private static void set(Player p, Limb l, @Nullable Slot slot) {
        Map<Limb, Slot> slots = new EnumMap<>(Limb.class);
        slots.putAll(of(p).slots);
        if (slot == null) slots.remove(l);
        else slots.put(l, slot);
        p.setData(ModAttachments.BODY, slots.isEmpty() ? WHOLE : new Body(slots));
        settle(p);
    }

    /** Which hand they use now, and how fast they get about. */
    private static void settle(Player p) {
        Body b = of(p);
        boolean left = b.works(Limb.ARM_L), right = b.works(Limb.ARM_R);
        if (p.getData(ModAttachments.ARM_LOST) != !(left && right)) p.setData(ModAttachments.ARM_LOST, !(left && right));
        if (!left || !right) Arms.empty(p);
        hand(p, b);
        double slow = 0;
        int none = 0;
        for (Limb l : new Limb[] {Limb.LEG_L, Limb.LEG_R}) {
            if (b.gone(l)) none++;
            else if (!b.works(l)) slow += 0.15;
        }
        if (none == 1) slow += 0.40; // with none left they crawl, which is slow enough
        modify(p, Attributes.MOVEMENT_SPEED, LIMPS, -slow, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modify(p, Attributes.STEP_HEIGHT, CLIMBS, none == 2 ? 0.5 : 0, AttributeModifier.Operation.ADD_VALUE); // or they would never get up a stair
    }

    private static void hand(Player p, Body b) {
        boolean left = b.works(Limb.ARM_L), right = b.works(Limb.ARM_R);
        HumanoidArm own = p instanceof ServerPlayer s && s.clientInformation() != null ? s.clientInformation().mainHand() : HumanoidArm.RIGHT, use = left == right ? own : left ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        if (p.getMainArm() != use) p.setMainArm(use);
    }

    private static void modify(Player p, Holder<Attribute> what, ResourceLocation id, double by, AttributeModifier.Operation how) {
        AttributeInstance a = p.getAttribute(what);
        if (a == null) return;
        a.removeModifier(id);
        if (by != 0) a.addTransientModifier(new AttributeModifier(id, by, how));
    }

    /** Their game says again and again which hand they like best, and what slows them is not saved. */
    static void tick(ServerPlayer p) {
        Body b = of(p);
        if (b == WHOLE && p.getData(ModAttachments.ARM_LOST)) { // from before there was more than one to lose
            take(p, Limb.arm(Arms.side(p) == HumanoidArm.RIGHT));
            return;
        }
        if (b.slots.isEmpty()) return;
        if (p.tickCount % 20 == 1) settle(p);
        else hand(p, b);
        if (p.isSprinting() && limps(p)) p.setSprinting(false);
    }
}
