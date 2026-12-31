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
