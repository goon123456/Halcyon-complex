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

    private ModAttachments() {}
}
