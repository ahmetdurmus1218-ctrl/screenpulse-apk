# The questions film's pictures: python3 -I prepare.py <PromoFilm out> <PromoFrames out> <hires tr/widgets> <hero dir> <app icon> <lock background>
# Writes a/ (questions film): the phone's screens (1080 wide), the moving widgets (864x496, on dark), still widgets, the turning phone.
# The same with <hires>, <hero> and <icon> given as "-" writes b/ (trailer, day) from the run at 864 dpi, everything twice as big.
import os, sys, glob
from concurrent.futures import ProcessPoolExecutor
from PIL import Image, ImageDraw
FILM, FRAMES, WID, HERO, ICON, LOCK = sys.argv[1:7]; K = 2 if WID == '-' else 1
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'b' if K == 2 else 'a'); W, H = 1080 * K, 2344 * K; BG = (13, 19, 40, 255)
def tall(im):
    im = im.convert('RGB')
    if im.height >= H: return im
    c = Image.new('RGB', (W, H), im.getpixel((W // 2, im.height - 1))); c.paste(im); return c
def jpg(im, p, q=91): os.makedirs(os.path.dirname(f'{OUT}/{p}'), exist_ok=True); im.convert('RGB').save(f'{OUT}/{p}', quality=q, subsampling=0)
def flat(f, size=None):
    im = Image.open(f).convert('RGBA'); c = Image.new('RGBA', im.size, BG); c.alpha_composite(im); return c if size is None else c.resize(size, Image.LANCZOS)
def mask(size, r):
    m = Image.new('L', (size[0] * 4, size[1] * 4), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, size[0] * 4 - 1, size[1] * 4 - 1), r * 4, fill=255); return m.resize(size, Image.LANCZOS)
def one(a):
    kind, i, f, name = a
    if kind == 'screen': jpg(tall(Image.open(f)), f'{name}/{i:04d}.jpg')
    elif kind == 'widget': jpg(flat(f), f'{name}/{i:04d}.jpg')
    elif kind == 'lock': c = Image.open(LOCK).convert('RGB'); im = flat(f, (1000 * K, 515 * K)).convert('RGB'); c.paste(im, (40 * K, 1010 * K), mask(im.size, 60 * K)); jpg(c, f'lock/{i:04d}.jpg')
    elif kind == 'still': jpg(flat(f), f'w/{name}.jpg')
    elif kind == 'hero': os.makedirs(f'{OUT}/hero', exist_ok=True); Image.open(f).save(f'{OUT}/hero/{name}')
def tile(kind):  # stands for the real apps' icons, which a test machine doesn't have
    k = 8; im = Image.new('RGBA', (130 * k, 130 * k)); d = ImageDraw.Draw(im); w = 'white'; B = lambda *v: [x * k for x in v]
    d.rounded_rectangle(B(0, 0, 129.9, 129.9), 30 * k, fill=('#ff3b30', '#d6339a', '#25b85b', '#3b82f6', '#1db954')[kind])
    if kind == 0: d.polygon([(x * k, y * k) for x, y in ((50, 38), (50, 92), (94, 65))], fill=w)
    if kind == 1: d.rounded_rectangle(B(34, 34, 96, 96), 18 * k, outline=w, width=7 * k); d.ellipse(B(50, 50, 80, 80), outline=w, width=7 * k); d.ellipse(B(79, 42, 88, 51), fill=w)
    if kind == 2: d.rounded_rectangle(B(32, 36, 98, 84), 18 * k, fill=w); d.polygon([(x * k, y * k) for x, y in ((44, 78), (44, 102), (68, 82))], fill=w)
    if kind == 3: d.ellipse(B(33, 33, 97, 97), outline=w, width=7 * k); d.ellipse(B(50, 33, 80, 97), outline=w, width=6 * k); d.line(B(36, 65, 94, 65), fill=w, width=6 * k)
    if kind == 4: d.ellipse(B(38, 74, 60, 94), fill=w); d.rectangle(B(54, 36, 60, 84), fill=w); d.ellipse(B(72, 68, 94, 88), fill=w); d.rectangle(B(88, 32, 94, 78), fill=w); d.polygon([(x * k, y * k) for x, y in ((54, 36), (94, 28), (94, 42), (54, 50))], fill=w)
    return im
if __name__ == '__main__':
    jobs = []
    for d in ('curve', 'noon', 'ring', 'gallery'): jobs += [('screen', i, f, d) for i, f in enumerate(sorted(glob.glob(f'{FILM}/{d}/*.png')))]
    for d in ('widget', 'watt_ring', 'watt_wave', 'watt_bolt', 'watt_fill'): jobs += [('widget', i, f, d) for i, f in enumerate(sorted(glob.glob(f'{FRAMES}/{d}/*.png')))]
    jobs += [('lock', i, f, '') for i, f in enumerate(sorted(glob.glob(f'{FRAMES}/notif/*.png')))]
    if K == 1: jobs += [('still', 0, f'{WID}/{n}.png', n) for n in ('widget_4x4_dark', 'widget_4x1_dark', 'watt_fill_4x4_dark_charging', 'watt_ring_4x4_dark_battery', 'watt_wave_4x1_dark_charging')]
    if K == 1: jobs += [('hero', 0, f, os.path.basename(f)) for f in glob.glob(f'{HERO}/*.png')]
    jpg(tall(Image.open(f'{FILM}/home.png')), 'home.jpg'); a = tall(Image.open(f'{FILM}/apps.png'))
    for i in range(5): t = tile(i).resize((130 * K, 130 * K), Image.LANCZOS); a.paste(t, (86 * K, (567 + 284 * i) * K), t)
    jpg(a, 'apps.jpg')
    if K == 2:
        jpg(tall(Image.open(f'{FILM}/analytics.png')), 'an.jpg')
        for f in glob.glob(f'{FILM}/day/*.png'): jpg(flat(f), 'day/' + os.path.basename(f)[:-4] + '.jpg')
    else: im = Image.open(ICON).convert('RGBA').resize((512, 512), Image.LANCZOS); im.save(f'{OUT}/icon.png')
    with ProcessPoolExecutor(4) as p: list(p.map(one, jobs, chunksize=8))
    print({d: len(os.listdir(f'{OUT}/{d}')) for d in sorted(os.listdir(OUT)) if os.path.isdir(f'{OUT}/{d}')})
