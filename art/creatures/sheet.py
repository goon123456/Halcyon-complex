import sys
from PIL import Image
p, names, cols = sys.argv[1], sys.argv[2].split(","), int(sys.argv[3])
im = [Image.open(p.replace(".png", f"_{n}.png")).convert("RGB") for n in names]; w, h = im[0].size
W = Image.new("RGB", (w*cols, h*-(-len(im)//cols)))
for i, x in enumerate(im): W.paste(x, (i%cols*w, i//cols*h))
W.save(p.replace(".png", "_sheet.jpg"), quality=90)
