"""The ice that grows in from the edges of the screen when somebody is freezing, drawn finely enough for the rest of the mod."""
import math, random
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

W, H, S = 1024, 576, 2
random.seed(11)
rng = np.random.default_rng(11)
im = Image.new("F", (W * S, H * S), 0)
d = ImageDraw.Draw(im)


def fern(x, y, a, length, width, light, depth):
    """A needle of ice with smaller ones off both sides."""
    steps, bend = max(3, int(length / 9)), random.gauss(0, 0.012)
    for i in range(steps):
        t = i / steps
        nx, ny = x + math.cos(a) * length / steps, y + math.sin(a) * length / steps
        d.line((x, y, nx, ny), fill=light * (1 - 0.6 * t), width=max(1, round(width * (1 - t))))
        if depth and i:
            for side in (-1, 1):
                if random.random() < 0.85: fern(nx, ny, a + side * (1.02 + random.gauss(0, 0.05)), length * (0.42 if depth > 1 else 0.30) * (1 - t) * random.uniform(0.6, 1.1), width * 0.6, light * 0.8, depth - 1)
        x, y, a = nx, ny, a + bend


for _ in range(230):
    s = random.random() * 2 * (W + H)
    if s < W: x, y, a = s, 0, math.pi / 2
    elif s < 2 * W: x, y, a = s - W, H, -math.pi / 2
    elif s < 2 * W + H: x, y, a = 0, s - 2 * W, 0
    else: x, y, a = W, s - 2 * W - H, math.pi
    corner = 1 - min(1, min(math.hypot(x - cx, y - cy) for cx in (0, W) for cy in (0, H)) / 330)
    a += random.gauss(0, 0.45)
    fern(x * S, y * S, a, S * random.uniform(35, 90) * (1 + 1.5 * corner), S * 1.7, random.uniform(0.35, 1), 2)

lines = np.asarray(im.resize((W, H), Image.LANCZOS)).clip(0, 1)
glow = np.asarray(Image.fromarray((lines * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(7))) / 255
yy, xx = np.mgrid[0:H, 0:W]
edge = np.minimum(np.minimum(xx, W - 1 - xx), np.minimum(yy, H - 1 - yy)).astype(float)
grain = np.asarray(Image.fromarray(rng.integers(0, 256, (H // 3, W // 3), np.uint8)).resize((W, H), Image.BICUBIC).filter(ImageFilter.GaussianBlur(1.2))) / 255
sheet = np.clip(1 - edge / (26 + 60 * grain), 0, 1) ** 1.3 # solid along the very edge
alpha = np.clip(lines * 0.85 + glow * 0.55 + sheet * 0.6, 0, 0.93)
light = np.clip(0.60 + 0.40 * lines + 0.10 * (grain - 0.5), 0, 1)
rgb = np.stack([light * 0.88, light * 0.95, light], -1)
out = Path(__file__).parents[2] / "src/main/resources/assets/minecraft/textures/misc/powder_snow_outline.png"
out.parent.mkdir(parents=True, exist_ok=True)
Image.fromarray((np.dstack([rgb, alpha]) * 255).astype(np.uint8), "RGBA").save(out, optimize=True)
bg = Image.new("RGBA", (W, H), (50, 52, 58, 255)); bg.alpha_composite(Image.open(out)); bg.convert("RGB").save("/tmp/bite.jpg")
