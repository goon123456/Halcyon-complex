package com.halcyon.client;

import com.halcyon.item.RadioState;
import com.halcyon.network.RadioPayload;
import com.halcyon.registry.ModAttachments;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/** The key to talk on the radio, and a small sign beside the hotbar that shows the channel while anybody is talking on it. */
public final class RadioHud {
    private static final int LINGER = 30;

    private static volatile boolean talking; // the voice chat asks on its own thread
    private static boolean told;
    private static int state, stay;
    private static float alpha, alphaOld;

    private RadioHud() {}

    /** The key is held and there is a radio to talk into. */
    public static boolean talking() {
        return talking;
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            talking = told = false;
            state = stay = 0;
            alpha = alphaOld = 0;
            return;
        }
        boolean held = HalcyonClient.RADIO.isDown() && mc.player.isAlive();
        if (held != told) PacketDistributor.sendToServer(new RadioPayload(told = held));
        int now = mc.player.getData(ModAttachments.RADIO);
        talking = held && RadioState.sending(now);
        if (now != 0) {
            if (RadioState.sending(now) || RadioState.receiving(now) || RadioState.channel(now) != RadioState.channel(state)) stay = LINGER;
            state = now;
        } else if (state != 0) {
            stay = 0;
            if (alpha <= 0) state = 0;
        }
        alphaOld = alpha;
        alpha = Mth.clamp(alpha + (stay-- > 0 ? 0.25f : -0.12f), 0, 1);
    }

    static void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float a = Mth.lerp(delta.getGameTimeDeltaPartialTick(true), alphaOld, alpha);
        if (mc.player == null || mc.options.hideGui || a <= 0.05f) return;
        boolean sending = RadioState.sending(state), receiving = RadioState.receiving(state);
        int x = g.guiWidth() / 2 - 176, y = g.guiHeight() - 24, rgb = sending ? PromptHud.RED : PromptHud.BONE; // left of the off hand, below the chat
        Component channel = PromptHud.text(Component.translatable("halcyon.radio.channel", RadioState.channel(state)).getString());
        write(g, channel, x, y, 1.5f, PromptHud.BONE, a);
        if (sending || receiving) write(g, PromptHud.text(Component.translatable(sending ? "halcyon.radio.sending" : "halcyon.radio.receiving").getString()), x, y + 13, 1, rgb, a);
        if (sending || !receiving) return;
        VertexConsumer to = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        float bars = x + mc.font.width(channel) * 1.5f + 6;
        for (int i = 0; i < 4; i++) PromptHud.line(to, m, bars + i * 3.5f, y + 9, bars + i * 3.5f, y + 6.5f - i * 1.9f, 2, PromptHud.BONE, (i < 4 - RadioState.poor(state) ? 0.95f : 0.22f) * a);
    }

    private static void write(GuiGraphics g, Component text, float x, float y, float scale, int rgb, float a) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(Minecraft.getInstance().font, text, 0, 0, rgb & 0xFFFFFF | (int) (a * 255) << 24, true);
        g.pose().popPose();
    }
}
