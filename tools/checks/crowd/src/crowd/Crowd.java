package crowd;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.*;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.*;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Players that are not there, for measuring a server: real ones to it, with a real connection whose other end only counts the bytes. */
@Mod("crowd")
public class Crowd {
    static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("crowd");
    static final boolean HALCYON = ModList.get().isLoaded("halcyon");
    static final List<Bot> BOTS = new ArrayList<>();
    static final AtomicLong BYTES = new AtomicLong();
    static final Random R = new Random(7);
    static int deaths, dropped; static double walked;
    static long began; static List<Long> ticks = new ArrayList<>(); static long since = System.nanoTime(), bytes0;
    static Field await, awaitId, alive;
    static NioEventLoopGroup clients = new NioEventLoopGroup(1), servers = new NioEventLoopGroup(2);
    static final BlockingQueue<Connection> OPEN = new LinkedBlockingQueue<>();
    static int port = -1;

    static class Bot {
        ServerGamePacketListenerImpl net; Connection wire; String place; int home; Vec3 to; int stuck; boolean run;
        ServerPlayer p() { return net.player; }
    }

    public Crowd(IEventBus bus) throws Exception {
        await = ServerGamePacketListenerImpl.class.getDeclaredField("awaitingPositionFromClient"); await.setAccessible(true);
        awaitId = ServerGamePacketListenerImpl.class.getDeclaredField("awaitingTeleport"); awaitId.setAccessible(true);
        alive = ServerCommonPacketListenerImpl.class.getDeclaredField("keepAlivePending"); alive.setAccessible(true);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> { began = System.nanoTime(); drive(e.getServer()); mine += System.nanoTime() - began; });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ServerTickEvent.Post e) -> ticks.add(System.nanoTime() - began));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> { clients.shutdownGracefully(0, 1, TimeUnit.SECONDS); servers.shutdownGracefully(0, 1, TimeUnit.SECONDS); });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("crowd")
            .then(Commands.literal("add").then(Commands.argument("n", IntegerArgumentType.integer(1)).then(Commands.argument("where", StringArgumentType.word()).executes(c -> {
                int n = IntegerArgumentType.getInteger(c, "n"); String w = StringArgumentType.getString(c, "where");
                for (int i = 0; i < n; i++) COMING.add(w);
                return n; }))))
            .then(Commands.literal("ride").executes(c -> { hold = true; Below.ride(c.getSource().getServer()); return 1; }))
            .then(Commands.literal("push").executes(c -> { Below.push(c.getSource().getServer()); return 1; }))
            .then(Commands.literal("loose").executes(c -> { hold = false; return 1; }))
            .then(Commands.literal("share").executes(c -> { Share.begin(c.getSource().getServer()); return 1; }))
            .then(Commands.literal("breaks").then(Commands.argument("which", StringArgumentType.word()).executes(c -> { Breaks.begin(StringArgumentType.getString(c, "which")); return 1; })))
            .then(Commands.literal("where").executes(c -> { where(c.getSource().getServer()); return 1; }))
            .then(Commands.literal("reset").executes(c -> { reset(); return 1; }))
            .then(Commands.literal("report").then(Commands.argument("name", StringArgumentType.word()).executes(c -> { report(c.getSource().getServer(), StringArgumentType.getString(c, "name")); return 1; })))
            .then(Commands.literal("clear").executes(c -> { for (Bot b : List.copyOf(BOTS)) b.net.disconnect(net.minecraft.network.chat.Component.literal("bye")); return 1; }))));
    }

    static boolean hold;
    static void where(MinecraftServer s) {
        Map<String, Integer> m = new TreeMap<>(); int dead = 0, seats = 0;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) { m.merge(p.level().dimension().location().getPath(), 1, Integer::sum); if (p.isDeadOrDying()) dead++; if (p.isPassenger()) seats++; }
        LOG.info("CROWD where {} dead {} seated {} deaths so far {}", m, dead, seats, deaths);
    }
    static long mine;
    static void reset() { ticks = new ArrayList<>(); since = System.nanoTime(); bytes0 = BYTES.get(); mine = 0; deaths = 0; walked = 0; }

    static void report(MinecraftServer s, String name) {
        List<Long> t = new ArrayList<>(ticks); Collections.sort(t);
        if (t.isEmpty()) return;
        double sec = (System.nanoTime() - since) / 1e9, avg = t.stream().mapToLong(x -> x).average().orElse(0) / 1e6;
        int chunks = 0, mobs = 0, all = 0, levels = 0;
        for (ServerLevel l : s.getAllLevels()) { chunks += l.getChunkSource().getLoadedChunksCount(); if (!l.players().isEmpty()) levels++; for (var e : l.getAllEntities()) { all++; if (e instanceof net.minecraft.world.entity.Mob) mobs++; } }
        int n = t.size(); double mineMs = mine / 1e6 / n; long b = BYTES.get() - bytes0;
        double tps = n / sec;
        System.gc();
        Runtime r = Runtime.getRuntime();
        LOG.info(String.format("CROWD %-12s players %3d in %2d worlds | tick avg %6.1f p50 %6.1f p95 %6.1f p99 %6.1f max %6.0f ms (own %.1f) tps %.1f | heap %4d MB chunks %5d mobs %4d entities %5d | %.0f kB/s each | deaths %d dropped %d walked %.1f m/s",
            name, s.getPlayerCount(), levels, avg, t.get(n / 2) / 1e6, t.get(n * 95 / 100) / 1e6, t.get(n * 99 / 100) / 1e6, t.get(n - 1) / 1e6, mineMs, tps, (r.totalMemory() - r.freeMemory()) >> 20, chunks, mobs, all, b / 1024.0 / sec / Math.max(1, BOTS.size()), deaths, dropped, walked / sec / Math.max(1, BOTS.size())));
        reset();
    }

    static void listen() throws Exception {
        Channel c = new ServerBootstrap().group(servers).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<Channel>() {
            protected void initChannel(Channel ch) {
                Connection conn = new Connection(PacketFlow.SERVERBOUND);
                Connection.configureSerialization(ch.pipeline(), PacketFlow.SERVERBOUND, false, null);
                conn.configurePacketHandler(ch.pipeline());
                ch.pipeline().replace("decoder", "inbound_config", new UnconfiguredPipelineHandler.Inbound());
                ch.pipeline().addAfter("inbound_config", "decoder", new ChannelInboundHandlerAdapter()); // some mods put their compression before it
                ch.eventLoop().schedule(() -> OPEN.add(conn), 20, TimeUnit.MILLISECONDS);
            }
        }).bind("127.0.0.1", 0).sync().channel();
        port = ((java.net.InetSocketAddress) c.localAddress()).getPort();
    }

    static int made;
    static void add(MinecraftServer s, String where) throws Exception { join(s, "Bot" + ++made, where); }
    /** where: "stay" for wherever they left the game. */
    static void join(MinecraftServer s, String name, String where) throws Exception {
        if (port < 0) listen();
        new Bootstrap().group(clients).channel(NioSocketChannel.class).handler(new SimpleChannelInboundHandler<ByteBuf>() {
            protected void channelRead0(ChannelHandlerContext x, ByteBuf b) { BYTES.addAndGet(b.readableBytes()); }
        }).connect("127.0.0.1", port).sync();
        Connection conn = OPEN.poll(5, TimeUnit.SECONDS);
        GameProfile who = new GameProfile(net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name), name);
        ServerPlayer p = new ServerPlayer(s, s.overworld(), who, ClientInformation.createDefault());
        try { Class<?> ca = Class.forName("net.neoforged.neoforge.network.registration.ChannelAttributes"); var m = ca.getDeclaredMethod("setConnectionType", Connection.class, net.neoforged.neoforge.network.connection.ConnectionType.class); m.setAccessible(true); m.invoke(null, conn, net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE); } catch (ReflectiveOperationException x) { throw new RuntimeException(x); }
        var type = net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE;
        conn.setupOutboundProtocol(GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(s.registryAccess(), type)));
        conn.setupCompression(256, false);
        conn.channel().pipeline().remove("decoder");
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(conn);
        s.getPlayerList().placeNewPlayer(conn, p, new CommonListenerCookie(who, 0, view(s), false, type));
        s.getConnection().getConnections().add(conn);
        Bot b = new Bot(); b.net = p.connection; b.wire = conn; b.place = where; b.home = BOTS.size();
        BOTS.add(b);
        if (!where.equals("stay")) settle(b);
    }
    static ClientInformation view(MinecraftServer s) {
        ClientInformation d = ClientInformation.createDefault();
        return new ClientInformation(d.language(), s.getPlayerList().getViewDistance(), d.chatVisibility(), d.chatColors(), d.modelCustomisation(), d.mainHand(), d.textFilteringEnabled(), d.allowsListing());
    }

    static boolean up(Bot b) { return b.place.equals("top") || b.place.equals("wide"); }
    static void settle(Bot b) {
        ServerPlayer p = b.p();
        b.to = null;
        if (up(b)) {
            int x = R.nextInt(60) - 30, z = R.nextInt(60) - 30;
            if (b.place.equals("wide")) { x += b.home % 6 * 400 - 1000; z += b.home / 6 * 400 - 1000; } // each of them somewhere else
            BlockPos sp = p.server.overworld().getSharedSpawnPos();
            p.server.overworld().getChunk((sp.getX() + x) >> 4, (sp.getZ() + z) >> 4);
            p.teleportTo(p.server.overworld(), sp.getX() + x + .5, p.server.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, sp.getX() + x, sp.getZ() + z), sp.getZ() + z + .5, 0, 0);
        } else if (HALCYON) Below.settle(b);
    }

    static final ArrayDeque<String> COMING = new ArrayDeque<>();
    static void drive(MinecraftServer s) {
        if (HALCYON) { Share.tick(s); Breaks.tick(s); }
        if (s.getTickCount() % 8 == 0 && !COMING.isEmpty()) try { add(s, COMING.poll()); } catch (Exception x) { LOG.error("CROWD could not add", x); COMING.clear(); }
        for (Iterator<Bot> it = BOTS.iterator(); it.hasNext();) {
            Bot b = it.next();
            if (!b.wire.isConnected() || !s.getPlayerList().getPlayers().contains(b.p())) { it.remove(); dropped++; LOG.warn("CROWD {} is gone: {}", b.p().getScoreboardName(), b.wire.getDisconnectionDetails()); continue; }
            try { step(b); } catch (Exception e) { LOG.error("CROWD step", e); }
        }
    }

    static void step(Bot b) throws Exception {
        ServerPlayer p = b.p();
        alive.setBoolean(b.net, false);
        b.net.chunkSender.onChunkBatchReceivedByClient(25);
        if (await.get(b.net) != null) b.net.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(awaitId.getInt(b.net)));
        if (HALCYON) Below.arrived(p);
        if (p.isDeadOrDying()) {
            if (++b.stuck > 60) { deaths++; b.net.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN)); b.stuck = 0; settle(b); }
            return;
        }
        if (p.isPassenger() || p.isSleeping() || hold) return;
        if (!up(b) && HALCYON && !Below.home(b)) { settle(b); return; }
        if (b.to == null || b.stuck > 25 || b.to.distanceToSqr(p.position()) < 2) {
            b.to = up(b) || !HALCYON ? p.position().add(R.nextInt(40) - 20, 0, R.nextInt(40) - 20) : Below.next(b);
            b.stuck = 0; b.run = R.nextInt(3) == 0;
            b.net.handlePlayerCommand(new ServerboundPlayerCommandPacket(p, b.run ? ServerboundPlayerCommandPacket.Action.START_SPRINTING : ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
        }
        Vec3 d = b.to.subtract(p.position()); double len = Math.hypot(d.x, d.z); double v = b.run ? .28 : .21;
        Vec3 go = len < .01 ? Vec3.ZERO : new Vec3(d.x / len * v, 0, d.z / len * v);
        Vec3 got = net.minecraft.world.entity.Entity.collideBoundingBox(p, go.add(0, -.4, 0), p.getBoundingBox(), p.level(), List.of());
        if (Math.hypot(got.x, got.z) < v * .5) { // a step up
            Vec3 up = net.minecraft.world.entity.Entity.collideBoundingBox(p, go, p.getBoundingBox().move(0, .6, 0), p.level(), List.of());
            if (Math.hypot(up.x, up.z) > v * .8 && p.level().noCollision(p, p.getBoundingBox().expandTowards(0, .6, 0))) got = up.add(0, .6, 0); else b.stuck++;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        walked += Math.hypot(got.x, got.z);
        b.net.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(p.getX() + got.x, p.getY() + got.y, p.getZ() + got.z, yaw, 0, got.y > -.39));
        if (p.tickCount % 12 == 0) { // whoever has something in front of them hits it
            b.net.handleAnimate(new ServerboundSwingPacket(net.minecraft.world.InteractionHand.MAIN_HAND));
            for (var e : p.level().getEntities(p, p.getBoundingBox().inflate(2), e -> e instanceof net.minecraft.world.entity.Mob)) { p.attack(e); break; }
        }
    }
}
