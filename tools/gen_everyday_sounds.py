"""Footsteps, doors, lockers and other everyday sounds, cut from public domain (CC0) recordings.
usage: gen_everyday_sounds.py SOURCES OUT [name starts, comma separated]
SOURCES holds one folder per page of opengameart.org/content/..., unpacked; tools/everyday_sounds.md lists them."""
import subprocess, sys, os, glob
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve

SRC, OUT = sys.argv[1], sys.argv[2]
ONLY = tuple(sys.argv[3].split(",")) if len(sys.argv) > 3 else ("",)
R = 44100
rng = np.random.default_rng(7)
FILES = {os.path.splitext(os.path.basename(f))[0]: f for f in sorted(glob.glob(SRC + "/**/*", recursive=True), key=lambda f: f.endswith("flac")) if f.lower().endswith((".wav", ".ogg", ".mp3", ".flac"))}
cache = {}


def src(name, p=1.0, g=1.0, a=0.0, b=None, fade=0.03):
    """A recording, cut from a to b seconds, played p times as fast, peak at g."""
    if name not in cache:
        x = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", FILES[name], "-f", "f32le", "-ac", "1", "-ar", str(R), "-"], capture_output=True, check=True).stdout, "f4").astype(float)
        on = np.flatnonzero(abs(x) > abs(x).max() * 0.02)
        cache[name] = x[max(0, on[0] - 60):on[-1] + 400]
    x = cache[name][int(a * R):int(b * R) if b else None].copy()
    x = np.interp(np.arange(0, len(x) - 1, p), np.arange(len(x)), x) if p != 1 else x
    n = min(int(fade * R), len(x) // 2)
    x[-n:] *= np.linspace(1, 0, n) ** 2
    if a: x[:40] *= np.linspace(0, 1, 40)
    return x / abs(x).max() * g


def at(t, x): return np.concatenate([np.zeros(int(t * R)), x])
def mix(*xs):
    y = np.zeros(max(map(len, xs)))
    for x in xs: y[:len(x)] += x
    return y
def lp(x, f, n=2): return sosfilt(butter(n, f, fs=R, output="sos"), x)
def hp(x, f, n=2): return sosfilt(butter(n, f, "high", fs=R, output="sos"), x)
def ease(x, a, b):
    n = len(x); e = np.ones(n); i, o = int(a * R), int(b * R)
    if i: e[:i] = np.linspace(0, 1, i)
    if o: e[-o:] *= np.linspace(1, 0, o)
    return x * e


def die(x, t):
    """Lets it ring for about t seconds after the blow, whatever the recording does."""
    k = int(np.argmax(abs(x) > .5 * abs(x).max())); return x * np.minimum(1, np.exp(-3 * (np.arange(len(x)) - k - .012 * R) / (t * R)))


def room(x, wet, seconds, f=3500, seed=1):
    """A bare concrete corridor answering."""
    r = np.random.default_rng(seed); n = int(seconds * R)
    t = np.arange(n) / R
    h = lp(r.standard_normal(n) * np.exp(-6.9 * t / seconds), f); h[:int(.008 * R)] = 0
    for d in (.011, .017, .026): h[int(d * R)] += 6
    h /= np.sqrt((h ** 2).sum())
    y = fftconvolve(np.concatenate([x, np.zeros(n)]), h)[:len(x) + n]
    return mix(x, y * wet)


def air(seconds, lo, hi):
    x = rng.standard_normal(int(seconds * R)); x = hp(lp(x, hi), lo)
    return x / abs(x).max()


def loop(x, seconds, f):
    """Goes round without a seam: what comes after the end is faded into the beginning."""
    n, m = int(seconds * R), int(f * R); k = np.linspace(0, 1, m)
    y = x[:n].copy(); y[:m] = x[:m] * np.sqrt(k) + x[n:n + m] * np.sqrt(1 - k)
    return y


LOOPS = {"annex_rumble", "annex_outside", "flare_burn", "airdrop_plane", "airdrop_flutter"}
S = {}
def make(name, loud):
    """loud: the loudest 50 ms, in dB below full scale."""
    def f(g): S[name] = (g, loud)
    return f


# ---- footsteps: one boot, the thing it lands on, and a little of the corridor
STONE = [f"Fantozzi-Stone{s}" for s in ("L1", "R1", "L2", "R2", "L3", "R3")]
BOOT = ["03-footstep", "04-footstep", "05-footstep", "03-footstep", "04-footstep", "05-footstep"]
SHEET = ["metal_sheet_06", "metal_sheet_03", "metal_sheet_05", "metal_sheet_06", "metal_sheet_03", "metal_sheet_05"]
CHAIN = ["metal_steps_01", "metal_steps_04", "metal_steps_08", "metal_steps_06", "metal_steps_22", "metal_steps_16"]
SLIME = ["slime1", "slime2", "slime4", "slime7", "slime10"]
WOOD = ["wood_hit_03", "wood_hit_08", "wood_hit_02", "wood_hit_06", "wood_hit_04"]
P = [1.0, .95, 1.05, .98, 1.03, .92]
for i in range(6):
    make(f"step_hard{i + 1}", -19)(lambda i=i: room(mix(lp(src(STONE[i], P[i] * .9), 4200), lp(src(BOOT[i], P[i]), 700) * .8), .16, .45))
    make(f"step_metal{i + 1}", -18.5)(lambda i=i: room(mix(lp(src(STONE[i], P[i] * .85), 3000) * .6, lp(src(BOOT[i], P[i] * .8), 500) * .8, lp(die(src(SHEET[i], .5 * P[i]), .22), 2600) * .5, die(src("metal_slam_01", P[i] * 1.1), .2) * .3), .2, .7))
    make(f"step_grate{i + 1}", -18.5)(lambda i=i: room(mix(lp(src(STONE[i], P[i]), 3500) * .45, lp(src(BOOT[i], P[i]), 600) * .5, src(CHAIN[i], .8 * P[i]) * .55, at(.012, lp(die(src(SHEET[i], .72 * P[i]), .22), 5000) * .45), at(.05 + .008 * i, src(CHAIN[(i + 2) % 6], 1.05 * P[i]) * .16)), .18, .7))
for i in range(5):
    make(f"step_flesh{i + 1}", -19)(lambda i=i: mix(lp(src(SLIME[i], .8 * P[i]), 3800), lp(src(BOOT[i], .7 * P[i]), 350) * .7, at(.05, lp(src(SLIME[(i + 2) % 5], 1.1), 5000) * .3)))
    make(f"step_wood{i + 1}", -19)(lambda i=i: room(mix(lp(src(WOOD[i], .75 * P[i]), 2600), lp(src(BOOT[i], P[i]), 600) * .7, lp(src(STONE[i], P[i]), 3500) * .22), .1, .35))

# ---- lockers, crates and drawers. Opening: catch, then the leaf; closing: the leaf comes home (the lid takes 8 ticks)
make("locker_open", -13)(lambda: room(mix(src("lock_open_01", 1.0, .5, b=.35), at(.2, src("metal_open_01", .85) * .8), at(.3, lp(die(src("metal_sheet_06", .45), .6), 1800) * .5), at(.75, src("rattle1", .9) * .12)), .2, .8))
make("locker_close", -11)(lambda: room(mix(src("squeakyclick2", .8) * .15, at(.38, mix(src("metal_close_01", .85) * .8, src("metal_slam_01", 1.1) * .8, lp(die(src("metal_sheet_03", .5), .6), 2000) * .5)), at(.7, src("lightclunk1", .9) * .25)), .25, .9))
make("crate_open", -13)(lambda: room(mix(src("metal_interaction1", .8) * .5, at(.17, src("metal_interaction2", .75) * .7), at(.36, lp(die(src("metal_sheet_05", .38), .6), 1700) * .6), at(.38, src("metal_swing1", 1.0) * .5)), .18, .7))
make("crate_close", -11)(lambda: room(mix(at(.38, mix(src("metal_slam_01", .75), lp(die(src("metal_sheet_01", .4), .6), 1500) * .4)), at(.65, src("metal_interaction2", .8) * .4), at(.85, src("metal_interaction1", .85) * .35)), .22, .8))
make("case_open", -13)(lambda: room(mix(src("metal_interaction2", .65) * .7, at(.14, src("metal_interaction2", .72) * .6), at(.26, ease(air(.75, 900, 5200), .02, .7) * .45), at(.34, src("metal_open_01", .55) * .55)), .16, .7))
make("case_close", -11)(lambda: room(mix(at(.38, src("metal_slam_01", .62)), at(.38, src("qubodup-DoorClose06", .7) * .5), at(.7, src("metal_interaction2", .65) * .5), at(.88, src("metal_interaction2", .7) * .45)), .2, .9))
make("drawer_open", -15)(lambda: room(mix(src("lightclunk1", .9) * .5, at(.08, lp(src("mechanical1", .7), 5000) * .45), at(.1, lp(src("metal_sheet_05", .6), 2400) * .4), at(.95, src("metal_interaction1", 1.0, b=.2) * .45)), .12, .5))
make("drawer_close", -13)(lambda: room(mix(lp(src("mechanical2", .75), 4500) * .3, at(.38, mix(src("metal_close_01", 1.05) * .6, src("metal_slam_01", 1.45) * .7))), .14, .5))

# ---- doors
make("annex_door_open", -13)(lambda: room(mix(src("lock_open_01", .85, b=.3) * .5, at(.16, src("qubodup-DoorOpen07", .85) * .8), at(.3, src("door_open_01", .7) * .35)), .22, 1.0))
make("annex_door_close", -11)(lambda: room(mix(src("qubodup-DoorClose06", .8), src("metal_slam_01", .9) * .8, at(.17, src("lightclunk1", .75) * .3)), .25, 1.1))


def hiss(t, lo=700, hi=7000): return ease(air(t, lo, hi), .015, t * .85)
make("deco_lab_door", -9)(lambda: room(mix(src("lightclunk1", .8) * .35, hiss(.45) * .4, at(.03, lp(src("old_elevator_door", 2.6, a=.4, b=2.1), 2500) * .55), at(.62, src("metal_slam_01", 1.25) * .75), at(.66, hiss(.3, 1500, 9000) * .2)), .2, .8))
make("deco_cell_door", -11.5)(lambda: room(mix(src("lock_open_01", .7, b=.35) * .5, at(.12, ease(src("old_elevator_door", 1.75, a=.2, b=1.9), .05, .1) * .8), *[at(.18 + .13 * k, src(CHAIN[k % 6], .8) * (.22 + .05 * (k % 3))) for k in range(7)]), .25, 1.1))
make("deco_cell_stop", -7)(lambda: room(mix(src("metal_slam_01", .7), src("clank1", .55) * .45, at(.01, lp(die(src("metal_sheet_03", .33), .6), 1800) * .6), at(.13, src("rattle1", .8) * .2)), .4, 1.9, 3000))


def grind(seconds, p, a, b):
    """The heavy part of the old lift door, laid end over end."""
    y = np.zeros(int(seconds * R)); t = 0; k = 0
    while t < seconds:
        x = ease(src("old_elevator_door", p * (1 + .04 * (k % 3 - 1)), a=a, b=b), .25, .25); i = int(t * R); n = min(len(x), len(y) - i)
        y[i:i + n] += x[:n]; t += len(x) / R - .25; k += 1
    return y
make("deco_blast_door", -8)(lambda: room(mix(src("metal_slam_01", .5) * .7, at(.05, hiss(.9, 400, 4000) * .3), at(.15, ease(grind(3.6, .6, .3, 1.85), .2, .4)), at(.15, ease(lp(grind(3.6, .3, .3, 1.85), 160), .3, .4) * .8), *[at(.5 + .46 * k, src("metal_steps_25", .5) * .16) for k in range(7)]), .28, 1.6, 2500))
make("deco_blast_stop", -6)(lambda: room(mix(src("metal_slam_01", .42), lp(src("Chunky_Explosion", 1.3, b=.9, fade=.6), 260) * .7, at(.02, lp(die(src("metal_sheet_06", .28), .6), 1500) * .5), at(.35, src("metal_interaction2", .5) * .3), at(.5, hiss(.8, 500, 5000) * .16)), .45, 2.6, 2200))

# ---- things to turn, pull and press
make("valve_turn", -14)(lambda: room(mix(lp(src("door_open_01", .42), 3500) * .8, at(.55, lp(src("wood_squeak_01", .8), 5000) * .25), at(.9, src("metal_interaction1", .7) * .5), at(1.05, hiss(.7, 1200, 7000) * .12)), .2, .9))
make("switch_flip", -13)(lambda: room(mix(src("metal_button_press2", .75) * .8, at(.02, src("metal_interaction2", .8) * .6), at(.09, src("lightclunk1", .6) * .3)), .2, .9))
make("flashlight", -20)(lambda: src("lightclunk1", 1.35, a=.05, b=.33))


def old(name): return src("old_" + name)
make("deco_terminal_yes", -9)(lambda: mix(src("typewriter", 1.1) * .4, at(.06, old("deco_terminal_yes") * .7)))
make("deco_terminal_no", -8)(lambda: mix(src("typewriter", 1.0) * .4, at(.06, old("deco_terminal_no") * .7)))

# ---- vents
make("deco_vent_cover", -11.5)(lambda: room(mix(src("rattle1", .85) * .5, at(.12, die(src("metal_sheet_01", .6), .6) * .6), at(.3, die(src("metal_sheet_03", .55), .6) * .7), at(.42, src("rattle1", 1.0) * .3)), .3, 1.0, 4000))
for i in range(3):
    make(f"deco_vent_crawl{i}", -12.5)(lambda i=i: room(mix(lp(die(src(SHEET[i], .32 * P[i]), .6), 1100), lp(src("metal_slam_01", .8 * P[i]), 500) * .8, at(.16, src(["cloth", "cloth-heavy", "armor-light"][i], .8) * .2), at(.3 + .04 * i, lp(die(src(SHEET[i + 1], .42), .6), 1600) * .3)), .45, .9, 1800))

# ---- the lift
make("lift_start", -8)(lambda: room(mix(src("metal_interaction2", .6) * .6, at(.1, src("metal_slam_01", .6) * .7), at(.25, ease(old("lift_start"), .1, .5) * .55), at(.3, ease(grind(2.2, .7, .3, 1.7), .4, 1.2) * .35)), .15, .9))
make("lift_stop", -8)(lambda: room(mix(ease(grind(.9, .7, .3, 1.7), .1, .5) * .5, at(.55, src("metal_slam_01", .5)), at(.6, lp(src("metal_sheet_03", .35), 1500) * .4), at(.85, src("clank1", .7) * .22), at(1.1, hiss(.8, 500, 5000) * .1)), .25, 1.4))
make("lift_thud", -6)(lambda: room(mix(src("metal_slam_01", .45), lp(die(src("metal_sheet_06", .3), .6), 1200) * .9, at(.2, die(src("metal_sheet_05", .4), .6) * .25), at(.75, lp(src("metal_slam_01", .6), 900) * .3)), .4, 2.0, 2200))

# ---- a locker with something in it
make("lodger_door1", -9)(lambda: room(mix(src("metal_slam_01", .85), src("metal_close_01", .7) * .7, at(.03, lp(die(src("metal_sheet_06", .4), .6), 2200) * .8), at(.28, die(src("metal_sheet_02", .6), .6) * .3), at(.4, src("rattle1", .85) * .25)), .35, 1.4))
make("lodger_door2", -9)(lambda: room(mix(src("metal_slam_01", .78), die(src("metal_sheet_03", .5), .6) * .8, at(.05, src("metal_open_01", .7) * .5), at(.33, die(src("metal_sheet_05", .55), .6) * .3), at(.45, src("rattle1", .75) * .22)), .35, 1.4))
make("lodger_knock1", -12)(lambda: room(mix(lp(die(src("metal_sheet_05", .55), .35), 2000), at(.27, lp(die(src("metal_sheet_05", .52), .35), 1800) * .7)), .25, .9, 2200))
make("lodger_knock2", -13)(lambda: room(mix(lp(die(src("metal_sheet_03", .6), .35), 1900), at(.2, src("rattle1", .8) * .2)), .25, .9, 2200))

def knocks(body): return mix(body, at(.26, body * .85))
for i in range(2):
    q = 1 + .08 * i
    make(f"lodger_creak{i + 1}", -14)(lambda i=i, q=q: room(mix(lp(src("wood_squeak_01", .34 * q), 5200) * .8, at(.5, lp(src("wood_squeak_02", .36 * q), 4600) * .7), at(.1, ease(src("door_open_01", .33 * q), .2, .4) * .35)), .3, 1.0))
    make(f"lodger_answer{i + 1}", -8)(lambda i=i, q=q: ease(room(mix(src("metal_slam_01", .7 * q), lp(die(src("metal_sheet_06", .36 * q), .6), 1700) * .8), .25, .35, 2200)[:int(.62 * R)], 0, .15))
    # empty: the sheet rings on. Full: the body behind it stops it at once, and only the dull part is left
    make(f"locker_hollow{i + 1}", -13)(lambda i=i, q=q: room(knocks(mix(die(src("metal_sheet_06", .55 * q, fade=.4), .28) * .7, src("metal_hit_03", .8 * q) * .5, lp(src("clank1", .5 * q), 2500) * .1)), .4, 1.1, 4000))
    make(f"locker_full{i + 1}", -14)(lambda i=i, q=q: knocks(ease(lp(mix(src("metal_slam_01", 1.1 * q, b=.12, fade=.1), src("metal_sheet_05", .6 * q, b=.07, fade=.06) * .3), 480), 0, .03)))

# ---- the Vent Rat, and what lives in the ducts. A real rat gnawing, and a real mouse played slower, so that it is a bigger animal
def cut(name, a, b, p=1.0, g=1.0, fade=.03):
    """src, but by the clock of the recording itself, and without the hiss under it."""
    x = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-ss", str(a), "-t", str(b - a), "-i", FILES[name], "-f", "f32le", "-ac", "1", "-ar", str(R), "-"], capture_output=True, check=True).stdout, "f4").astype(float)
    x = hp(np.interp(np.arange(0, len(x) - 1, p), np.arange(len(x)), x), 180)
    return ease(x / abs(x).max(), .002, min(fade, len(x) / R / 2)) * g


LOWER = .7 # a mouse this small is shrill, and that gets on people's nerves
SQUEAK = [(2.11, 2.30), (4.80, 5.00), (10.43, 10.60), (10.83, 10.95), (5.93, 6.05), (11.98, 12.10)]
def squeak(i, p, g=1.0, f=3800): return lp(cut("big_0459", *SQUEAK[i], p * LOWER, g), f, 3)
def shriek(a, b, p, g=1.0, f=3800): return lp(cut("big_0459", a, b, p * LOWER, g, .06), f, 3)
def gnaw(a, s, p=.8, g=1.0, f=4200): return lp(cut("big_0185", a, a + s * p, p, g, .06), f)
for i, notes in enumerate((((0, .56),), ((1, .60), (3, .62, .17, .6)), ((2, .52),), ((4, .60), (5, .58, .19, .7)))):
    make(f"rat_squeak{i + 1}", -13)(lambda notes=notes: room(mix(*(at(n[2] if len(n) > 2 else 0, squeak(n[0], n[1], n[3] if len(n) > 3 else 1)) for n in notes)), .22, .8, 2600))
for i in range(3): # nails, and the sheet under them
    make(f"rat_patter{i + 1}", -17)(lambda i=i: room(mix(*(at(t, mix(lp(die(src(SHEET[(i + k) % 6], 1.25 + .12 * ((k * 5 + i) % 4)), .05), 1700) * (.35 + .08 * (k % 3)), gnaw(13.0 + .31 * k + i, .04, .9, .30, 3800))) for k, t in enumerate((0, .055, .115, .16, .225)[:5 - i % 2]))), .22, .7, 1800))
for i, a in enumerate((1.74, 7.42)):
    make(f"rat_bite{i + 1}", -14)(lambda i=i, a=a: room(mix(gnaw(a, .20, .72, .9), at(.02, lp(src(("slime1", "slime4")[i], 1.1), 3800) * .7), squeak(3 + i, .55, .28)), .10, .4))
for i, a in enumerate((2.6, 13.6, 30.2)):
    make(f"rat_gnaw{i + 1}", -17)(lambda i=i, a=a: mix(gnaw(a, .72, .78), at(.12, lp(src(SLIME[i], 1.15), 2600) * .16)))
make("rat_hurt1", -12)(lambda: room(shriek(8.68, 8.86, .60), .16, .6, 2800))
make("rat_hurt2", -12)(lambda: room(shriek(9.87, 10.02, .55), .16, .6, 2800))
make("rat_death", -12)(lambda: room(mix(shriek(3.54, 3.80, .50), at(.55, squeak(2, .42, .45, 3200)), at(.62, lp(src("slime4", .7), 2200) * .4), at(.85, lp(src("03-footstep", .9), 500) * .5)), .2, .9, 2400))
make("rat_enter", -11)(lambda: room(mix(lp(src("slime7", .55), 3200), at(.25, lp(src("cloth-heavy", .55), 1800) * .5), at(.35, lp(src("slime10", .6), 3400) * .9), at(.2, gnaw(21.3, .5, .6, .45, 3000)), at(.8, lp(src("slime2", .5), 2200) * .8), at(.1, squeak(0, .5, .22, 2200))), .12, .5, 2200))
make("rat_burst", -8)(lambda: room(mix(lp(src("slime4", .6), 4500), lp(src("03-footstep", .6), 400) * .9, at(.02, src("big_1299", .6, .55, b=.7)), at(.12, lp(src("slime10", .55), 4000) * .8), at(.45, shriek(6.32, 6.56, .55, .6)), at(.6, lp(src("slime1", .6), 3000) * .5)), .2, .9))
make("deco_vent_scuttle", -14)(lambda: room(lp(mix(*(at(t, mix(lp(die(src(SHEET[k % 6], 1.0 + .1 * (k * 3 % 5)), .07), 1300) * (.7 - .05 * k), gnaw(13.0 + .27 * k, .05, .8, .22, 2600))) for k, t in enumerate((0, .07, .13, .21, .27, .36, .95, 1.02, 1.10, 1.17)))), 1800), .5, 1.6, 1500))

# ---- wiping slime off a thing (0.75 s, the hand is quickest in the middle), and three shakes 0.35 s apart
WIPES = [("slime10", "slime7", "slime4"), ("slime7", "slime10", "slime2")]
for i in range(2):
    q = 1 + .07 * i
    make(f"goop_wipe{i + 1}", -17)(lambda i=i, q=q: mix(lp(src("cloth-heavy", .55 * q), 1800) * .30, lp(src(WIPES[i][2], .75 * q), 4500) * .5, at(.13, lp(src(WIPES[i][0], .62 * q), 5200)), at(.40, lp(src(WIPES[i][1], .68 * q), 5200) * .85), at(.74, lp(src("slime1", .8 * q), 4500) * .6)))
    make(f"goop_flick{i + 1}", -18)(lambda i=i, q=q: room(mix(lp(src("swing", .95 * q), 2600) * .30, at(.05, lp(src(["slime1", "slime4"][i], 1.05 * q), 6000)), at(.33, lp(src(["slime4", "slime1"][i], 1.5 * q, b=.12), 3500) * .22), at(.47 + .04 * i, lp(src("slime2", 1.6 * q, b=.12), 3000) * .13)), .10, .5))

# ---- the Annex coming down, and the flares
make("annex_blast", -5)(lambda: mix(src("Chunky_Explosion", .72), at(.3, src("explosion_somewhere_far", .55) * .7), at(.9, lp(src("bfh1_rock_falling_03", .5), 1800) * .25), at(1.6, lp(src("bfh1_rock_falling_01", .45), 1600) * .2), at(2.6, lp(src("bfh1_rock_falling_09", .5), 1500) * .14), at(.2, ease(lp(src("rumble", .8, a=3, b=11), 500), .5, 7) * .35))[:int(10.2 * R)])
make("annex_klaxon", -9)(lambda: room(hp(src("oogah_2542", 1, b=.86, fade=.10), 220), .30, 1.0, 3200))
make("annex_rumble", -9)(lambda: loop(lp(src("rumble", a=2, b=11.2, fade=.01), 900), 8, 1))
for i in range(2):
    make(f"annex_quake{i + 1}", -5)(lambda i=i: ease(mix(lp(src("rumble", .9 + .15 * i, a=8 + 3 * i, b=12.5 + 3 * i), 700), lp(src("explosion_somewhere_far", .6 + .1 * i), 400) * .8, *[at(.4 + .55 * k + .2 * i, src(f"bfh1_rock_falling_0{(2 * k + i) % 9 + 1}", .75) * .22) for k in range(6)], at(1.1, lp(src("metal_sheet_06", .25), 1200) * .3))[:int(5.2 * R)], .02, 1.4))
make("annex_outside", -15.5)(lambda: loop(hp(src("Forest 4", a=9, b=22.2, fade=.01), 400), 12, 1))


def burning(seconds, p=.55):
    """The fuse is half a second long: short pieces of it, laid over each other."""
    f = src("fuse_0", p); n = int(seconds * R); y = np.zeros(n + 9000); g = 5200; w = np.hanning(g)
    for i in range(0, n, g // 4):
        j = rng.integers(len(f) // 6, len(f) - g); y[i:i + g] += f[j:j + g] * w
    return mix(y[:n], lp(y[:n], 700) * .8)


make("flare_strike", -10)(lambda: room(mix(src("mechanical2", 1.5, b=.12) * .3, at(.16, src("mechanical2", 1.4, b=.13) * .4), at(.29, src("fuse_0", .6)), at(.29, ease(burning(1.5), .02, .8) * .6)), .12, .5, 6000))
make("flare_burn", -16)(lambda: loop(burning(4.6), 4, .5))
make("flare_throw", -15.5)(lambda: ease(mix(src("swing", .75), burning(.35) * .2), .01, .1))
make("flare_land1", -20)(lambda: room(mix(lp(src("wood_hit_07", 1.2), 5000), src("metal_hit_03", 1.1) * .2, at(.1, lp(src("wood_hit_04", 1.4), 5000) * .5), at(.17, src("wood_hit_07", 1.5) * .25)), .18, .5))
make("flare_land2", -20)(lambda: room(mix(lp(src("wood_hit_08", 1.25), 5000), src("metal_hit_03", 1.0) * .2, at(.08, src("wood_hit_06", 1.5) * .45)), .18, .5))
make("flare_out", -15)(lambda: burning(1.3, .5) * np.exp(-3.2 * np.arange(int(1.3 * R)) / R))


# ---- the Hollow: cloth, dragged slowly, and wet where it has hold of somebody
for i, q in enumerate((1, .9, 1.12)):
    make(f"hollow_creep{i + 1}", -21)(lambda i=i, q=q: room(mix(hp(ease(src("cloth-heavy", .42 * q), .12, .3), 250), at(.18, hp(ease(src("cloth", .5 * q), .08, .2), 400) * .6), at(.3 + .06 * i, lp(src("Fantozzi-StoneL2", .4 * q), 2600) * .16)), .2, .6))
for i, q in enumerate((.30, .26)):
    make(f"hollow_breath{i + 1}", -21)(lambda q=q: room(mix(lp(ease(src("cloth", q), .35, .5), 1300), at(.9, lp(ease(src("cloth", q * .85)[::-1].copy(), .4, .5), 900) * .8)), .4, 1.1))
for i, q in enumerate((1, .88)):
    make(f"hollow_grab{i + 1}", -11)(lambda i=i, q=q: room(mix(src("cloth-heavy", 1.15 * q), src(("slime4", "slime7")[i], .8 * q) * .7, at(.05, lp(src("wood_hit_04", .7 * q), 900) * .7), at(.12, src("slime1", .65 * q) * .4)), .15, .5))
for i, n in enumerate(("slime2", "slime10", "slime1")):
    make(f"hollow_cut{i + 1}", -13)(lambda i=i, n=n: room(mix(hp(src("cloth", 1.5 + .15 * i), 500), hp(src("cloth-heavy", 2 + .2 * i), 700) * .7, at(.04, src(n, 1.1) * .55)), .12, .4))
for i, q in enumerate((1, 1.15)):
    make(f"hollow_hurt{i + 1}", -13)(lambda i=i, q=q: room(mix(src("cloth-heavy", 1.35 * q), at(.03, src(("slime7", "slime2")[i], 1.2) * .5)), .15, .5))
make("hollow_death1", -11)(lambda: room(mix(src("cloth-heavy", .75), at(.1, src("slime10", .55) * .8), at(.4, src("cloth", .5) * .8), at(.55, lp(src("slime4", .5), 1800) * .8), at(1.0, lp(ease(src("cloth", .28), .2, .6), 1200) * .7)), .25, .9))


# ---- the airdrop: a small propeller plane slowed down until it is a big one, flags, wood and iron
make("airdrop_plane", -11)(lambda: loop(mix(lp(src("big_0501", .60, b=9.5, fade=.01), 2600), lp(src("big_0501", .447, b=7.5, fade=.01), 900) * .8), 11, 2.5))
make("airdrop_chute", -9)(lambda: mix(src("cloth-heavy", .8), at(.10, src("big_1787", .7)), at(.13, lp(src("wood_hit_04", .35), 260) * .9), at(.4, src("big_1789", .8, b=2.2) * .5)))
make("airdrop_flutter", -20)(lambda: loop(lp(hp(src("big_1632", .8, a=20, b=34), 90), 3800), 8, 2))
make("airdrop_land", -6)(lambda: mix(lp(src("wood_hit_04", .42), 1200), at(.004, lp(src("bfh1_rock_falling_03", .5), 700) * .9), at(.01, die(src("metal_slam_01", .55), .3) * .45), at(.07, src("wood_hit_07", .6) * .5), at(.16, src("rattle1", .7) * .2), at(.22, src("wood_hit_02", .7) * .3)))
for i, (n, t) in enumerate((("wood_squeak_01", "big_1299"), ("wood_squeak_02", "big_1299"), ("wood_squeak_01", "big_1301"))):
    make(f"airdrop_pry{i + 1}", -14)(lambda i=i, n=n, t=t: mix(src(n, .62 + .12 * i) * .9, at(.05, src("metal_interaction2", .6 + .06 * i) * .35), at(.22, src(t, .55 + .1 * i, a=.05 + .5 * i, b=.7 + .5 * i) * .4)))
make("airdrop_lid", -8)(lambda: mix(src("big_1299", .5, b=.8), src("wood_hit_06", .55) * .8, at(.05, src("wood_squeak_02", .8) * .5), at(.55, mix(lp(src("wood_hit_08", .5), 1800), die(src("metal_slam_01", .7), .25) * .3)), at(.78, src("wood_hit_03", .7) * .4)))
for i in range(3): make(f"airdrop_knock{i + 1}", -13)(lambda i=i: mix(lp(src(WOOD[i], .5 + .05 * i), 850), at(.02, lp(src(SLIME[i], .6), 1500) * .4), *([at(.24, lp(src(WOOD[i + 1], .52), 700) * .7)] if i else [])))
for i in range(2): make(f"airdrop_take{i + 1}", -18)(lambda i=i: mix(src(("cloth", "armor-light")[i], .95), at(.05, src("wood_hit_03", .9) * .2)))


def write(item):
    name, (g, loud) = item
    x = hp(g(), 28)
    if name not in LOOPS:
        end = np.flatnonzero(abs(x) > abs(x).max() * .003)[-1]
        x = ease(x[:end + 1], 0, min(.15, end / R / 4))
    e = np.sqrt(np.convolve(x ** 2, np.ones(2205) / 2205, "same").max())
    x = x * 10 ** (loud / 20) / e
    x = np.where(abs(x) > .7, np.sign(x) * (.7 + .22 * np.tanh((abs(x) - .7) / .22)), x)
    path = f"{OUT}/{name}.ogg"
    for _ in range(4):
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(R), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5", path], input=x.astype("f4").tobytes(), check=True)
        y = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-f", "f32le", "-"], capture_output=True).stdout, "f4")
        if abs(y).max() <= .98: break
        x *= .95 / abs(y).max()
    return f"{name:20} {len(y) / R:5.2f} s  peak {abs(y).max():.2f}"


os.makedirs(OUT, exist_ok=True)
from multiprocessing import Pool


def job(n): return write((n, S[n]))


if __name__ == "__main__":
    names = [n for n in S if n.startswith(ONLY)]
    with Pool(4) as p: print("\n".join(p.map(job, names)))
