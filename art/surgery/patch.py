"""The four big pictures, cut down to the bare belly in them, so that the game can lay them on a body: python patch.py folder
Everything outside of the skin becomes see-through, and so does the dish, which the game has a real one for."""
import sys
import numpy as np
from PIL import Image
from scipy import ndimage as nd

d = sys.argv[1]
a = np.asarray(Image.open(f'{d}/shut0.png').convert('RGB')).astype(float)
y, x = np.mgrid[0:720, 0:1280]
drape = a[..., 1] > a[..., 0] + 4
skin = nd.binary_opening(~drape, iterations=6)
r = (np.abs((x - 635) / 566) ** 2.5 + np.abs((y - 359) / 335) ** 2.5) ** .4  # by hand, along the edge of the drape
ragged = .012 * np.sin(np.arctan2(y - 359, x - 635) * 23) + .008 * np.sin(np.arctan2(y - 359, x - 635) * 41 + 1)
alpha = np.clip((.985 + ragged - r) / .02, 0, 1) * np.clip((1112 + 14 * np.sin(y / 17.) - x) / 10, 0, 1)
alpha = np.minimum(alpha, nd.gaussian_filter(nd.binary_fill_holes(skin).astype(float), 1.5))
for n in ('shut0', 'shut1', 'cut', 'open', 'sewn'):
    p = np.asarray(Image.open(f'{d}/{n}.png').convert('RGB'))
    Image.fromarray(np.dstack([p, (alpha * 255).astype(np.uint8)])).save(f'{d}/{n}.png', optimize=True)
