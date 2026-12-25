# epic.html's score: the trailer's, with the sounds of what is seen laid over it (glass, electricity, metal, deep drops).
import numpy as np, os, sys
here = os.path.dirname(os.path.abspath(__file__)); src = open(os.path.join(here, 'music-trailer.py')).read(); assert src.rstrip().endswith('finish(sys.argv[1])')
__file__ = os.path.join(here, 'music-trailer.py'); exec(src.rstrip()[:-len('finish(sys.argv[1])')])
def glass(amp, length=1.1): # a pane bursting: a crack, then many small high rings
    n = int(length * SR); tt = np.arange(n) / SR; x = filt(rng.standard_normal(n), lo=3000) * np.exp(-tt * 26) * .5
    for _ in range(46):
        a = rng.random() ** 1.6 * .6; f = 2200 + 7000 * rng.random(); s = tt - a; x += np.where(s > 0, np.sin(2 * np.pi * f * np.maximum(s, 0)) * np.exp(-np.maximum(s, 0) * (14 + 40 * rng.random())), 0) * (.05 + .09 * rng.random()) * (1 - a)
    return x * amp
def zap(length, amp): # an arc: a rough hum that comes and goes
    n = int(length * SR); tt = np.arange(n) / SR; gate = np.repeat((rng.random(n // 1200 + 1) > .42) * (.4 + .6 * rng.random(n // 1200 + 1)), 1200)[:n]; gate = np.convolve(gate, np.ones(200) / 200, 'same')
    x = np.sign(np.sin(2 * np.pi * 100 * tt + 3 * np.sin(2 * np.pi * 37 * tt))) * .4 + rng.standard_normal(n); return filt(x, lo=1800, hi=9000) * gate * amp * np.minimum(1, (length - tt) / .1)
def drop(amp, length=1.8): n = int(length * SR); tt = np.arange(n) / SR; return np.tanh(2 * np.sin(2 * np.pi * np.cumsum(24 + 62 * np.exp(-tt * 2.6)) / SR)) * np.exp(-tt * 1.7) * amp
def clang(amp, m=62): n = int(2.2 * SR); tt = np.arange(n) / SR; return sum(np.sin(2 * np.pi * hz(m) * r * tt) * np.exp(-tt * (2 + i * 1.3)) / (1 + i * .5) for i, r in enumerate((1, 2.76, 5.4, 8.93, 1.51, 3.9))) * amp
for t in (.45, 2.65): both(t, clang(.05, 74))
both(6.0, drop(.8, 1.5)); both(6.0, clang(.16, 50)); both(7.45, glass(.5)); both(7.3, whoosh(.6, .45))
for i, t in enumerate((8, 11, 14, 17)): both(t - .06, glass(.35), 1, .35 + .1 * i); both(t, drop(.45)); both(t + 2.7, glass(.6), 1, .6 - .1 * i); both(t + 2.55, whoosh(.45, .45))
for i in range(5): both(11.5 + .25 * i, clang(.05, 74 + i * 2), 1, .3 + .1 * i)
both(17.5, zap(2.2, .1), 1, .35); both(17.9, zap(1.8, .08), 1, .7); both(20.1, zap(.8, .08)); both(22, zap(2, .09))
for i, t in enumerate(cuts): both(t - .12, whoosh(.2, .3)); both(t, clang(.05, 62 + i % 4 * 3), 1, .3 if i % 2 else .7)
both(25.8, glass(.8)); both(26, drop(.9, 2)); both(26.1, whoosh(.5, .3)); both(26.5, clang(.12, 62)); both(27.5, riser(.5, .5, 800, 11000))
both(28, drop(1.0, 2.4)); both(28, glass(.4)); both(28.7, zap(2.2, .1)); both(30, clang(.1, 62)); both(30.25, clang(.1, 65)); both(30.5, clang(.2, 50)); both(30.5, drop(.9, 2.6))
finish(sys.argv[1])
