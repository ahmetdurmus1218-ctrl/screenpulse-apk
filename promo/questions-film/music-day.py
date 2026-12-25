# The day's score (34 s, 120 bpm, C major): birds-early marimba at dawn, a walking band by day, a wide night. A DAN-DAN-DAN at every chapter.
import numpy as np, wave, sys, os
DUR = 34.0; exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'synth.py')).read())
P = [[60, 64, 67], [55, 59, 62], [57, 60, 64], [53, 57, 60]]; C = [3.5, 8, 12.5, 17.5, 22, 26.5, 30]
def ch(t): return P[int(t // 2) % 4]
duck = np.ones(N); K, CL, HC = kick(), clap(), hat()
def sidekick(t, g):
    both(t, K, g); i0 = int(t * SR); m = min(int(.4 * SR), N - i0); duck[i0:i0 + m] = np.minimum(duck[i0:i0 + m], 1 - .5 * np.exp(-np.arange(m) / SR * 9))
def big(t, k=1.0):
    c = ch(t); base = [c[0] - 24, c[0] - 12, c[2] - 12, c[0]]
    for i, h in enumerate((0, .25, .5)):
        last = i == 2; both(t + h, dan(base + ([c[1], c[0] + 12] if last else []), (.5 if last else .4) * k, .9 if last else .3)); both(t + h, kick(1.25), .6); both(t + h, tom(c[0] - 24, .35))
        if last: both(t + h, impact(.32 * k, 1.6)); both(t + h, shimmer(.8, .06, int(t)))
# dawn
for i, t in enumerate(np.arange(0, 3.5, .25)): c = ch(t); both(t, mar(c[i % 3] + 12 + 12 * (i % 6 == 5), .13), 1, .35 + .3 * (i % 2))
both(0, shimmer(2.5, .07, 1)); both(.4, impact(.4, 2.2)); both(2.5, riser(1.0, .4))
TUNE = [0, 1, 2, 4, 2, 1, 2, 0, 3, 4, 2, 1, 2, 4, 5, 4]
t = 3.5; k = 0
while t < 32 - 1e-6:
    c = ch(t); ns = [c[0], c[1], c[2], c[0] + 12, c[1] + 12, c[2] + 12]; full = 8 <= t < 26.5 or t >= 30.5
    if k % 4 == 0: sidekick(t, .85)
    if k % 8 == 4: both(t, CL, .4)
    if k % 2 or full: both(t, HC, [.1, .08, .16, .08][k % 4], .4 if k % 2 else .6)
    if k % 2 == 0: both(t, bass(c[0] - 24 + (12 if k % 8 in (6,) else 0), .24, 1000), .32)
    both(t, mar(ns[TUNE[k % 16]] + 12, .17 if k % 4 == 0 else .11), 1, .5 + .3 * np.sin(k * .8))
    if full and k % 2 == 0: both(t, pluck(ns[TUNE[(k + 5) % 16]] + 24, .06), 1, .5 - .3 * np.sin(k))
    if full and k % 4 == 2:
        n = int(.24 * SR); tt = np.arange(n) / SR; x = filt(sum(saw(hz(m + 12) * d, tt, 14) for m in c for d in (.994, 1.006)), hi=3800) * np.exp(-tt * 12) * .02; both(t, x)
    t += .125; k += 1
pad = np.zeros(N)
for b in np.arange(2, 34, 2.0):
    c = ch(b); n = int(2.4 * SR); tt = np.arange(n) / SR; e = np.minimum(tt / .1, 1) * np.clip((2.4 - tt) / .4, 0, 1)
    for m in c + [c[0] + 12]: 
        for d in (.995, 1.005): add(pad, b, saw(hz(m) * d, tt, 10) * e * .018)
pad = filt(pad, hi=2600) * duck; L += pad; R += np.roll(pad, 500)
for t in C:
    both(t - .45, whoosh(.5, .3)); big(t, 1.15 if t >= 30 else 1.0)
for t in (27.25, 27.5): both(t, impact(.2, 1))
both(29.2, riser(.8, .4)); both(32, dan([36, 48, 55, 60, 64, 72], .6, 1.8)); both(32, kick(1.4), .9); both(32, impact(.8, 2)); both(32, shimmer(1.4, .1, 3))
finish(sys.argv[1])
