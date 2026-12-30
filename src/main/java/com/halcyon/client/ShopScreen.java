package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Quartermaster;
import com.halcyon.network.DealPayload;
import com.halcyon.network.ShopPayload;
import com.halcyon.trade.Goods;
import com.halcyon.trade.Scrap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** The shop. It takes the right of the screen, and the Quartermaster itself the left. */
public final class ShopScreen extends Screen {
    private static final ResourceLocation FONT = Halcyon.id("prompt");
    private static final int BONE = 0xFFE8D9B8, DIM = 0xFF8E7F6A, GOLD = 0xFFE0A93C, RED = 0xFFC04A3E, EDGE = 0xFF6A1F1A, PANEL = 0xEC120A0A, CELL = 0x90361715, CELL_LIT = 0xC05E2420;
    private static final int WIDE = 250, HEAD = 40, FOOT = 44, ROW = 25, GAP = 2;
    private static final int LINES = 5;

    private ShopPayload shop;
    private final List<Offered> cells = new ArrayList<>();
    private int left, top, bottom, rows, scroll, line = 1;
    private String line0 = "greet";
    /** What was in their pockets last, so that the buttons for it are only made again when that changes. */
    private String pockets = "";

    private ShopScreen(ShopPayload shop) {
        super(Component.translatable("entity.halcyon.quartermaster"));
        this.shop = shop;
        line = 1 + (int) (Math.random() * LINES);
    }

    public static void on(ShopPayload shop) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ShopScreen s && s.shop.merchant() == shop.merchant()) {
            boolean fewer = s.shop.offers().size() != shop.offers().size();
            s.shop = shop;
            if (fewer) s.rebuildWidgets();
        } else if (shop.open()) mc.setScreen(new ShopScreen(shop));
    }

    private static Component big(String key, Object... with) {
        return Component.literal(Component.translatable(key, with).getString().toUpperCase(Locale.ROOT)).withStyle(Style.EMPTY.withFont(FONT));
    }

    @Override
    protected void init() {
        left = width - WIDE - 8;
        top = 8;
        bottom = height - 8;
        rows = Math.max(1, (bottom - FOOT - top - HEAD) / (ROW + GAP));
        scroll = Mth.clamp(scroll, 0, most());
        cells.clear();
        for (int i = 0; i < shop.offers().size(); i++) cells.add(addRenderableWidget(new Offered(i)));
        place();
        pockets = pockets();
        Inventory all = minecraft.player.getInventory();
        int x = left + 6;
        for (int i = 0; i < all.getContainerSize(); i++) if (Scrap.worth(all.getItem(i)) > 0 && x < left + WIDE - 100) {
            addRenderableWidget(new Piece(x, i));
            x += 19;
        }
        if (haul() > 0) addRenderableWidget(new All());
    }

    /** Their own hands would be in front of it. */
    static void onHand(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        if (Minecraft.getInstance().screen instanceof ShopScreen) event.setCanceled(true);
    }

    private int most() {
        return Math.max(0, (shop.offers().size() + 1) / 2 - rows);
    }

    private void place() {
        int wide = (WIDE - 12 - GAP - (most() > 0 ? 5 : 0)) / 2;
        for (Offered o : cells) {
            int row = o.which / 2 - scroll;
            o.visible = row >= 0 && row < rows;
            o.setPosition(left + 6 + o.which % 2 * (wide + GAP), top + HEAD + row * (ROW + GAP));
            o.setWidth(wide);
        }
    }

    private String pockets() {
        StringBuilder s = new StringBuilder();
        Inventory all = minecraft.player.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) if (Scrap.worth(all.getItem(i)) > 0) s.append(i).append(all.getItem(i));
        return s.toString();
    }

    private int haul() {
        int worth = 0;
        Inventory all = minecraft.player.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) worth += Scrap.worth(all.getItem(i)) * all.getItem(i).getCount();
        return worth;
    }

    private void say(String what) {
        line0 = what;
    }

    @Override
    public void tick() {
        if (!(minecraft.level.getEntity(shop.merchant()) instanceof Quartermaster q) || !q.isAlive() || q.cowers() || minecraft.player.distanceTo(q) > 6 || !minecraft.player.isAlive()) {
            onClose();
            return;
        }
        if (!pockets.equals(pockets())) rebuildWidgets();
        Vec3 to = q.position().add(0, 1.25, 0).subtract(minecraft.player.getEyePosition()); // so that it is not behind the panel
        float aside = (float) (minecraft.options.fov().get() * 0.5 * width / height * 0.5 * WIDE / width), yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)) + aside, pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
        minecraft.player.setYRot(minecraft.player.getYRot() + Mth.wrapDegrees(yaw - minecraft.player.getYRot()) * 0.35f);
        minecraft.player.setXRot(Mth.lerp(0.35f, minecraft.player.getXRot(), pitch));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int was = scroll;
        scroll = Mth.clamp(scroll - (int) Math.signum(dy), 0, most());
        if (was != scroll) place();
        return true;
    }

    /** The key that opened it closes it. */
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (super.keyPressed(key, scan, modifiers)) return true;
        if (!minecraft.options.keyInventory.matches(key, scan)) return false;
        onClose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        for (int i = 0; i < 30; i++) g.fill(left - 30 + i, 0, left - 29 + i, height, (int) (i * 4.6f) << 24);
        g.fill(left, 0, width, height, 0x8C000000);
        g.fill(left, top, left + WIDE, bottom, PANEL);
        g.renderOutline(left, top, WIDE, bottom - top, EDGE);
        g.renderOutline(left + 1, top + 1, WIDE - 2, bottom - top - 2, 0x60000000);
        g.fill(left + 6, top + HEAD - 5, left + WIDE - 6, top + HEAD - 4, EDGE);
        g.fill(left + 6, bottom - FOOT + 3, left + WIDE - 6, bottom - FOOT + 4, EDGE);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.pose().pushPose();
        g.pose().translate(left + 7, top + 7, 0);
        g.pose().scale(1.25f, 1.25f, 1);
        g.drawString(font, big("entity.halcyon.quartermaster"), 0, 0, BONE, false);
        g.pose().popPose();
        Component points = big("halcyon.shop.points", shop.points());
        g.drawString(font, points, left + WIDE - 7 - font.width(points), top + 9, GOLD, false);
        Component said = Component.translatable(line0.equals("greet") ? "halcyon.quartermaster.greet" + line : "halcyon.quartermaster." + line0).withStyle(s -> s.withItalic(true));
        g.drawString(font, font.plainSubstrByWidth(said.getString(), WIDE - 14), left + 7, top + 24, DIM, false);
        if (most() > 0) {
            int track = rows * (ROW + GAP) - GAP, tall = track * rows / (rows + most()), x = left + WIDE - 8;
            g.fill(x, top + HEAD, x + 3, top + HEAD + track, 0x60000000);
            g.fill(x, top + HEAD + (track - tall) * scroll / most(), x + 3, top + HEAD + (track - tall) * scroll / most() + tall, EDGE);
        }
        g.drawString(font, big(haul() > 0 ? "halcyon.shop.scrap" : "halcyon.shop.no_scrap"), left + 7, bottom - FOOT + 8, haul() > 0 ? BONE : DIM, false);
        for (var c : children()) {
            if (c instanceof Offered o && o.isHovered()) g.renderTooltip(font, o.offer().item(), mouseX, mouseY);
            if (c instanceof Piece p && p.isHovered()) g.renderTooltip(font, p.item(), mouseX, mouseY);
        }
    }

    private void frame(GuiGraphics g, AbstractButton b, boolean dull) {
        g.fill(b.getX(), b.getY(), b.getX() + b.getWidth(), b.getY() + b.getHeight(), !dull && b.isHoveredOrFocused() ? CELL_LIT : CELL);
        if (!dull && b.isHoveredOrFocused()) g.renderOutline(b.getX(), b.getY(), b.getWidth(), b.getHeight(), GOLD);
    }

    /** One thing it sells. */
    private final class Offered extends AbstractButton {
        private final int which;

        Offered(int which) {
            super(0, 0, 100, ROW, Component.translatable("halcyon.shop.buy", shop.offers().get(which).item().getHoverName(), shop.offers().get(which).price()));
            this.which = which;
        }

        Goods.Offer offer() {
            return shop.offers().get(which);
        }

        @Override
        public void onPress() {
            Goods.Offer o = offer();
            say(o.left() <= 0 ? "gone" : shop.points() < o.price() ? "poor" : "sold");
            PacketDistributor.sendToServer(new DealPayload(shop.merchant(), true, shop.stock(), which));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            Goods.Offer o = offer();
            boolean gone = o.left() <= 0, poor = shop.points() < o.price();
            frame(g, this, gone);
            g.renderItem(o.item(), getX() + 4, getY() + 4);
            g.renderItemDecorations(font, o.item(), getX() + 4, getY() + 4);
            g.pose().pushPose();
            if (gone) {
                g.pose().translate(0, 0, 250);
                g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0xA0100808);
            }
            int room = getWidth() - 28;
            String name = o.item().getHoverName().getString();
            if (font.width(name) > room) name = font.plainSubstrByWidth(name, room - font.width("…")) + "…";
            g.drawString(font, name, getX() + 25, getY() + 4, gone ? 0xFF5C5045 : BONE, false);
            g.drawString(font, gone ? Component.translatable("halcyon.shop.gone") : Component.translatable("halcyon.shop.price", o.price()), getX() + 25, getY() + 14, gone ? 0xFF5C5045 : poor ? RED : GOLD, false);
            if (o.left() > 1) {
                Component more = Component.translatable("halcyon.shop.left", o.left());
                g.drawString(font, more, getX() + getWidth() - 4 - font.width(more), getY() + 14, DIM, false);
            }
            g.pose().popPose();
        }

        @Override
        public void playDownSound(net.minecraft.client.sounds.SoundManager sounds) {}

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    /** Some scrap of theirs. Pressed, only that is sold. */
    private final class Piece extends AbstractButton {
        private final int slot;

        Piece(int x, int slot) {
            super(x, bottom - 24, 18, 18, Component.translatable("halcyon.shop.sell", minecraft.player.getInventory().getItem(slot).getHoverName()));
            this.slot = slot;
        }

        ItemStack item() {
            return minecraft.player.getInventory().getItem(slot);
        }

        @Override
        public void onPress() {
            say("eats");
            PacketDistributor.sendToServer(new DealPayload(shop.merchant(), false, 0, slot));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            frame(g, this, false);
            g.renderItem(item(), getX() + 1, getY() + 1);
            g.renderItemDecorations(font, item(), getX() + 1, getY() + 1);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    /** All of it at once. */
    private final class All extends AbstractButton {
        All() {
            super(left + WIDE - 92, bottom - 26, 86, 20, Component.translatable("halcyon.shop.sell_all", haul()));
        }

        @Override
        public void onPress() {
            say("eats");
            PacketDistributor.sendToServer(new DealPayload(shop.merchant(), false, 0, -1));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), isHoveredOrFocused() ? 0xFF8A2E22 : 0xFF641E18);
            g.renderOutline(getX(), getY(), getWidth(), getHeight(), isHoveredOrFocused() ? GOLD : EDGE);
            Component text = big("halcyon.shop.sell_all", haul());
            g.drawString(font, text, getX() + (getWidth() - font.width(text)) / 2, getY() + 6, BONE, false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
