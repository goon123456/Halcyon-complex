package com.halcyon.client;

import com.halcyon.Halcyon;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

/**
 * PackEngine, which Fracture Point is made with, puts the sleeves of what you wear on your own hands. Every arm of theirs that is drawn here
 * in place of those hands asks for the same. Without it the game shows bare hands, and so do we.
 */
final class Sleeves {
    private static MethodHandle draw, hides, hidden;

    static {
        if (ModList.get().isLoaded("packengine")) try {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            Class<?> sleeves = Class.forName("com.raiiiden.packengine.client.hands.ArmorSleeves");
            MethodHandle d = lookup.findStatic(sleeves, "draw", MethodType.methodType(void.class, PoseStack.class, MultiBufferSource.class, AbstractClientPlayer.class, boolean.class, int.class));
            hides = lookup.findStatic(sleeves, "hidesSkinSleeve", MethodType.methodType(boolean.class, AbstractClientPlayer.class));
            hidden = lookup.findStatic(Class.forName("com.raiiiden.packengine.client.armor.SkinLayers"), "hidden", MethodType.methodType(Set.class, Player.class));
            draw = d;
        } catch (ReflectiveOperationException | LinkageError e) {
            Halcyon.LOGGER.warn("PackEngine's sleeves are not where they were, so our own arms go without", e);
        }
    }

    private Sleeves() {}

    /** The stack is at the joint of that arm, as the game's own arm hangs from it. */
    static void draw(PoseStack stack, MultiBufferSource buffers, AbstractClientPlayer who, boolean right, int light) {
        if (draw == null) return;
        stack.pushPose();
        try {
            draw.invokeExact(stack, buffers, who, !right, light);
        } catch (Throwable e) {
            failed(e);
        }
        stack.popPose();
    }

    /** Whether the sleeve of their skin would come through what is over it. */
    static boolean over(AbstractClientPlayer who) {
        if (draw == null) return false;
        try {
            return (boolean) hides.invokeExact(who);
        } catch (Throwable e) {
            failed(e);
            return false;
        }
    }

    /** Which parts of a body have something on that the clothes on the skin would come through. */
    static Set<String> covered(AbstractClientPlayer who) {
        Set<String> all = new HashSet<>();
        if (draw == null) return all;
        try {
            for (Object region : (Set<?>) hidden.invoke((Player) who)) switch (region.toString()) {
                case "HEAD" -> all.add("head");
                case "CHEST" -> all.addAll(Set.of("torso", "arm_l", "arm_r"));
                case "LEGS" -> all.addAll(Set.of("leg_l", "leg_r"));
                default -> {}
            }
        } catch (Throwable e) {
            failed(e);
        }
        return all;
    }

    private static void failed(Throwable e) {
        draw = null;
        Halcyon.LOGGER.warn("PackEngine's sleeves do not work any more, so our own arms go without", e);
    }
}
