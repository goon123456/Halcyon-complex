package crowd;

import com.halcyon.facility.Underground;
import com.halcyon.lift.*;
import com.halcyon.registry.ModItems;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.*;

/** /crowd share, with six stand-ins on floor6: whether what is protected in a shared Annex is. Each line in the log says right or WRONG. */
class Share {
    static final ArrayDeque<Runnable> STEPS = new ArrayDeque<>();
    static int wait;
    static void tick(MinecraftServer s) { if (!STEPS.isEmpty() && ++wait >= 30) { wait = 0; try { STEPS.poll().run(); } catch (Exception e) { Crowd.LOG.error("SHARE WRONG", e); } } }
    static void is(String what, Object want, Object got) { Crowd.LOG.info("SHARE {} {}: {}", want.equals(got) ? "right" : "WRONG", what, got); }
    static Object call(Object on, String name, Object... with) { try { Class<?> c = on instanceof Class<?> k ? k : on.getClass(); for (Method m : c.getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == with.length) { m.setAccessible(true); return m.invoke(on instanceof Class<?> ? null : on, with); } throw new RuntimeException(name); } catch (ReflectiveOperationException e) { throw new RuntimeException(name, e); } }
    static Object get(Object on, String name) { try { Field f = on.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(on); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } }

    static ServerPlayer p(int i) { return Crowd.BOTS.get(i).p(); }
    static ServerLevel level(MinecraftServer s, int floor) { return s.getLevel(Lift.floor(floor)); }
    static List<Container> boxes(MinecraftServer s, int floor, String item, boolean all) {
        Underground u = Underground.of(s.getWorldData().worldGenOptions().seed(), 0, 0); Object things = get(u, "things"); List<Container> out = new ArrayList<>();
        Collection<?> from = all ? (Collection<?>) ((List<?>) get(things, "kept")).get(floor) : (Collection<?>) get(things, "finds");
        for (Object f : from) { if (!all && ((int) call(f, "floor") != floor || !call(f, "item").equals(item))) continue;
            BlockPos at = (BlockPos) call(f, "at"); BlockPos r = new BlockPos(at.getX() + Underground.middleX(0), Underground.realY(at.getY(), floor), at.getZ() + Underground.middleZ(0));
            if (level(s, floor).getBlockEntity(r) instanceof Container c) out.add(c); }
        return out;
    }
    static int count(MinecraftServer s, int floor, Item it, boolean all) { int n = 0; for (Container c : boxes(s, floor, BuiltInRegistries.ITEM.getKey(it).getPath(), all)) for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(it)) n += c.getItem(i).getCount(); return n; }
    static ItemStack take(MinecraftServer s, int floor, Item it) { for (Container c : boxes(s, floor, BuiltInRegistries.ITEM.getKey(it).getPath(), false)) for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(it)) return c.removeItemNoUpdate(i); throw new RuntimeException("none of " + it); }
    static int has(ServerPlayer p, Item it) { return p.getInventory().countItem(it); }
    static void to(ServerPlayer p, ServerLevel l, double x, double y, double z) { p.teleportTo(l, x, y, z, 0, 0); }
    static Lift car(MinecraftServer s, int stop) { var d = Lifts.get(s).arrival(s, 0, stop); return new Lift(s.getLevel(d == null ? null : stop < 0 ? s.overworld().dimension() : Lift.floor(stop)), d.over().relative(d.facing(), -4).below(4), d.facing()); }
    static boolean press(MinecraftServer s, int stop, ServerPlayer who) { Lift c = car(s, stop); BlockPos at = (BlockPos) call(c, "panel", false); BlockEntity be = c.level().getBlockEntity(at); return (boolean) call(Lifts.get(s), "press", be, who); }

    /** The first door of a floor that wants a thing, whether its floor has power or not. */
    static com.halcyon.deco.SlidingDoorEntity door(MinecraftServer s, int floor, String wants) {
        Underground u = Underground.of(s.getWorldData().worldGenOptions().seed(), 0, 0); Map<?, ?> doors = (Map<?, ?>) ((List<?>) get(get(u, "things"), "doors")).get(floor);
        for (Object l : doors.values()) for (Object o : (List<?>) l) { BlockPos at = (BlockPos) o; BlockPos r = new BlockPos(at.getX() + Underground.middleX(0), Underground.realY(at.getY(), floor), at.getZ() + Underground.middleZ(0));
            if (level(s, floor).getBlockEntity(r) instanceof com.halcyon.deco.SlidingDoorEntity d && d.needs().contains(wants)) return d; }
        throw new RuntimeException("no door wants " + wants);
    }
    static boolean opens(MinecraftServer s, ServerPlayer who, com.halcyon.deco.SlidingDoorEntity d) { return com.halcyon.facility.Annex.locked(who, d) == null; }

    static void begin(MinecraftServer s) {
        Crowd.hold = true; Item card = ModItems.RED_KEYCARD.get(), fuse = ModItems.FUSE.get(); int f = 6; int[] fuses = new int[1];
        for (int i = 0; i < 6; i++) p(i).setInvulnerable(true);
        STEPS.add(() -> { fuses[0] = count(s, f, fuse, false); is("one keycard in its box", 1, count(s, f, card, true)); p(0).getInventory().add(take(s, f, card)); is("taken", 1, has(p(0), card)); is("box is empty", 0, count(s, f, card, true)); });
        STEPS.add(() -> { is("keeps it on its floor", 1, has(p(0), card)); com.halcyon.facility.Annex.restore(p(0)); com.halcyon.facility.Annex.restore(p(0)); var d = door(s, f, "red_keycard"); is("it opens its door", true, opens(s, p(0), d)); is("nobody else's does", false, opens(s, p(1), d)); to(p(0), level(s, 7), p(0).getX(), 102, p(0).getZ()); });
        STEPS.add(() -> { is("keeps it on another floor", 1, has(p(0), card)); to(p(0), s.overworld(), 0, 200, 0); });
        STEPS.add(() -> { is("gone at the surface", 0, has(p(0), card)); is("back in the box", 1, count(s, f, card, true));
            p(1).getInventory().add(take(s, f, card)); p(1).setInvulnerable(false); p(1).kill(); });
        STEPS.add(() -> { is("back after a death", 1, count(s, f, card, true)); ItemStack bag = new ItemStack(Items.BUNDLE); bag.set(DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(List.of(take(s, f, card), new ItemStack(Items.APPLE)))); p(2).getInventory().add(bag); to(p(2), s.overworld(), 3, 200, 0); });
        STEPS.add(() -> { is("back out of a bundle", 1, count(s, f, card, true)); is("the rest of the bundle stays", 1, p(2).getInventory().items.stream().filter(x -> x.is(Items.BUNDLE)).mapToInt(x -> (int) x.get(DataComponents.BUNDLE_CONTENTS).itemCopyStream().count()).sum());
            SimpleContainer chest = p(3).getEnderChestInventory(); p(3).openMenu(new SimpleMenuProvider((id, inv, who) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv, chest), net.minecraft.network.chat.Component.literal("x"))); chest.setItem(4, take(s, f, card)); chest.setItem(5, new ItemStack(fuse)); p(3).closeContainer(); });
        STEPS.add(() -> { is("not in an ender chest", 1, count(s, f, card, true)); is("a bought fuse stays there", 1, p(3).getEnderChestInventory().countItem(fuse)); p(3).drop(take(s, f, card), false); });
        STEPS.add(() -> { is("lies on the floor", 0, count(s, f, card, true)); for (int i = 2; i < Crowd.BOTS.size(); i++) to(p(i), s.overworld(), i * 3, 200, 0); });
        STEPS.add(() -> { is("back when nobody is near", 1, count(s, f, card, true)); is("none left lying", 0, level(s, f).getEntitiesOfClass(ItemEntity.class, new AABB(-3e5, 0, -3e5, 3e5, 300, 3e5), e -> e.getItem().is(card)).size());
            ItemStack some = take(s, f, fuse); some.grow(fuses[0] - 1); for (Container c : boxes(s, f, "fuse", false)) for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(fuse)) c.setItem(i, ItemStack.EMPTY);
            is("no fuses left", 0, count(s, f, fuse, false)); p(4).getInventory().add(some); p(4).connection.disconnect(net.minecraft.network.chat.Component.literal("bye")); });
        STEPS.add(() -> { is("all fuses back after logging off", fuses[0], count(s, f, fuse, false)); var u = Underground.of(s.getWorldData().worldGenOptions().seed(), 0, 0); Crowd.hold = true;
            for (int i = 0; i < 4; i++) to(p(i), level(s, i == 3 ? 2 : 24), 8.5 + i + Underground.middleX(0), 100, 8.5); for (int i = 0; i < 4; i++) p(i).resetLastActionTime(); });
        STEPS.add(() -> { Object place = call(cls("Annex"), "place", p(0).level(), p(0).blockPosition()); call(cls("Ruin"), "overload", p(0), place); call(cls("Ruin"), "overload", p(0), place); is("one of four is not enough", false, Lifts.get(s).melt(0).running()); s.getCommands().performPrefixedCommand(p(1).createCommandSourceStack(), "reactor no"); s.getCommands().performPrefixedCommand(p(2).createCommandSourceStack(), "reactor yes"); is("two of four are not enough", false, Lifts.get(s).melt(0).running()); });
        STEPS.add(() -> { call(car(s, 0), "room", 0, true); Lift top = car(s, -1); to(p(3), s.overworld(), top.middle().getX() + .5, top.middle().getY(), top.middle().getZ() + .5); });
        STEPS.add(() -> { is("two of the three still below are", true, Lifts.get(s).melt(0).running()); Object melt = Lifts.get(s).melt(0); try { for (String n : List.of("left", "blast")) { Field x = Meltdown.class.getDeclaredField(n); x.setAccessible(true); x.setInt(melt, -1); } } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } });
        STEPS.add(() -> { is("stands at the top", -1, call(call(Lifts.get(s), "shaft", 0), "below").equals(false) ? -1 : 0); is("no calling it away from who is in it", false, press(s, 0, null)); to(p(3), s.overworld(), 40, 200, 40); });
        STEPS.add(() -> is("an empty one comes", true, press(s, 0, null)));
        STEPS.add(() -> Crowd.LOG.info("SHARE done"));
    }
    static Class<?> cls(String n) { try { return Class.forName("com.halcyon.facility." + n); } catch (ClassNotFoundException e) { throw new RuntimeException(e); } }
}
