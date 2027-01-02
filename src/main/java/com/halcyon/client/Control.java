package com.halcyon.client;

import com.halcyon.entity.Surgery;
import com.halcyon.lift.Practice;
import com.halcyon.network.SurgeryPayload;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * For operators on the floor that is their own, and for nobody else: whoever lies on a table there has a card at the side of the screen, with what is to
 * become of it. The keys are for the nearest one, and with the mouse let go of any of them can be clicked. The same button again leaves it to the hands.
 */
final class Control {
    private static final KeyMapping WORK = key("work", GLFW.GLFW_KEY_RIGHT), FAIL = key("fail", GLFW.GLFW_KEY_LEFT), MOUSE = key("mouse", GLFW.GLFW_KEY_UP);
    private static final int WIDE = 132, HIGH = 46, GAP = 4, MOST = 4, BUTTON = 60;

    private Control() {}

    private static KeyMapping key(String what, int key) {
        return new KeyMapping("key.halcyon.control_" + what, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key, "key.categories.halcyon");
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> List.of(WORK, FAIL, MOUSE).forEach(e::register));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post e) -> {
            if (!(Minecraft.getInstance().screen instanceof Loose)) draw(e.getGuiGraphics(), -1, -1);
        });
    }

    /** Those they can decide about, the nearest first. */
    private static List<Surgery> all() {
        Minecraft mc = Minecraft.getInstance();
        List<Surgery> all = new ArrayList<>();
        if (mc.player == null || mc.level == null || !Practice.on(mc.level) || !mc.player.hasPermissions(2)) return all;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof Surgery s && s.occupant() != null) all.add(s);
        all.sort(Comparator.comparingDouble(s -> s.distanceToSqr(mc.player)));
        return all.size() > MOST ? all.subList(0, MOST) : all;
    }

    private static void tick() {
        List<Surgery> all = null;
        while (WORK.consumeClick()) if (!(all = all()).isEmpty()) rule(all.getFirst(), Surgery.WORKS);
        while (FAIL.consumeClick()) if (!(all = all()).isEmpty()) rule(all.getFirst(), Surgery.FAILS);
        while (MOUSE.consumeClick()) if (!all().isEmpty()) Minecraft.getInstance().setScreen(new Loose());
    }

    private static void rule(Surgery s, int how) {
        PacketDistributor.sendToServer(new SurgeryPayload(s.getId(), SurgeryPayload.Act.RULE, s.ruled() == how ? Surgery.FREE : how));
    }

    /** For checks. */
    static void rule(String how) {
        List<Surgery> all = all();
        com.halcyon.Halcyon.LOGGER.info("CHECK control has {} cards", all.size());
        if (!all.isEmpty() && !how.equals("none")) rule(all.getFirst(), how.equals("work") ? Surgery.WORKS : Surgery.FAILS);
    }

    private static int top(int height, int cards, int i) { return (height - cards * (HIGH + GAP)) / 2 + i * (HIGH + GAP); }

    private static void draw(GuiGraphics g, int mouseX, int mouseY) {
        List<Surgery> all = all();
        if (all.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        int x = g.guiWidth() - WIDE - 6;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200); // over what those who lie there see
        for (int i = 0; i < all.size(); i++) {
            Surgery s = all.get(i);
            int y = top(g.guiHeight(), all.size(), i);
            g.fill(x, y, x + WIDE, y + HIGH, 0xD0100C0C);
            g.fill(x, y, x + 2, y + HIGH, i == 0 ? 0xFF8E1414 : 0xFF3A2A2A);
            Component blood = Component.translatable("halcyon.control.blood", Math.round(s.vitals() * 100));
            g.drawString(font, font.plainSubstrByWidth(s.occupant().getScoreboardName(), WIDE - 16 - font.width(blood)), x + 6, y + 5, 0xFFD8CFC4, false);
            g.drawString(font, blood, x + WIDE - 4 - font.width(blood), y + 5, 0xFF9A8F86, false);
            button(g, font, x + 4, y + 18, "fail", i == 0 ? FAIL : null, s.ruled() == Surgery.FAILS, 0xFF8E1414, mouseX, mouseY);
            button(g, font, x + WIDE - 4 - BUTTON, y + 18, "work", i == 0 ? WORK : null, s.ruled() == Surgery.WORKS, 0xFF2E6B3E, mouseX, mouseY);
        }
        if (mouseX < 0) {
            Component hint = Component.translatable("halcyon.control.mouse", MOUSE.getTranslatedKeyMessage());
            g.drawString(font, hint, x + WIDE - font.width(hint), top(g.guiHeight(), all.size(), all.size()), 0xFF8A8078, true);
        }
        g.pose().popPose();
    }

    private static void button(GuiGraphics g, Font font, int x, int y, String what, KeyMapping key, boolean on, int color, int mouseX, int mouseY) {
        boolean over = mouseX >= x && mouseX < x + BUTTON && mouseY >= y && mouseY < y + 22;
        g.fill(x, y, x + BUTTON, y + 22, over || on ? 0xFFE0D6CA : color);
        g.fill(x + 1, y + 1, x + BUTTON - 1, y + 21, on || over ? color : 0xFF1C1616);
        g.drawCenteredString(font, Component.translatable("halcyon.control." + what), x + BUTTON / 2, key == null ? y + 7 : y + 3, 0xFFF0E8DE);
        if (key != null) g.drawCenteredString(font, key.getTranslatedKeyMessage(), x + BUTTON / 2, y + 12, 0xFF9A8F86);
    }

    /** The same cards, with a mouse to click them. It closes as soon as something is decided. */
    private static final class Loose extends Screen {
        Loose() { super(CommonComponents.EMPTY); }

        @Override public boolean isPauseScreen() { return false; }
        @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}
        @Override public void tick() { if (all().isEmpty()) onClose(); }
        @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) { draw(g, mouseX, mouseY); }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            if (!MOUSE.matches(key, scan)) return super.keyPressed(key, scan, modifiers);
            onClose();
            return true;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            List<Surgery> all = all();
            int x = width - WIDE - 6;
            for (int i = 0; i < all.size(); i++) {
                int y = top(height, all.size(), i) + 18;
                if (mouseY < y || mouseY >= y + 22) continue;
                boolean fail = mouseX >= x + 4 && mouseX < x + 4 + BUTTON, work = mouseX >= x + WIDE - 4 - BUTTON && mouseX < x + WIDE - 4;
                if (!fail && !work) continue;
                rule(all.get(i), fail ? Surgery.FAILS : Surgery.WORKS);
                onClose();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
    }
}
