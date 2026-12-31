"""The sheets that notes are written on, and the note's picture as an item. Run from the project's folder."""
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as blur
W, H = 416, 520
rng = np.random.default_rng(7)

def noise(s):
    n = blur(rng.standard_normal((H, W)), s, mode="wrap")
    return n / np.abs(n).max()

def sheet(base, dirt, lined=False, grease=0):
    y, x = np.mgrid[0:H, 0:W].astype(float)
    v = 1 + .03 * noise(1) + .05 * noise(14) - dirt * .10 * np.clip(noise(40), 0, 1)
    for at, down in ((H / 3, 0), (2 * H / 3, 0), (W / 2, 1)): # folded twice, and once across
        off = (x if down else y) - at + 1.5 * noise(30)
        v += .05 * np.exp(-((off - 2) / 1.6) ** 2) - .11 * np.exp(-(off / 1.4) ** 2)
    edge = np.minimum(np.minimum(x, W - 1 - x), np.minimum(y, H - 1 - y))
    v -= (.10 + .12 * dirt) * np.exp(-edge / 16)
    rgb = np.stack([v * c for c in base], -1)
    if lined:
        for row in range(52, H - 24, 26): rgb[row:row + 2] *= (.80, .88, .96)
        rgb[:, 34:36] *= (.95, .72, .72)
    for _ in range(grease):
        cx, cy, r = rng.uniform(.1, .9) * W, rng.uniform(.1, .9) * H, rng.uniform(18, 60)
        d = np.hypot(x - cx, y - cy) + 7 * noise(9)
        spot = 1 / (1 + np.exp((d - r) / 2)); ring = np.exp(-((d - r) / 2.5) ** 2)
        rgb *= 1 - (spot * .13 + ring * .10)[..., None] * np.array((.5, .8, 1.3))
    alpha = (edge + 3 * noise(3) + 2 * noise(12) > 1.5).astype(float)
    return np.dstack([np.clip(rgb, 0, 1), alpha])

for name, args in dict(clean=((.86, .85, .81), .4), greasy=((.83, .77, .64), 1, False, 6), lined=((.87, .84, .74), .7, True, 2)).items():
    a = sheet(*args)
    Image.fromarray((a * 255).astype("uint8")).save(f"src/main/resources/assets/halcyon/textures/note/{name}.png", optimize=True)
    if name == "greasy":
        small = np.asarray(Image.fromarray((a * 255).astype("uint8")).resize((22, 28), Image.LANCZOS)).copy()
        small[..., 3] = 255
        for row in range(5, 24, 3): small[row, 3:3 + rng.integers(10, 17), :3] = (62, 58, 60)
        icon = np.zeros((32, 32, 4), "uint8"); icon[2:30, 5:27] = small
        Image.fromarray(icon).save("src/main/resources/assets/halcyon/textures/item/note.png", optimize=True)

# ---- the card: worn plastic with a clip hole, a red band and a picture somebody scratched the face out of
from PIL import ImageDraw, ImageFilter
CW, CH = 416, 262
mask = Image.new("L", (CW, CH), 0); d = ImageDraw.Draw(mask)
d.rounded_rectangle((0, 0, CW - 1, CH - 1), 20, fill=255); d.rounded_rectangle((180, 10, 236, 22), 6, fill=0)
im = Image.new("RGB", (CW, CH), (212, 211, 203)); d = ImageDraw.Draw(im)
d.rectangle((0, 32, CW, 70), fill=(122, 26, 22))
for i in range(5): d.rectangle((182, 196 + 11 * i, 182 + int(rng.integers(90, 200)), 200 + 11 * i), fill=(150, 149, 144))
face = Image.new("RGB", (130, 158), (148, 156, 160)); f = ImageDraw.Draw(face)
f.ellipse((6, 112, 124, 230), fill=(196, 198, 196)); f.polygon(((52, 114), (78, 114), (65, 150)), fill=(60, 66, 80))
f.rectangle((54, 88, 76, 120), fill=(168, 136, 116)); f.ellipse((34, 20, 96, 84), fill=(52, 42, 38)); f.ellipse((40, 30, 90, 104), fill=(184, 150, 128)); f.pieslice((36, 20, 94, 80), 180, 360, fill=(52, 42, 38))
face = face.filter(ImageFilter.GaussianBlur(2.2)); f = ImageDraw.Draw(face)
for _ in range(46):
    x, y, a = rng.uniform(34, 96), rng.uniform(34, 98), rng.normal(-.7, .35); l = rng.uniform(14, 40)
    f.line((x - l * np.cos(a), y - l * np.sin(a), x + l * np.cos(a), y + l * np.sin(a)), fill=tuple(int(v) for v in rng.integers(205, 236, 1).repeat(3)), width=int(rng.integers(1, 4)))
im.paste(face, (24, 86)); d.rectangle((24, 86, 153, 243), outline=(90, 90, 88), width=2)
a = np.asarray(im).astype(float) / 255
grime = np.asarray(Image.fromarray(noise(22)).resize((CW, CH))); a *= (1 - .16 * np.clip(grime, 0, 1))[..., None] * (1 + .02 * rng.standard_normal((CH, CW)))[..., None]
im = Image.fromarray((np.clip(a, 0, 1) * 255).astype("uint8")); d = ImageDraw.Draw(im)
for _ in range(16):
    x, y, t, l = rng.uniform(0, CW), rng.uniform(0, CH), rng.uniform(0, 3.1), rng.uniform(15, 80)
    d.line((x, y, x + l * np.cos(t), y + l * np.sin(t)), fill=(186, 185, 178), width=1)
im.putalpha(mask); im.save("src/main/resources/assets/halcyon/textures/note/card.png", optimize=True)
icon = Image.new("RGBA", (32, 32)); icon.paste(im.resize((28, 18), Image.LANCZOS), (2, 7)); icon.putalpha(icon.getchannel("A").point(lambda v: 255 if v > 100 else 0))
icon.save("src/main/resources/assets/halcyon/textures/item/note_id_card.png", optimize=True)
