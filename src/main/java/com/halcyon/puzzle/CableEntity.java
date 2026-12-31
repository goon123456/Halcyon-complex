package com.halcyon.puzzle;

import com.halcyon.Halcyon;
import com.halcyon.hunt.Noise;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A live cable on a reel, and a socket across the room that only takes it when the cable lies against every sound post on the way. It lies round them like a real one:
 * walk round a post and it catches, walk back and it comes off again. The burnt posts lead into the ground. Whoever drags it against one of those gets all of it.
 */
public class CableEntity extends PuzzleEntity {
    /** How high the cable runs, how much of it there is beyond the shortest way, and how far somebody reaches for the socket. */
    public static final double HIGH = .98;
    private static final double REACH = 3.2;

    public record Post(double x, double z, boolean bad) {}
    /** Where it bends: round which post, which way (1 or -1), how far round, and where it went from there last. */
    private static final class Bend {
        final int post, way;
        double turn;
        Bend(int post, int way) { this.post = post; this.way = way; }
    }

    private final List<Post> posts = new ArrayList<>();
    private final List<Bend> bends = new ArrayList<>();
    private Vec3 socket;
    private double most = 30;
    /** The entity that has the plug in its hand, or -1. */
    private int holder = -1;
    /** The post that it shorted on last, and when. */
    private int shorted = -1;
    private long shortedAt = -1000;

    // ---- only on the server
    @Nullable private Player who;
    private double hx, hz;

    public CableEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.CABLE.get(), pos, state);
    }

    public List<Post> posts() { return posts; }
    public int bends() { return bends.size(); }
    public int post(int bend) { return bends.get(bend).post; }
    public int way(int bend) { return bends.get(bend).way; }
    public int holder() { return holder; }
    public int shorted() { return shorted; }
    public long shortedAt() { return shortedAt; }
    public double most() { return most; }
    @Nullable public Vec3 socket() { return socket; }
    /** Where the cable comes out of the reel. */
    public Vec3 outlet() { return at(0, HIGH, .46); }
    public boolean lit(int post) { return live && !posts.get(post).bad && (finished || bends.stream().anyMatch(b -> b.post == post)); }

    // ---- the room
    /** Looks for the posts and the socket, once all of the room is there. */
    private boolean look(ServerLevel level) {
        BlockPos a = worldPosition.offset(-19, 0, -19), b = worldPosition.offset(19, 0, 19);
        if (!level.hasChunksAt(a, b)) return false;
        List<Post> found = new ArrayList<>();
        Vec3 to = null;
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            BlockState state = level.getBlockState(p);
            if (!(state.getBlock() instanceof PuzzlePart part)) {
                if (!(level.getBlockState(p.above()).getBlock() instanceof PuzzlePart up) || up.role != PuzzlePart.Role.SOCKET) continue;
                var f = level.getBlockState(p.above()).getValue(com.halcyon.deco.Prop.FACING);
                to = Vec3.atBottomCenterOf(p).add(-f.getStepX() * .12, 1.45, -f.getStepZ() * .12);
                continue;
            }
            if (part.role == PuzzlePart.Role.POST || part.role == PuzzlePart.Role.BAD_POST) found.add(new Post(p.getX() + .5, p.getZ() + .5, part.role == PuzzlePart.Role.BAD_POST));
        }
        if (to == null || found.isEmpty()) return false;
        if (found.equals(posts) && to.equals(socket)) return true;
        posts.clear();
        posts.addAll(found);
        socket = to;
        measure();
        changed();
        return true;
    }

    /** The best way past all the sound posts, which is what the length of the cable comes from. Going close by a burnt one counts as a detour. */
    private double shortest() {
        List<Integer> good = new ArrayList<>();
        for (int i = 0; i < posts.size(); i++) if (!posts.get(i).bad) good.add(i);
        Vec3 from = outlet();
        return best(from.x, from.z, good, 0);
    }

    private double best(double x, double z, List<Integer> left, int depth) {
        if (left.isEmpty()) return step(x, z, socket.x, socket.z);
        if (depth > 6) return 0; // nobody builds that many
        double best = Double.MAX_VALUE;
        for (int i = 0; i < left.size(); i++) {
            Post p = posts.get(left.get(i));
            List<Integer> rest = new ArrayList<>(left);
            rest.remove(i);
            best = Math.min(best, step(x, z, p.x, p.z) + best(p.x, p.z, rest, depth + 1));
        }
        return best;
    }

    private double step(double x0, double z0, double x1, double z1) {
        double dx = x1 - x0, dz = z1 - z0, length = Math.hypot(dx, dz), more = 0;
        for (Post p : posts) if (p.bad) {
            double t = Mth.clamp(((p.x - x0) * dx + (p.z - z0) * dz) / (length * length + 1e-6), 0, 1);
            if (Math.hypot(x0 + dx * t - p.x, z0 + dz * t - p.z) < .5) more += 1.5;
        }
        return length + more;
    }

    // ---- the cable
    private double x(int bend) { return bend < 0 ? outlet().x : posts.get(bends.get(bend).post).x; }
    private double z(int bend) { return bend < 0 ? outlet().z : posts.get(bends.get(bend).post).z; }

    /** How much of it is out, to a place it is held at. */
    public double length(double x, double z) {
        double sum = 0;
        for (int i = 0; i < bends.size(); i++) sum += Math.hypot(x(i) - x(i - 1), z(i) - z(i - 1));
        return sum + Math.hypot(x - x(bends.size() - 1), z - z(bends.size() - 1));
    }

    /** Its end goes to somewhere else. Returns a burnt post that it came against on the way, or -1. */
    private int drag(double x, double z) {
        int steps = Math.max(1, Mth.ceil(Math.hypot(x - hx, z - hz) / (level == null ? .15 : .05)));
        double fx = hx, fz = hz;
        for (int k = 1; k <= steps; k++) {
            double nx = Mth.lerp(k / (double) steps, fx, x), nz = Mth.lerp(k / (double) steps, fz, z);
            int last = bends.size() - 1;
            if (last >= 0) { // off again?
                Bend b = bends.get(last);
                b.turn += angle(hx - x(last), hz - z(last), nx - x(last), nz - z(last));
                if (b.turn * b.way < 0) {
                    bends.remove(last);
                    if (last > 0) { // what it was turned round the one before is measured to here
                        Bend before = bends.get(last - 1);
                        double ax = x(last - 1), az = z(last - 1);
                        before.turn += angle(posts.get(b.post).x - ax, posts.get(b.post).z - az, nx - ax, nz - az);
                    }
                    hx = nx; hz = nz;
                    changed();
                    continue;
                }
            }
            double ax = x(last), az = z(last), far = Math.hypot(nx - ax, nz - az);
            int caught = -1;
            double nearest = Double.MAX_VALUE;
            for (int i = 0; i < posts.size(); i++) {
                Post p = posts.get(i);
                if (last >= 0 && bends.get(last).post == i) continue;
                double px = p.x - ax, pz = p.z - az, d = Math.hypot(px, pz);
                if (d < .2 || d > far || px * (nx - ax) + pz * (nz - az) < 0) continue;
                double before = cross(hx - ax, hz - az, px, pz), after = cross(nx - ax, nz - az, px, pz);
                if (before == 0 || before > 0 == after > 0 || d >= nearest) continue;
                nearest = d;
                caught = i;
            }
            if (caught >= 0) {
                Post p = posts.get(caught);
                int way = cross(hx - ax, hz - az, nx - ax, nz - az) > 0 ? 1 : -1;
                if (last >= 0) bends.get(last).turn += angle(nx - ax, nz - az, p.x - ax, p.z - az);
                Bend bend = new Bend(caught, way);
                bend.turn = angle(p.x - ax, p.z - az, nx - p.x, nz - p.z);
                if (bend.turn * way < 0) bend.turn = 0;
                bends.add(bend);
                changed();
                if (p.bad) { hx = nx; hz = nz; return caught; }
                caught(caught);
            }
            hx = nx;
            hz = nz;
        }
        return -1;
    }

    private static double cross(double ax, double az, double bx, double bz) { return ax * bz - az * bx; }
    private static double angle(double ax, double az, double bx, double bz) { return Math.atan2(cross(ax, az, bx, bz), ax * bx + az * bz); }

    private void caught(int post) {
        if (level == null) return; // only thinking about it
        Post p = posts.get(post);
        int lit = (int) bends.stream().map(b -> b.post).distinct().count();
        Vec3 at = new Vec3(p.x, worldPosition.getY() + HIGH, p.z);
        sound(at, ModSounds.PUZZLE_SPARK.get(), .7f, .8f + .1f * lit);
        ((ServerLevel) level).sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6, .06, .06, .06, .3);
    }

    // ---- hands
    @Override
    protected void use(ServerLevel level, ServerPlayer player, BlockPos part, PuzzlePart.Role role) {
        if (role == PuzzlePart.Role.REEL) {
            if (who == player) { letGo(level); return; }
            if (who != null || !look(level)) return;
            who = player;
            walks = null;
            Halcyon.LOGGER.info("CHECK cable taken by {}", player.getScoreboardName());
            holder = player.getId();
            bends.clear();
            Vec3 out = outlet();
            hx = out.x;
            hz = out.z;
            Vec3 front = at(0, 0, 1.2); // it is pulled straight out first, and from there to wherever they stand
            drag(front.x, front.z);
            sound(out, ModSounds.PUZZLE_REEL.get(), .9f, 1);
            Noise.emit(level, out, 10, player);
            changed();
        } else if (role == PuzzlePart.Role.SOCKET) {
            if (who != player || socket == null) {
                if (who == null) sound(Vec3.atCenterOf(part), ModSounds.LAMP_TICK.get(), 1, .6f);
                return;
            }
            double x = hx, z = hz;
            int bad = drag(socket.x, socket.z);
            if (bad >= 0) { shorts(level, player, bad); return; }
            boolean all = true;
            for (int i = 0; i < posts.size(); i++) all &= posts.get(i).bad || lit(i);
            if (all) {
                who = null;
                holder = -1;
                sound(socket, ModSounds.PUZZLE_PLUG.get(), 1.4f, 1);
                sound(socket, ModSounds.PUZZLE_POWER.get(), 2f, 1);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, socket.x, socket.y, socket.z, 24, .1, .1, .1, .6);
                solved(level, player);
                return;
            }
            drag(x, z); // it is not enough: dead in the socket, and out it comes
            sound(socket, ModSounds.PUZZLE_PLUG.get(), 1, .8f);
            sound(socket, ModSounds.TERMINAL_NO.get(), .8f, .5f);
            Noise.emit(level, socket, 12, player);
        }
    }

    @Override
    protected void tick(ServerLevel level) {
        if (socket == null && level.getGameTime() % 40 == 7) look(level);
        if (who == null || finished) return;
        if (!(who instanceof ServerPlayer player) || !com.halcyon.hunt.Down.up(player) || Math.hypot(player.getX() - hx, player.getZ() - hz) > 6 || player.isRemoved() || player.isSpectator() || player.level() != level || player.hurtTime > 0 && player.hurtTime == player.hurtDuration || Math.abs(player.getY() - worldPosition.getY()) > 3) {
            letGo(level);
            return;
        }
        int bad = drag(player.getX(), player.getZ());
        if (bad >= 0) { shorts(level, player, bad); return; }
        double over = length(hx, hz) - most;
        if (over > 1.6) { letGo(level); return; } // torn out of their hand
        if (over > 0) {
            Vec3 back = new Vec3(x(bends.size() - 1) - hx, 0, z(bends.size() - 1) - hz).normalize();
            Vec3 now = player.getDeltaMovement();
            player.setDeltaMovement(now.x * .3 + back.x * (.10 + .3 * over), now.y, now.z * .3 + back.z * (.10 + .3 * over));
            player.hurtMarked = true;
            if (level.getGameTime() % 12 == 0) sound(player.position().add(0, 1, 0), ModSounds.GORE_STRETCH.get(), .6f, .6f);
        }
    }

    /** Into the ground, by way of whoever holds it. */
    private void shorts(ServerLevel level, ServerPlayer player, int post) {
        Post p = posts.get(post);
        Vec3 at = new Vec3(p.x, worldPosition.getY() + HIGH, p.z), hand = player.position().add(0, 1.1, 0);
        shorted = post;
        shortedAt = level.getGameTime();
        Halcyon.LOGGER.info("CHECK cable shorted on post {} by {}", post, player.getScoreboardName());
        sound(at, ModSounds.PUZZLE_SHORT.get(), 2.4f, 1);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 50, .12, .2, .12, .9);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, hand.x, hand.y, hand.z, 24, .25, .4, .25, .5);
        level.sendParticles(ParticleTypes.SMOKE, hand.x, hand.y, hand.z, 14, .2, .4, .2, .02);
        Noise.emit(level, at, 34, player);
        letGo(level);
        player.hurt(level.damageSources().source(DamageTypes.LIGHTNING_BOLT), 6);
        Vec3 away = player.position().subtract(at).multiply(1, 0, 1).normalize();
        player.setDeltaMovement(away.x * .5, .25, away.z * .5);
        player.hurtMarked = true;
    }

    private void letGo(ServerLevel level) {
        if (who != null) Halcyon.LOGGER.info("CHECK cable let go by {}", who.getScoreboardName());
        if (who != null) sound(who.position().add(0, .8, 0), ModSounds.PUZZLE_REEL.get(), 1, 1.35f);
        who = null;
        holder = -1;
        bends.clear();
        changed();
    }

    @Override
    protected void stopped(ServerLevel level) { if (!finished && who != null) letGo(level); }

    // ---- whether it can be done at all
    /** The same without a room, to think about. */
    public static CableEntity plan(BlockPos reel, BlockState state, List<Post> posts, Vec3 socket) {
        CableEntity plan = new CableEntity(reel, state);
        plan.posts.addAll(posts);
        plan.socket = socket;
        plan.measure();
        return plan;
    }

    /** The cable is as long as somebody needs who goes the right way, and a little more. */
    private void measure() {
        double least = shortest();
        for (double more : new double[] {1.12, 1.25, 1.4, 1.6, 1.9}) {
            most = least * more + 1;
            if (!way().isEmpty()) break;
        }
        most += 1.5;
    }

    /** Where somebody has to walk, one place after the other, who does it right. Empty if nobody could. */
    public List<Vec3> way() {
        CableEntity plan = new CableEntity(worldPosition, getBlockState());
        plan.posts.addAll(posts);
        plan.socket = socket;
        plan.most = most;
        Vec3 out = outlet(), front = at(0, 0, 1.2);
        plan.hx = out.x;
        plan.hz = out.z;
        plan.drag(front.x, front.z);
        List<Vec3> way = new ArrayList<>(List.of(front));
        return plan.find(way, new ArrayList<>(), new int[] {900}) ? way : List.of();
    }

    /** Goes past one more post, on any side of it, and sees whether the cable stays there on the way to the next. */
    private boolean find(List<Vec3> way, List<Integer> past, int[] tries) {
        if (tries[0]-- <= 0) return false;
        double x = hx, z = hz;
        List<Bend> before = keep();
        int walked = way.size();
        if (walk(way, socket.x + facing().getStepX() * 1.2, socket.z + facing().getStepZ() * 1.2) && drag(socket.x, socket.z) < 0 && all()) return true;
        back(before, x, z);
        way.subList(walked, way.size()).clear();
        for (int i = 0; i < posts.size(); i++) {
            Post p = posts.get(i);
            if (p.bad || past.contains(i)) continue;
            for (int side = 0; side < 8; side++) {
                double a = (side + .5) * Math.PI / 4 + Math.atan2(p.z - z, p.x - x);
                if (walk(way, p.x + .75 * Math.cos(a), p.z + .75 * Math.sin(a)) && past.stream().allMatch(q -> bends.stream().anyMatch(b -> b.post == q))) {
                    past.add(i);
                    if (find(way, past, tries)) return true;
                    past.remove(past.size() - 1);
                }
                back(before, x, z);
                way.subList(walked, way.size()).clear();
            }
        }
        return false;
    }

    /** Straight there, but round whatever post is in the way, on the side that is nearer. */
    private boolean walk(List<Vec3> way, double x, double z) {
        double fx = hx, fz = hz, dx = x - fx, dz = z - fz, far = dx * dx + dz * dz + 1e-6;
        List<double[]> stops = new ArrayList<>();
        for (Post p : posts) {
            double t = ((p.x - fx) * dx + (p.z - fz) * dz) / far, ox = fx + dx * t - p.x, oz = fz + dz * t - p.z, off = Math.hypot(ox, oz);
            if (t <= 0 || t >= 1 || off > .55) continue;
            if (off < .02) return false;
            stops.add(new double[] {t, p.x + ox / off * .62, p.z + oz / off * .62});
        }
        stops.sort(java.util.Comparator.comparingDouble(s -> s[0]));
        stops.add(new double[] {1, x, z});
        for (double[] s : stops) {
            if (drag(s[1], s[2]) >= 0 || length(hx, hz) > most) return false;
            way.add(new Vec3(s[1], 0, s[2]));
        }
        return true;
    }

    private boolean all() {
        for (int i = 0; i < posts.size(); i++) {
            int post = i;
            if (!posts.get(i).bad && bends.stream().noneMatch(b -> b.post == post)) return false;
        }
        return true;
    }

    private List<Bend> keep() {
        List<Bend> all = new ArrayList<>();
        for (Bend b : bends) { Bend c = new Bend(b.post, b.way); c.turn = b.turn; all.add(c); }
        return all;
    }

    private void back(List<Bend> to, double x, double z) {
        bends.clear();
        for (Bend b : to) { Bend c = new Bend(b.post, b.way); c.turn = b.turn; bends.add(c); }
        hx = x;
        hz = z;
    }

    @Nullable private List<Vec3> walks;

    @Override
    protected void work(ServerLevel level, ServerPlayer player, boolean right) {
        if (who == null) {
            if (level.getGameTime() - shortedAt < 60 || !look(level)) return;
            Vec3 front = at(0, 0, 1.2);
            player.teleportTo(front.x, front.y, front.z);
            use(level, player, worldPosition, PuzzlePart.Role.REEL);
            walks = right ? new ArrayList<>(way()) : new ArrayList<>();
            if (!right) for (Post p : posts) if (p.bad && walks.isEmpty()) {
                double dx = p.x - front.x, dz = p.z - front.z, far = Math.hypot(dx, dz);
                for (double s : new double[] {.7, -1.5}) walks.add(new Vec3(p.x + (dx - dz * s) / far, 0, p.z + (dz + dx * s) / far));
            }
            Halcyon.LOGGER.info("CHECK cable way {} {}", walks.size(), report());
            return;
        }
        if (who instanceof ServerPlayer holds) player = holds; // whoever is nearer
        if (walks == null) walks = new ArrayList<>(way());
        if (walks.isEmpty()) {
            if (right) use(level, player, BlockPos.containing(socket.x, socket.y - .4, socket.z), PuzzlePart.Role.SOCKET);
            return;
        }
        Vec3 to = walks.get(0), now = player.position();
        double dx = to.x - now.x, dz = to.z - now.z, far = Math.hypot(dx, dz), step = Math.min(far, .22);
        if (far > 1e-6) player.connection.teleport(now.x + dx / far * step, worldPosition.getY(), now.z + dz / far * step, (float) Math.toDegrees(Math.atan2(-dx, dz)), 14);
        if (far <= .22) walks.remove(0);
    }

    /** For the checks: the posts in a good order to go round them, burnt ones left out. */
    public String report() {
        StringBuilder out = new StringBuilder("most " + String.format("%.1f", most) + " socket " + socket + " posts");
        for (Post p : posts) out.append(String.format(" %.1f,%.1f%s", p.x, p.z, p.bad ? "x" : ""));
        return out.append(" lit ").append(bends.stream().map(b -> "" + b.post).toList()).append(String.format(" out %.1f", length(hx, hz))).toString();
    }

    @Override
    protected void write(CompoundTag tag, boolean sent) {
        if (!sent && !finished) return;
        int[] all = new int[posts.size() * 3], round = new int[bends.size() * 2];
        for (int i = 0; i < posts.size(); i++) {
            all[i * 3] = Mth.floor(posts.get(i).x);
            all[i * 3 + 1] = Mth.floor(posts.get(i).z);
            all[i * 3 + 2] = posts.get(i).bad ? 1 : 0;
        }
        for (int i = 0; i < bends.size(); i++) {
            round[i * 2] = bends.get(i).post;
            round[i * 2 + 1] = bends.get(i).way;
        }
        tag.putIntArray("Posts", all);
        tag.putIntArray("Bends", round);
        if (socket != null) {
            tag.putDouble("SocketX", socket.x);
            tag.putDouble("SocketY", socket.y);
            tag.putDouble("SocketZ", socket.z);
        }
        tag.putDouble("Most", most);
        if (!sent) return;
        tag.putInt("Holder", holder);
        tag.putInt("Shorted", shorted);
        tag.putLong("ShortedAt", shortedAt);
    }

    @Override
    protected void read(CompoundTag tag, boolean sent) {
        if (!tag.contains("Posts")) return;
        posts.clear();
        bends.clear();
        int[] all = tag.getIntArray("Posts"), round = tag.getIntArray("Bends");
        for (int i = 0; i + 2 < all.length; i += 3) posts.add(new Post(all[i] + .5, all[i + 1] + .5, all[i + 2] != 0));
        for (int i = 0; i + 1 < round.length; i += 2) if (round[i] < posts.size()) bends.add(new Bend(round[i], round[i + 1]));
        socket = tag.contains("SocketX") ? new Vec3(tag.getDouble("SocketX"), tag.getDouble("SocketY"), tag.getDouble("SocketZ")) : null;
        most = tag.getDouble("Most");
        if (!sent) return;
        holder = tag.getInt("Holder");
        shorted = tag.getInt("Shorted");
        shortedAt = tag.getLong("ShortedAt");
    }
}
