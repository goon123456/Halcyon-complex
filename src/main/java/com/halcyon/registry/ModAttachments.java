package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Halcyon.MODID);

    /** How far the lacquer has spread through a player, 0 to 1. Saved with the player, gone after death. */
    public static final Supplier<AttachmentType<Float>> INFECTION = ATTACHMENTS.register("infection",
            () -> AttachmentType.builder(() -> 0f).serialize(Codec.FLOAT).build());

    /** Until when somebody is pushing their way into a duct, in game time. */
    public static final Supplier<AttachmentType<Long>> PUSHING_IN = ATTACHMENTS.register("pushing_in", () -> AttachmentType.builder(() -> 0L).build());

    /** Whether a flashlight they carry is on. Everyone near is told. */
    public static final Supplier<AttachmentType<Boolean>> SHINING = ATTACHMENTS.register("shining",
            () -> AttachmentType.builder(() -> false).sync(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());

    /** When the rat under somebody's skin comes out again, in game time. 0 for no rat. */
    public static final Supplier<AttachmentType<Long>> RAT_OUT = ATTACHMENTS.register("rat_out",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());

    /** When the eggs in somebody hatch, in game time. 0 for none. See hunt/Clutch.java. */
    public static final Supplier<AttachmentType<Long>> EGGS = ATTACHMENTS.register("eggs",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());

    /** Which fit somebody is having, in the lowest three bits, and above them the game time at which it began. See infection/Fits.java. */
    public static final Supplier<AttachmentType<Long>> FIT = ATTACHMENTS.register("fit",
            () -> AttachmentType.builder(() -> 0L).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());

    /** Whether their voice goes out over the radio. Only they are told: it opens their microphone. */
    public static final Supplier<AttachmentType<Boolean>> ON_AIR = ATTACHMENTS.register("on_air",
            () -> AttachmentType.builder(() -> false).sync((holder, to) -> holder == to, net.minecraft.network.codec.ByteBufCodecs.BOOL).build());

    /** Whether the Surgeon has their other arm. Everyone near is told. Saved with the player, and not kept when they die. See limb/Arms.java. */
    public static final Supplier<AttachmentType<Boolean>> ARM_LOST = ATTACHMENTS.register("arm_lost",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).sync(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());
    /** Which arms and legs somebody has, and whose they are. Everyone near is told. Not kept when they die. See limb/Body.java. */
    public static final Supplier<AttachmentType<com.halcyon.limb.Body>> BODY = ATTACHMENTS.register("body",
            () -> AttachmentType.builder(() -> com.halcyon.limb.Body.WHOLE).serialize(com.halcyon.limb.Body.CODEC).sync(com.halcyon.limb.Body.STREAM).build());
    /** What the Quartermaster owes somebody for scrap. Their own, and dying does not lose it. */
    public static final Supplier<AttachmentType<Integer>> POINTS = ATTACHMENTS.register("points",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    /** Ticks of blood left in somebody who is down, and 0 for everybody else. Everyone near is told. See hunt/Down.java. */
    public static final Supplier<AttachmentType<Integer>> BLEEDING = ATTACHMENTS.register("bleeding",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    /** The id of the entity/Fallen.java that somebody has hold of, or 0. */
    public static final Supplier<AttachmentType<Integer>> HOLDING = ATTACHMENTS.register("holding",
            () -> AttachmentType.builder(() -> 0).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    /** Which piece of a boss is sewn into somebody. Everyone near can see it. It stays with their body when they die. See graft/Grafts.java. */
    public static final Supplier<AttachmentType<com.halcyon.graft.Graft>> GRAFT = ATTACHMENTS.register("graft",
            () -> AttachmentType.builder(() -> com.halcyon.graft.Graft.NONE).serialize(com.halcyon.graft.Graft.CODEC).sync(com.halcyon.graft.Graft.STREAM).build());
    /** The last thing it did. */
    public static final Supplier<AttachmentType<com.halcyon.graft.Grafts.Use>> GRAFT_USE = ATTACHMENTS.register("graft_use",
            () -> AttachmentType.builder(() -> com.halcyon.graft.Grafts.Use.NEVER).sync(com.halcyon.graft.Grafts.Use.STREAM).build());

    /** Ticks until what is locked round somebody's head springs open. 0 for nobody, and under 0 when it has. Everyone near is told. See facility/Trials.java. */
    public static final Supplier<AttachmentType<Integer>> JAW_TRAP = ATTACHMENTS.register("jaw_trap",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    /** The lower block of the stand whose needle is in somebody's arm. Everyone near is told. See infection/Drip.java. */
    public static final Supplier<AttachmentType<Long>> DRIP = ATTACHMENTS.register("drip",
            () -> AttachmentType.builder(() -> com.halcyon.infection.Drip.NONE).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());

    private ModAttachments() {}
}
