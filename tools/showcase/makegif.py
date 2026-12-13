import sys, glob, os
from PIL import Image
d, out, width = sys.argv[1], sys.argv[2], int(sys.argv[3])
fs = sorted(glob.glob(os.path.join(d, 'f*.png')))
# (start, end, step, frame_ms): speed up the clicking, real time for the swap, hold the result.
segments = [(0, 16, 4, 250), (16, 188, 4, 100), (188, 216, 2, 150), (240, 241, 1, 3000)]
frames, durs = [], []
for a, b, step, ms in segments:
    for f in fs[a:b:step]:
        im = Image.open(f).convert('RGB')
        im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
        frames.append(im); durs.append(ms)
durs[-1] = 3500
pal = [im.quantize(colors=128, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE) for im in frames]
pal[0].save(out, save_all=True, append_images=pal[1:], duration=durs, loop=0, optimize=True, disposal=1)
print(len(frames), 'frames,', round(sum(durs) / 1000, 1), 's,', round(os.path.getsize(out) / 1e6, 2), 'MB')
