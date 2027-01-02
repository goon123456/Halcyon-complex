package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.entity.Butcher;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.VentRat;
import com.halcyon.entity.Viper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Developer check: gradlew runClient -Pshots=file.txt makes a throwaway world, runs the script and quits.
 * Each line of the script is "wait N", "shot name", "film name|off", "log", "lights", "fps", "press N", "close", "gun ID", "fire ZONE TICKS",
 * "mash TICKS" (keep pressing jump), "solve N" (work the nearest machine, a touch every N ticks), "poke N" (use one part of it), "type KEY", "play right|wrong|off" (answer the timed prompts), "track N" (a line about the nearest creature every N ticks), "watch TICKS" (keep facing the nearest hound), "use TICKS", "say quiet|normal|shout|hiss" and "hold KEY down|up" (both need voice.sh), "view first|back|front", "vision ID|off" (goggles, with -Pfracture), "radio down|up", "left on|off" (the left button), "hidden" (who is in a locker), "friend hide X Y Z", "rush N", "ride N", "turning N" (see there), "friend press" (the button in the lift), "quit" or a server command.
 */
final class DevShots {
    private static List<String> script = new ArrayList<>();
    private static int line, wait = 60;
    private static boolean started;
    private static com.halcyon.hunt.BodyZone aim;
    private static int aimTicks, useTicks, mashTicks, untilTicks;
    private static String until;
    private static boolean shooting, using;
    private static String screen = "none";
    private static int tracking, tracked, spinTicks;
    private static float spinRight, spinUp;
    private static long spun;
    private static String play = "off";
    private static int still;
    private static Vec3 froze = Vec3.ZERO;
    private static int answered = -1, pressing = -1, lastPrompt = -1;

    private DevShots() {}

    static void start(String file) {
        try {
            script = java.nio.file.Files.readAllLines(java.nio.file.Path.of(file));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        NeoForge.EVENT_BUS.addListener(DevShots::tick);
        NeoForge.EVENT_BUS.addListener(DevShots::frame);
        NeoForge.EVENT_BUS.addListener(DevShots::heard);
        NeoForge.EVENT_BUS.addListener(DevShots::fired);
        NeoForge.EVENT_BUS.addListener(DevShots::spin);
        net.minecraft.util.TimeSource.NanoTimeSource real = net.minecraft.Util.timeSource;
        net.minecraft.Util.timeSource = () -> film == null ? real.getAsLong() + ahead : filmed;
    }

    // ---- "film NAME" to "film off": 30 pictures for every second of the game, however long each one takes. The game's own clock,
    // the server's too, only moves when a picture has been taken. What was heard goes into a list beside it: tools/film.py puts them together.
    private static java.io.OutputStream film;
    private static java.io.PrintWriter heard;
    private static Process encoder;
    private static volatile long filmed, ahead;
    private static int frames;
    private static final java.util.List<net.minecraft.client.resources.sounds.SoundInstance> lasting = new java.util.ArrayList<>();

    private static void film(Minecraft mc, String name) {
        try {
            if (film != null) {
                long real = net.minecraft.Util.timeSource.getAsLong();
                film.close();
                heard.println(frames + " end");
                heard.close();
                encoder.waitFor();
                film = null;
                ahead = 0;
                ahead = real - net.minecraft.Util.timeSource.getAsLong();
            }
            if (name.equals("off")) return;
            java.io.File dir = new java.io.File(mc.gameDirectory, "film");
            dir.mkdirs();
            var target = mc.getMainRenderTarget();
            filmed = net.minecraft.Util.timeSource.getAsLong();
            frames = 0;
            synchronized (lasting) { lasting.clear(); }
            heard = new java.io.PrintWriter(new java.io.File(dir, name + ".txt"));
            encoder = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", target.width + "x" + target.height, "-r", "30", "-i", "-",
                    "-vf", "vflip", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14", "-pix_fmt", "yuv420p", new java.io.File(dir, name + ".mkv").getPath()).redirectOutput(ProcessBuilder.Redirect.INHERIT).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            film = new java.io.BufferedOutputStream(encoder.getOutputStream(), 1 << 23);
        } catch (java.io.IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        if (film == null) return;
        var target = Minecraft.getInstance().getMainRenderTarget();
        java.nio.ByteBuffer pixels = org.lwjgl.system.MemoryUtil.memAlloc(target.width * target.height * 4);
        try {
            com.mojang.blaze3d.systems.RenderSystem.bindTexture(target.getColorTextureId());
            org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1);
            org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, pixels);
            byte[] row = new byte[pixels.remaining()];
            pixels.get(row);
            film.write(row);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(pixels);
        }
        synchronized (lasting) { // the ones that go on, get louder and stop
            lasting.removeIf(l -> {
                boolean on = Minecraft.getInstance().getSoundManager().isActive(l);
                heard.println(String.format(java.util.Locale.ROOT, "%d ~ %d %.3f", frames, System.identityHashCode(l), on ? l.getVolume() : 0));
                return !on;
            });
        }
        frames++;
        filmed += 1_000_000_000L / 30;
    }

    /** One line for each sound: picture, file, how loud, how high, how far, and how much to the right. */
    private static void heard(net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent event) {
        var s = event.getSound();
        if (film == null) {
            if (s.getSound().getLocation().getNamespace().equals(Halcyon.MODID)) Halcyon.LOGGER.info("CHECK heard {} volume {} pitch {}", s.getSound().getLocation().getPath(), String.format("%.2f", s.getVolume()), String.format("%.2f", s.getPitch()));
            return;
        }
        var ear = Minecraft.getInstance().gameRenderer.getMainCamera();
        net.minecraft.world.phys.Vec3 to = new net.minecraft.world.phys.Vec3(s.getX(), s.getY(), s.getZ()).subtract(ear.getPosition());
        boolean flat = s.isRelative() || s.getAttenuation() == net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE;
        double right = flat || to.length() < 0.01 ? 0 : -to.normalize().dot(new net.minecraft.world.phys.Vec3(ear.getLeftVector()));
        heard.println(String.format(java.util.Locale.ROOT, "%d %s %.3f %.3f %.2f %.2f %d %s %d", frames, s.getSound().getLocation(), s.getVolume(), s.getPitch(), flat ? 0 : to.length(), right, s.getSound().getAttenuationDistance(), s.isLooping(), System.identityHashCode(s)));
        if (s.isLooping() || s instanceof net.minecraft.client.resources.sounds.TickableSoundInstance) synchronized (lasting) { lasting.add(s); }
    }

    /** The head turns with every picture, as with a mouse. */
    private static void spin(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        long now = net.minecraft.Util.getNanos();
        float ticks = Math.min((now - spun) / 5e7f, 3);
        spun = now;
        var me = Minecraft.getInstance().player;
        if (spinTicks <= 0 || me == null) return;
        me.setYRot(me.getYRot() + spinRight * ticks);
        me.setXRot(me.getXRot() - spinUp * ticks);
    }

    /** How far a bullet of a player leaves from where the barrel points and from where that player looks, in degrees, and from their eyes, in blocks. */
    private static void fired(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof com.tacz.guns.entity.EntityKineticBullet b) || !(b.getOwner() instanceof net.minecraft.world.entity.player.Player p)) return;
        double off = Math.toDegrees(Math.acos(Math.min(1, b.getDeltaMovement().normalize().dot(p.getLookAngle()))));
        double wrong = Math.toDegrees(Math.acos(Math.min(1, b.getDeltaMovement().normalize().dot(com.halcyon.hunt.Barrel.turned(GunWeight.barrel(), p.getXRot(), p.getYRot())))));
        Halcyon.LOGGER.info("CHECK bullet off barrel {} look {} from {} {}", String.format("%.3f", wrong), String.format("%.3f", off), String.format("%.3f", b.position().distanceTo(p.getEyePosition())), GunWeight.report());
    }

    /** Answers prompts through the real keyboard handler, so that the whole way there and back is checked. */
    private static void play(Minecraft mc) {
        if (pressing >= 0) {
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), pressing, 0, org.lwjgl.glfw.GLFW.GLFW_RELEASE, 0);
            pressing = -1;
        }
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        var p = PromptHud.current();
        if (PromptHud.frozen() ? ++still == 1 : still > 0) {
            if (still == 1) froze = mc.player.position();
            Halcyon.LOGGER.info(still == 1 ? "CHECK froze at {} hp {} ammo {}" : "CHECK thawed after " + still + " ticks, moved {} hp {} ammo {}", still == 1 ? froze : String.format("%.2f", froze.subtract(mc.player.position()).horizontalDistance()), mc.player.getHealth(),
                    mc.player.getMainHandItem().getItem() instanceof com.tacz.guns.api.item.IGun g ? g.getCurrentAmmoCount(mc.player.getMainHandItem()) : -1);
            if (!PromptHud.frozen()) still = 0;
        }
        if (lastPrompt >= 0 && (p == null || p.id() != lastPrompt)) {
            Halcyon.LOGGER.info("CHECK prompt ended {}", PromptHud.outcome());
            lastPrompt = -1;
        }
        if (p == null) return;
        if (p.id() != lastPrompt) {
            lastPrompt = p.id();
            Halcyon.LOGGER.info("CHECK prompt {} {} {} ticks {}", p.look().caption(), p.look().kind(), p.look().action(), p.ticks());
        }
        if (play.equals("off")) return;
        boolean mash = p.look().kind() == com.halcyon.hunt.Prompts.Kind.MASH;
        float when = p.look().kind() == com.halcyon.hunt.Prompts.Kind.TIMING ? (play.equals("wrong") ? 0.3f : (p.from() + p.to()) / 2) * p.ticks() : 7;
        if (mash ? PromptHud.age() % 3 != 0 : p.id() == answered || PromptHud.age() < when) return;
        answered = p.id();
        var action = p.look().action();
        if (play.equals("wrong") && p.look().kind() == com.halcyon.hunt.Prompts.Kind.PRESS) action = action == com.halcyon.hunt.Prompts.Action.BACK ? com.halcyon.hunt.Prompts.Action.JUMP : com.halcyon.hunt.Prompts.Action.BACK;
        var key = PromptHud.key(action);
        if (key.getKey().getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE) key.setDown(true);
        else mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), pressing = key.getKey().getValue(), 0, org.lwjgl.glfw.GLFW.GLFW_PRESS, 0);
    }

    private static net.minecraft.server.level.ServerPlayer friend;
    private static int parted;

    /** Somebody else in the same world, as the server sees it: on its list, on the client's list, and with a place of their own. */
    private static void friend(MinecraftServer server, String what) {
        var me = server.getPlayerList().getPlayers().get(0);
        if (what.equals("mortal")) {
            if (friend == null) return;
            friend.setInvulnerable(false);
            friend.hasChangedDimension(); // which their game would have said, and until then nothing hurts them
            return;
        }
        if (what.equals("off")) {
            server.getPlayerList().remove(friend);
            friend = null;
            return;
        }
        if (what.startsWith("shoot ")) { // friend shoot N: that much harm to the nearest creature
            me.level().getEntitiesOfClass(Butcher.class, me.getBoundingBox().inflate(30)).forEach(b -> b.hurt(me.damageSources().playerAttack(friend), Float.parseFloat(what.substring(6))));
            return;
        }
        if (what.startsWith("open ")) { // friend open X Y Z: opens the locker there
            String[] at = what.split(" ");
            var pos = new net.minecraft.core.BlockPos(Integer.parseInt(at[1]), Integer.parseInt(at[2]), Integer.parseInt(at[3]));
            me.serverLevel().getBlockState(pos).useWithoutItem(me.serverLevel(), friend, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.SOUTH, pos, false));
            return;
        }
        if (what.startsWith("hide ")) { // friend hide X Y Z: in the locker there
            String[] at = what.split(" ");
            com.halcyon.entity.Hideout.climb(friend, new net.minecraft.core.BlockPos(Integer.parseInt(at[1]), Integer.parseInt(at[2]), Integer.parseInt(at[3])));
            return;
        }
        if (what.startsWith("pull ")) { // friend pull N: turned to the nearest Lodger, for N ticks
            friendPulls = Integer.parseInt(what.substring(5));
            return;
        }
        if (what.startsWith("donor ")) { // friend donor in|out: an arm into the nearest machine that wants blood
            for (var at : net.minecraft.core.BlockPos.betweenClosed(friend.blockPosition().offset(-3, -1, -3), friend.blockPosition().offset(3, 3, 3)))
                if (friend.level().getBlockEntity(at) instanceof com.halcyon.donor.DonorEntity m) { friend.setYRot(m.facing().getOpposite().toYRot()); friend.setYHeadRot(friend.getYRot()); friend.setYBodyRot(friend.getYRot()); com.halcyon.donor.Donations.hold(friend, at.immutable(), what.endsWith("in")); return; }
            return;
        }
        if (what.startsWith("help ")) { // friend help N: works the nearest machine, every N ticks
            helping = Integer.parseInt(what.substring(5));
            return;
        }
        if (what.equals("wear")) { // friend wear: the same armor as the first player's
            List<com.mojang.datafixers.util.Pair<net.minecraft.world.entity.EquipmentSlot, net.minecraft.world.item.ItemStack>> all = new java.util.ArrayList<>();
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) if (slot.isArmor() && slot != net.minecraft.world.entity.EquipmentSlot.BODY) {
                friend.setItemSlot(slot, me.getItemBySlot(slot).copy());
                all.add(com.mojang.datafixers.util.Pair.of(slot, friend.getItemBySlot(slot)));
            }
            me.serverLevel().getChunkSource().broadcast(friend, new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(friend.getId(), all)); // they do not tick, so nobody else would say it
            return;
        }
        if (what.equals("bare")) {
            friend.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.item.ItemStack.EMPTY);
            return;
        }
        if (what.startsWith("graft ")) { // friend graft KIND: they lie down on the table by them with that in their hand
            friend.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, com.halcyon.graft.Graft.of(what.substring(6)).item());
            com.halcyon.entity.Surgery.check(friend);
            return;
        }
        if (what.equals("patient")) { // friend patient: they lie down on the table by them, with eggs in them
            com.halcyon.hunt.Clutch.set(friend, 4000);
            com.halcyon.entity.Surgery.check(friend);
            return;
        }
        if (what.equals("down")) { // friend down: something has left them for dead
            com.halcyon.hunt.Down.go(friend);
            return;
        }
        if (what.startsWith("take ") || what.equals("release") || what.equals("lay") || what.equals("kit")) { // friend take drag|shoulder, release, lay (on the nearest table) or kit (on the floor): with whoever is down
            var held = com.halcyon.hunt.Down.held(friend);
            if (what.equals("release")) held.release();
            else if (what.equals("lay")) com.halcyon.entity.Surgery.check(friend);
            else friend.level().getEntitiesOfClass(com.halcyon.entity.Fallen.class, friend.getBoundingBox().inflate(4)).forEach(f -> {
                friend.setShiftKeyDown(what.endsWith("shoulder"));
                friend.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(what.equals("kit") ? com.halcyon.registry.ModItems.TRAUMA_KIT.get() : net.minecraft.world.item.Items.AIR));
                Halcyon.LOGGER.info("CHECK friend {} {}", what, f.interact(friend, net.minecraft.world.InteractionHand.MAIN_HAND));
                friend.setShiftKeyDown(false);
            });
            return;
        }
        if (what.equals("press")) { // friend press: the button of the lift they are in
            net.minecraft.core.BlockPos.betweenClosedStream(friend.blockPosition().offset(-4, -1, -4), friend.blockPosition().offset(4, 3, 4)).map(net.minecraft.core.BlockPos::immutable)
                .filter(at -> friend.level().getBlockEntity(at) instanceof com.halcyon.lift.LiftPanelEntity).min(java.util.Comparator.comparingDouble(at -> at.distToCenterSqr(friend.position()))) // the one in the car, not the one in the hall
                .ifPresent(at -> friend.level().getBlockState(at).useWithoutItem(friend.level(), friend, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false)));
            return;
        }
        if (what.startsWith("walk ")) { // friend walk DX DZ TICKS: that far each tick
            String[] by = what.split(" ");
            friendWalks = new double[] {Double.parseDouble(by[1]), Double.parseDouble(by[2]), Integer.parseInt(by[3])};
            return;
        }
        if (what.startsWith("operate ")) { // friend operate right|wrong|off: on whoever lies on a table near them
            friendOperates = what.substring(8);
            return;
        }
        if (what.startsWith("say ")) {
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.ServerChatEvent(friend, what.substring(4), net.minecraft.network.chat.Component.literal(what.substring(4))));
            return;
        }
        if (friend == null) {
            var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(java.util.UUID.fromString("5a0e8c1e-1111-4222-8333-444455556667"), "Marlow"), false);
            friend = new net.minecraft.server.level.ServerPlayer(server, me.serverLevel(), cookie.gameProfile(), cookie.clientInformation());
            var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            server.getPlayerList().placeNewPlayer(connection, friend, cookie);
            friend.setGameMode(GameType.SURVIVAL);
            friend.setInvulnerable(true);
            friend.setNoGravity(true);
            friend.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
            friend.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, com.tacz.guns.api.item.builder.GunItemBuilder.create().setId(net.minecraft.resources.ResourceLocation.parse("tacz:ak47")).setAmmoCount(30).build(server.registryAccess()));
        }
        String[] d = what.split(" ");
        friend.teleportTo(me.serverLevel(), me.getX() + Double.parseDouble(d[0]), me.getY(), me.getZ() + Double.parseDouble(d[1]), 180, 0);
    }

    private static int friendPulls, solving, helping;

    /** "solve N": does what is right on the nearest machine every N ticks, by looking at the part and using it. "friend help N": so does the friend. */
    private static void solve(Minecraft mc, MinecraftServer server) {
        var machine = solving > 0 || helping > 0 ? Machines.nearest() : null;
        if (machine == null) return;
        var me = server.getPlayerList().getPlayers().get(0);
        var at = machine.getBlockPos();
        if (solving > 0 && mc.level.getGameTime() % solving == 0) server.execute(() -> {
            int[] hint = com.halcyon.repair.Repairs.hint(me.serverLevel(), at);
            mc.execute(() -> Machines.work(machine, hint));
        });
        if (helping > 0 && friend != null && mc.level.getGameTime() % helping == helping / 2) server.execute(() -> com.halcyon.repair.Repairs.help(friend, at));
    }
    private static String friendOperates = "off";
    private static double[] friendWalks = {0, 0, 0};

    private static void walks() {
        if (friend == null || friendWalks[2]-- <= 0) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-friendWalks[0], friendWalks[1]));
        friend.setYRot(yaw);
        friend.setYBodyRot(yaw);
        friend.setYHeadRot(yaw);
        friend.setPos(friend.getX() + friendWalks[0], friend.getY(), friend.getZ() + friendWalks[1]);
    }

    /** On the server: a friend with both hands on whoever is in the locker, six times a second. */
    private static void pulls(MinecraftServer server) {
        if (friend == null || friendPulls <= 0 || --friendPulls % 3 != 0) return;
        friend.level().getEntitiesOfClass(com.halcyon.entity.Lodger.class, friend.getBoundingBox().inflate(6)).forEach(l -> friend.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, l.bodyAt().add(0, 0.3, 0)));
        friend.level().getEntitiesOfClass(com.halcyon.entity.Cocoon.class, friend.getBoundingBox().inflate(6)).forEach(c -> friend.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, c.belly()));
        friend.level().getEntitiesOfClass(com.halcyon.entity.Hollow.class, friend.getBoundingBox().inflate(6)).forEach(h -> friend.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.position().add(0, 1.2, 0)));
        com.halcyon.hunt.Prompts.push(friend);
    }

    private static double[] stalk;

    private static void stalks(Minecraft mc) {
        if (stalk != null) mc.level.getEntitiesOfClass(com.halcyon.entity.Hollow.class, mc.player.getBoundingBox().inflate(60), h -> h.deathTime == 0).stream().min(java.util.Comparator.comparingDouble(h -> h.distanceTo(mc.player))).ifPresent(h -> {
            net.minecraft.world.phys.Vec3 at = h.position().add(new net.minecraft.world.phys.Vec3(stalk[0], 0, stalk[1]).yRot(-h.getYRot() * net.minecraft.util.Mth.DEG_TO_RAD));
            mc.player.setPos(at.x, mc.player.getY(), at.z);
            mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.position().add(0, h.upright() ? 1.05 : 0.1, 0));
        });
    }

    /** The only kind of creature to aim at, or null for any. */
    private static String hunted;

    /** The nearest sac that is still whole, or the middle of it. */
    private static net.minecraft.world.phys.Vec3 aimAt(com.halcyon.entity.Paunch p, net.minecraft.world.phys.Vec3 from) {
        net.minecraft.world.phys.Vec3 best = p.position().add(0, 2.5, 0);
        double least = Double.MAX_VALUE;
        for (int i = 0; i < com.halcyon.entity.Paunch.SACS.length; i++) if (!p.open(i) && p.sacAt(i).distanceTo(from) < least) least = (best = p.sacAt(i)).distanceTo(from);
        return best;
    }

    private static String fightGun;
    private static int fight, fightRounds, fought, reloading;
    private static float lost, lastHealth;

    private static net.minecraft.world.phys.Vec3 was = net.minecraft.world.phys.Vec3.ZERO;

    /** On a real server: this game fights the Paunch by itself from when it wakes until it is dead, with whatever gun and ammunition it has been given. For tools/checks/paunch.sh. */
    public static void fights() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.getSingleplayerServer() != null) return;
            mc.options.pauseOnLostFocus = false;
            if (fight == 0 && (mc.player.isCreative() || mc.level.getEntitiesOfClass(com.halcyon.entity.Paunch.class, mc.player.getBoundingBox().inflate(40)).stream().noneMatch(p -> p.isAlive() && p.state() != com.halcyon.entity.Paunch.State.SLEEP))) return;
            play = "right";
            play(mc);
            if (fight == 0) {
                fight = 20 * 1500;
                fought = 0;
                lost = 0;
                lastHealth = mc.player.getHealth();
            }
            fight(mc, null);
        });
    }

    /** Runs from what it brings up and from what comes out of the floor, and shoots it whenever it can be hurt; and the small ones, once they are near. */
    private static void fight(Minecraft mc, MinecraftServer server) {
        fight--;
        fought++;
        var me = mc.player;
        float health = me.getHealth();
        if (health < lastHealth) lost += lastHealth - health;
        lastHealth = health;
        var all = mc.level.getEntitiesOfClass(com.halcyon.entity.Paunch.class, me.getBoundingBox().inflate(80));
        var keys = mc.options;
        if (all.isEmpty() || all.getFirst().isDeadOrDying() || fight <= 0) {
            Halcyon.LOGGER.info("CHECK fight over after {} s, dead {}, lost {} health", fought / 20, all.isEmpty() || all.getFirst().isDeadOrDying(), lost);
            fight = 0;
            for (var k : new net.minecraft.client.KeyMapping[] {keys.keyUp, keys.keyDown, keys.keyLeft, keys.keyRight, keys.keySprint}) k.setDown(false);
            return;
        }
        var p = all.getFirst();
        if (fought % 300 == 1) Halcyon.LOGGER.info("CHECK fight {} s: {} hp {} of {} sacs left {} lost {} dist {} cuds {} infection {} fps {}", fought / 20, p.state(), p.getHealth(), p.getMaxHealth(), 4 - p.broken(), lost, String.format("%.1f", p.distanceTo(me)),
                mc.level.getEntitiesOfClass(com.halcyon.entity.Cud.class, p.getBoundingBox().inflate(40), net.minecraft.world.entity.LivingEntity::isAlive).size(), String.format("%.2f", com.halcyon.infection.Infection.get(me)), mc.getFps());
        var gun = com.tacz.guns.api.item.IGun.getIGunOrNull(me.getMainHandItem());
        if (server == null) {
            if (gun != null && gun.getCurrentAmmoCount(me.getMainHandItem()) == 0 && fought % 10 == 0) com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator.fromLocalPlayer(me).reload();
            if (me.getY() < p.getY() - 1.5 && fought % 100 == 0) { // five seconds for the way back to a ladder and up
                Halcyon.LOGGER.info("CHECK fight fell in");
                me.connection.sendUnsignedCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f", p.getX() + 11.5, p.getY(), p.getZ()));
            }
            keys.keyJump.setDown(me.onGround() && fought % 8 == 0 && me.position().distanceTo(was) < 0.15);
            if (fought % 8 == 0) was = me.position();
        } else if (reloading > 0 && --reloading == 0) {
            String id = fightGun;
            int n = fightRounds;
            server.execute(() -> server.getPlayerList().getPlayers().get(0).setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, com.tacz.guns.api.item.builder.GunItemBuilder.create().setId(net.minecraft.resources.ResourceLocation.parse(id))
                    .setAmmoCount(n).setAmmoInBarrel(true).setFireMode(com.tacz.guns.api.item.gun.FireMode.AUTO).build(server.registryAccess())));
        } else if (reloading == 0 && (gun == null || gun.getCurrentAmmoCount(me.getMainHandItem()) == 0)) reloading = 70;
        net.minecraft.world.phys.Vec3 out = me.position().subtract(p.position()).multiply(1, 0, 1), round = new net.minecraft.world.phys.Vec3(-out.z, 0, out.x).normalize();
        float aside = net.minecraft.util.Mth.degreesDifferenceAbs(p.yBodyRot, (float) (net.minecraft.util.Mth.atan2(out.z, out.x) * net.minecraft.util.Mth.RAD_TO_DEG) - 90);
        boolean run = p.state() == com.halcyon.entity.Paunch.State.SPEW && p.clientStateAge > 12 && aside < 45 || p.state() == com.halcyon.entity.Paunch.State.RAIN && p.clientStateAge > 34
                || !mc.level.getEntitiesOfClass(com.halcyon.entity.Root.class, me.getBoundingBox().inflate(1.6)).isEmpty() || mc.level.getBlockState(me.blockPosition()).is(com.halcyon.registry.ModBlocks.PUDDLE.get());
        var near = mc.level.getEntitiesOfClass(com.halcyon.entity.Cud.class, me.getBoundingBox().inflate(server == null ? 4 : 7), c -> c.isAlive() && me.hasLineOfSight(c)).stream().min(java.util.Comparator.comparingDouble(c -> c.distanceTo(me)));
        double inner = server == null ? 10.8 : 9, off = out.length() < inner ? 0.5 : out.length() > inner + (server == null ? 1.8 : 3) ? -0.5 : 0;
        net.minecraft.world.phys.Vec3 way = round.add(out.normalize().scale(off));
        keys.keyUp.setDown(run);
        keys.keySprint.setDown(run);
        boolean still = server == null && aside > 45 && near.isEmpty(); // a gun shoots straighter
        keys.keyLeft.setDown(!run && !still && fought / 50 % 2 == 0);
        keys.keyRight.setDown(!run && !still && fought / 50 % 2 == 1);
        keys.keyDown.setDown(!run && out.length() < inner);
        var eye = net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES;
        if (run) me.lookAt(eye, me.getEyePosition().add(way));
        else {
            me.lookAt(eye, near.isPresent() ? near.get().position().add(0, 0.9, 0).add(near.get().position().subtract(near.get().xo, near.get().yo, near.get().zo).scale(3)) : aimAt(p, me.getEyePosition()));
            if (reloading == 0 && (near.isPresent() || p.out(1) > 0.45f && p.state() != com.halcyon.entity.Paunch.State.BURST)) com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator.fromLocalPlayer(me).shoot();
        }
    }

    private static void track(Minecraft mc) {
        mc.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, mc.player.getBoundingBox().inflate(100), m -> net.minecraft.world.entity.EntityType.getKey(m.getType()).getNamespace().equals(Halcyon.MODID)).stream()
                .min(java.util.Comparator.comparingDouble(m -> m.distanceTo(mc.player))).ifPresent(m -> {
                    Object state = m instanceof Inkhound h ? h.state() : m instanceof Seeper s ? s.state() : m instanceof Moth t ? t.state() : m instanceof Echo e ? e.state() : m instanceof Viper v ? v.state() : m instanceof Rosemaw r ? r.state() : m instanceof Butcher b ? b.state() : m instanceof com.halcyon.entity.Hollow o2 ? o2.state() + String.format(" on %.2f cut %.2f", o2.on(1), o2.cut(1)) : m instanceof com.halcyon.entity.Lodger l2 ? l2.state() + String.format(" deep %.2f", l2.deep(1)) : m instanceof VentRat r2 ? r2.state() : m instanceof com.halcyon.entity.Crawler c2 ? c2.state() : m instanceof com.halcyon.entity.Host h2 ? h2.stage() : m instanceof com.halcyon.entity.Titan p3 ? p3.state() : m instanceof com.halcyon.entity.Paunch p2 ? p2.state() : m instanceof com.halcyon.entity.Cud d2 ? d2.state() : "";
                    Halcyon.LOGGER.info("CHECK track {} {} {} dist {} hp {} infection {} z {} sprinting {}", tracked, m.getType().toShortString(), state, String.format("%.1f", m.distanceTo(mc.player)),
                            String.format("%.1f", mc.player.getHealth()), String.format("%.3f", Senses.infectionShown(1)), String.format("%.1f", mc.player.getZ()), mc.player.isSprinting());
                });
    }

    private static boolean fleeing;
    private static java.util.List<net.minecraft.world.phys.Vec3> flight = java.util.List.of();

    /** Runs for the elevator down of the maze, round every corner, as somebody would who knew the way. */
    private static void flee(Minecraft mc, MinecraftServer server) {
        if (!fleeing) return;
        boolean sat = mc.player.isPassenger();
        if (flight.isEmpty()) server.execute(() -> {
            var way = com.halcyon.facility.Maze.wayOut(server.getPlayerList().getPlayers().get(0));
            mc.execute(() -> flight = new java.util.ArrayList<>(way));
        });
        while (flight.size() > 1 && flight.get(0).subtract(mc.player.position()).horizontalDistanceSqr() < 1.4) flight.remove(0);
        boolean run = !sat && !flight.isEmpty() && flight.get(0).subtract(mc.player.position()).horizontalDistanceSqr() > 0.5;
        if (run) {
            var to = flight.get(0).subtract(mc.player.position());
            mc.player.setYRot((float) (net.minecraft.util.Mth.atan2(to.z, to.x) * net.minecraft.util.Mth.RAD_TO_DEG) - 90);
            mc.player.setXRot(2);
        }
        mc.options.keyUp.setDown(run);
        mc.options.keySprint.setDown(run);
        if (sat) fleeing = false;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (!started) {
            if (!(mc.screen instanceof TitleScreen) && !(mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)) return;
            started = true;
            mc.options.onboardAccessibility = false;
            mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            GameRules rules = new GameRules();
            mc.createWorldOpenFlows().createFreshLevel("halcyon-check-" + System.currentTimeMillis() / 1000,
                    new LevelSettings("Halcyon check", GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(4242L, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null || mc.level == null) return;
        if (friendWalks[2] > 0) server.execute(DevShots::walks);
        if (friendPulls > 0) server.execute(() -> pulls(server));
        if (friend != null && !friendOperates.equals("off")) server.execute(() -> com.halcyon.entity.Surgery.check(friend, friendOperates.equals("right")));
        play(mc);
        flee(mc, server);
        solve(mc, server);
        String showing = mc.screen == null ? "none" : mc.screen.getClass().getName();
        if (!showing.equals(screen)) Halcyon.LOGGER.info("CHECK screen {} in {} at tick {}", screen = showing, mc.level.dimension().location(), server.getTickCount());
        if (using || solving > 0 && Machines.pressed) mc.options.keyUse.setDown(true); // it lets go of it every tick
        if (tracking > 0 && ++tracked % tracking == 0) track(mc);
        if (fight > 0) {
            fight(mc, server);
            return;
        }
        if (aimTicks > 0) {
            aimTicks--;
            mc.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, mc.player.getBoundingBox().inflate(60)).stream()
                    .filter(h -> h.isAlive() && (h instanceof Inkhound || h instanceof Seeper || h instanceof Moth || h instanceof Echo || h instanceof Viper || h instanceof Rosemaw || h instanceof Butcher || h instanceof Swallower || h instanceof VentRat || h instanceof com.halcyon.entity.Crawler || h instanceof com.halcyon.entity.Host s2 && s2.stage() != com.halcyon.entity.Host.Stage.OPEN || h instanceof com.halcyon.entity.Hollow || h instanceof com.halcyon.entity.Lodger || h instanceof com.halcyon.entity.Paunch || h instanceof com.halcyon.entity.Titan || h instanceof com.halcyon.entity.Cud) && (hunted == null || net.minecraft.world.entity.EntityType.getKey(h.getType()).getPath().equals(hunted)))
                    .min(java.util.Comparator.comparingDouble(h -> h.distanceTo(mc.player))).ifPresentOrElse(h -> {
                        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h instanceof com.halcyon.entity.Titan t3 ? t3.aimed(mc.player.getEyePosition()) : h instanceof com.halcyon.entity.Paunch p3 ? aimAt(p3, mc.player.getEyePosition()) : h instanceof com.halcyon.entity.Cud ? h.position().add(0, 0.9, 0) : h instanceof com.halcyon.entity.Hollow ? h.getBoundingBox().getCenter() : h instanceof com.halcyon.entity.Lodger l ? aim == com.halcyon.hunt.BodyZone.HEAD ? l.headAt() : l.bodyAt() : h instanceof VentRat || h instanceof com.halcyon.entity.Crawler || h instanceof com.halcyon.entity.Host ? h.getBoundingBox().getCenter() : h instanceof com.halcyon.entity.BroodMother m2 && aim == com.halcyon.hunt.BodyZone.BELLY ? m2.bellyAt() : h instanceof Swallower w ? aim == com.halcyon.hunt.BodyZone.HEAD ? w.headAt() : w.bodyAt() : h instanceof Butcher b ? aim == com.halcyon.hunt.BodyZone.HEAD ? b.headAt() : b.chestAt() : h instanceof Rosemaw r ? r.center(aim == com.halcyon.hunt.BodyZone.HEAD ? Rosemaw.Zone.HEAD : Rosemaw.Zone.BODY) : h instanceof Viper v ? v.center(aim == com.halcyon.hunt.BodyZone.HEAD ? Viper.Zone.HEAD : aim == com.halcyon.hunt.BodyZone.BELLY ? Viper.Zone.HOOD : Viper.Zone.BODY) : h instanceof Echo e ? e.center(aim == com.halcyon.hunt.BodyZone.HEAD ? Echo.Zone.HEAD : aim == com.halcyon.hunt.BodyZone.NECK ? Echo.Zone.EAR : aim == com.halcyon.hunt.BodyZone.BELLY ? Echo.Zone.WING : Echo.Zone.BODY) : h instanceof Moth m ? m.center(aim == com.halcyon.hunt.BodyZone.HEAD ? Moth.Zone.HEAD : aim == com.halcyon.hunt.BodyZone.BELLY ? Moth.Zone.WING : Moth.Zone.BODY) : h instanceof Seeper s ? s.heart().add(aim == com.halcyon.hunt.BodyZone.BELLY ? 0.5 : 0, aim == com.halcyon.hunt.BodyZone.BELLY ? -0.75 : 0, 0) : aim.center((Inkhound) h));
                        if (shooting) com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator.fromLocalPlayer(mc.player).shoot();
                    }, () -> { // or straight ahead
                        if (shooting) com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator.fromLocalPlayer(mc.player).shoot();
                    });
            return;
        }
        stalks(mc);
        if (untilTicks > 0) {
            untilTicks--;
            if (com.halcyon.entity.Hideout.of(mc.player) != null && com.halcyon.entity.Hideout.of(mc.player).state().name().equals(until)
                    || mc.level.getEntitiesOfClass(Seeper.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(s -> s.state().name().equals(until))
                    || Machines.nearest() instanceof com.halcyon.repair.RepairEntity r3 && (until.equals("REPAIRED") && r3.finished() || until.equals("BLOWN") && Machines.wrong(r3))
                    || Puzzles.sees(until)
                    || until.startsWith("ENDING") && LastMoments.clock() >= Integer.parseInt("0" + until.substring(6))
                    || until.equals("ROOT") && !mc.level.getEntitiesOfClass(com.halcyon.entity.Root.class, mc.player.getBoundingBox().inflate(40)).isEmpty()
                    || PromptHud.current() != null && PromptHud.current().look().caption().equals(until)
                    || mc.level.getEntitiesOfClass(Inkhound.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(h -> h.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(Moth.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(m -> m.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(Echo.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(e -> e.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(Viper.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(v -> v.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(Rosemaw.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(r -> r.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(Butcher.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(b -> b.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(VentRat.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(r -> r.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Clinger.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(r -> r.state().name().equals(until))
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Lodger.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(l -> until.equals("LODGER_" + l.state().name()) || l.isDeadOrDying() && until.equals("LODGER_DEAD"))
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Crawler.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(c -> until.equals("CRAWLER_" + c.state().name()))
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Host.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(h -> until.equals((h.prisoner() ? "HOST_" : "SAC_") + h.stage().name()))
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.BroodMother.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(m -> until.equals("BROOD_BURST") && !m.full() || until.equals("BROOD_DEAD") && m.isDeadOrDying())
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Cast.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(m -> until.equals("CAST_BARE") && !m.shelled() || until.equals("CAST_DEAD") && m.isDeadOrDying())
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Titan.class, mc.player.getBoundingBox().inflate(90)).stream().anyMatch(m -> until.equals("TITAN_" + m.state().name()) || until.equals("TITAN_DEAD") && m.isDeadOrDying())
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Paunch.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(m -> until.equals("PAUNCH_" + m.state().name()) || until.equals("SACS_" + m.broken()) || until.equals("PAUNCH_DEAD") && m.isDeadOrDying())
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Cud.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(m -> until.equals("CUD_" + m.state().name()) || until.equals("CUD_DEAD") && m.isDeadOrDying())
                    || mc.level.getEntitiesOfClass(com.halcyon.entity.Hollow.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(h -> until.equals("HOLLOW_" + h.state().name()) || until.startsWith("HOLLOW_ON_") && h.on(1) >= Float.parseFloat(until.substring(10)) || until.startsWith("HOLLOW_CUT_") && h.cut(1) >= Float.parseFloat(until.substring(11)) || until.equals("HOLLOW_DEAD") && h.isDeadOrDying())
                    || until.equals("NO_LODGER") && mc.level.getEntitiesOfClass(com.halcyon.entity.Lodger.class, mc.player.getBoundingBox().inflate(60)).isEmpty()
                    || until.equals("EGGS") && com.halcyon.hunt.Clutch.has(mc.player)
                    || until.equals("NO_EGGS") && !com.halcyon.hunt.Clutch.has(mc.player)
                    || until.equals("DOWN") && com.halcyon.hunt.Down.is(mc.player)
                    || until.equals("UP") && !com.halcyon.hunt.Down.is(mc.player)
                    || until.equals("FREE") && mc.player.getVehicle() == null
                    || until.equals("HELD") && mc.player.getVehicle() instanceof com.halcyon.entity.Bound
                    || until.startsWith("HANDS_") && SurgeryView.check(until.substring(6))
                    || until.equals("CUT_OPEN") && mc.player.getVehicle() instanceof com.halcyon.entity.Surgery s1 && s1.cut() >= 1
                    || until.equals("EGG_OUT") && mc.player.getVehicle() instanceof com.halcyon.entity.Surgery s2 && s2.out(1)
                    || until.equals("EMPTY") && mc.player.getVehicle() instanceof com.halcyon.entity.Surgery s3 && s3.empty()
                    || until.startsWith("OPERATE") && mc.level.getEntitiesOfClass(Butcher.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(b -> b.state() == Butcher.State.OPERATE && b.clientStateAge >= Integer.parseInt("0" + until.substring(7)))
                    || until.startsWith("TAKEN_") && com.halcyon.entity.Taken.of(mc.player) instanceof com.halcyon.entity.Taken t0 && until.startsWith("TAKEN_" + t0.state().name() + "_") && t0.age(0) >= Integer.parseInt(until.substring(until.lastIndexOf('_') + 1))
                    || until.equals("BURROWED") && com.halcyon.hunt.Burrow.has(mc.player)
                    || mc.level.getEntitiesOfClass(Swallower.class, mc.player.getBoundingBox().inflate(60)).stream().anyMatch(w -> w.state().name().equals(until))) untilTicks = 0;
            return;
        }
        if (mashTicks > 0) {
            mc.options.keyJump.setDown(--mashTicks % 4 > 1);
            return;
        }
        if (useTicks > 0) {
            mc.options.keyUse.setDown(--useTicks > 0);
            return;
        }
        if (spinTicks > 0) spinTicks--;
        if (server.tickRateManager().isSprinting()) return; // "tick sprint N" has to get there first
        if (wait-- > 0) return;
        wait = 0;
        while (line < script.size()) {
            String s = script.get(line++).trim();
            if (s.isEmpty() || s.startsWith("#")) continue;
            String[] w = s.split(" ", 2);
            switch (w[0]) {
                case "wait" -> {
                    wait = Integer.parseInt(w[1]);
                    return;
                }
                case "shot" -> Screenshot.grab(mc.gameDirectory, w[1] + ".png", mc.getMainRenderTarget(), c -> {});
                case "gun" -> server.execute(() -> server.getPlayerList().getPlayers().get(0).setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                        com.tacz.guns.api.item.builder.GunItemBuilder.create().setId(net.minecraft.resources.ResourceLocation.parse(w[1]))
                                .setAmmoCount(30).setAmmoInBarrel(true).setFireMode(com.tacz.guns.api.item.gun.FireMode.AUTO).build(server.registryAccess())));
                case "fire" -> { // fire ZONE TICKS, always aimed at the nearest hound. On a Seeper, BELLY is the empty gel and the rest is its heart. On a Moth, BELLY is a wing. On an Echo, BELLY is a wing and NECK an ear. On a Viper, BELLY is the hood
                    shooting = true;
                    aim = com.halcyon.hunt.BodyZone.valueOf(w[1].split(" ")[0]);
                    aimTicks = Integer.parseInt(w[1].split(" ")[1]);
                    return;
                }
                case "fight" -> { // fight GUN ROUNDS SECONDS: against the Paunch the way somebody would who knows what they are doing. Says what it cost
                    String[] a = w[1].split(" ");
                    fightGun = a[0];
                    fightRounds = Integer.parseInt(a[1]);
                    fight = Integer.parseInt(a[2]) * 20;
                    fought = 0;
                    lost = 0;
                    lastHealth = mc.player.getHealth();
                    return;
                }
                case "shoot" -> com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator.fromLocalPlayer(mc.player).shoot(); // one shot at whatever is in front
                case "flesh" -> { // flesh [on|off|plain]: how much there is, or not drawn, or as with a shader pack
                    if (w.length > 1) FleshRenderer.forced = w[1];
                    Halcyon.LOGGER.info("CHECK flesh {}", FleshRenderer.state());
                }
                case "hunt" -> hunted = w[1].equals("any") ? null : w[1]; // hunt crawler: aim only at those
                case "play" -> play = w[1];
                case "stalk" -> stalk = w[1].equals("off") ? null : java.util.Arrays.stream(w[1].split(" ")).mapToDouble(Double::parseDouble).toArray(); // stalk LEFT AHEAD: stays there beside the nearest Hollow and looks at it
                case "flee" -> { // flee on: runs to the elevator down of the maze and sits down in it
                    fleeing = w[1].equals("on");
                    flight = java.util.List.of();
                }
                case "solve" -> {
                    solving = Integer.parseInt(w[1]);
                    if (solving == 0) mc.options.keyUse.setDown(Machines.pressed = false);
                }
                case "poke" -> { // poke N: uses that part of the nearest machine once
                    if (Machines.nearest() != null) Machines.poke(Machines.nearest(), Integer.parseInt(w[1]));
                }
                case "type" -> mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), Integer.parseInt(w[1]), 0, org.lwjgl.glfw.GLFW.GLFW_PRESS, 0); // type N: that key, by its GLFW number
                case "graft" -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.halcyon.network.GraftPayload(w.length > 1)); // graft: what the key for it does. "graft rude": the other key
                case "mobs" -> server.execute(() -> { // mobs: where everything alive or lying about near the player is, and how it is
                    var me = server.getPlayerList().getPlayers().get(0);
                    for (var e : me.serverLevel().getEntities(me, me.getBoundingBox().inflate(40)))
                        Halcyon.LOGGER.info("CHECK mob {} at {} from me {} {}", e.getType().toShortString(), String.format("%.1f %.1f %.1f", e.getX(), e.getY(), e.getZ()), String.format("%.1f", e.distanceTo(me)), e instanceof net.minecraft.world.entity.LivingEntity l ? String.format("hp %.1f of %.0f slow %s target %s%s", l.getHealth(), l.getMaxHealth(), l.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), l instanceof net.minecraft.world.entity.Mob m ? m.getTarget() : null, l instanceof Butcher b ? " " + b.state() : "") : e instanceof net.minecraft.world.entity.item.ItemEntity i ? i.getItem().toString() : "");
                });
                case "over" -> { // over X Y SECONDS: with the scalpel over a friend, the head turns to that place on them
                    String[] to = w[1].split(" ");
                    SurgeryView.aim(Float.parseFloat(to[0]), Float.parseFloat(to[1]), Float.parseFloat(to[2]));
                }
                case "holds" -> Halcyon.LOGGER.info("CHECK hand {}", SurgeryView.tells());
                case "control" -> Control.rule(w[1]); // control work|fail|none: what an operator makes of the nearest surgery on their floor
                case "operate" -> Operating.auto = w[1]; // operate right|wrong|off: plays the surgery by itself
                case "track" -> { // track N: a short line about the nearest creature every N ticks, 0 for none
                    tracking = Integer.parseInt(w[1]);
                    tracked = 0;
                }
                case "watch" -> {
                    shooting = false;
                    aim = com.halcyon.hunt.BodyZone.CHEST;
                    aimTicks = Integer.parseInt(w[1]);
                    return;
                }
                case "until" -> { // until STATE TICKS: wait for a creature to be doing that, or for the prompt with that caption, or, with ENDING40, for 40 ticks into their death
                    until = w[1].split(" ")[0];
                    untilTicks = Integer.parseInt(w[1].split(" ")[1]);
                    return;
                }
                case "board" -> { // board N: the same for the one who steps into a lift
                    if (BoardingView.age() < Integer.parseInt(w[1]) && ++parted < 600) {
                        line--;
                        return;
                    }
                }
                case "rush", "ride", "turning" -> { // rush N: the same for the run into the lift. ride N: for the lamps of the car on the last way up, from when they come back. turning N: for somebody who turns in it
                    int far = w[0].equals("rush") ? RushView.age() : w[0].equals("ride") ? LiftRide.guests() : TurningView.age();
                    if (far < Integer.parseInt(w[1]) && ++parted < 900) {
                        line--;
                        return;
                    }
                }
                case "part" -> { // part N: until what happens at the doors of a lift is N ticks old, or for 30 seconds if nothing does
                    if (PartingView.age() < Integer.parseInt(w[1]) && ++parted < 600) {
                        line--;
                        return;
                    }
                }
                case "scene" -> { // scene N: until the scene of a boss is N ticks old, or for 30 seconds if there is none
                    if (ShowingView.age() < Integer.parseInt(w[1]) && ++parted < 600) {
                        line--;
                        return;
                    }
                    parted = 0;
                }
                case "mash" -> {
                    mashTicks = Integer.parseInt(w[1]);
                    return;
                }
                case "use" -> {
                    useTicks = Integer.parseInt(w[1]);
                    return;
                }
                case "view" -> mc.options.setCameraType(w[1].equals("back") ? net.minecraft.client.CameraType.THIRD_PERSON_BACK
                        : w[1].equals("front") ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.FIRST_PERSON);
                case "film" -> film(mc, w[1]);
                case "vision" -> Goggles.hold(w[1]); // vision nvg|thermal|digital|...|off: look through goggles from Fracture Point
                case "fps" -> Halcyon.LOGGER.info("CHECK fps {} {} ms {}", mc.getFps(), mc.getFrameTimeNs() / 1000000, w.length > 1 ? w[1] : "");
                case "textures" -> { // textures: which of the big ones are on the graphics card
                    Halcyon.LOGGER.info("CHECK textures {}", HdTexture.report());
                }
                case "originals" -> HdTexture.originals(w[1].equals("off") ? null : w[1]); // originals FOLDER|off: the textures as they were before the build shrank them
                case "detail" -> { // detail N|auto: creatures with their triangles halved N times, or as many as the distance wants
                    HoundMesh.forced = w[1].equals("auto") ? -1 : Integer.parseInt(w[1]);
                    HoundMesh.fullTriangles = HoundMesh.drawnTriangles = 0;
                }
                case "triangles" -> Halcyon.LOGGER.info("CHECK triangles {} drawn of {}", HoundMesh.drawnTriangles, HoundMesh.fullTriangles);
                case "hud" -> mc.options.hideGui = w[1].equals("off");
                case "look" -> { // look YAW PITCH
                    mc.player.setYRot(Float.parseFloat(w[1].split(" ")[0]));
                    mc.player.setXRot(Float.parseFloat(w[1].split(" ")[1]));
                }
                case "turn" -> { // turn RIGHT PITCH: so many degrees to the right of where they look now
                    mc.player.setYRot(mc.player.getYRot() + Float.parseFloat(w[1].split(" ")[0]));
                    mc.player.setXRot(Float.parseFloat(w[1].split(" ")[1]));
                }
                case "spin" -> { // spin RIGHT UP TICKS: turns the head by so many degrees a tick
                    String[] by = w[1].split(" ");
                    spinRight = Float.parseFloat(by[0]);
                    spinUp = Float.parseFloat(by[1]);
                    spinTicks = Integer.parseInt(by[2]);
                }
                case "gunweight" -> { // gunweight on|off|LABEL: how the gun is held, or whether it has any weight at all
                    if (w[1].equals("on") || w[1].equals("off")) {
                        ClientConfig.GUN_LIFT.set(w[1].equals("on"));
                        ClientConfig.GUN_SWING.set(w[1].equals("on") ? 1.0 : 0.0);
                    }
                    Halcyon.LOGGER.info("CHECK gunweight {} {}", w[1], GunWeight.report());
                }
                case "sights" -> com.tacz.guns.client.input.AimKey.setControllerAimDown(w[1].equals("on")); // sights on|off: aims down them
                case "key" -> { // key sneak|sprint|forward|use on|off
                    boolean on = w[1].endsWith(" on");
                    if (w[1].startsWith("use")) {
                        using = on;
                        if (on) net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey());
                    }
                    else (w[1].startsWith("sneak") ? mc.options.keyShift : w[1].startsWith("jump") ? mc.options.keyJump : w[1].startsWith("back") ? mc.options.keyDown : w[1].startsWith("sprint") ? mc.options.keySprint : mc.options.keyUp).setDown(on);
                }
                case "hold" -> Halcyon.LOGGER.info("CHECK hold {}", w[1]); // hold KEY down|up: voice.sh presses the real key, which some mods insist on
                case "say" -> Halcyon.LOGGER.info("CHECK say {}", w[1]); // tools/checks/voice.sh plays that sound into the microphone
                case "respawn" -> mc.player.respawn();
                case "interact" -> { // what TaCZ's key does to a block with a gun in hand, which it does not do in a window without focus
                    boolean may = mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && com.tacz.guns.config.util.InteractKeyConfigRead.canInteractBlock(mc.level.getBlockState(hit.getBlockPos()));
                    Halcyon.LOGGER.info("CHECK interact may {}", may);
                    if (may) try {
                        var use = Minecraft.class.getDeclaredMethod("startUseItem");
                        use.setAccessible(true);
                        com.tacz.guns.client.input.InteractKey.INTERACT_KEY.setDown(true);
                        use.invoke(mc);
                        com.tacz.guns.client.input.InteractKey.INTERACT_KEY.setDown(false);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }
                case "peek" -> server.execute(() -> { // the Lodgers nearby look out of their lockers
                    var me = server.getPlayerList().getPlayers().get(0);
                    for (var at : net.minecraft.core.BlockPos.betweenClosed(me.blockPosition().offset(-16, -4, -16), me.blockPosition().offset(16, 4, 16)))
                        if (me.level().getBlockEntity(at) instanceof com.halcyon.deco.StorageEntity box && box.lodged()) com.halcyon.facility.Lodgings.lookOut(me.serverLevel(), box);
                });
                case "keep" -> server.execute(() -> { // keep X Y Z: the Surgeon of the operating table there
                    String[] at = w[1].split(" ");
                    com.halcyon.entity.Surgeon.keep(server.getPlayerList().getPlayers().get(0).serverLevel(), new net.minecraft.core.BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2])), net.minecraft.core.Direction.NORTH);
                });
                case "surgeon" -> server.execute(() -> { // surgeon off LIMB | sew WHERE WHAT | dose WHICH | trap: what the mad surgeon does to people, to the first player. What is sewn on is the friend's. "surgeon log": how the two of them are
                    String[] how = w[1].split(" ");
                    var me = server.getPlayerList().getPlayers().get(0);
                    switch (how[0]) {
                        case "off" -> com.halcyon.surgeon.LimbSawItem.off(me, me, com.halcyon.limb.Limb.valueOf(how[1]));
                        case "sew" -> {
                            var what = com.halcyon.limb.Limb.valueOf(how[2]);
                            com.halcyon.limb.Body.sew(me, com.halcyon.limb.Limb.valueOf(how[1]), new com.halcyon.limb.Arms.Owner(friend.getUUID(), "Marlow", what.right(), what.leg()));
                        }
                        case "dose" -> com.halcyon.surgeon.Dose.valueOf(how[1]).into(me);
                        case "trap" -> com.halcyon.facility.Trials.shut(me, Integer.parseInt(how[1]));
                        case "face" -> { // surgeon face YAW: the friend turns that way, all of them, and wherever it is known. They do not tick, so their body would stay as it was
                            float yaw = Float.parseFloat(how[1]);
                            friend.setYRot(yaw);
                            friend.setYHeadRot(yaw);
                            friend.setYBodyRot(yaw);
                            me.serverLevel().getChunkSource().broadcast(friend, new net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket(friend));
                            me.serverLevel().getChunkSource().broadcast(friend, new net.minecraft.network.protocol.game.ClientboundRotateHeadPacket(friend, (byte) (yaw * 256 / 360)));
                        }
                        case "stranger" -> { // surgeon stranger: the friend, who is no operator, tries all of them on the first player
                            for (var x : me.getInventory().items) if (x.getItem() instanceof com.halcyon.surgeon.SyringeItem || x.getItem() instanceof com.halcyon.surgeon.LimbSawItem || x.getItem() instanceof com.halcyon.surgeon.HeadTrapItem) {
                                friend.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, x.copy());
                                Halcyon.LOGGER.info("CHECK stranger {} {} looks at {}", x.getHoverName().getString(), x.getItem().use(friend.level(), friend, net.minecraft.world.InteractionHand.MAIN_HAND).getResult(), com.halcyon.surgeon.Aim.whom(friend));
                            }
                        }
                        case "aim" -> Halcyon.LOGGER.info("CHECK aim {} {}", com.halcyon.surgeon.Aim.at(me, false), com.halcyon.surgeon.Aim.at(me, true));
                        default -> {
                            for (var p : friend == null ? List.of(me) : List.of(me, friend)) Halcyon.LOGGER.info("CHECK body {} {} lost {} none {} main {} off hand {} speed {} scale {} eggs {} rat {} trap {} fit {} pose {} in {} hp {} carries {}", p.getGameProfile().getName(), com.halcyon.limb.Body.of(p).slots(),
                                    com.halcyon.limb.Arms.lost(p), com.halcyon.limb.Arms.none(p), p.getMainArm(), p.getOffhandItem(), p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED), p.getScale(), com.halcyon.hunt.Clutch.has(p), com.halcyon.hunt.Burrow.has(p),
                                    p.getData(com.halcyon.registry.ModAttachments.JAW_TRAP), com.halcyon.infection.Fits.fit(p), p.getPose(), p.getVehicle() instanceof com.halcyon.entity.Fallen f ? f.strapped() ? "strapped" : f.asleep() ? "asleep" : "down" : p.getVehicle(), p.getHealth(),
                                    p.getInventory().items.stream().filter(x -> !x.isEmpty()).map(x -> x.getHoverName().getString()).toList());
                        }
                    }
                });
                case "friend" -> server.execute(() -> friend(server, w[1])); // friend DX DZ: a second player, that far from the first. "friend say TEXT", "friend off"
                case "touch" -> { // a real right click on whatever is under the crosshair, creatures too
                    Halcyon.LOGGER.info("CHECK touch {}", mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult e ? e.getEntity().getClass().getSimpleName() : mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? mc.level.getBlockState(b.getBlockPos()).toString() : "nothing");
                    try {
                        var use = Minecraft.class.getDeclaredMethod("startUseItem");
                        use.setAccessible(true);
                        use.invoke(mc);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }
                case "sluice" -> server.execute(() -> { // sluice N: stand in front of the Nth gate of the nearest Long Man and look at its wheel. "sluice shut": shut them all. "sluice" alone: how they are, and he, on the server
                    var me = server.getPlayerList().getPlayers().get(0);
                    for (var m : me.serverLevel().getEntitiesOfClass(com.halcyon.entity.LongMan.class, me.getBoundingBox().inflate(60))) if (m.run() != null) {
                        StringBuilder all = new StringBuilder();
                        for (int g : m.run().gates) {
                            if (w.length > 1 && w[1].equals("shut")) com.halcyon.deco.Mains.Sluice.set(me.serverLevel(), m.run().cells.get(g), true);
                            all.append(' ').append(g).append(me.level().getBlockState(m.run().cells.get(g)).getValue(com.halcyon.deco.Mains.Sluice.SHUT) ? " shut" : " open");
                        }
                        Halcyon.LOGGER.info("CHECK sluices{} {} {}", all, m.state(), m.about());
                        if (w.length < 2 || w[1].equals("shut")) continue;
                        String[] n = w[1].split(" "); // "sluice N wheel": the coolant wheel of the stretch from there on
                        var at = n.length > 1 ? m.wheel(me.serverLevel(), Integer.parseInt(n[0])) : m.run().cells.get(m.run().gates[Integer.parseInt(n[0])]);
                        Vec3 out = Vec3.atLowerCornerOf(me.level().getBlockState(at).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING).getNormal()), to = Vec3.atCenterOf(at).add(out.scale(1.9)).subtract(0, 1.5, 0);
                        me.teleportTo(me.serverLevel(), to.x, to.y, to.z, (float) (net.minecraft.util.Mth.atan2(-out.z, -out.x) * net.minecraft.util.Mth.RAD_TO_DEG) - 90, 4);
                    }
                });
                case "log" -> {
                    for (com.halcyon.entity.Clinger c : mc.level.getEntitiesOfClass(com.halcyon.entity.Clinger.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK clinger {} hp {} dist {} wet {}", c.state(), c.getHealth(), String.format("%.1f", c.distanceTo(mc.player)), c.isInWater());
                    server.getPlayerList().getPlayers().forEach(p -> Halcyon.LOGGER.info("CHECK diver hp {} air {} tank {} suit {} under {} at {}", p.getHealth(), p.getAirSupply(), com.halcyon.dive.AirTankItem.air(com.halcyon.dive.Diving.tank(p)),
                            com.halcyon.dive.Diving.suited(p), com.halcyon.dive.Diving.under(p), String.format("%.1f %.1f %.1f", p.getX(), p.getY(), p.getZ())));
                    for (Inkhound h : mc.level.getEntitiesOfClass(Inkhound.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK hound {} hp {} dist {} legs lost {} y {}", h.state(), h.getHealth(),
                                String.format("%.1f", h.distanceTo(mc.player)), h.legsLost(), String.format("%.1f", h.getY()));
                    for (Seeper h : mc.level.getEntitiesOfClass(Seeper.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK seeper {} hp {} dist {} at {}", h.state(), h.getHealth(), String.format("%.1f", h.distanceTo(mc.player)), h.position());
                    for (Moth m : mc.level.getEntitiesOfClass(Moth.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK moth {} hp {} dist {} wings torn {} at {}", m.state(), m.getHealth(), String.format("%.1f", m.distanceTo(mc.player)), String.format("%.2f", m.tornWings()), m.position());
                    for (Echo e : mc.level.getEntitiesOfClass(Echo.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK echo {} hp {} dist {} wings torn {} at {}", e.state(), e.getHealth(), String.format("%.1f", e.distanceTo(mc.player)), String.format("%.2f", e.tornWings()), e.position());
                    for (Viper v : mc.level.getEntitiesOfClass(Viper.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK viper {} hp {} dist {} at {} doses {}", v.state(), v.getHealth(), String.format("%.1f", v.distanceTo(mc.player)), v.position(), com.halcyon.hunt.Venom.doses(mc.player));
                    for (Rosemaw r : mc.level.getEntitiesOfClass(Rosemaw.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK rosemaw {} hp {} dist {} colour {} at {} scent {}", r.state(), r.getHealth(), String.format("%.1f", r.distanceTo(mc.player)), String.format("%.2f", r.colour()), r.position(), com.halcyon.hunt.Scent.depth(mc.player));
                    for (Swallower w2 : mc.level.getEntitiesOfClass(Swallower.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK swallower {} hp {} dist {} at {} player {} hp {}", w2.state(), w2.getHealth(), String.format("%.1f", w2.distanceTo(mc.player)), w2.position(), mc.player.position(), mc.player.getHealth());
                    server.execute(() -> {
                        var me = server.getPlayerList().getPlayers().get(0);
                        int n = 0;
                        StringBuilder in = new StringBuilder();
                        for (var at : net.minecraft.core.BlockPos.betweenClosed(me.blockPosition().offset(-48, -8, -48), me.blockPosition().offset(48, 8, 48)))
                            if (me.level().getBlockEntity(at) instanceof com.halcyon.deco.StorageEntity box && box.kind() == com.halcyon.deco.Storage.Kind.LOCKER) {
                                n++;
                                if (box.lodged()) in.append(' ').append(at.toShortString()).append(String.format(" (%.0f away)", Math.sqrt(at.distSqr(me.blockPosition()))));
                            }
                        Halcyon.LOGGER.info("CHECK lockers {} lodged{}", n, in);
                        if (friend != null) Halcyon.LOGGER.info("CHECK friend hp {} at {} held {}", friend.getHealth(), friend.position(), friend.getVehicle());
                    });
                    for (com.halcyon.entity.Hollow h : mc.level.getEntitiesOfClass(com.halcyon.entity.Hollow.class, mc.player.getBoundingBox().inflate(90)))
                        Halcyon.LOGGER.info("CHECK hollow {} on {} cut {} hp {} at {} dist {} room {}", h.isDeadOrDying() ? "DEAD" : h.state(), String.format("%.2f", h.on(1)), String.format("%.2f", h.cut(1)), h.getHealth(), h.position(), String.format("%.1f", h.distanceTo(mc.player)), h.clientRoom);
                    for (com.halcyon.entity.Lodger l : mc.level.getEntitiesOfClass(com.halcyon.entity.Lodger.class, mc.player.getBoundingBox().inflate(64)))
                        Halcyon.LOGGER.info("CHECK lodger {} deep {} hp {} dist {}", l.state(), String.format("%.2f", l.deep(1)), l.getHealth(), String.format("%.1f", l.distanceTo(mc.player)));
                    for (com.halcyon.entity.BroodMother m : mc.level.getEntitiesOfClass(com.halcyon.entity.BroodMother.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK brood mother {} full {} hp {}", m.state(), m.full(), m.getHealth());
                    Halcyon.LOGGER.info("CHECK crawlers {} hosts {}", mc.level.getEntitiesOfClass(com.halcyon.entity.Crawler.class, mc.player.getBoundingBox().inflate(128), net.minecraft.world.entity.LivingEntity::isAlive).stream().map(c -> c.state().name()).toList(),
                            mc.level.getEntitiesOfClass(com.halcyon.entity.Host.class, mc.player.getBoundingBox().inflate(128)).stream().map(h -> (h.prisoner() ? "prisoner " : "sac ") + h.stage() + (h.spoilt() ? " spoilt" : "")).toList());
                    for (VentRat r : mc.level.getEntitiesOfClass(VentRat.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK rat {} hp {} dist {} at {} climbing {} host {}", r.state(), r.getHealth(), String.format("%.1f", r.distanceTo(mc.player)), r.position(), r.climbing(), r.host() != null);
                    Halcyon.LOGGER.info("CHECK eggs {} left {} rides {} young {}", com.halcyon.hunt.Clutch.has(mc.player), com.halcyon.hunt.Clutch.left(mc.player), mc.player.getVehicle(), mc.level.getEntitiesOfClass(com.halcyon.entity.Weaverling.class, mc.player.getBoundingBox().inflate(40)).size());
                    for (com.halcyon.entity.Surgery op : mc.level.getEntitiesOfClass(com.halcyon.entity.Surgery.class, mc.player.getBoundingBox().inflate(40)))
                        Halcyon.LOGGER.info("CHECK surgery cut {} vitals {} empty {} hands {} patient {}", op.cut(), String.format("%.2f", op.vitals()), op.empty(), op.hands(), op.occupant());
                    Halcyon.LOGGER.info("CHECK arm lost {} off hand {} riding {} at {}", com.halcyon.limb.Arms.lost(mc.player), mc.player.getOffhandItem(), mc.player.getVehicle(), mc.player.position());
                    for (com.halcyon.limb.ArmJar j : mc.level.getEntitiesOfClass(com.halcyon.limb.ArmJar.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK jar of {} dist {} at {}", j.owner(), String.format("%.1f", j.distanceTo(mc.player)), j.position());
                    for (com.halcyon.entity.Fallen f : mc.level.getEntitiesOfClass(com.halcyon.entity.Fallen.class, mc.player.getBoundingBox().inflate(64)))
                        Halcyon.LOGGER.info("CHECK fallen {} left {} holder {} lifted {} at {}", f.occupant(), f.occupant() == null ? 0 : f.occupant().getData(com.halcyon.registry.ModAttachments.BLEEDING), f.holder(), f.lifted(), f.position());
                    Halcyon.LOGGER.info("CHECK down {} left {}", com.halcyon.hunt.Down.is(mc.player), mc.player.getData(com.halcyon.registry.ModAttachments.BLEEDING));
                    Halcyon.LOGGER.info("CHECK burrowed {} left {}", com.halcyon.hunt.Burrow.has(mc.player), com.halcyon.hunt.Burrow.left(mc.player));
                    for (Butcher b : mc.level.getEntitiesOfClass(Butcher.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK {} {} hp {} dist {} at {}", b.getType().toShortString(), b.state(), b.getHealth(), String.format("%.1f", b.distanceTo(mc.player)), b.position());
                    for (com.halcyon.entity.Cast f : mc.level.getEntitiesOfClass(com.halcyon.entity.Cast.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK cast shelled {} heat {} slag {} hot {} burning {}", f.shelled(), String.format("%.2f", f.heat(1)), net.minecraft.core.BlockPos.betweenClosedStream(f.blockPosition().offset(-10, -2, -10), f.blockPosition().offset(10, 2, 10)).filter(at -> mc.level.getBlockState(at).getBlock() instanceof com.halcyon.deco.Slag).count(),
                                mc.getSingleplayerServer() == null ? 0 : mc.getSingleplayerServer().getPlayerList().getPlayers().stream().map(p -> String.format("%.2f", com.halcyon.hunt.Heat.get(p))).toList(), mc.player.isOnFire());
                    for (com.halcyon.entity.Titan f : mc.level.getEntitiesOfClass(com.halcyon.entity.Titan.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK {} {} hp {} of {} dist {} at {} {}", f.getType().toShortString(), f.state(), f.getHealth(), f.getMaxHealth(), String.format("%.1f", f.distanceTo(mc.player)), f.position(), f.about());
                    for (com.halcyon.entity.Paunch f : mc.level.getEntitiesOfClass(com.halcyon.entity.Paunch.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK paunch {}{} hp {} of {} sacs {} {} {} {} brings {} dist {} cuds {} (up {}) puddles {}", f.state(), f.out(1) > 0.45f ? "" : " (drawn in)", f.getHealth(), f.getMaxHealth(), String.format("%.2f", f.left(0)), String.format("%.2f", f.left(1)), String.format("%.2f", f.left(2)), String.format("%.2f", f.left(3)), f.bringing(), String.format("%.1f", f.distanceTo(mc.player)),
                                mc.level.getEntitiesOfClass(com.halcyon.entity.Cud.class, f.getBoundingBox().inflate(40), net.minecraft.world.entity.LivingEntity::isAlive).size(), mc.level.getEntitiesOfClass(com.halcyon.entity.Cud.class, f.getBoundingBox().inflate(40), c -> c.isAlive() && c.getY() > f.getY() - 1).size(), net.minecraft.core.BlockPos.betweenClosedStream(f.blockPosition().offset(-16, -2, -16), f.blockPosition().offset(16, 2, 16)).filter(at -> mc.level.getBlockState(at).getBlock() instanceof com.halcyon.deco.Puddle).count());
                    for (com.halcyon.entity.Frost f : mc.level.getEntitiesOfClass(com.halcyon.entity.Frost.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK frost crusted {} rime {} chill {} air {} moving {}", f.crusted(), net.minecraft.core.BlockPos.betweenClosedStream(f.blockPosition().offset(-10, -2, -10), f.blockPosition().offset(10, 2, 10)).filter(at -> mc.level.getBlockState(at).getBlock() instanceof com.halcyon.deco.Rime).count(),
                                String.format("%.2f", (double) mc.player.getPercentFrozen()), mc.player.getAirSupply(), String.format("%.3f", mc.player.getDeltaMovement().horizontalDistance()));
                    for (com.halcyon.entity.Guise g : mc.level.getEntitiesOfClass(com.halcyon.entity.Guise.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK guise disguised {} look {} name {} box {} map {}", g.disguised(), g.look(), g.getName().getString(), g.getBoundingBox().getSize(), g.mapLook());
                    for (com.halcyon.entity.Likeness k : mc.level.getEntitiesOfClass(com.halcyon.entity.Likeness.class, mc.player.getBoundingBox().inflate(128)))
                        Halcyon.LOGGER.info("CHECK likeness disguised {} owner {} items {} crouching {} name {} friend {}", k.disguised(), k.look().getString("Name"), k.look().getCompound("Items").getAllKeys(), k.crouching(), k.getName().getString(), friend == null ? "none" : String.format("%.1f from me, %.1f from it", friend.distanceTo(mc.player), friend.distanceTo(k)));
                    for (com.halcyon.entity.Remains r : mc.level.getEntitiesOfClass(com.halcyon.entity.Remains.class, mc.player.getBoundingBox().inflate(64)))
                        Halcyon.LOGGER.info("CHECK remains upper {} at {} ground {} screen {}", r.upper(), r.position(), r.onGround(), mc.screen);
                    for (com.halcyon.entity.Ending e : mc.level.getEntitiesOfClass(com.halcyon.entity.Ending.class, mc.player.getBoundingBox().inflate(64)))
                        Halcyon.LOGGER.info("CHECK ending {} clock {} at {} by {} screen {}", e.kind(), e.clock, e.position(), e.by(), mc.screen);
                    for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) if (net.minecraft.world.entity.EntityType.getKey(e.getType()).getNamespace().equals("corpse"))
                        Halcyon.LOGGER.info("CHECK corpse {} at {} yaw {} seen {} floats {} box {}", e.getId(), e.position(), e.getYRot(), mc.getEntityRenderDispatcher().shouldRender(e, new net.minecraft.client.renderer.culling.Frustum(new org.joml.Matrix4f(), new org.joml.Matrix4f()) { @Override public boolean isVisible(net.minecraft.world.phys.AABB box) { return true; } }, e.getX(), e.getY(), e.getZ()), e.isNoGravity(), e.getBoundingBox());
                    server.getPlayerList().getPlayers().forEach(p -> Halcyon.LOGGER.info("CHECK head data {}", p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).get(net.minecraft.core.component.DataComponents.CUSTOM_DATA)));
                    Halcyon.LOGGER.info("CHECK time {} carries {} wears {} screen {} drops {}", server.overworld().getGameTime(), mc.player.getInventory().items.stream().filter(i -> !i.isEmpty()).toList(), mc.player.getInventory().armor.stream().filter(i -> !i.isEmpty()).toList(), mc.screen, mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, mc.player.getBoundingBox().inflate(64)).size());
                    server.getPlayerList().getPlayers().forEach(p -> Halcyon.LOGGER.info("CHECK pulse {} riding {} y {}", String.format("%.2f", com.halcyon.hunt.Pulse.get(p)), p.getVehicle() != null, String.format("%.1f", p.getY())));
                    server.getPlayerList().getPlayers().forEach(p -> Halcyon.LOGGER.info("CHECK stamina {} winded {} shown {} winded {} sprinting {} there {} z {}", String.format("%.2f", com.halcyon.hunt.Stamina.get(p)), com.halcyon.hunt.Stamina.winded(p), String.format("%.2f", Panting.left()), Panting.winded(), mc.player.isSprinting(), p.isSprinting(), String.format("%.1f", p.getZ())));
                    server.getPlayerList().getPlayers().forEach(p -> Halcyon.LOGGER.info("CHECK fit {} infection {} alive {} ammo {}", com.halcyon.infection.Fits.fit(p), com.halcyon.infection.Infection.get(p), p.isAlive(), p.getMainHandItem().getItem() instanceof com.tacz.guns.api.item.IGun g ? g.getCurrentAmmoCount(p.getMainHandItem()) : -1));
                    server.getPlayerList().getPlayers().forEach(p -> Halcyon.LOGGER.info("CHECK graft {} hp {} of {} carries {} speed {}", com.halcyon.graft.Grafts.of(p), p.getHealth(), p.getMaxHealth(), p.getInventory().items.stream().filter(i -> com.halcyon.graft.Graft.of(i) != com.halcyon.graft.Graft.NONE).toList(), String.format("%.3f", p.getSpeed())));
                    Halcyon.LOGGER.info("CHECK player hp {} infection {} alive {} pose {}", mc.player.getHealth(),
                            String.format("%.3f", Senses.infectionShown(1)), mc.player.isAlive(), mc.player.getPose());
                }
                case "radio" -> HalcyonClient.RADIO.setDown(w[1].equals("down")); // radio down|up: the key to talk on it
                case "flashlight" -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.halcyon.network.FlashlightPayload());
                case "click" -> { // what is looked at
                    var hit = (net.minecraft.world.phys.BlockHitResult) mc.player.pick(4.5, 1, false);
                    Halcyon.LOGGER.info("CHECK click {} at {} from {}", mc.level.getBlockState(hit.getBlockPos()).getBlock(), hit.getBlockPos().toShortString(), mc.player.position());
                    mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                }
                case "hit" -> { // strikes what is looked at with what is in the hand
                    if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit) mc.gameMode.attack(mc.player, hit.getEntity());
                    else Halcyon.LOGGER.info("CHECK hit nothing: {}", mc.hitResult == null ? null : mc.hitResult.getType());
                }
                case "strike" -> { // turns to the nearest creature within reach and strikes it, once the weapon is ready again. Says what it did
                    double reach = mc.player.entityInteractionRange() + 0.5;
                    mc.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, mc.player.getBoundingBox().inflate(reach + 2)).stream()
                            .filter(h -> h.isAlive() && h.getBoundingBox().distanceToSqr(mc.player.getEyePosition()) < reach * reach)
                            .min(java.util.Comparator.comparingDouble(h -> h.distanceTo(mc.player))).ifPresent(h -> {
                                if (mc.player.getAttackStrengthScale(0) < 0.95f) return;
                                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.getBoundingBox().getCenter());
                                mc.gameMode.attack(mc.player, h);
                                mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                                Halcyon.LOGGER.info("CHECK strike {} hp {} with {}", h.getType().toShortString(), String.format("%.1f", h.getHealth()), mc.player.getMainHandItem().getItem());
                            });
                }
                case "dig" -> { // tries to break what is looked at, the way a player who has dug long enough does
                    net.minecraft.core.BlockPos at = ((net.minecraft.world.phys.BlockHitResult) mc.player.pick(4.5, 1, false)).getBlockPos();
                    server.execute(() -> {
                        var one = server.getPlayerList().getPlayers().get(0);
                        var was = one.level().getBlockState(at);
                        one.gameMode.destroyBlock(at);
                        if (one.level().destroyBlock(at, false, null)) Halcyon.LOGGER.info("CHECK dig: a bullet would have taken it"); // the way they go through glass
                        Halcyon.LOGGER.info("CHECK dig {} speed {} left {}", was.getBlock(), one.getDigSpeed(was, at), one.level().getBlockState(at).getBlock());
                    });
                }
                case "where" -> Halcyon.LOGGER.info("CHECK where {} {} pose {} server {}", w.length > 1 ? w[1] : "", mc.player.position(), mc.player.getPose(), server.getPlayerList().getPlayers().get(0).position() + " " + server.getPlayerList().getPlayers().get(0).getPose() + " in " + com.halcyon.deco.Crawl.flat(server.getPlayerList().getPlayers().get(0)) + " hp " + mc.player.getHealth());
                case "flares" -> server.execute(() -> { // where each flare is as the server has it, and what the player holds
                    var me = server.getPlayerList().getPlayers().get(0);
                    StringBuilder out = new StringBuilder();
                    for (var f : me.serverLevel().getEntitiesOfClass(com.halcyon.entity.Flare.class, me.getBoundingBox().inflate(60))) out.append(String.format(" [%.1f away at %.1f %.1f %.1f, %s, moves %.2f, %d ticks left]", f.distanceTo(me), f.getX(), f.getY(), f.getZ(), f.burning() ? "burns" : "out", f.getDeltaMovement().length(), f.end() - f.level().getGameTime()));
                    Halcyon.LOGGER.info("CHECK flares {} hand {} lit {} off {} lit {} carried {}{}", w.length > 1 ? w[1] : "", me.getMainHandItem(), com.halcyon.item.FlareItem.lit(me.getMainHandItem()), me.getOffhandItem(), com.halcyon.item.FlareItem.lit(me.getOffhandItem()), me.getInventory().countItem(com.halcyon.item.FlareItem.item()), out);
                });
                case "pain" -> server.execute(() -> { // pain: how numb everybody is, what they are hooked up to and how full it is
                    for (var p : server.getPlayerList().getPlayers()) {
                        var at = com.halcyon.infection.Drip.of(p);
                        Halcyon.LOGGER.info("CHECK pain {} numb {} drip {} bag {} blood {}", p.getScoreboardName(), com.halcyon.infection.Numb.of(p), at == null ? "none" : at.toShortString(), at == null ? "-" : p.level().getBlockState(at).getValues().get(com.halcyon.deco.DripStand.BAG),
                                p.getVehicle() instanceof com.halcyon.entity.Surgery bed ? String.format("%.2f", bed.vitals()) : "-");
                    }
                });
                case "tooltips" -> { // tooltips: the lines under the name of every item of ours that has some
                    for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
                        if (!net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Halcyon.MODID)) continue;
                        var lines = new net.minecraft.world.item.ItemStack(item).getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level), mc.player, net.minecraft.world.item.TooltipFlag.NORMAL);
                        if (lines.size() > 1) Halcyon.LOGGER.info("CHECK tooltip {}", lines.stream().map(net.minecraft.network.chat.Component::getString).toList());
                    }
                }
                case "slot" -> mc.player.getInventory().selected = Integer.parseInt(w[1]);
                case "lights" -> Halcyon.LOGGER.info("CHECK lights {}", Lights.report());
                case "option" -> { // option N: the same for a button in a list, as the settings have
                    if (mc.screen != null) mc.screen.children().stream().filter(c -> c instanceof net.minecraft.client.gui.components.ContainerObjectSelectionList<?>).flatMap(c -> ((net.minecraft.client.gui.components.ContainerObjectSelectionList<?>) c).children().stream())
                            .flatMap(e -> e.children().stream()).filter(c -> c instanceof net.minecraft.client.gui.components.AbstractButton).skip(Integer.parseInt(w[1])).findFirst().ifPresent(c -> {
                                var b = (net.minecraft.client.gui.components.AbstractButton) c;
                                Halcyon.LOGGER.info("CHECK option {}", b.getMessage().getString());
                                b.onPress();
                            });
                }
                case "press" -> { // press N: click the Nth button of the open screen, from 0
                    if (mc.screen != null && mc.screen.children().stream().filter(c -> c instanceof net.minecraft.client.gui.components.AbstractButton).skip(Integer.parseInt(w[1])).findFirst().orElse(null) instanceof net.minecraft.client.gui.components.AbstractButton b) {
                        Halcyon.LOGGER.info("CHECK press {} on {}", b.getMessage().getString(), mc.screen.getClass().getSimpleName());
                        mc.screen.mouseClicked(b.getX() + b.getWidth() / 2.0, b.getY() + b.getHeight() / 2.0, 0);
                    } else Halcyon.LOGGER.info("CHECK press found nothing on {}", mc.screen);
                }
                case "creative" -> { // creative: builds every creative tab and opens the creative inventory
                    net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), true, mc.level.registryAccess());
                    Halcyon.LOGGER.info("CHECK creative tab holds {} things", com.halcyon.registry.ModBlocks.TAB.get().getDisplayItems().size());
                    for (var tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) { // ours must be in no other tab, search aside
                        long ours = tab.getDisplayItems().stream().filter(i -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i.getItem()).getNamespace().equals(Halcyon.MODID)).count();
                        if (ours > 0) Halcyon.LOGGER.info("CHECK creative {} holds {} of ours", tab.getDisplayName().getString(), ours);
                    }
                    for (var item : com.halcyon.registry.ModItems.ITEMS.getEntries()) if (com.halcyon.registry.ModBlocks.TAB.get().getDisplayItems().stream().noneMatch(i -> i.is(item.get()))) Halcyon.LOGGER.info("CHECK creative misses {}", item.getId());
                    if (w.length > 1) // creative ours: on our own tab
                        net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class, null, com.halcyon.registry.ModBlocks.TAB.get(), "selectedTab");
                    mc.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
                }
                case "inventory" -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                case "bag" -> server.execute(() -> { // every slot that holds something
                    net.minecraft.world.entity.player.Inventory all = server.getPlayerList().getPlayers().get(0).getInventory();
                    for (int i = 0; i < all.getContainerSize(); i++) if (!all.getItem(i).isEmpty()) Halcyon.LOGGER.info("CHECK bag {} {} {} {}", w.length > 1 ? w[1] : "", i, all.getItem(i), all.getItem(i).getComponentsPatch());
                    if (net.neoforged.fml.ModList.get().isLoaded("curios")) Halcyon.LOGGER.info("CHECK bag {} worn {}", w.length > 1 ? w[1] : "", com.halcyon.compat.Trinkets.worn(server.getPlayerList().getPlayers().get(0)));
                });
                case "close" -> {
                    if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
                    else if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) mc.setScreen(null);
                }
                case "talk" -> { // right-click the nearest Quartermaster. "talk hit" strikes it instead
                    mc.level.getEntitiesOfClass(com.halcyon.entity.Quartermaster.class, mc.player.getBoundingBox().inflate(6)).stream().findFirst().ifPresent(q -> {
                        if (w.length > 1) mc.gameMode.attack(mc.player, q);
                        else mc.gameMode.interact(mc.player, q, net.minecraft.world.InteractionHand.MAIN_HAND);
                    });
                }
                case "shop" -> server.execute(() -> { // shop: a line about what the nearest one has
                    var me = server.getPlayerList().getPlayers().get(0);
                    for (var q : me.level().getEntitiesOfClass(com.halcyon.entity.Quartermaster.class, me.getBoundingBox().inflate(32)))
                        Halcyon.LOGGER.info("CHECK shop health {} open {} cowers {} at {} yaw {} points {} {}", q.getHealth(), q.opened(), q.cowers(), q.position(), q.getYRot(), me.getData(com.halcyon.registry.ModAttachments.POINTS), q.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getList("Offers", 10));
                });
                case "goopy" -> com.halcyon.entity.Quartermaster.goopy = Float.parseFloat(w[1]); // goopy 0..1: how often what the Quartermaster sells is covered in slime
                case "slime" -> Goop.on(new com.halcyon.network.GoopPayload(mc.player.getMainHandItem().copyWithCount(1))); // slime: on whatever is held
                case "mouse" -> { // mouse on|off: the right button itself, as mods get to see it. Says whether one of them took it
                    boolean took = net.neoforged.neoforge.client.ClientHooks.onMouseButtonPre(1, w[1].equals("on") ? 1 : 0, 0);
                    Halcyon.LOGGER.info("CHECK mouse {} taken {}", w[1], took);
                }
                case "left" -> { // left on|off: the left button, the same way
                    boolean took = net.neoforged.neoforge.client.ClientHooks.onMouseButtonPre(0, w[1].equals("on") ? 1 : 0, 0);
                    Halcyon.LOGGER.info("CHECK left {} taken {} at {} from {}", w[1], took, mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult e ? e.getEntity().getType().toShortString() : mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? mc.level.getBlockState(b.getBlockPos()).getBlock() : null, mc.player.position());
                }
                case "hidden" -> server.execute(() -> { // hidden: whoever is in a locker, and what everything near does about it
                    for (var p : server.getPlayerList().getPlayers()) {
                        var h = com.halcyon.entity.Hideout.of(p);
                        Halcyon.LOGGER.info("CHECK hidden {} {} state {} hides {} holds {} lungs {} visited {} at {} hp {} ammo {}", w.length > 1 ? w[1] : "", p.getScoreboardName(), h == null ? "-" : h.state(), com.halcyon.entity.Hideout.hides(p), com.halcyon.entity.Hideout.holds(p),
                                h == null ? "-" : String.format("%.2f", h.lungs()), h != null && h.visited(), String.format("%.2f %.2f %.2f", p.getX(), p.getY(), p.getZ()), p.getHealth(), p.getMainHandItem().getItem() instanceof com.tacz.guns.api.item.IGun g ? g.getCurrentAmmoCount(p.getMainHandItem()) : -1);
                    }
                    var me = server.getPlayerList().getPlayers().get(0);
                    for (var m : me.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, me.getBoundingBox().inflate(40)))
                        Halcyon.LOGGER.info("CHECK hidden by {} {} away target {}", m.getType().toShortString(), String.format("%.1f", m.distanceTo(me)), m.getTarget());
                });
                case "aim" -> Stall.aim(w[1]); // aim N|mouth|off: keeps looking at the Quartermaster's Nth thing. "mouse on" then takes it
                case "closescreen" -> { if (mc.screen != null) mc.screen.onClose(); }
                case "filter" -> { // filter water|spiders|vomit on|off: the phobia filters
                    String[] f = w[1].split(" ");
                    (f[0].equals("water") ? PhobiaConfig.NO_WATER : f[0].equals("spiders") ? PhobiaConfig.NO_SPIDERS : PhobiaConfig.NO_VOMIT).set(f[1].equals("on"));
                }
                case "config" -> mc.setScreen(new net.neoforged.neoforge.client.gui.ConfigurationScreen(net.neoforged.fml.ModList.get().getModContainerById(Halcyon.MODID).orElseThrow(), new net.minecraft.client.gui.screens.TitleScreen())); // Mods > Halcyon Annex > Config
                case "wet" -> Halcyon.LOGGER.info("CHECK wet {} under {} hidden {} air {} hp {} pose {} at {}", mc.player.isInWater(), mc.player.isUnderWater(), Filters.hidesWater(), mc.player.getAirSupply(), mc.player.getHealth(), mc.player.getPose(), String.format("%.1f %.1f %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ()));
                case "redraw" -> mc.levelRenderer.allChanged();
                case "quit" -> mc.stop();
                default -> server.execute(() -> server.getCommands().performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput().withEntity(server.getPlayerList().getPlayers().get(0))
                                .withPosition(server.getPlayerList().getPlayers().get(0).position()).withLevel(server.getPlayerList().getPlayers().get(0).serverLevel()), s));
            }
        }
    }
}
