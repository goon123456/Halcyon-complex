package com.halcyon.client;

import com.halcyon.entity.Quartermaster;
import com.halcyon.network.DealPayload;
import com.halcyon.network.ShopPayload;
import com.halcyon.trade.Goods;
import com.halcyon.trade.Scrap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Trading with the Quartermaster, by hand: look at something that hangs on it and hold the use button to pull it off, or look at its mouth and hold the
 * button to feed it scrap. There is no screen, and nothing says what to press. QuartermasterRenderer says where everything is, and draws the prices.
 */
public final class Stall {
    /** Ticks it takes to pull something off, and between two things that it eats. */
    static final int PULL = 13, BITE = 12;
    private static final double REACH = 4;
    static final int MOUTH = 100, NOTHING = -1;

    @Nullable private static ShopPayload shop;
    private static int focus = NOTHING, held, rest, takenAge = 100, away = 100;
    private static boolean pressed, release;
    private static String aim = "off";
    /** What has just come off, and flies to whoever took it. */
    private static int taken = NOTHING;

    private Stall() {}

    public static void on(ShopPayload now) {
        shop = now;
    }

    /** What it has, or nothing if nobody has said yet. */
    static List<Goods.Offer> offers(Quartermaster q) {
        return shop != null && shop.merchant() == q.getId() ? shop.offers() : List.of();
    }

    static int points() {
        return shop == null ? 0 : shop.points();
    }

    static int focus(Quartermaster q) {
        return shop != null && shop.merchant() == q.getId() ? focus : NOTHING;
    }

    /** 0 to 1: how far the thing they look at has been pulled. */
    static float pulled(float partial) {
        return held == 0 ? 0 : Math.min(1, (held - 1 + partial) / PULL);
    }

    /** 0 to 1 while that one flies to them, or -1. */
    static float flies(Quartermaster q, int which, float partial) {
        return focusOf(q) && which == taken && takenAge < 5 ? (takenAge + partial) / 5 : -1;
    }

    private static boolean focusOf(Quartermaster q) {
        return shop != null && shop.merchant() == q.getId();
    }

    /** Whether it is about to be fed. It opens its mouth for that. */
    static boolean feeds(Quartermaster q) {
        return focus(q) == MOUTH && scrap(Minecraft.getInstance().player) >= 0;
    }

    /** The slot of what they would feed it: what is in their hand, or else the first scrap they have. */
    private static int scrap(LocalPlayer player) {
        if (Scrap.worth(player.getMainHandItem()) > 0) return player.getInventory().selected;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (Scrap.worth(player.getInventory().getItem(i)) > 0) return i;
        return -1;
    }

    private static float lowered, loweredOld;

    /** What they hold sinks out of the way while they look at it, unless it is something to feed it. */
    static void onHand(RenderHandEvent event) {
        float down = Mth.lerp(event.getPartialTick(), loweredOld, lowered);
        if (event.isCanceled() || down <= 0 || Goop.playing()) return;
        if (down >= 0.99f) event.setCanceled(true);
        else event.getPoseStack().translate(0, -0.9f * down * down, 0);
    }

    /** Before TaCZ or the game itself make anything of it. */
    static void onButton(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.keyUse.matchesMouse(event.getButton())) return;
        if (event.getAction() == GLFW.GLFW_RELEASE) pressed = false;
        else if (mc.screen == null && focus != NOTHING) {
            pressed = true;
            event.setCanceled(true);
        }
    }

    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        takenAge++;
        if (rest > 0) rest--;
        if (player == null || shop == null) {
            shop = null;
            lowered = loweredOld = 0;
            focus = NOTHING;
            held = 0;
            return;
        }
        if (mc.isPaused()) return;
        int was = focus;
        loweredOld = lowered;
        focus = NOTHING;
        if (mc.screen == null && player.isAlive() && !player.isSpectator() && !Goop.playing() && mc.level.getEntity(shop.merchant()) instanceof Quartermaster q && q.isAlive() && q.opened() && q.clientAnimation instanceof QuartermasterAnimator a && a.placed) {
            aim(player, q, a);
            focus = look(player, q, a);
        }
        away = focus != NOTHING ? 0 : away + 1; // not up and down again between two things
        lowered = Mth.clamp(lowered + (away < 12 && Scrap.worth(player.getMainHandItem()) == 0 ? 0.2f : -0.2f), 0, 1);
        boolean down = pressed || mc.screen == null && mc.options.keyUse.isDown();
        if (!down) release = false;
        if (focus == NOTHING || focus != was || !down || release) {
            held = 0;
            return;
        }
        if (focus == MOUTH) {
            int slot = scrap(player);
            if (rest > 0 || slot < 0) return;
            rest = BITE;
            player.swing(InteractionHand.MAIN_HAND);
            PacketDistributor.sendToServer(new DealPayload(shop.merchant(), false, 0, player.isShiftKeyDown() ? -1 : slot));
        } else if (++held > PULL) {
            Goods.Offer offer = shop.offers().get(focus);
            if (shop.points() >= offer.price()) {
                taken = focus;
                takenAge = 0;
                player.swing(InteractionHand.MAIN_HAND);
            }
            PacketDistributor.sendToServer(new DealPayload(shop.merchant(), true, shop.stock(), focus));
            held = 0;
            release = true; // the next one needs another pull
        }
    }

    /** What they look at, by how near their gaze passes it for its size. */
    private static int look(LocalPlayer player, Quartermaster q, QuartermasterAnimator a) {
        Vec3 eye = player.getEyePosition(), gaze = player.getViewVector(1);
        List<Goods.Offer> offers = shop.offers();
        int best = NOTHING;
        double least = 1;
        for (int i = 0; i < offers.size() && i < a.at.length; i++) if (offers.get(i).left() > 0) {
            boolean gun = Goods.isGun(offers.get(i).item());
            for (int k = gun ? -2 : 0; k <= (gun ? 2 : 0); k++) {
                double d = off(eye, gaze, a.world(q, a.at[i]).add(a.world(q, a.along[i]).subtract(q.position()).scale(k * 0.1))) / 0.085;
                if (d < least) {
                    least = d;
                    best = i;
                }
            }
        }
        double mouth = off(eye, gaze, a.world(q, a.mouth)) / 0.2;
        return mouth < least ? MOUTH : best;
    }

    /** How far from a place their gaze passes, or a lot if they cannot reach it. */
    private static double off(Vec3 eye, Vec3 gaze, Vec3 at) {
        Vec3 to = at.subtract(eye);
        double along = to.dot(gaze);
        return along < 0 || to.length() > REACH ? 1000 : to.subtract(gaze.scale(along)).length();
    }

    /** For DevShots. */
    static void aim(String what) {
        aim = what;
    }

    private static void aim(LocalPlayer player, Quartermaster q, QuartermasterAnimator a) {
        if (aim.equals("off")) return;
        Vec3 to = a.world(q, aim.equals("mouth") ? a.mouth : a.at[Integer.parseInt(aim)]).subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
    }
}
