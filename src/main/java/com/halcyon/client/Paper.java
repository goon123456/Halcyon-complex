package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.Fixture;
import com.halcyon.lore.NoteEntity;
import com.halcyon.lore.Notes;
import com.halcyon.registry.ModComponents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import org.joml.Matrix4f;

/** Draws the notes: the sheet with what is written on it, on a wall, on a table and in the hand. */
public final class Paper {
    /** The size of a sheet in its own measure, and how much of it stays empty at the edges. */
    private static final float W = 104, H = 130, EDGE = 10, LINE = 11;

    private static MutableComponent in(String hand, String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(Halcyon.id("note_" + hand)));
    }

    /** The sheet's upper left corner is at 0, 0 and y runs down. The writing is as large as fits. */
    private static void sheet(PoseStack pose, MultiBufferSource buffers, int light, @Nullable Notes note) {
        if (note != null && note.card()) {
            card(pose, buffers, light, note);
            return;
        }
        boolean scratched = note != null && note.scratched();
        if (!scratched) {
            VertexConsumer out = buffers.getBuffer(RenderType.text(Halcyon.id("textures/note/" + (note == null ? "clean" : note.paper) + ".png")));
            Matrix4f m = pose.last().pose();
            out.addVertex(m, 0, H, 0).setColor(-1).setUv(0, 1).setLight(light);
            out.addVertex(m, W, H, 0).setColor(-1).setUv(1, 1).setLight(light);
            out.addVertex(m, W, 0, 0).setColor(-1).setUv(1, 0).setLight(light);
            out.addVertex(m, 0, 0, 0).setColor(-1).setUv(0, 0).setLight(light);
        }
        if (note == null || !note.written()) return;
        String[] parts = note.text().split("\n~~~\n", 2);
        Font font = Minecraft.getInstance().font;
        final float LINE = scratched ? 17 : Paper.LINE; // that hand is a tall one
        List<FormattedCharSequence> first = List.of(), second = List.of();
        float scale = scratched ? 1.6f : 1;
        for (; scale > 0.2f; scale -= 0.04f) {
            int wide = (int) ((W - (scratched ? 0 : 2 * EDGE)) / scale);
            first = lines(font, note.hand, parts[0], wide);
            second = parts.length > 1 ? lines(font, "vasko", parts[1], wide) : List.of();
            if ((first.size() + second.size() + (second.isEmpty() ? 0 : 1)) * LINE * scale <= H - 2 * EDGE && whole(font, note, wide)) break;
        }
        int ink = scratched ? 0xFFC9C5BC : note.hand.equals("typed") ? 0xFF1E1C1A : 0xFF1D2438;
        pose.pushPose();
        pose.translate(scratched ? 0 : EDGE, scratched ? (H - first.size() * LINE * scale) / 2 : EDGE, 0);
        pose.scale(scale, scale, 1);
        float y = 0;
        for (FormattedCharSequence line : first) { write(font, line, y, ink, pose, buffers, light); y += LINE; }
        if (!second.isEmpty()) {
            pose.translate(0, y + LINE * 0.7f, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(-3)); // squeezed in at a slant
            y = 0;
            for (FormattedCharSequence line : second) { write(font, line, y, 0xFF7A1512, pose, buffers, light); y += LINE; }
        }
        pose.popPose();
    }

    /** Whether every word fits into a line, so that none is broken in two. */
    private static boolean whole(Font font, Notes note, int wide) {
        for (String word : note.text().split("\\s+")) if (font.width(in(note.hand, word)) > wide) return false;
        return true;
    }

    /** Lies across the sheet's middle and is as wide as one. The name goes beside what is left of the picture. */
    private static void card(PoseStack pose, MultiBufferSource buffers, int light, Notes note) {
        float high = W * 0.63f, top = (H - high) / 2, wide = 52;
        VertexConsumer out = buffers.getBuffer(RenderType.text(Halcyon.id("textures/note/card.png")));
        Matrix4f m = pose.last().pose();
        out.addVertex(m, 0, top + high, 0).setColor(-1).setUv(0, 1).setLight(light);
        out.addVertex(m, W, top + high, 0).setColor(-1).setUv(1, 1).setLight(light);
        out.addVertex(m, W, top, 0).setColor(-1).setUv(1, 0).setLight(light);
        out.addVertex(m, 0, top, 0).setColor(-1).setUv(0, 0).setLight(light);
        Font font = Minecraft.getInstance().font;
        float y = top + 24;
        for (String line : note.text().split("\n")) {
            MutableComponent text = in(note.hand, line);
            float scale = Math.min(1, wide / font.width(text));
            pose.pushPose();
            pose.translate(45, y, 0);
            pose.scale(scale, scale, 1);
            font.drawInBatch(text, 0, 0, 0xFF1E1C1A, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
            pose.popPose();
            y += LINE * scale + 3;
        }
    }

    private static List<FormattedCharSequence> lines(Font font, String hand, String text, int wide) {
        List<FormattedCharSequence> all = new ArrayList<>();
        for (String line : text.split("\n", -1)) { // an empty line stays one
            List<FormattedCharSequence> split = font.split(in(hand, line), wide);
            if (split.isEmpty()) all.add(FormattedCharSequence.EMPTY); else all.addAll(split);
        }
        return all;
    }

    private static void write(Font font, FormattedCharSequence line, float y, int ink, PoseStack pose, MultiBufferSource buffers, int light) {
        font.drawInBatch(line, 0, y, ink, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
    }

    /** From where the game would draw a map. */
    public static void inHand(PoseStack pose, MultiBufferSource buffers, int light, ItemStack stack) {
        String id = stack.get(ModComponents.NOTE.get());
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.scale(0.38f, 0.38f, 0.38f);
        pose.translate(-0.5f, -0.5f, 0);
        pose.scale(1 / 128f, 1 / 128f, 1 / 128f);
        float grow = 1.12f;
        pose.translate(64 - W * grow / 2, 64 - H * grow / 2, 0);
        pose.scale(grow, grow, 1);
        sheet(pose, buffers, light, id == null ? null : Notes.of(id));
    }

    static final class OnWall implements BlockEntityRenderer<NoteEntity> {
        @Override
        public void render(NoteEntity entity, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            BlockState state = entity.getBlockState();
            AttachFace face = state.getValue(Fixture.FACE);
            Notes note = entity.note();
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(Fixture.FACING).toYRot()));
            if (face != AttachFace.WALL) pose.mulPose(Axis.XP.rotationDegrees(face == AttachFace.FLOOR ? -90 : 90));
            long lot = entity.getBlockPos().asLong() * 0x9E3779B97F4A7C15L >>> 60; // nobody pins one up quite straight
            pose.mulPose(Axis.ZP.rotationDegrees((lot - 7.5f) * (face == AttachFace.WALL ? 0.4f : 1.2f)));
            pose.translate(0, 0, -0.5 + 0.004);
            float size = (note != null && note.scratched() ? 1.15f : note != null && note.card() ? 0.42f : 0.62f) / H;
            pose.scale(size, -size, size);
            pose.translate(-W / 2, -H / 2, 0);
            sheet(pose, buffers, light, note);
            pose.popPose();
        }

        @Override
        public int getViewDistance() {
            return 48;
        }
    }

    private Paper() {}
}
