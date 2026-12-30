package com.halcyon.client.blood;

import com.halcyon.blood.Blood;
import com.halcyon.blood.BloodPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Blood in motion: thrown, falling, landing, running, pooling, trodden about. One step a tick. */
public final class BloodSim {
    static final int MAX_DROPS = 900;
    /** A kind that is not blood at all. The others are 0 for blood to 1 for lacquer. */
    static final float BILE = 2;
    /** 9.8 metres per second squared, in blocks per tick squared. */
    private static final double GRAVITY = 0.0245;

    static final class Drop {
        Vec3 was, at, v;
        float size, kind;
        int age;
        Atlas cell;
        boolean strand;
    }

    static final class Mist {
        Vec3 was, at, v;
        float size, grows, opacity, kind, spin;
        int age, life;
        Atlas cell;
        boolean water;
    }

    /** Something that has been opened and is still losing blood. */
    private static final class Bleeder {
        float kind, lost, recent;
        int since, dead = -1, nextDrip;
        Vec3 hole = Vec3.ZERO, out = Vec3.ZERO, last = Vec3.ZERO;
        float width = 0.6f, height = 1.8f;
        boolean pooled;
    }

    /** What is on the soles of someone's feet. */
    private static final class Feet {
        float blood, kind;
        Vec3 last;
        boolean left;
    }

    static final List<Decal> decals = new ArrayList<>();
    static final List<Drop> drops = new ArrayList<>();
    static final List<Mist> mists = new ArrayList<>();
    private static final Map<Long, List<Decal>> places = new HashMap<>();
    private static final Map<Integer, Bleeder> bleeders = new HashMap<>();
    private static final Map<Integer, Feet> feet = new HashMap<>();
    private static final List<Runnable> soon = new ArrayList<>();
    private static final RandomSource random = RandomSource.create();
    private static int ticks;

    private BloodSim() {}

    static void clear() {
        decals.clear();
        drops.clear();
        mists.clear();
        places.clear();
        bleeders.clear();
        feet.clear();
        soon.clear();
        Wounds.clear();
    }

    // ------------------------------------------------------------------ being opened

    public static void open(BloodPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        float k = BloodConfig.amount();
        if (level == null || k <= 0) return;
        Entity entity = level.getEntity(p.entity());
        Vec3 dir = p.dir().lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : p.dir().normalize();
        float power = Mth.clamp(p.amount() / 8f, 0.25f, 3f);
        double through = 0.3;
        if (entity instanceof LivingEntity living) {
            Bleeder b = bleeders.computeIfAbsent(p.entity(), i -> new Bleeder());
            b.kind = kind(p.kind());
            b.lost += p.amount();
            b.since = 0;
            b.hole = p.at().subtract(entity.position());
            b.out = dir.scale(p.style() == Blood.Style.SHOT ? 1 : -1);
            b.width = entity.getBbWidth();
            b.height = entity.getBbHeight();
            power /= 1 + b.recent * 0.45f; // a shotgun is eight hits at once, not eight times the mess
            b.recent += 1;
            through = Math.min(1.2, entity.getBbWidth() * 0.9);
            if (living != Minecraft.getInstance().getCameraEntity() || !Minecraft.getInstance().options.getCameraType().isFirstPerson())
                Wounds.add(living, p.at(), dir, p.amount(), b.kind, p.style());
        }
        // Being bitten must not fill your own view.
        boolean own = entity != null && entity == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        int count = Math.round((14 + 26 * power) * k * (own ? 0.4f : 1)), had = mists.size();
        switch (p.style()) {
            case SHOT -> {
                Vec3 exit = p.at().add(dir.scale(through));
                for (int i = 0; i < count; i++) drop(exit.add(jitter(0.05)), dir.scale(0.12 + 0.62 * random.nextFloat() * random.nextFloat() + 0.1).add(jitter(0.13)), size(), pick(p.kind()));
                for (int i = 0; i < count / 4; i++) drop(p.at(), dir.scale(-0.04 - 0.2 * random.nextFloat()).add(jitter(0.07)), size() * 0.7f, pick(p.kind()));
                puff(exit, dir.scale(0.16), 0.10f + 0.07f * power, 0.75f, pick(p.kind()));
                puff(exit, dir.scale(0.07), 0.16f + 0.08f * power, 0.5f, pick(p.kind()));
                puff(p.at(), dir.scale(-0.05), 0.08f + 0.04f * power, 0.5f, pick(p.kind()));
                behind(level, exit, dir, power * k, p.kind());
            }
            case CUT -> {
                Vec3 side = dir.cross(new Vec3(0, 1, 0)).scale(random.nextBoolean() ? 1 : -1);
                for (int i = 0; i < count * 2 / 3; i++) {
                    double s = random.nextFloat();
                    drop(p.at().add(jitter(0.08)), side.scale(0.08 + 0.3 * s).add(dir.scale(-0.05 + 0.1 * random.nextFloat())).add(0, 0.05 + 0.12 * random.nextFloat(), 0).add(jitter(0.05)), size(), pick(p.kind()));
                }
                puff(p.at(), side.scale(0.05), 0.12f, 0.5f, pick(p.kind()));
            }
            case BURST -> {
                for (int i = 0; i < count * 3 / 2; i++) drop(p.at().add(jitter(0.12)), jitter(0.2).add(dir.scale(0.16 * random.nextFloat())).add(0, 0.1 * random.nextFloat(), 0), size() * 1.15f, pick(p.kind()));
                for (int i = 0; i < 3; i++) puff(p.at().add(jitter(0.15)), jitter(0.05), 0.2f + 0.08f * power, 0.6f, pick(p.kind()));
            }
        }
        if (own) while (mists.size() > had) mists.remove(mists.size() - 1);
    }

    /** A bullet carries the worst of it straight on into whatever stands behind. */
    private static void behind(ClientLevel level, Vec3 exit, Vec3 dir, float power, Blood.Kind blood) {
        double range = 3 + 1.6 * power;
        BlockHitResult hit = clip(level, exit.subtract(dir.scale(0.2)), exit.add(dir.scale(range)));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        double far = hit.getLocation().distanceTo(exit);
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        double square = -dir.dot(n);
        double half = (0.26 + 0.09 * far) * Math.sqrt(power) * (0.85 + random.nextFloat() * 0.35);
        float kind = pick(blood), thin = (float) Mth.clamp(1.15 - far / range * 0.55, 0.45, 1);
        int wait = (int) (far / 1.1);
        Vec3 slide = dir.subtract(n.scale(dir.dot(n)));
        Decal d;
        if (square > 0.72) d = new Decal(hit.getLocation(), n, spin(n), half, half, Atlas.splat(random), Decal.Form.MARK, kind);
        else {
            double stretch = Math.min(1.7, 0.75 / Math.max(square, 0.3));
            Vec3 way = slide.normalize();
            d = new Decal(hit.getLocation().add(way.scale(half * stretch * 0.55)), n, way, half * stretch, half, Atlas.fan(random), Decal.Form.MARK, kind);
        }
        d.reach = thin;
        d.delay = wait;
        d.dries = 2200;
        add(level, d);
        for (int i = 0; i < 2; i++) {
            Decal s = new Decal(hit.getLocation().add(slide.scale(half * 0.8)).add(flat(n, half * 0.5)), n, spin(n), half * (1.5 + i * 0.6), half * (1.4 + i * 0.6), Atlas.spatter(random), Decal.Form.MARK, kind);
            s.delay = wait;
            s.dries = 700;
            add(level, s);
        }
        if (Math.abs(n.y) < 0.1) runs(level, hit.getLocation(), n, half * 0.34, 1 + Math.round(power * thin * 2.2f), power * thin, kind, wait);
        if (n.y < -0.9) for (int i = 0; i < 3 + power * 4; i++) {
            Vec3 from = hit.getLocation().add(flat(n, half * 0.5)).add(0, -0.03, 0);
            later(20 + random.nextInt(160), () -> drop(from, Vec3.ZERO, 0.022f, kind));
        }
        later(wait, () -> sound(level, hit.getLocation(), SoundEvents.SLIME_BLOCK_PLACE, 0.28f * power, 0.75f));
    }

    /** Down the wall, faster at first, then slower as it thins, and onto the floor if it gets there. */
    private static void runs(ClientLevel level, Vec3 at, Vec3 n, double spread, int count, float volume, float kind, int wait) {
        Vec3 side = new Vec3(0, -1, 0).cross(n);
        for (int i = 0; i < count; i++) {
            double half = Mth.clamp((0.18 + 0.42 * random.nextFloat()) * Math.sqrt(volume), 0.1, 0.95);
            Vec3 top = at.add(side.scale((random.nextFloat() * 2 - 1) * spread)).add(0, (random.nextFloat() - 0.6) * spread, 0);
            BlockHitResult floor = clip(level, top.add(n.scale(0.04)), top.add(n.scale(0.04)).add(0, -2 * half, 0));
            boolean lands = floor.getType() == HitResult.Type.BLOCK;
            Decal d = new Decal(top.add(0, -half, 0), n, side, 0.05 + 0.03 * random.nextFloat(), half, Atlas.run(random), Decal.Form.RUN, kind);
            d.delay = wait + 4 + random.nextInt(30);
            d.grow = (float) (90 + 420 * half * (0.6 + random.nextFloat()));
            d.dries = 2600;
            add(level, d);
            if (lands) {
                double part = (top.y - floor.getLocation().y) / (2 * half);
                Vec3 foot = floor.getLocation().add(n.scale(0.03));
                later(d.delay + (int) (d.grow * Math.pow(part, 1 / 0.55)), () -> pool(level, foot, 0.07 + 0.1 * random.nextFloat(), 500, kind));
            }
        }
    }

    private static void pool(ClientLevel level, Vec3 at, double half, float grow, float kind) {
        // Two puddles that touch are one puddle.
        for (Decal o : decals) if (o.form == Decal.Form.POOL && !o.gone && Math.abs(o.at.y - at.y) < 0.05 && o.at.distanceTo(at) < (o.hu + half) * 0.75) {
            double all = Math.min(2.4, Math.sqrt(o.hu * o.hu + half * half)), k = o.hu / all;
            if (all < o.hu * 1.03) {
                o.age = Math.min(o.age, o.grow);
                return;
            }
            Decal d = new Decal(at.lerp(o.at, o.hu * o.hu / (all * all)), o.n, o.t, all, all * o.hv / o.hu, o.cell, Decal.Form.POOL, kind > 1.5f || o.kind > 1.5f ? k * k > 0.5 ? o.kind : kind : (float) Mth.lerp(k * k, kind, o.kind));
            d.dries = o.dries;
            d.grow = Math.max(grow, 200);
            d.age = d.grow * (float) (1 - Math.cbrt(1 - Math.min(0.98, k * o.spread(0)))); // starts as wide as the old one was
            o.gone = true;
            add(level, d);
            return;
        }
        Decal d = new Decal(at, new Vec3(0, 1, 0), spin(new Vec3(0, 1, 0)), half, half * (0.8 + random.nextFloat() * 0.35), Atlas.pool(random), Decal.Form.POOL, kind);
        d.grow = grow;
        d.dries = 6000;
        add(level, d);
    }

    // ------------------------------------------------------------------ every tick

    static void tick(ClientLevel level) {
        ticks++;
        for (Runnable r : new ArrayList<>(soon)) r.run();
        soon.removeIf(r -> r instanceof Later l && l.done);
        for (int i = 0; i < drops.size(); i++) step(level, drops.get(i));
        drops.removeIf(d -> d.age < 0);
        for (Mist m : mists) {
            m.was = m.at;
            m.at = m.at.add(m.v);
            m.v = m.v.scale(m.water ? 0.93 : 0.80).add(0, m.water ? 0 : -0.0025, 0);
            m.age++;
        }
        mists.removeIf(m -> m.age >= m.life);
        bleed(level);
        if (BloodConfig.PRINTS.get()) walk(level);
        age(level);
        Wounds.tick(level);
    }

    private static void step(ClientLevel level, Drop d) {
        d.was = d.at;
        if (d.age++ > 120) {
            d.age = -1;
            return;
        }
        double speed = d.v.length();
        // Small drops are stopped by the air much sooner than large ones.
        d.v = d.v.scale(1 / (1 + speed * 0.012 / Math.max(d.size, 0.006))).add(0, -GRAVITY, 0);
        Vec3 to = d.at.add(d.v);
        BlockHitResult hit = clip(level, d.at, to);
        if (hit.getType() == HitResult.Type.BLOCK) {
            land(level, hit, d);
            d.age = -1;
            return;
        }
        if (level.getFluidState(BlockPos.containing(to)).is(FluidTags.WATER)) {
            cloud(to, d.v.scale(0.12), d.size * 9, d.kind);
            d.age = -1;
            return;
        }
        d.at = to;
    }

    private static void land(ClientLevel level, BlockHitResult hit, Drop d) {
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal()), at = hit.getLocation();
        double speed = d.v.length(), sin = Mth.clamp(-d.v.dot(n) / Math.max(speed, 1e-6), 0.12, 1);
        List<Decal> here = places.get(key(at));
        if (here != null && n.y > 0.9) for (Decal o : here) // it falls into a puddle and is gone
            if (o.form == Decal.Form.POOL && !o.gone && o.wet() > 0.4f && o.at.distanceTo(at) < o.hu * 0.78 * o.spread(0)) {
                if (random.nextInt(4) == 0) sound(level, at, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.12f, 0.6f);
                return;
            }
        if (here != null && here.size() > 9) { // already soaked: feed what is there instead
            Decal old = here.get(random.nextInt(here.size()));
            old.age = Math.min(old.age, Math.max(old.grow, old.age * 0.7f));
            if (random.nextInt(4) != 0) return;
        }
        // The angle of a bloodstain is its width over its length.
        double half = d.size * (1.9 + Math.min(1.6, speed * 3)) * (0.85 + 0.3 * random.nextFloat());
        Decal m;
        if (d.strand) m = new Decal(at, n, d.v, half * 2.1, half * 2.1, Atlas.strand(random), Decal.Form.MARK, d.kind);
        else if (sin > 0.62) m = new Decal(at, n, spin(n), half * 1.35, half * 1.35, Atlas.drop(random), Decal.Form.MARK, d.kind);
        else m = new Decal(at, n, d.v, half * Math.min(3.4, 1 / sin) * 1.15, half * 1.5, Atlas.streak(random), Decal.Form.MARK, d.kind);
        m.grow = 2;
        m.dries = 500 + d.size * 30000;
        add(level, m);
        if (Math.abs(n.y) < 0.1 && d.size > 0.026 && random.nextInt(3) == 0) runs(level, at, n, 0.005, 1, 0.12f + d.size * 5, d.kind, 0);
        if (n.y > 0.9 && d.size > 0.02 && speed > 0.25 && random.nextInt(3) == 0) // a heavy drop throws up smaller ones
            for (int i = 0; i < 2; i++) drop(at.add(0, 0.02, 0), new Vec3(d.v.x * 0.2, 0.05 + 0.04 * random.nextFloat(), d.v.z * 0.2).add(jitter(0.03)), d.size * 0.35f, d.kind);
        if (speed < 0.7 && speed > 0.2 && d.size > 0.02 && random.nextInt(5) == 0) sound(level, at, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.10f, 0.7f);
    }

    /** Dripping while hurt, spurting while dying, then the pool. */
    private static void bleed(ClientLevel level) {
        bleeders.entrySet().removeIf(e -> {
            Bleeder b = e.getValue();
            b.since++;
            b.recent = Math.max(0, b.recent - 0.34f);
            Entity entity = level.getEntity(e.getKey());
            if (entity instanceof LivingEntity living) {
                b.last = entity.position();
                if (living.isDeadOrDying() && b.dead < 0) b.dead = 0;
            } else if (b.dead < 0) {
                if (b.since > 8) return true;
                b.dead = 0; // it went before its death could be seen
            }
            Vec3 hole = b.last.add(b.hole);
            if (b.dead < 0) {
                LivingEntity living = (LivingEntity) entity;
                float left = living.getHealth() / Math.max(1, living.getMaxHealth());
                if (b.since > 1200 || left > 0.92f && b.since > 100) return true;
                if (--b.nextDrip <= 0 && left < 0.8f) {
                    b.nextDrip = 3 + (int) (left * 26) + random.nextInt(6) + b.since / 40;
                    Vec3 low = b.last.add((random.nextFloat() - 0.5) * b.width * 0.6, Math.min(b.hole.y, b.height * 0.45), (random.nextFloat() - 0.5) * b.width * 0.6);
                    drop(low, living.getDeltaMovement().scale(0.4), 0.014f + 0.018f * random.nextFloat(), b.kind);
                }
                return false;
            }
            int t = b.dead++;
            if (t < 64 && b.lost > 5 && t % 15 < 4) { // the heart does not know yet
                float force = 1 - t / 64f;
                Vec3 up = b.out.scale(0.10).add(0, 0.11, 0).scale(0.5 + force * (1 - t % 15 * 0.15));
                Vec3 from = new Vec3(hole.x, Math.max(b.last.y + 0.25, hole.y - t * 0.05), hole.z);
                for (int i = 0; i < 5; i++) drop(from.add(jitter(0.02)), up.add(jitter(0.022)), 0.010f + 0.018f * random.nextFloat(), b.kind);
            }
            if (t == 10 && !b.pooled) {
                b.pooled = true;
                double half = Mth.clamp(Math.sqrt(b.width * b.height) * 0.62 * Math.sqrt(Mth.clamp(b.lost / 14, 0.35, 1.6)) * Math.sqrt(BloodConfig.amount()), 0.2, 1.8);
                Vec3 from = b.last.add(0, 0.4, 0);
                BlockHitResult floor = clip(level, from, from.add(0, -4, 0));
                if (floor.getType() == HitResult.Type.BLOCK) pool(level, floor.getLocation(), half, 420, b.kind);
                if (level.getFluidState(BlockPos.containing(b.last)).is(FluidTags.WATER)) for (int i = 0; i < 14; i++) cloud(b.last.add(jitter(0.3)), jitter(0.012), 0.35f, b.kind);
            }
            return t > 70;
        });
    }

    /** Step in it and it comes with you. */
    private static void walk(ClientLevel level) {
        Player viewer = Minecraft.getInstance().player;
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity walker) || !e.onGround() || e.isSpectator() || e.getBbWidth() < 0.5 || viewer == null || e.distanceToSqr(viewer) > 40 * 40) continue;
            Feet f = feet.get(e.getId());
            if ((ticks + e.getId()) % 3 == 0) {
                List<Decal> here = places.get(key(e.position()));
                if (here != null) for (Decal d : here) {
                    if (d.n.y < 0.9 || d.wet() < 0.35f || d.hu < 0.16 || d.delay > 0 || d.at.distanceToSqr(e.position()) > d.hu * d.hu * 0.55) continue;
                    if (f == null) feet.put(e.getId(), f = new Feet());
                    if (f.last == null) f.last = e.position();
                    f.blood = d.form == Decal.Form.POOL ? 1 : Math.max(f.blood, 0.75f);
                    f.kind = d.kind;
                }
            }
            if (f == null) continue;
            Vec3 step = e.position().subtract(f.last).multiply(1, 0, 1);
            boolean paw = !(e instanceof Player) && (!(e instanceof Monster) || e.getBbHeight() < 1.6f || Blood.of(e) == Blood.Kind.MIXED);
            if (step.length() < (paw ? 0.42 : 0.72)) continue;
            f.last = e.position();
            f.left = !f.left;
            if (step.length() < 3 && f.blood > 0.06f) {
                Vec3 way = step.normalize(), right = way.cross(new Vec3(0, 1, 0));
                double wide = Math.min(0.32, e.getBbWidth() * 0.2) * (f.left ? -1 : 1);
                // The toes are at the top of the picture, so +v points back the way they came.
                Decal d = new Decal(e.position().add(right.scale(wide)), new Vec3(0, 1, 0), right, paw ? 0.10 : 0.155, paw ? 0.10 : 0.155, Atlas.print(f.left, paw), Decal.Form.MARK, f.kind);
                d.opacity = f.blood;
                d.grow = 1;
                d.dries = 500;
                add(level, d);
                if (f.blood > 0.6f) sound(level, e.position(), SoundEvents.MUD_STEP, 0.12f, 1.1f);
            }
            f.blood *= 0.87f;
            if (f.blood < 0.06f) feet.remove(e.getId());
        }
        if (ticks % 200 == 0) feet.keySet().removeIf(id -> level.getEntity(id) == null);
    }

    private static void age(ClientLevel level) {
        int life = BloodConfig.MINUTES.get() * 1200, over = decals.size() - BloodConfig.LIMIT.get();
        for (int i = 0; i < decals.size(); i++) {
            Decal d = decals.get(i);
            if (i < over) d.age = Math.max(d.age, life - 60); // the oldest go first
            if (d.delay > 0) {
                d.delay--;
                continue;
            }
            d.age++;
            if ((ticks + i) % 4 == 0 && !d.gone && d.lightChanged(level)) d.relight(level);
            if ((ticks + i) % 20 == 0) {
                if (!level.isLoaded(BlockPos.containing(d.at)) || !d.check(level)) d.gone = true;
                else if (level.isRainingAt(BlockPos.containing(d.at.add(d.n.scale(0.5))))) d.age += life / 90f; // rain washes it off
                if ((ticks + i) % 60 == 0 && !d.gone) d.relight(level);
            }
            if (d.age >= life) d.gone = true;
        }
        if (ticks % 5 == 0 && decals.removeIf(d -> d.gone)) {
            places.values().forEach(l -> l.removeIf(d -> d.gone));
            places.values().removeIf(List::isEmpty);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static final class Later implements Runnable {
        int left;
        boolean done;
        final Runnable what;

        Later(int left, Runnable what) {
            this.left = left;
            this.what = what;
        }

        @Override
        public void run() {
            if (done || left-- > 0) return;
            done = true;
            what.run();
        }
    }

    private static void later(int in, Runnable what) {
        soon.add(new Later(in, what));
    }

    private static void add(ClientLevel level, Decal d) {
        if (!d.build(level)) return;
        decals.add(d);
        int r = d.form == Decal.Form.POOL || d.hu > 0.4 ? Mth.ceil(d.hu * 2) : 0;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++)
            places.computeIfAbsent(key(d.at.add(x * 0.5, 0, z * 0.5)), k -> new ArrayList<>()).add(d);
    }

    /** Half-block cells. */
    private static long key(Vec3 p) {
        return BlockPos.asLong(Mth.floor(p.x * 2), Mth.floor(p.y * 2 + 0.2), Mth.floor(p.z * 2));
    }

    /** What comes out of somebody's mouth: blood, or what they last ate. Only on this client, for as long as somebody calls it. */
    public static void spew(Vec3 at, Vec3 v, double spread, int count, float size, boolean blood) {
        float k = BloodConfig.amount();
        if (k <= 0) return;
        for (int i = Math.max(1, Math.round(count * Math.min(k, 1.5f))); i > 0; i--)
            drop(at.add(v.scale(random.nextFloat())).add(jitter(0.015)), v.scale(0.8 + 0.4 * random.nextFloat()).add(jitter(spread)), size * (0.45f + 0.9f * random.nextFloat()), blood ? 0 : BILE);
    }

    static void drop(Vec3 at, Vec3 v, float size, float kind) {
        if (drops.size() >= MAX_DROPS) return;
        Drop d = new Drop();
        d.was = d.at = at;
        d.v = v;
        d.size = size;
        d.kind = kind;
        d.strand = size > 0.016f && v.lengthSqr() > 0.05 && random.nextInt(4) == 0;
        d.cell = d.strand ? Atlas.strand(random) : Atlas.streak(random);
        drops.add(d);
    }

    private static void puff(Vec3 at, Vec3 v, float size, float opacity, float kind) {
        Mist m = new Mist();
        m.was = m.at = at;
        m.v = v;
        m.size = size;
        m.grows = 2.6f;
        m.opacity = opacity * Math.min(1, BloodConfig.amount());
        m.kind = kind;
        m.life = 9 + random.nextInt(7);
        m.spin = random.nextFloat() * 6.28f;
        m.cell = Atlas.mist(random);
        mists.add(m);
    }

    private static void cloud(Vec3 at, Vec3 v, float size, float kind) {
        if (mists.size() > 250) return;
        puff(at, v, size, 0.55f, kind);
        Mist m = mists.get(mists.size() - 1);
        m.water = true;
        m.grows = 5;
        m.life = 90 + random.nextInt(70);
    }

    /** Many small, few large. */
    private static float size() {
        float r = random.nextFloat();
        return 0.006f + 0.030f * r * r * r * r + 0.006f * random.nextFloat();
    }

    static float kind(Blood.Kind kind) {
        return switch (kind) { case RED -> 0; case MIXED -> 0.55f; case LACQUER -> 1; };
    }

    /** What mixes in the body comes out as threads of one and of the other. */
    private static float pick(Blood.Kind kind) {
        return kind == Blood.Kind.MIXED ? new float[] {0, 0.35f, 0.8f, 1}[random.nextInt(4)] : kind(kind);
    }

    private static Vec3 jitter(double s) {
        return new Vec3(random.nextGaussian() * s * 0.6, random.nextGaussian() * s * 0.6, random.nextGaussian() * s * 0.6);
    }

    private static Vec3 spin(Vec3 n) {
        Vec3 a = Decal.any(n), b = n.cross(a);
        double r = random.nextFloat() * Math.PI * 2;
        return a.scale(Math.cos(r)).add(b.scale(Math.sin(r)));
    }

    private static Vec3 flat(Vec3 n, double s) {
        Vec3 j = jitter(s);
        return j.subtract(n.scale(j.dot(n)));
    }

    private static BlockHitResult clip(ClientLevel level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.HOSTILE, volume, pitch + random.nextFloat() * 0.15f, false);
    }
}
