# The short cut's textures from the app's own pictures (PromoFrames.kt): python3 -I prepare-short.py <PROMO_OUT>
# Writes short/: the phone's screens (1080x2344, 0001.jpg...), the four Watt widgets and the analytics cards.
import os, sys, glob
from concurrent.futures import ProcessPoolExecutor
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__)); SRC = sys.argv[1]; OUT = os.path.join(HERE, 'short')
W, H = 1080, 2344
def frames(d): return sorted(glob.glob(f'{SRC}/{d}/*.png'))
def save(im, d, i):
    os.makedirs(f'{OUT}/{d}', exist_ok=True); im.convert('RGB').save(f'{OUT}/{d}/{i:04d}.jpg', quality=92, subsampling=0)
def mask(size, r):
    m = Image.new('L', (size[0] * 4, size[1] * 4), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, size[0] * 4 - 1, size[1] * 4 - 1), r * 4, fill=255); return m.resize(size, Image.LANCZOS)
def ring(a): i, f = a; im = Image.open(f).convert('RGB'); c = Image.new('RGB', (W, H), im.getpixel((540, im.height - 1))); c.paste(im); save(c, 'ring', i + 1)
def watt(a): l, i, f = a; im = Image.open(f).convert('RGBA'); c = Image.new('RGBA', im.size, (8, 14, 38, 255)); c.alpha_composite(im); save(c, 'watt_' + l, i)
def homescreen(a):
    i, f, g = a; c = Image.open(f'{HERE}/tex/short-home.jpg').convert('RGBA')
    for src, y in ((f, 170), (g, 790)): im = Image.open(src).convert('RGBA').resize((980, 563), Image.LANCZOS); c.alpha_composite(im, (50, y))
    save(c, 'homescreen', i)
def lockscreen(a):
    i, f = a; c = Image.open(f'{HERE}/tex/short-lock.jpg').convert('RGB'); im = Image.open(f).convert('RGB').resize((1000, 515), Image.LANCZOS); c.paste(im, (40, 1010), mask(im.size, 60)); save(c, 'lockscreen', i)
def home(i):  # 4 s at 60 fps: rests, then a finger's flick down to the battery card
    im = Image.open(f'{SRC}/home.png').convert('RGB'); u = i / 60; k = min(1, max(0, (u - .8) / 1.5)); k = 4 * k ** 3 if k < .5 else 1 - (-2 * k + 2) ** 3 / 2
    y = round(1250 * k); save(im.crop((0, y, W, y + H)), 'home', i + 1)
if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    a = Image.open(f'{SRC}/analytics.png').convert('RGB')
    for n, y in zip(('pattern', 'curve', 'charge', 'ratio', 'power'), (314, 810, 1306, 1802, 2298)): a.crop((43, y, 1037, y + 464)).save(f'{OUT}/card_{n}.png')
    with ProcessPoolExecutor(4) as p:
        jobs = [p.map(ring, enumerate(frames('ring'))), p.map(homescreen, [(i + 1, f, g) for i, (f, g) in enumerate(zip(frames('widget'), frames('watt_ring')))]),
                p.map(lockscreen, [(i + 1, f) for i, f in enumerate(frames('notif'))]), p.map(home, range(240))]
        jobs += [p.map(watt, [(l, i + 1, f) for i, f in enumerate(frames('watt_' + l))]) for l in ('ring', 'wave', 'bolt', 'fill')]
        for j in jobs: list(j)
    print({d: len(os.listdir(f'{OUT}/{d}')) for d in sorted(os.listdir(OUT)) if os.path.isdir(f'{OUT}/{d}')})
