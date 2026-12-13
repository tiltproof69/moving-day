import sys, os, glob
from PIL import Image, ImageDraw
d, out, step = sys.argv[1], sys.argv[2], int(sys.argv[3])
fs = sorted(glob.glob(os.path.join(d, 'f*.png')))[::step]
w, h = 320, 180; cols = 6; rows = (len(fs) + cols - 1) // cols
sheet = Image.new('RGB', (cols * w, rows * (h + 16)), 'white')
for i, f in enumerate(fs):
    im = Image.open(f).convert('RGB').resize((w, h))
    x, y = (i % cols) * w, (i // cols) * (h + 16)
    sheet.paste(im, (x, y + 16))
    ImageDraw.Draw(sheet).text((x + 4, y + 2), os.path.basename(f), fill='black')
sheet.save(out)
