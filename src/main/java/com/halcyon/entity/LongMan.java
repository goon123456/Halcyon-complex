package com.halcyon.entity;

import com.halcyon.Halcyon;
import com.halcyon.blood.Blood;
import com.halcyon.deco.Mains;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The boss of the coolant plant: one man, nearly a hundred blocks of him, in the main that goes round the hall. It goes round and round, and out of
 * whatever is open an arm comes. Bullets do next to nothing through the glass. But the main has gates, and a wheel for every stretch of it that lets
 * the coolant in: shut in on both sides and flooded, that much of him freezes, and what is frozen breaks. When there is hardly any of him left he
 * comes out.
 */
public class LongMan extends Titan implements Showing.Staged {
    public enum State {
        /** Going round, and nobody has his attention. */
        LURK,
        PROWL,
        /** He has just lost a good deal of himself. */
        THRASH,
        /** On his way out of it, and down to the floor. */
        EMERGE,
        CRAWL, LUNGE,
        /** Holding somebody under him. */
        MAUL,
        /** He missed. */
        STUN
    }

    public static final ResourceKey<DamageType> PIPED = ResourceKey.create(Registries.DAMAGE_TYPE, Halcyon.id("piped"));
    public static final float WHOLE = 92, LEFT = 8.5f;
    /** How many times he can be broken before he comes out, and what is left of his health then. */
    public static final int BREAKS = 4, REAR = 13;
    private static final float LAST = 0.28f;
    private static final int BODY = 44, ARMS = 3;
    private static final double REACH = 8.5;
    private static final int FLOOD = 28, FROZEN = 260, PATIENCE = 230;

    private static final EntityDataAccessor<BlockPos> HOME = SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> HEAD = SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LONG = SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.FLOAT);
    /** For each arm: 1 after somebody, 2 at a gate; whether it is out, holding on or going back; and the cell it comes from. */
    private static final List<EntityDataAccessor<Integer>> ARM = List.of(SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.INT), SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.INT), SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.INT));
    private static final List<EntityDataAccessor<Vector3f>> TIP = List.of(SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.VECTOR3), SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.VECTOR3), SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.VECTOR3));

    public static final int OUT = 0, HOLD = 1, BACK = 2;

    /** One of them, on both sides. */
    public static final class Arm {
        public int kind, phase, cell, age;
        public Vec3 from = Vec3.ZERO, tip = Vec3.ZERO, was = Vec3.ZERO, out = Vec3.ZERO;
        private Vec3 v = Vec3.ZERO;
        private float hurt;
        @Nullable private ServerPlayer after;
    }

    /** Where he has been since he came out: all of him goes the way his head went. */
    private static final class Trail implements Mains.Line {
        private final List<Vec3> at = new ArrayList<>();
        private final List<Double> far = new ArrayList<>();
        double head;

        void add(Vec3 p) {
            if (!at.isEmpty()) {
                double d = p.distanceTo(at.get(at.size() - 1));
                if (d < 0.02) return;
                head += d;
            }
            at.add(p);
            far.add(head);
            while (at.size() > 200) {
                at.remove(0);
                far.remove(0);
            }
        }

        @Override
        public void at(double s, double[] into) {
            int i = 0, j = at.size() - 1;
            while (i + 1 < j) {
                int m = (i + j) / 2;
                if (far.get(m) <= s) i = m;
                else j = m;
            }
            Vec3 a = at.get(i), b = at.get(j), way = b.subtract(a);
            double u = j == i ? 0 : (s - far.get(i)) / Math.max(1e-6, far.get(j) - far.get(i));
            way = way.lengthSqr() < 1e-9 ? new Vec3(0, 0, 1) : way.normalize();
            // round the corners of it
            if (u >= 0 && u <= 1) {
                Vec3 before = i > 0 ? a.subtract(at.get(i - 1)).normalize() : way, after = j + 1 < at.size() ? at.get(j + 1).subtract(b).normalize() : way;
                Vec3 turned = (u < 0.5 ? before.lerp(way, u * 2) : way.lerp(after, u * 2 - 1));
                if (turned.lengthSqr() > 0.1) way = turned.normalize();
            }
            Vec3 p = a.lerp(b, u), up = Math.abs(way.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            up = up.subtract(way.scale(up.dot(way))).normalize();
            double[] all = {p.x, p.y, p.z, way.x, way.y, way.z, up.x, up.y, up.z};
            System.arraycopy(all, 0, into, 0, 9);
        }
    }

    @Nullable private Mains.Run run;
    @Nullable private Trail trail;
    private final Arm[] arms = new Arm[ARMS];
    private float s, sOld, length = WHOLE, lengthOld = WHOLE;
    private int breaks, flooding = -1, floodAge, frozen = -1, frozenAge, alone, inside, reachIn = 60, punchIn = 300, lungeIn = 40;
    private int[] shutFor = {};
    @Nullable private BlockPos[] wheels;
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
    private int hitCell = -1;
    private boolean known;

    public LongMan(EntityType<? extends LongMan> type, Level level) {
        super(type, level, BODY + ARMS);
        for (int i = 0; i < ARMS; i++) arms[i] = new Arm();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 2400).add(Attributes.MOVEMENT_SPEED, 0.345).add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.1);
    }

    // ------------------------------------------------------------------ where he is

    @Override
    protected String book() {
        return "halcyon_longmen";
    }

    /** @param pos one length of the main he lives in */
    @Nullable
    public static LongMan keep(ServerLevel level, BlockPos pos) {
        if (Mains.trace(level, pos) == null) return null;
        return keep(level, pos, 0, l -> new LongMan(ModEntities.LONG_MAN.get(), l));
    }

    /** Whether the one that belongs here is dead: then nothing goes past behind the glass any more. */
    public static boolean over(ServerLevel level, BlockPos pos) {
        return Casts.get(level, "halcyon_longmen").all.entrySet().stream().anyMatch(e -> !e.getValue() && e.getKey().closerThan(pos, com.halcyon.lift.Lift.below(level) ? 900 : 48));
    }

    @Override
    protected void placed() {
        entityData.set(HOME, place);
        s = 1;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(HOME, BlockPos.ZERO);
        builder.define(HEAD, 0f);
        builder.define(LONG, WHOLE);
        for (int i = 0; i < ARMS; i++) {
            builder.define(ARM.get(i), 0);
            builder.define(TIP.get(i), new Vector3f());
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Home", NbtUtils.writeBlockPos(entityData.get(HOME)));
        tag.putFloat("Head", s);
        tag.putFloat("Long", length);
        tag.putInt("Breaks", breaks);
        tag.putBoolean("Loose", loose());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        NbtUtils.readBlockPos(tag, "Home").ifPresent(at -> entityData.set(HOME, at));
        s = sOld = tag.getFloat("Head");
        if (tag.contains("Long")) length = lengthOld = tag.getFloat("Long");
        breaks = tag.getInt("Breaks");
        entityData.set(HEAD, s);
        entityData.set(LONG, length);
        if (tag.getBoolean("Loose")) enter(State.CRAWL);
    }

    @Override public State state() { return State.values()[stateIndex()]; }
    @Override protected Enum<?>[] states() { return State.values(); }

    /** Whether he is out of it. */
    public boolean loose() {
        return state().ordinal() >= State.EMERGE.ordinal();
    }

    public Arm[] arms() {
        return arms;
    }

    /** What he lies along. Null until all of it is there. */
    @Nullable
    public Mains.Line line() {
        return trail != null ? trail : run;
    }

    @Nullable
    public Mains.Run run() {
        return run;
    }

    /** How far along that his head is. */
    public double headAt(float partial) {
        if (trail != null) return trail.head;
        float d = s - sOld;
        if (run != null && run.ring) d -= Math.round(d / run.length()) * run.length();
        return sOld + d * partial;
    }

    public float length(float partial) {
        return Mth.lerp(partial, lengthOld, length);
    }

    private double wrap(double x) {
        return Mth.positiveModulo(x, run.length());
    }

    /** Whether some of him is in this cell. */
    private boolean in(int cell) {
        return wrap(s - cell - 0.5) < length;
    }

    @Override
    public void tick() {
        if (run == null && trail == null && (tickCount % 10 == 1 || !known)) {
            known = true;
            BlockPos home = entityData.get(HOME);
            if (!home.equals(BlockPos.ZERO)) run = Mains.trace(level(), home);
            if (run != null) shutFor = new int[run.gates.length];
            if (run != null && level().isClientSide) s = sOld = entityData.get(HEAD);
        }
        if (loose() && trail == null) {
            trail = new Trail();
            if (run != null && length < 60) for (double x = headAt(1) - 11; x < headAt(1); x += 0.35) trail.add(run.at(x));
            else for (int i = 40; i > 0; i--) trail.add(position().add(getLookAngle().multiply(1, 0, 1).scale(-0.3 * i)).add(0, 0.36, 0));
        }
        noPhysics = !loose() || state() == State.EMERGE;
        setNoGravity(noPhysics);
        super.tick();
        lengthOld = length;
        if (level().isClientSide) {
            length += (entityData.get(LONG) - length) * 0.12f;
            sOld = s;
            if (run != null && trail == null) {
                float d = entityData.get(HEAD) - s;
                if (run.ring) d -= Math.round(d / run.length()) * run.length();
                s = (float) wrap(s + d * 0.5f);
                sit();
            }
            for (int i = 0; i < ARMS; i++) {
                Arm a = arms[i];
                int all = entityData.get(ARM.get(i));
                if ((all & 3) != a.kind || (all >> 4) != a.cell) {
                    a.age = 0;
                    a.kind = all & 3;
                    a.cell = all >> 4;
                    if (a.kind != 0 && run != null) mouth(a);
                    a.tip = a.was = a.from;
                }
                a.phase = all >> 2 & 3;
                a.age++;
                a.was = a.tip;
                if (a.kind != 0) a.tip = a.tip.lerp(new Vec3(entityData.get(TIP.get(i))), 0.6);
            }
        }
        if (trail != null) trail.add(position().add(0, 0.36, 0));
        if (trail != null) arrange();
    }

    /** His head is where he is. */
    private void sit() {
        double[] p = new double[9];
        run.at(s, p);
        setPos(p[0], p[1] - 0.45, p[2]);
        setYRot((float) (Mth.atan2(p[5], p[3]) * Mth.RAD_TO_DEG) - 90);
        yBodyRot = yHeadRot = getYRot();
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (loose()) super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    protected void arrange() {
        Mains.Line line = line();
        TitanPart[] parts = getParts();
        double[] p = new double[9];
        double head = headAt(1), each = (length - 0.4) / BODY;
        for (int i = 0; i < BODY; i++) {
            if (line == null || each < 0.12 && i > length * 2) {
                parts[i].put(null);
                continue;
            }
            AABB box = null;
            for (int k = 0; k < 3; k++) {
                line.at(head - 0.4 - (i + k * 0.5) * each, p);
                AABB one = new AABB(p[0] - .36, p[1] - .36, p[2] - .36, p[0] + .36, p[1] + .36, p[2] + .36);
                box = box == null ? one : box.minmax(one);
            }
            parts[i].put(box);
        }
        for (int i = 0; i < ARMS; i++) parts[BODY + i].put(arms[i].kind == 0 ? null : AABB.ofSize(arms[i].tip, 0.9, 0.9, 0.9));
    }

    @Override
    public void travel(Vec3 input) {
        if (noPhysics) setDeltaMovement(Vec3.ZERO);
        else super.travel(input);
    }

    // ------------------------------------------------------------------ what he does

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        if (loose()) hunt(level);
        else if (run != null) {
            if (spot == null) round(level);
            sit();
        }
        entityData.set(HEAD, s);
        entityData.set(LONG, length);
        for (int i = 0; i < ARMS; i++) {
            Arm a = arms[i];
            entityData.set(ARM.get(i), a.kind == 0 ? 0 : a.kind | a.phase << 2 | a.cell << 4);
            entityData.set(TIP.get(i), a.tip.toVector3f());
        }
    }

    /** Everybody who is in the hall with him. */
    private List<ServerPlayer> company() {
        AABB hall = new AABB(run.cells.get(0));
        for (BlockPos c : run.cells) hall = hall.minmax(new AABB(c));
        List<ServerPlayer> all = new ArrayList<>();
        for (ServerPlayer p : ((ServerLevel) level()).players()) if (prey(p) && hall.inflate(-0.5, 3, -0.5).contains(p.position())) all.add(p);
        return all;
    }

    private void round(ServerLevel level) {
        List<ServerPlayer> all = company();
        State state = state();
        if (state == State.LURK) {
            inside = all.isEmpty() ? 0 : inside + 1;
            if (stateTicks % 20 == 0 && getHealth() < roof()) heal(getMaxHealth() * 0.01f);
            if (inside > (shown ? 110 : 14)) wake(all.get(0));
        } else if (all.isEmpty()) {
            if (++alone > 500) enter(State.LURK);
        } else alone = 0;
        if (state == State.THRASH && stateTicks > 60) enter(State.PROWL);
        slide(level, state);
        gates(level, state);
        flood(level);
        if (!all.isEmpty()) ready(level);
        for (Arm a : arms) if (a.kind != 0) reach(level, a);
        if (reachIn > 0) reachIn--;
        if (punchIn > 0) punchIn--;
        if (state != State.LURK && reachIn == 0 && !all.isEmpty()) grope(level, all);
        if (tickCount % 46 == 0) sound(position(), ModSounds.LONGMAN_SLIDE.get(), state == State.LURK ? 0.9f : 1.6f, 1);
        if (state != State.LURK && tickCount % 130 == 60) sound(run.at(s - random.nextFloat() * length), random.nextInt(3) == 0 ? ModSounds.LONGMAN_BREATHE.get() : ModSounds.LONGMAN_KNOCK.get(), 1.8f, 1);
        if (breaks >= BREAKS && state != State.THRASH) comeOut(level);
    }

    private float roof() {
        return getMaxHealth() * (1 - (1 - LAST) / BREAKS * breaks);
    }

    private void wake(LivingEntity by) {
        if (state() != State.LURK || Showing.busy(this)) return;
        setTarget(by);
        if (!shown && by instanceof ServerPlayer p && (spot != null || comes(p))) return;
        shown = true;
        enter(State.PROWL);
        alone = 0;
        reachIn = 70;
        sound(position(), ModSounds.LONGMAN_WAKE.get(), 4, 1);
    }

    @Override
    public void hear(Vec3 pos, double radius, @Nullable Entity source) {
        if (state() == State.LURK && isAlive() && run != null && prey(source) && company().contains(source)) wake((LivingEntity) source);
    }

    /** Along he goes, unless a gate has come down on him, or in front of him. */
    private void slide(ServerLevel level, State state) {
        float step = state == State.LURK ? 0.09f : state == State.THRASH ? 0.46f : 0.15f + 0.05f * breaks;
        if (frozen >= 0) return;
        for (int g : run.gates) if (level.getBlockState(run.cells.get(g)).getValue(Mains.Sluice.SHUT) && (in(g) || wrap(g - s) < step + 0.75)) {
            if (tickCount % 34 == 0) sound(run.at(s - Math.min(length, 6) * random.nextFloat()), ModSounds.LONGMAN_KNOCK.get(), 2.2f, 1.1f);
            return;
        }
        s = (float) wrap(s + step);
    }

    /** He does not leave one shut for long if it is in his way. */
    private void gates(ServerLevel level, State state) {
        for (int i = 0; i < run.gates.length; i++) {
            BlockPos at = run.cells.get(run.gates[i]);
            boolean shut = level.getBlockState(at).getValue(Mains.Sluice.SHUT);
            shutFor[i] = shut ? shutFor[i] + 1 : 0;
            if (!shut || shutFor[i] < PATIENCE - 20 * breaks || frozen >= 0 || !(in(run.gates[i]) || wrap(run.gates[i] - s) < 2)) continue;
            int cell = run.gates[i];
            boolean on = false;
            Arm spare = null;
            for (Arm a : arms) {
                if (a.kind == 0) spare = a;
                on |= a.kind == 2 && a.cell == cell;
            }
            if (!on && spare != null) begin(spare, 2, cell, null);
        }
    }

    // ---- arms

    /** Where one comes out, and which way. */
    private void mouth(Arm a) {
        BlockPos at = run.cells.get(a.cell % run.length());
        BlockState state = level().getBlockState(at);
        if (state.getBlock() instanceof Mains.Sluice) {
            a.out = Vec3.atLowerCornerOf(state.getValue(Mains.Sluice.FACING).getNormal());
            a.from = Vec3.atCenterOf(at).add(a.out.scale(0.25));
        } else {
            Vec3 mid = Vec3.ZERO;
            for (BlockPos c : run.cells) mid = mid.add(Vec3.atCenterOf(c));
            a.from = run.at(a.cell + 0.5);
            Vec3 in = mid.scale(1.0 / run.length()).subtract(a.from);
            a.out = Math.abs(in.x) > Math.abs(in.z) ? new Vec3(Math.signum(in.x), 0, 0) : new Vec3(0, 0, Math.signum(in.z));
        }
    }

    private void begin(Arm a, int kind, int cell, @Nullable ServerPlayer after) {
        a.kind = kind;
        a.cell = cell;
        a.phase = OUT;
        a.age = 0;
        a.hurt = 0;
        a.v = Vec3.ZERO;
        a.after = after;
        mouth(a);
        a.tip = a.was = a.from;
        sound(a.from, ModSounds.LONGMAN_ARM.get(), 1.6f, kind == 2 ? 0.9f : 1.05f);
    }

    /** Looks for somebody near something open that he is in. */
    private void grope(ServerLevel level, List<ServerPlayer> all) {
        reachIn = 10;
        Arm spare = null;
        int busy = 0;
        for (Arm a : arms) if (a.kind == 0) spare = a; else if (a.kind == 1) busy++;
        if (spare == null || busy >= Math.min(ARMS, 1 + (breaks + all.size()) / 2)) return;
        int best = -1;
        ServerPlayer who = null;
        double least = REACH;
        boolean hole = false;
        for (int c = 0; c < run.length(); c++) {
            if (!in(c)) continue;
            BlockState state = level.getBlockState(run.cells.get(c));
            boolean gate = state.getBlock() instanceof Mains.Sluice, whole = state.getBlock() instanceof Mains.Length && state.getValue(Mains.Length.GLASS) == Mains.Glass.WHOLE;
            if (gate && state.getValue(Mains.Sluice.SHUT)) continue;
            if (!gate && !(state.getBlock() instanceof Mains.Length) || state.getBlock() instanceof Mains.Length && state.getValue(Mains.Length.GLASS) == Mains.Glass.COLD) continue;
            if (whole && punchIn > 0) continue;
            Vec3 at = Vec3.atCenterOf(run.cells.get(c));
            for (ServerPlayer p : all) {
                double d = p.getEyePosition().distanceTo(at) + (whole ? 4 : 0);
                if (d >= least || !loose(p) || !clear(p.getEyePosition(), at.add(p.getEyePosition().subtract(at).normalize().scale(0.95)))) continue;
                least = d;
                best = c;
                who = p;
                hole = whole;
            }
        }
        if (who == null) return;
        if (hole) { // straight through it
            BlockPos at = run.cells.get(best);
            smash(level, at, false);
            sound(Vec3.atCenterOf(at), ModSounds.LONGMAN_SHATTER.get(), 1.6f, 1.35f);
            punchIn = 420 - 60 * breaks;
        }
        begin(spare, 1, best, who);
        reachIn = 90 - 14 * breaks + random.nextInt(30);
    }

    private void reach(ServerLevel level, Arm a) {
        a.age++;
        a.was = a.tip;
        if (a.phase == BACK) { // whatever it was after
            a.tip = a.tip.lerp(a.from, 0.17);
            if (a.age > 22) a.kind = 0;
        } else if (a.kind == 2) {
            BlockPos at = run.cells.get(a.cell);
            Vec3 wheel = Vec3.atCenterOf(at).add(a.out.scale(0.78)).add(0, 0.16, 0);
            if (a.phase == OUT) {
                Vec3 way = a.age < 16 ? a.from.add(a.out.scale(1.5)).add(0, 0.5, 0) : wheel;
                a.tip = a.tip.lerp(way, 0.16);
                if (a.age == 26) level.playSound(null, at, ModSounds.LONGMAN_VALVE.get(), SoundSource.HOSTILE, 1.2f, 0.8f);
                if (a.age > 48) {
                    if (level.getBlockState(at).getBlock() instanceof Mains.Sluice) Mains.Sluice.set(level, at, false);
                    a.phase = BACK;
                    a.age = 0;
                }
            }
        } else if (a.phase == OUT) {
            ServerPlayer p = a.after;
            if (p == null || !prey(p) || p.level() != level || a.age > 80 || p.getEyePosition().distanceTo(a.from) > REACH + 1.5) back(a);
            else {
                Vec3 at = p.position().add(0, p.getBbHeight() * 0.62, 0), d = at.subtract(a.tip);
                // first it feels its way out, and then it goes for them
                double most = a.age < 14 ? 0.07 : 0.40 + 0.03 * breaks;
                Vec3 want = a.age < 14 ? a.out.scale(most) : d.normalize().scale(Math.min(most, d.length()));
                a.v = a.v.lerp(want, 0.24);
                a.tip = a.tip.add(a.v);
                if (a.age >= 14 && p.getBoundingBox().inflate(0.32).contains(a.tip) && held == null && loose(p)) {
                    a.phase = HOLD;
                    seize(p, "long_man");
                }
            }
        } else if (a.phase == HOLD) {
            ServerPlayer p = held;
            int how = struggle(64);
            if (p != null) a.tip = a.tip.lerp(p.position().add(0, p.getBbHeight() * 0.6, 0), 0.5);
            if (how == 0 || p == null) {
                if (p == null) back(a);
                return;
            }
            back(a);
            Vec3 in = a.from.subtract(p.position()).multiply(1, 0, 1).normalize();
            if (how > 0) {
                fling(p, in.scale(-0.45).add(0, 0.2, 0));
                return;
            }
            maul(p, in.scale(0.7).add(0, 0.35, 0));
        }
    }

    private void back(Arm a) {
        a.phase = BACK;
        a.age = 0;
        a.after = null;
    }

    /** They did not get loose in time. */
    private void maul(ServerPlayer p, Vec3 v) {
        if (p.getHealth() + p.getAbsorptionAmount() <= 8 && finish(p, PIPED, Ending.Kind.PIPED)) {
            reachIn = 160;
            sound(p.position(), ModSounds.LONGMAN_BREATHE.get(), 2, 0.9f);
            return;
        }
        p.invulnerableTime = 0;
        if (p.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
            Blood.hit(p, p.position().add(0, 1, 0), v.normalize(), 14, Blood.Style.BURST);
            p.playSound(ModSounds.GORE_CRUNCH.get(), 1.4f, 0.9f);
        }
        fling(p, v);
    }

    // ---- gates, wheels and glass

    @Nullable
    private static LongMan by(ServerLevel level, BlockPos pos) {
        for (LongMan m : level.getEntitiesOfClass(LongMan.class, new AABB(pos).inflate(64, 24, 64), m -> m.isAlive() && m.run != null && !m.loose())) if (m.run.cells.stream().anyMatch(c -> c.closerThan(pos, 6))) return m;
        return null;
    }

    /** Somebody has put their hands to a gate. */
    public static void turn(ServerLevel level, BlockPos pos, Player player) {
        BlockState state = level.getBlockState(pos);
        LongMan m = by(level, pos);
        if (m != null && m.wrench(pos)) return;
        Mains.Sluice.set(level, pos, !state.getValue(Mains.Sluice.SHUT));
        if (m != null && m.prey(player)) m.wake(player);
    }

    /** His hand is on it to open it: they are the stronger, and it stays shut a while longer. */
    private boolean wrench(BlockPos pos) {
        for (Arm a : arms) if (a.kind == 2 && a.phase == OUT && run.cells.get(a.cell).equals(pos)) {
            for (int i = 0; i < run.gates.length; i++) if (run.gates[i] == a.cell) shutFor[i] = 0;
            back(a);
            sound(a.tip, ModSounds.LONGMAN_HURT.get(), 1.2f, 1.3f);
            level().playSound(null, pos, ModSounds.LONGMAN_VALVE.get(), SoundSource.BLOCKS, 1.6f, 0.9f);
            return true;
        }
        return false;
    }

    /** Somebody has let the coolant in. */
    public static void flood(ServerLevel level, BlockPos wheel, Player player) {
        LongMan m = by(level, wheel);
        level.playSound(null, wheel, ModSounds.LONGMAN_FLOOD.get(), SoundSource.BLOCKS, 2, 1);
        if (m == null) return;
        if (m.prey(player)) m.wake(player);
        int stretch = m.fed(wheel);
        if (m.flooding >= 0 || m.frozen >= 0) return;
        m.flooding = stretch;
        m.floodAge = 0;
    }

    private boolean closed(int stretch) {
        for (int g : new int[] {run.gates[stretch], run.gateAfter(stretch)}) if (!level().getBlockState(run.cells.get(g)).getValue(Mains.Sluice.SHUT)) return false;
        return true;
    }

    private void flood(ServerLevel level) {
        if (flooding >= 0) {
            List<BlockPos> cells = run.within(flooding);
            for (int i = 0; i < 3; i++) {
                BlockPos c = cells.get(random.nextInt(cells.size()));
                level.sendParticles(ModParticles.STEAM.get(), c.getX() + .5, c.getY() + .5, c.getZ() + .5, 2, .4, .4, .4, .02);
            }
            leak(level, flooding);
            if (++floodAge < FLOOD) return;
            // with a gate open it only runs off
            boolean held = closed(flooding) && cells.stream().anyMatch(c -> level.getBlockState(c).getBlock() instanceof Mains.Length && level.getBlockState(c).getValue(Mains.Length.GLASS) == Mains.Glass.WHOLE);
            if (held) {
                for (BlockPos c : cells) glaze(level, c, Mains.Glass.WHOLE, Mains.Glass.COLD);
                frozen = flooding;
                frozenAge = 0;
                sound(Vec3.atCenterOf(cells.get(cells.size() / 2)), ModSounds.LONGMAN_FREEZE.get(), 3, 1);
                Halcyon.LOGGER.info("CHECK longman frozen in {}: {} of him", frozen, overlap(frozen));
                for (Arm a : arms) if (a.kind != 0) {
                    if (a.phase == HOLD) release();
                    back(a);
                }
            }
            flooding = -1;
        }
        if (frozen >= 0) {
            List<BlockPos> cells = run.within(frozen);
            BlockPos c = cells.get(random.nextInt(cells.size()));
            level.sendParticles(ParticleTypes.SNOWFLAKE, c.getX() + .5, c.getY() + .5, c.getZ() + .5, 2, .5, .5, .5, .01);
            if (++frozenAge > FROZEN || !closed(frozen)) thaw(level);
        }
    }

    /** With a gate open the coolant runs out there, and anybody can see where. */
    private void leak(ServerLevel level, int stretch) {
        for (int g : new int[] {run.gates[stretch], run.gateAfter(stretch)}) {
            BlockPos at = run.cells.get(g);
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof Mains.Sluice) || state.getValue(Mains.Sluice.SHUT)) continue;
            Vec3 out = Vec3.atLowerCornerOf(state.getValue(Mains.Sluice.FACING).getNormal()), from = Vec3.atCenterOf(at).add(out.scale(0.62));
            for (int i = 0; i < 24; i++) level.sendParticles(ModParticles.STEAM.get(), from.x, from.y - 0.3, from.z, 0, out.x + random.nextGaussian() * 0.25, -0.25 + random.nextGaussian() * 0.2, out.z + random.nextGaussian() * 0.25, 0.22);
            if (floodAge % 8 == 1) level.playSound(null, at, ModSounds.LONGMAN_FLOOD.get(), SoundSource.BLOCKS, 1.4f, 1.5f);
        }
    }

    /** A stretch that is shut on both sides with enough of him in it: the feed over it frosts up and drips, all the way to its wheel. */
    private void ready(ServerLevel level) {
        if (tickCount % 6 != 0 || flooding >= 0 || frozen >= 0) return;
        for (int i = 0; i < run.gates.length; i++) {
            if (overlap(i) < 5 || !closed(i)) continue;
            BlockPos wheel = wheel(level, i);
            if (wheel == null) continue;
            level.sendParticles(ModParticles.STEAM.get(), wheel.getX() + .5, wheel.getY() + .5, wheel.getZ() + .5, 14, .35, .3, .35, .02);
            if (tickCount % 48 == 0) level.playSound(null, wheel, ModSounds.LONGMAN_FLOOD.get(), SoundSource.BLOCKS, 0.7f, 1.7f);
        }
    }

    /** Where the coolant for a stretch is let in. */
    @Nullable
    public BlockPos wheel(ServerLevel level, int stretch) {
        if (wheels == null) {
            wheels = new BlockPos[run.gates.length];
            AABB hall = new AABB(run.cells.get(0));
            for (BlockPos c : run.cells) hall = hall.minmax(new AABB(c));
            for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(hall.minX, hall.minY, hall.minZ), BlockPos.containing(hall.maxX, hall.maxY, hall.maxZ))) if (level.getBlockState(at).getBlock() instanceof Mains.Wheel) wheels[fed(at)] = at.immutable();
        }
        return wheels[stretch];
    }

    /** Which stretch a wheel is for. */
    private int fed(BlockPos wheel) {
        int near = 0;
        for (int c = 0; c < run.length(); c++) if (run.cells.get(c).distSqr(wheel) < run.cells.get(near).distSqr(wheel)) near = c;
        return run.stretch(near);
    }

    private void thaw(ServerLevel level) {
        for (BlockPos c : run.within(frozen)) glaze(level, c, Mains.Glass.COLD, Mains.Glass.WHOLE);
        frozen = -1;
        for (int i = 0; i < shutFor.length; i++) shutFor[i] = Math.max(shutFor[i], PATIENCE);
    }

    private static void glaze(ServerLevel level, BlockPos pos, Mains.Glass was, Mains.Glass is) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof Mains.Length && state.getValue(Mains.Length.GLASS) == was) level.setBlock(pos, state.setValue(Mains.Length.GLASS, is), Block.UPDATE_ALL);
    }

    private void smash(ServerLevel level, BlockPos pos, boolean ice) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Mains.Length) || state.getValue(Mains.Length.GLASS) == Mains.Glass.BROKEN) return;
        level.setBlock(pos, state.setValue(Mains.Length.GLASS, Mains.Glass.BROKEN), Block.UPDATE_ALL);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, (ice ? Blocks.PACKED_ICE : Blocks.GLASS).defaultBlockState()), pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 22, .35, .35, .35, .12);
    }

    /** How much of him is in a stretch. */
    private int overlap(int stretch) {
        int n = 0;
        for (int i = (run.gates[stretch] + 1) % run.length(); i != run.gateAfter(stretch); i = (i + 1) % run.length()) if (in(i)) n++;
        return n;
    }

    /** Something has struck the glass while it is frozen through. */
    public static void crack(ServerLevel level, BlockPos pos, @Nullable Player by, float amount) {
        LongMan m = by(level, pos);
        if (m != null && m.frozen >= 0 && m.frozenAge > 8 && m.run.within(m.frozen).contains(pos)) m.shatter(level);
    }

    /** That much of him is gone. */
    public void shatter(ServerLevel level) {
        int stretch = frozen, lost = overlap(stretch);
        List<BlockPos> cells = run.within(stretch);
        for (int i = 0; i < cells.size(); i++) {
            BlockPos c = cells.get(i);
            boolean his = in((run.gates[stretch] + 1 + i) % run.length());
            smash(level, c, true);
            if (his && i % 2 == 0) Blood.burst(level, Vec3.atCenterOf(c), new Vec3(random.nextGaussian() * .5, .3, random.nextGaussian() * .5), 16, Blood.Kind.RED);
        }
        Vec3 mid = Vec3.atCenterOf(cells.get(cells.size() / 2));
        sound(mid, ModSounds.LONGMAN_SHATTER.get(), 4, 1);
        frozen = -1;
        for (int g : new int[] {run.gates[stretch], run.gateAfter(stretch)}) Mains.Sluice.set(level, run.cells.get(g), false);
        if (lost < 5) return;
        length = Math.max(LEFT, length - lost);
        breaks = length < 14 ? BREAKS : Math.min(BREAKS, breaks + 1);
        float left = getMaxHealth() * (1 - (1 - LAST) / BREAKS * breaks);
        if (getHealth() > left) setHealth(left);
        enter(State.THRASH);
        sound(position(), ModSounds.LONGMAN_HURT.get(), 4, 0.85f);
        reachIn = 50;
        Halcyon.LOGGER.info("CHECK longman broken {}: {} gone, {} left, health {}", breaks, lost, length, getHealth());
    }

    /** For the command: shuts him in and lets it in. */
    public boolean drown(Player by) {
        if (run == null || loose()) return false;
        int best = -1;
        double least = 1e9;
        for (int i = 0; i < run.gates.length; i++) if (overlap(i) >= 5) for (BlockPos c : run.within(i)) if (c.distToCenterSqr(by.position()) < least && glazed(level(), c, by.getEyePosition())) {
            least = c.distToCenterSqr(by.position());
            best = i;
        }
        if (best < 0) best = fullest();
        for (int g : new int[] {run.gates[best], run.gateAfter(best)}) Mains.Sluice.set((ServerLevel) level(), run.cells.get(g), true);
        List<BlockPos> cells = run.within(best);
        flood((ServerLevel) level(), cells.get(cells.size() / 2), by);
        return true;
    }

    /** For the command: as if somebody had done everything right. */
    public boolean snap() {
        if (run == null || loose()) return false;
        frozen = fullest();
        shatter((ServerLevel) level());
        return true;
    }

    /** Whole glass that can be shot at from there. */
    private static boolean glazed(Level level, BlockPos c, Vec3 from) {
        BlockState state = level.getBlockState(c);
        return state.getBlock() instanceof Mains.Length && state.getValue(Mains.Length.GLASS) != Mains.Glass.BROKEN
                && c.equals(level.clip(new net.minecraft.world.level.ClipContext(from, Vec3.atCenterOf(c), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getBlockPos());
    }

    private int fullest() {
        int best = -1;
        for (int i = 0; i < run.gates.length; i++) if ((best < 0 || overlap(i) > overlap(best)) && run.within(i).stream().anyMatch(c -> level().getBlockState(c).getBlock() instanceof Mains.Length && level().getBlockState(c).getValue(Mains.Length.GLASS) != Mains.Glass.BROKEN)) best = i;
        return Math.max(0, best);
    }

    /** The nearest of him that can be seen: an arm, or what is behind the nearest glass. */
    @Override
    public Vec3 aimed(Vec3 from) {
        Vec3 best = position().add(0, 0.45, 0);
        if (loose() || run == null) return best;
        double least = 1e9;
        if (frozen >= 0) { // what there is to shoot at now
            for (BlockPos c : run.within(frozen)) {
                Vec3 at = Vec3.atCenterOf(c);
                if (at.distanceTo(from) < least && glazed(level(), c, from)) least = (best = at).distanceTo(from);
            }
            return best;
        }
        for (double x = 0; x < length; x += 1) {
            Vec3 at = run.at(s - x);
            if (at.distanceTo(from) < least && level().getBlockState(BlockPos.containing(at)).getBlock() instanceof Mains.Length) least = (best = at).distanceTo(from);
        }
        for (Arm a : arms) if (a.kind != 0) best = a.tip;
        return best;
    }

    @Override
    public String about() {
        StringBuilder all = new StringBuilder(String.format("head %.1f long %.1f run %d trail %b breaks %d arms", s, length, run == null ? -1 : run.length(), trail != null, breaks));
        for (Arm a : arms) all.append(String.format(" [%d phase %d cell %d age %d]", a.kind, a.phase, a.cell, a.age));
        return all.toString();
    }

    // ---- when there is hardly any of him left

    private void comeOut(ServerLevel level) {
        BlockPos at = run.cells.get(run.cell(s));
        BlockState state = level.getBlockState(at);
        if (!(state.getBlock() instanceof Mains.Length) || state.getValue(Mains.Length.GLASS) != Mains.Glass.BROKEN) {
            if (stateTicks < 700) return; // he looks for a way out
        }
        for (Direction d : Direction.Plane.HORIZONTAL) for (int far = 3; far >= 2; far--) {
            BlockPos.MutableBlockPos down = at.relative(d, far).mutable();
            for (int i = 0; i < 9 && level.getBlockState(down.below()).getCollisionShape(level, down.below()).isEmpty(); i++) down.move(Direction.DOWN);
            Vec3 spot = Vec3.atBottomCenterOf(down);
            if (level.getBlockState(down.below()).isAir() || !level.noCollision(this, getBoundingBox().move(spot.subtract(position()))) || company().isEmpty() || !clear(run.at(s).add(Vec3.atLowerCornerOf(d.getNormal())), spot.add(0, .5, 0))) continue;
            boolean between = false;
            for (int k = 1; k <= far; k++) between |= !level.getBlockState(at.relative(d, k)).getCollisionShape(level, at.relative(d, k)).isEmpty();
            if (between) continue;
            for (Arm a : arms) a.kind = 0;
            release();
            from = position();
            to = spot;
            length = LEFT;
            enter(State.EMERGE);
            sound(position(), ModSounds.LONGMAN_WAKE.get(), 4, 1.15f);
            Halcyon.LOGGER.info("CHECK longman out at {}", down);
            return;
        }
    }

    private void hunt(ServerLevel level) {
        LivingEntity target = prey(getTarget()) && getTarget().level() == level && getTarget().distanceTo(this) < 48 ? getTarget() : null;
        if (tickCount % 20 == 0 || target == null) {
            List<ServerPlayer> all = about(40, target != null);
            ServerPlayer near = null;
            for (ServerPlayer p : all) if (near == null || p.distanceToSqr(this) < near.distanceToSqr(this)) near = p;
            if (near != null) setTarget(target = near);
        }
        if (lungeIn > 0) lungeIn--;
        int t = stateTicks;
        switch (state()) {
            case EMERGE -> {
                float u = Math.min(1, t / 26f);
                setPos(Mth.lerp(Math.min(1, u * 1.6), from.x, to.x), Mth.lerp(Math.max(0, u * 1.7 - 0.7), from.y, to.y), Mth.lerp(Math.min(1, u * 1.6), from.z, to.z));
                if (u < 1) face(to.subtract(from));
                if (t > 40) enter(State.CRAWL);
            }
            case CRAWL -> {
                if (tickCount % 38 == 0) sound(position(), ModSounds.LONGMAN_BREATHE.get(), 1.5f, 1.1f);
                if (target == null) {
                    getNavigation().stop();
                    return;
                }
                if (tickCount % 7 == 0) getNavigation().moveTo(target, 1);
                getLookControl().setLookAt(target, 30, 30);
                double d = target.distanceTo(this);
                if (lungeIn == 0 && d < 5.2 && onGround() && sees(target)) {
                    getNavigation().stop();
                    enter(State.LUNGE);
                    sound(position(), ModSounds.LONGMAN_LUNGE.get(), 2.4f, 1);
                }
            }
            case LUNGE -> {
                if (target != null && t < REAR) face(target.position().subtract(position()));
                if (t == REAR && target != null) {
                    Vec3 d = com.halcyon.hunt.Pursuit.ahead(target, 5).subtract(position());
                    setDeltaMovement(d.multiply(1, 0, 1).normalize().scale(Mth.clamp(d.horizontalDistance() * 0.22, 0.6, 1.15)).add(0, 0.30 + Mth.clamp(d.y, 0, 2) * 0.12, 0));
                }
                if (t > REAR && t < REAR + 14) for (ServerPlayer p : about(4, false)) if (p.getBoundingBox().intersects(getBoundingBox().inflate(0.35)) && loose(p)) {
                    boolean hit = wound(p, 5);
                    lungeIn = 50 + random.nextInt(20);
                    setDeltaMovement(Vec3.ZERO);
                    if (hit && p.isAlive()) {
                        enter(State.MAUL);
                        seize(p, "long_man");
                    } else enter(State.CRAWL);
                    return;
                }
                if (t >= REAR + 14 || t > REAR + 3 && onGround()) {
                    lungeIn = 60 + random.nextInt(30);
                    enter(State.STUN);
                }
            }
            case MAUL -> {
                ServerPlayer p = held;
                if (p != null) face(p.position().subtract(position()));
                int how = struggle(58);
                if (how == 0) return;
                enter(how > 0 ? State.STUN : State.CRAWL);
                if (p == null) return;
                Vec3 out = p.position().subtract(position()).multiply(1, 0, 1).normalize();
                if (how > 0) fling(p, out.scale(0.6).add(0, 0.25, 0));
                else maul(p, out.scale(0.9).add(0, 0.4, 0));
            }
            case STUN -> {
                if (t > 28) enter(State.CRAWL);
            }
            default -> {}
        }
    }

    private void face(Vec3 d) {
        setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, 24));
        yBodyRot = yHeadRot = getYRot();
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    public float shot(Vec3 from, Vec3 dir) {
        hitCell = -1;
        Mains.Line line = line();
        if (line == null) return 1;
        double[] p = new double[9];
        double head = headAt(1), best = 1e9, at = 0;
        for (double x = 0; x < length; x += 0.3) {
            line.at(head - x, p);
            Vec3 o = new Vec3(p[0], p[1], p[2]).subtract(from);
            double t = o.dot(dir), off = o.lengthSqr() - t * t, r = x < 1.2 ? 0.2 : 0.17;
            if (t < -0.5 || off > r || t - Math.sqrt(r - off) >= best) continue;
            best = t - Math.sqrt(r - off);
            at = x;
        }
        for (Arm a : arms) if (a.kind != 0) { // an arm in front of him is hit first
            Vec3 o = a.tip.subtract(from);
            double t = o.dot(dir);
            if (t > 0 && t < best && o.lengthSqr() - t * t < 0.5) {
                Blood.aim(this, a.tip, from, dir, 1);
                return 1;
            }
        }
        boolean face = at < 1.3;
        Vec3 where = best > 1e8 ? position().add(0, 0.4, 0) : line.at(head - at);
        if (trail != null) {
            Blood.aim(this, where, from, dir, face ? 1.2f : 0.7f);
            return face ? state() == State.STUN ? 1.6f : 1.2f : 0.6f;
        }
        hitCell = run.cell(head - at);
        BlockState state = level().getBlockState(run.cells.get(hitCell));
        boolean open = state.getBlock() instanceof Mains.Length && state.getValue(Mains.Length.GLASS) == Mains.Glass.BROKEN;
        Blood.aim(this, where, from, dir, open ? 0.8f : 0.1f);
        return open ? face ? 1.2f : 0.7f : state.getBlock() instanceof Mains.Length ? 0.15f : 0.02f;
    }

    @Override
    boolean struck(int part, DamageSource source, float amount) {
        if (part < BODY) return hurt(source, amount);
        Arm a = arms[part - BODY];
        if (level().isClientSide || a.kind == 0 || a.phase == BACK || harmless(source)) return false;
        a.hurt += amount;
        Blood.hit(this, a.tip, source.getEntity() == null ? new Vec3(0, 1, 0) : a.tip.subtract(source.getEntity().getEyePosition()).normalize(), amount, Blood.Style.SHOT);
        if (a.hurt < 26 + 6 * breaks) return true;
        if (a.phase == HOLD) release();
        if (a.kind == 2) for (int i = 0; i < run.gates.length; i++) if (run.gates[i] == a.cell) shutFor[i] = PATIENCE / 2;
        back(a);
        sound(a.tip, ModSounds.LONGMAN_HURT.get(), 1.6f, 1.25f);
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level() instanceof ServerLevel level && !loose() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (harmless(source)) return false;
            if (frozen >= 0 && frozenAge > 8) {
                if (bullet(source) && hitCell >= 0 && run.within(frozen).contains(run.cells.get(hitCell)) || !bullet(source) && source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
                    shatter(level);
                    return true;
                }
            }
            if (!bullet(source)) amount *= 0.15f;
            amount = Math.min(amount, getHealth() - getMaxHealth() * LAST); // the rest of it is in his head
            if (amount <= 0) return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected void provoked(Player by) {
        super.provoked(by);
        if (state() == State.LURK) wake(by);
    }

    /** Which length of the main he looks out of, while he does. */
    @Nullable private Integer spot;

    /** He goes past where they can see him, for the first time. */
    private boolean comes(ServerPlayer p) {
        ServerLevel level = (ServerLevel) level();
        Vec3 eye = p.getEyePosition();
        double least = 1e9;
        int cell = -1;
        Direction out = Direction.NORTH;
        for (int i = 0; i < run.length(); i++) {
            BlockPos c = run.cells.get(i);
            BlockState b = level.getBlockState(c);
            if (!(b.getBlock() instanceof Mains.Length) || b.getValue(Mains.Length.GLASS) == Mains.Glass.BROKEN || b.getValue(Mains.Length.AXIS).isVertical() || c.getY() + 0.5 < eye.y - 1.6 || c.getY() + 0.5 > eye.y + 3) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (d.getAxis() == b.getValue(Mains.Length.AXIS)) continue;
                Vec3 mid = Vec3.atCenterOf(c), before = mid.add(Vec3.atLowerCornerOf(d.getNormal()).scale(3.2));
                double far = before.distanceTo(eye) + 2 * Math.abs(mid.y - eye.y);
                if (far < least && clear(mid.add(Vec3.atLowerCornerOf(d.getNormal()).scale(0.6)), before) && clear(before, eye)) {
                    least = far;
                    cell = i;
                    out = d;
                }
            }
        }
        if (cell < 0 || !Showing.intro(Showing.Kind.LONGMAN_WAKES, this, Vec3.atCenterOf(run.cells.get(cell)).subtract(0, 1.6, 0), out.toYRot())) return false;
        spot = cell;
        shown = true;
        return true;
    }

    @Override
    public void put(Vec3 base, float yaw) {
        if (trail == null) return;
        Trail old = trail, now = new Trail();
        double[] p = new double[9];
        Vec3 way = Vec3.directionFromRotation(0, yaw), end = base.add(0, 0.36, 0);
        for (double x = Math.min(24, old.head); x > 1.6; x -= 0.3) {
            old.at(old.head - x, p);
            now.add(new Vec3(p[0], p[1], p[2]));
        }
        Vec3 from = now.at.isEmpty() ? end.subtract(way.scale(1.6)) : now.at.get(now.at.size() - 1), one = from.add(new Vec3(p[3], 0, p[5]).scale(0.5)), two = end.subtract(way.scale(1.1));
        for (int i = 1; i <= 10; i++) {
            double u = i / 10.0, q = 1 - u;
            now.add(from.scale(q * q * q).add(one.scale(3 * q * q * u)).add(two.scale(3 * q * u * u)).add(end.scale(u * u * u)));
        }
        trail = now;
    }

    @Override
    public void staged(Showing.Kind kind, int t, @Nullable ServerPlayer lead) {
        ServerLevel level = (ServerLevel) level();
        if (kind == Showing.Kind.LONGMAN_WAKES) {
            if (spot == null || run == null) return;
            float u = Mth.clamp((t - 6) / (Showing.THERE - 6f), 0, 1);
            s = (float) wrap(spot + 0.6 - 6.5 * (1 - u) * (1 - u));
            if (t < 6 || t >= kind.length) s = (float) wrap(spot + 0.6 - (t < 6 ? 6.5 : 0));
            Vec3 at = Vec3.atCenterOf(run.cells.get(spot));
            if (t == 7) sound(at, ModSounds.LONGMAN_SLIDE.get(), 2.4f, 0.9f);
            if (t == Showing.THERE) sound(at, ModSounds.LONGMAN_BREATHE.get(), 2, 0.9f);
            if (t == Showing.SLAPS) {
                sound(at, ModSounds.LONGMAN_KNOCK.get(), 4, 0.8f);
                sound(at, ModSounds.LONGMAN_CRACK.get(), 1.6f, 1.2f);
            }
            if (t == Showing.SLAPS + 6 || t == kind.length && state() == State.LURK) {
                enter(State.PROWL);
                alone = 0;
                reachIn = 70;
                sound(at, ModSounds.LONGMAN_WAKE.get(), 4, 1);
            }
            if (t == kind.length) spot = null;
            return;
        }
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot()), neck = position().add(ahead.scale(0.35)).add(0, 0.5, 0), up = new Vec3(0, 0.2, 0), floor = position().add(ahead.scale(1.1)).add(0, 0.2, 0);
        if (t == 4) sound(neck, ModSounds.LONGMAN_HURT.get(), 2.4f, 0.85f);
        if (t == Showing.HEAD) sound(neck, ModSounds.GORE_GRAB.get(), 1.8f, 0.9f);
        for (int i = 0; i < 3; i++) if (t == Showing.TUGS[i] - 3) {
            sound(neck, ModSounds.GORE_STRETCH.get(), 2.2f, 1 - 0.14f * i);
            sound(neck, i == 2 ? ModSounds.GORE_TEAR.get() : ModSounds.LONGMAN_HURT.get(), 2, 1.1f);
            if (i > 0) Blood.burst(level, neck.add(0, 0.2, 0.0), up, 10 * i, Blood.Kind.RED);
        }
        if (t == Showing.OFF) {
            sound(neck, ModSounds.ENDING_SNAP.get(), 2.8f, 0.7f);
            sound(neck, ModSounds.GORE_TEAR.get(), 2.6f, 0.8f);
            Blood.burst(level, neck, up.add(ahead.scale(0.35)), 60, Blood.Kind.RED);
            splash(lead, 0.35f);
        }
        if (t > Showing.OFF && t < Showing.OFF + 34 && t % 4 == 0) Blood.burst(level, position().add(0, 0.4, 0), ahead.scale(0.3).add(0, 0.12, 0), 10, Blood.Kind.RED); // his heart does not know yet
        if (t == kind.falls) sound(position(), ModSounds.LONGMAN_DEATH.get(), 4, getVoicePitch());
        if (t == Showing.DROPS + 7) {
            sound(floor, ModSounds.ENDING_THUD.get(), 1.8f, 1);
            sound(floor, ModSounds.ENDING_SQUELCH.get(), 1.4f, 1);
        }
    }

    @Override
    public void die(DamageSource source) {
        boolean first = !dead;
        for (Arm a : arms) a.kind = 0;
        if (!level().isClientSide) for (int i = 0; i < ARMS; i++) entityData.set(ARM.get(i), 0);
        super.die(source);
        if (first && loose() && state() != State.EMERGE) Showing.finish(Showing.Kind.LONGMAN_ENDS, this, source, getDeathSound());
    }

    @Override public boolean onClimbable() { return false; }
    @Override public boolean isInWall() { return false; }
    @Override public boolean isInvisible() { return false; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.LONGMAN_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.LONGMAN_DEATH.get(); }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { if (random.nextInt(3) == 0) playSound(ModSounds.LONGMAN_ARM.get(), 0.6f, 1.3f); }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = getBoundingBox().inflate(12);
        if (run != null && trail == null) for (BlockPos c : run.cells) box = box.minmax(new AABB(c));
        return box;
    }
}
