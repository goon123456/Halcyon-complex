package com.halcyon.client;

import com.halcyon.entity.Surgery;
import com.halcyon.network.SurgeryPayload;
import com.halcyon.network.SurgeryPayload.Act;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The hand that cuts the eggs out of somebody: open them along the line, lift all five out to the dish without touching the arteries or the
 * sides, and staple them shut, before there is no blood left. It is all on the body itself: the tool is wherever they look, and nothing says
 * what to do but the line on the skin. On one's own chest the hand shakes and is slow, and nothing is sharp to look at.
 * Places are in the units of the pictures from art/surgery/surgery.py: 0, 0 in the middle, +x to the feet, +y to their left, and SIZE blocks each.
 */
final class Operating {
    static final float SIZE = 0.25f, MIDDLE = 0.21f, SKIN = 0.134f;
    static final float A0 = -0.86f, A1 = 0.86f, EGG = 0.115f, VESSEL = 0.07f, DISH = 1.22f;
    static final float[][] EGGS = {{-0.66f, 0}, {-0.40f, 0.19f}, {-0.36f, -0.24f}, {0.10f, -0.24f}, {0.14f, 0.24f}}, VESSELS = {{-0.13f, -0.03f}, {0.46f, 0.05f}};
    static final float[] MARKS = {-0.68f, -0.34f, 0, 0.34f, 0.68f};

    /** Where a piece of a boss is to go, and how near to it is near enough. */
    static final float PLACE = -0.42f, NEAR = 0.13f;

    /** The arm's own cords as they hang out of it, and what there is in the spine to tie them to. */
    static final float[][] LOOSE = {{-0.20f, 0.25f}, {-0.13f, 0.10f}, {-0.13f, -0.09f}, {-0.20f, -0.23f}}, NERVES = {{0.12f, 0.21f}, {0.19f, -0.19f}, {0.42f, 0.17f}, {0.49f, -0.15f}};
    static final float TIED = 0.095f;

    /** How long what is held may drag along something live, and how far into it, before it goes wrong. */
    private float rubbed;

    /** For checks: "right" plays it well, "wrong" does not, and "off" leaves it to whoever plays. */
    static String auto = "off";

    final Surgery on;
    final boolean alone;
    /** Which side of the table they are on: 1 is the left hand of whoever lies there. */
    final int side;
    private final RandomSource random = RandomSource.create();
    /** Where the point of the tool is, where the hand wants it, and how fast it goes. */
    float x, y, toX, toY;
    private float vx, vy;
    boolean down;
    private boolean must;
    /** From where to where it is open, along the line. */
    private float lo, hi;
    /** The blade is in the line, and not only on them. */
    private boolean biting;
    /** What the blade has done beside the line: x, y, and the same of the point before, or NaN. Only skin. */
    final java.util.ArrayDeque<float[]> scratches = new java.util.ArrayDeque<>();
    private float stung = 9;
    /** How much of it is cut, and which egg is held or on its way. */
    float cut, jolt, clock, slipped = 9;
    int holding = -1, gone = -1;
    private float jerkX, jerkY, jerkFor = 2, waited;
    private int leg;
    /** Which artery the clamp is on, and for how long it has been held there. */
    int pinching = -1;
    float pinched;
    static final float PINCH = 0.7f;
    private float told = -9;

    Operating(Surgery on, boolean alone, int side) {
        this.on = on;
        this.alone = alone;
        this.side = side;
        cut = on.cut();
        lo = Mth.lerp(on.from(), A0, A1);
        hi = lo + cut * (A1 - A0);
        x = toX = cut > 0 ? hi : 0;
        y = toY = path(x) - 0.2f * side;
    }

    private void tell(Act act, float value) {
        PacketDistributor.sendToServer(new SurgeryPayload(on.getId(), act, value));
    }

    void tick() {
        if (on.ruled() != Surgery.FREE && on.cut() > cut) { // it opens without them
            cut = on.cut();
            lo = Mth.lerp(on.from(), A0, A1);
            hi = lo + cut * (A1 - A0);
        }
        if (Minecraft.getInstance().player.tickCount % 3 != 0 || cut <= on.cut() + 0.001f) return;
        if (cut < 1 && (on.cut() <= 0 || from() < on.from() - 0.001f)) tell(Act.NICK, from());
        tell(Act.CUT, cut);
    }

    /** Where it begins, 0 to 1. */
    float from() { return cut >= 1 ? 0 : Mth.clamp((lo - A0) / (A1 - A0), 0, 1); }

    static float path(float x) {
        return 0.07f * Mth.sin(2.3f * x + 0.4f);
    }

    /** Half as wide as the wound is here, and where the middle of it is. The way out to the dish is part of it. */
    static float wide(float x) {
        float w = Math.abs(x) < 0.95f ? 0.40f * Mth.sqrt(1 - Mth.square(x / 0.95f)) : 0;
        return x > 0.55f ? Math.max(w, 0.135f) : w;
    }

    /** What the hand has to go through with something in the tweezers. Beside the way to the dish is only skin. */
    private float room(float x) { return x > 0.55f ? Math.max(wide(x), alone ? 0.20f : 0.27f) : wide(x); }

    static float middle(float x) {
        float k = Mth.clamp((x - 0.6f) / 0.3f, 0, 1);
        return Mth.lerp(k, path(x), 0.04f * Mth.sin(3 * x));
    }

    boolean cutting() { return cut < 1; }
    boolean stapling() { return on.ready(); }

    /** The artery that is under the tool and still runs, or -1. */
    private int running() {
        if (on.wound()) for (int i = 0; i < VESSELS.length; i++) if (!on.clamped(i) && Mth.square(x - VESSELS[i][0]) + Mth.square(y - VESSELS[i][1]) < Mth.square(VESSEL * 1.25f)) return i;
        return -1;
    }
    /** Not eggs: one thing, that comes out of the dish and goes in, or the other way. */
    boolean one() { return on.part() != com.halcyon.graft.Graft.NONE; }

    /** It is about the cords now. */
    boolean tying() { return on.behind() && !stapling() && (on.putsIn() ? on.out(0) : !(on.out(1) && on.out(2) && on.out(3) && on.out(4))); }

    /** Which nerve each of the cords belongs to. Not the same two times, and the same for whoever looks on. */
    static int[] match(Surgery s) {
        int[] to = {0, 1, 2, 3};
        java.util.Random r = new java.util.Random(s.getId() * 7919L + 13);
        for (int i = 3; i > 0; i--) {
            int j = r.nextInt(i + 1), k = to[i];
            to[i] = to[j];
            to[j] = k;
        }
        return to;
    }

    /** They all have their own beat: as many as this, and then a rest. What belongs together beats together. */
    static float beat(int cord, float t) {
        float u = t % 52;
        for (int i = 0; i <= cord; i++) if (u > i * 8 && u < i * 8 + 7) return Mth.sin((u - i * 8) / 7 * Mth.PI);
        return 0;
    }

    /** A place in there, for as far as it is held apart. */
    static boolean near(float x, float y, float[] at, float by) {
        return Mth.square(x - at[0]) + Mth.square(y - at[1]) < by * by;
    }

    /** Where the only thing there is lies. */
    float[] lies(int i) { return !one() ? EGGS[i] : on.putsIn() ? new float[] {1.44f, 0} : new float[] {PLACE, middle(PLACE)}; }
    int many() { return one() ? 1 : EGGS.length; }

    void press(boolean now) {
        if (now == down) return;
        down = now;
        if (!now) {
            must = biting = false;
            if (holding > 0 && on.behind()) for (int i = 0; i < NERVES.length; i++) if (near(x, y, NERVES[i], alone ? TIED : TIED * 1.3f)) {
                if (i == match(on)[holding - 1]) {
                    tell(Act.EGG, gone = holding);
                    told = clock;
                    jolt = 0.3f;
                } else slip();
                break;
            }
            if (holding == 0 && one() && (on.putsIn() ? x < 0.55f && room(x) > Math.abs(y - middle(x)) : x > DISH - 0.2f)) { // let go of in there, it finds its place
                tell(Act.EGG, gone = holding);
                jolt = 0.3f;
            }
            holding = -1; // back in
            pinching = -1;
            return;
        }
        if (cutting() || on.clientOpen < 0.9f && !stapling()) return;
        if (tying()) {
            if (clock - told < 0.5f) return;
            for (int i = 0; i < NERVES.length; i++) if (!on.out(i + 1) && i + 1 != gone && near(x, y, on.putsIn() ? LOOSE[i] : NERVES[match(on)[i]], alone ? 0.09f : 0.11f)) {
                if (on.putsIn()) holding = i + 1;
                else if (beat(i, on.tickCount) > 0.2f) slip(); // there was something in it
                else {
                    tell(Act.EGG, i + 1);
                    told = clock;
                    jolt = 0.3f;
                }
                return;
            }
            return;
        }
        if (!stapling()) {
            pinching = running();
            pinched = 0;
            if (pinching >= 0) return;
            float best = (alone ? 0.115f : 0.14f) + (one() ? 0.06f : 0);
            for (int i = 0; i < many(); i++) {
                float d = Mth.sqrt(Mth.square(x - lies(i)[0]) + Mth.square(y - lies(i)[1]));
                if (on.out(i) || i == gone || d > best) continue;
                best = d;
                holding = i;
                rubbed = 0;
            }
            if (holding < 0 && !on.behind()) for (float[] v : VESSELS) if (Mth.square(x - v[0]) + Mth.square(y - v[1]) < VESSEL * VESSEL) slip();
            return;
        }
        if (on.clientOpen > 0.4f) return;
        for (int i = 0; i < MARKS.length; i++) if (!on.closed(i) && Mth.square(x - MARKS[i]) + Mth.square(y - path(MARKS[i])) < Mth.square(alone ? 0.075f : 0.095f)) {
            tell(Act.STAPLE, i);
            jolt = 0.4f;
            return;
        }
        slip();
    }

    private void slip() {
        if (slipped < 0.7f) return;
        slipped = 0;
        jolt = 1;
        must = true;
        biting = false;
        holding = -1;
        pinching = -1;
        if (cut > 0) tell(Act.SLIP, 0);
    }

    /** dt in seconds. toX and toY are where they look. */
    void frame(float dt) {
        clock += dt;
        slipped += dt;
        stung += dt;
        jolt = Math.max(0, jolt - dt * 3);
        for (float left = dt; left > 0; left -= 0.01f) {
            if (!auto.equals("off")) steer(Math.min(left, 0.01f));
            move(Math.min(left, 0.01f));
        }
    }

    private void move(float dt) {
        if (alone) { // it comes after them, and it shakes, and now and then all of them does
            jerkFor -= dt;
            if (jerkFor < 0) {
                jerkFor = 2.2f + 2.6f * random.nextFloat();
                float jerk = 0.1f * (1 - com.halcyon.infection.Numb.of(net.minecraft.client.Minecraft.getInstance().player));
                jerkX = jerk * (random.nextFloat() - 0.5f);
                jerkY = jerk * (random.nextFloat() - 0.5f);
            }
            jerkX *= (float) Math.exp(-dt * 4);
            jerkY *= (float) Math.exp(-dt * 4);
            float numb = com.halcyon.infection.Numb.of(net.minecraft.client.Minecraft.getInstance().player), weak = (1 + 0.8f * (1 - on.vitals())) * (1 - 0.75f * numb), t = clock;
            float shakeX = 0.013f * weak * (Mth.sin(t * 11.3f) + 0.6f * Mth.sin(t * 17.9f + 1)) + jerkX, shakeY = 0.013f * weak * (Mth.sin(t * 12.7f + 2) + 0.6f * Mth.sin(t * 19.1f)) + jerkY;
            vx += ((toX + shakeX - x) * 70 - vx * 13) * dt;
            vy += ((toY + shakeY - y) * 70 - vy * 13) * dt;
            x += vx * dt;
            y += vy * dt;
        } else {
            float k = 1 - (float) Math.exp(-dt * 26);
            x += (toX - x) * k;
            y += (toY - y) * k;
        }
        x = Mth.clamp(x, -1.7f, 1.7f);
        y = Mth.clamp(y, -1, 1);
        if (!down || must) return;
        if (cutting()) {
            slice(dt);
        } else if (pinching >= 0) { // it has to be held still
            if (running() != pinching) slip();
            else if ((pinched += dt) > PINCH) {
                tell(Act.CLAMP, pinching);
                pinching = -1;
                must = true;
                jolt = 0.3f;
            }
        } else if (holding > 0 && on.behind()) {
            if (wide(x) - Math.abs(y - middle(x)) < 0.02f) slip();
        } else if (holding >= 0) {
            if (one() && on.putsIn() ? Mth.square(x - PLACE) + Mth.square(y - middle(PLACE)) < NEAR * NEAR : x > DISH) {
                tell(Act.EGG, holding);
                gone = holding;
                holding = -1;
                must = true;
                return;
            }
            float into = x < DISH - 0.1f ? (alone ? 0.075f : 0.06f) - room(x) + Math.abs(y - middle(x)) : 0;
            if (!on.behind()) for (float[] v : VESSELS) into = Math.max(into, VESSEL + EGG * 0.56f - Mth.sqrt(Mth.square(x - v[0]) + Mth.square(y - v[1])));
            rub(into, dt);
        }
    }

    /** The first touch makes them twitch. Whoever stays on it, or goes on into it, tears something. */
    private void rub(float into, float dt) {
        if (into <= 0) {
            rubbed = Math.max(0, rubbed - dt);
            return;
        }
        if (rubbed <= 0) {
            jolt = Math.max(jolt, 0.5f);
            net.minecraft.world.phys.Vec3 at = on.belly();
            on.level().playLocalSound(at.x, at.y, at.z, com.halcyon.registry.ModSounds.SURGERY_PULL.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.5f, false);
        }
        rubbed += dt;
        if (rubbed > (alone ? 0.2f : 0.4f) || into > (alone ? 0.07f : 0.12f)) slip();
    }

    /** It opens from wherever the blade goes in, both ways, as fast as skin lets it. Beside the line it only scratches, until they are open: then it tears. */
    private void slice(float dt) {
        float on = Mth.clamp(x, A0, A1), off = Math.abs(y - path(on)), past = Math.abs(x - on);
        if (!biting) {
            boolean begun = cut > 0;
            if (off > (begun ? 0.13f : 0.15f) || past > 0.3f || begun && (on < lo - 0.3f || on > hi + 0.3f)) {
                scratch();
                return;
            }
            if (!begun) lo = hi = on;
            biting = true;
        }
        if (off > (cut < 0.2f ? 0.15f : alone ? 0.125f : 0.11f) || on > hi + 0.45f || on < lo - 0.45f) {
            slip();
            return;
        }
        float most = (alone ? 1.3f : 1.7f) * dt;
        if (on > hi) hi = Math.min(on, hi + most);
        else if (on < lo) lo = Math.max(on, lo - most);
        cut = Mth.clamp((hi - lo) / (A1 - A0), 0.01f, 1);
        if (cut > 0.985f) cut = 1;
    }

    /** A thin red line where they went wrong, and it stings. */
    private void scratch() {
        float[] last = scratches.peekLast();
        boolean goes = last != null && stung < 0.1f;
        if (!goes || Mth.square(x - last[0]) + Mth.square(y - last[1]) > 0.0004f) {
            scratches.add(new float[] {x, y, goes ? last[0] : Float.NaN, goes ? last[1] : 0});
            if (scratches.size() > 400) scratches.removeFirst();
        }
        if (!goes) {
            jolt = Math.max(jolt, 0.45f);
            net.minecraft.world.phys.Vec3 at = this.on.belly();
            this.on.level().playLocalSound(at.x, at.y, at.z, com.halcyon.registry.ModSounds.SURGERY_CUT.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.55f, 1.45f, false);
        }
        stung = 0;
    }

    // ------------------------------------------------------------------ for checks

    /** Plays it by itself, through the same hand. */
    private void steer(float dt) {
        boolean wrong = auto.equals("wrong");
        waited += dt;
        if (must) {
            press(false);
            leg = 0;
            return;
        }
        if (cutting()) {
            float front = cut > 0 ? hi : A0;
            if (!down) {
                toX = front;
                toY = path(front);
                if (Mth.square(x - toX) + Mth.square(y - toY) < 0.0006f && slipped > 0.8f) press(true);
            } else {
                toX = Math.min(A1 + 0.02f, x + (alone ? 0.07f : 0.05f));
                toY = path(toX) + (wrong && cut > 0.3f ? 0.3f : 0);
            }
            return;
        }
        if (tying()) {
            if (on.clientOpen < 0.95f) return;
            int[] to = match(on);
            for (int i = 0; i < 4; i++) if (!on.out(i + 1) && i + 1 != gone) {
                float[] at = NERVES[to[wrong ? (i + 1) % 4 : i]];
                if (holding < 0 && on.putsIn()) at = LOOSE[i];
                float dx = at[0] - x, dy = at[1] - y, l = Mth.sqrt(dx * dx + dy * dy), step = Math.min(l, alone ? 0.09f : 0.05f);
                toX = x + dx / Math.max(l, 0.001f) * step;
                toY = y + dy / Math.max(l, 0.001f) * step;
                if (l > 0.035f || slipped < 0.8f || clock - told < 0.6f) return;
                if (on.putsIn()) press(holding < 0);
                else if (down) press(false);
                else if (wrong ? beat(i, on.tickCount) > 0.5f : on.tickCount % 52 > 38) press(true);
                return;
            }
            return;
        }
        if (!stapling()) {
            if (on.clientOpen < 0.95f) return;
            for (int i = 0; on.wound() && holding < 0 && i < VESSELS.length; i++) if (!on.clamped(i)) {
                toX = VESSELS[i][0] + (wrong && pinched > 0.3f ? 0.3f : 0);
                toY = VESSELS[i][1];
                if (!down && Mth.square(x - toX) + Mth.square(y - toY) < 0.002f && slipped > 0.8f) press(true);
                return;
            }
            if (holding < 0) {
                if (down) press(false);
                leg = 0;
                for (int i = 0; i < many(); i++) if (!on.out(i) && i != gone) {
                    toX = lies(i)[0];
                    toY = lies(i)[1];
                    if (Mth.square(x - toX) + Mth.square(y - toY) < 0.004f && slipped > 0.8f) press(true);
                    return;
                }
                return;
            }
            boolean low = !one() && EGGS[holding][1] < -0.1f; // above the first artery or below it, and below the second
            float[][] way = {{low ? -0.10f : -0.13f, low ? -0.23f : 0.245f}, {0.20f, low ? -0.16f : 0.02f}, {0.44f, -0.155f}, {0.60f, -0.06f}, {0.70f, 0.035f}, {0.95f, 0.012f}, {1.35f, -0.03f}};
            if (one() && on.putsIn()) way = new float[][] {{1.15f, 0}, {0.95f, 0.012f}, {0.70f, 0.035f}, {0.60f, -0.06f}, {0.44f, -0.155f}, {0.20f, 0.02f}, {0, 0.20f}, {-0.13f, 0.245f}, {-0.30f, 0.12f}, {PLACE, middle(PLACE)}};
            if (wrong) way = new float[][] {{0.46f, 0.05f}};
            while (leg < way.length - 1 && ((one() && on.putsIn() ? way[leg][0] > x + 0.02f : way[leg][0] < x - 0.02f) || Mth.square(x - way[leg][0]) + Mth.square(y - way[leg][1]) < 0.0012f)) leg++;
            float dx = way[leg][0] - x, dy = way[leg][1] - y, l = Mth.sqrt(dx * dx + dy * dy), step = Math.min(l, alone ? 0.10f : 0.07f);
            toX = x + dx / Math.max(l, 0.001f) * step;
            toY = y + dy / Math.max(l, 0.001f) * step;
            return;
        }
        if (down) press(false);
        for (int i = 0; i < MARKS.length; i++) if (!on.closed(i)) {
            toX = MARKS[i];
            toY = path(MARKS[i]) + (wrong ? 0.2f : 0);
            if (Mth.square(x - toX) + Mth.square(y - toY) < 0.0016f && waited > 0.45f) {
                waited = 0;
                press(true);
            }
            return;
        }
    }
}
