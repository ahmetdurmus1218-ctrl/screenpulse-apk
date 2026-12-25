# The trailer's score (34 s, 120 bpm, D minor): a pulse in the dark, a DAN-DAN-DAN on every shot, faster and faster, silence, the name.
import numpy as np, wave, sys, os
DUR = 34.0; exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'synth.py')).read())
CHT = [[50, 53, 57], [46, 50, 53], [41, 45, 48], [48, 52, 55]]
def ch(t): return CHT[int((t - 8) // 3) % 4]
drone = sum(saw(hz(m) * d, tt_all, 14) for m in (26, 38, 45) for d in (.997, 1.003)); env = np.interp(tt_all, [0, 2, 7.4, 7.6, 8, 20, 26, 26.05, 28, 28.1, 32, 34], [0, .6, 1, .15, .7, .9, 1.2, 0, 0, .8, .8, 0])
drone = filt(drone, hi=260) * .055 * env; L += drone; R += np.roll(drone, 700)
def heart(t, a): both(t, thump_(a)); both(t + .22, thump_(a * .6))
def thump_(a):
    n = int(.4 * SR); tt = np.arange(n) / SR; return np.sin(2 * np.pi * np.cumsum(38 + 40 * np.exp(-tt * 25)) / SR) * np.exp(-tt * 9) * a
for t in np.arange(0, 4.5, 1.0): heart(t, .9)
both(.4, tone(74, 2.5, .09, 1.5)); both(2.6, tone(77, 2.5, .09, 1.5)); both(2.4, whoosh(.5, .15))
both(4.1, riser(1.85, .5, 200, 7000)); both(4.6, impact(.4, 1.6))
for t in np.arange(4.6, 6, .125): both(t, tone(62 + int((t - 4.6) * 6), .1, .06, 30), 1, .3 if int(t * 8) % 2 else .7)
both(6.0, impact(1.1, 3)); both(6.0, braam([26, 38, 45, 50], .75, 2.0)); both(6.0, tom(33, .9)); both(7.2, riser(.8, .5, 400, 9000))
def big(t, k=1.0):
    c = ch(t); base = [c[0] - 24, c[0] - 12, c[2] - 12, c[0]]
    for i, h in enumerate((0, .25, .5)):
        last = i == 2; both(t + h, dan(base + ([c[1], c[0] + 12] if last else []), (.6 if last else .46) * k, .95 if last else .3)); both(t + h, kick(1.3), .8 if last else .6); both(t + h, tom(c[0] - 14, .5))
        if last: both(t + h, impact(.45 * k, 2))
for t in (8, 11, 14, 17, 20): both(t - .5, whoosh(.55, .35)); both(t, impact(.6, 1.6)); big(t)
# string-like ostinato, opening up; drums join shot by shot
OST = [0, 0, 2, 0, 1, 0, 2, 1]
t = 8.0; k = 0
while t < 26:
    c = ch(t); m = c[OST[k % 8]] + 12; n = int(.13 * SR); tt = np.arange(n) / SR; u = (t - 8) / 18
    x = sum(saw(hz(m + o) * d, tt, 22) for o in (0, 12) for d in (.996, 1.004)); x = filt(x, hi=900 + 4200 * u) * np.exp(-tt * 14) * np.minimum(tt / .003, 1) * (.028 + .022 * u) * (1.4 if k % 4 == 0 else 1)
    both(t, x, 1, .38 if k % 2 else .62)
    if k % 2 == 0: both(t, bass(c[0] - 12, .23, 500 + 900 * u), .22 + .12 * u)
    if t >= 11 and k % 4 == 0: both(t, kick(1.1), .7)
    if t >= 14 and k % 8 == 4: both(t, clap(), .5)
    if t >= 14 and k % 2: both(t, hat(), .14)
    if t >= 22 and k % 2 == 0: both(t, tom(38 + k % 3 * 3, .32))
    t += .125; k += 1
cuts = [21, 22, 22.5, 23, 23.5, 24, 24.25, 24.5, 24.75, 25, 25.5]
for i, t in enumerate(cuts): c = ch(t); both(t, dan([c[0] - 24, c[0] - 12, c[2] - 12, c[0], c[1]], .5, .35)); both(t, kick(1.3), .7); both(t, tom(33 + i % 3 * 2, .5)); both(t, impact(.25, .9))
both(22, riser(4.0, .55, 200, 9000))
L[int(26 * SR):int(26.45 * SR)] *= np.linspace(1, 0, int(.45 * SR)) ** 3; R[int(26 * SR):int(26.45 * SR)] *= np.linspace(1, 0, int(.45 * SR)) ** 3; L[int(26.45 * SR):] = 0; R[int(26.45 * SR):] = 0
both(26, impact(.8, 2)); both(26.5, tone(74, 2, .12, 2)); both(27, thump_(.8)); both(27.2, riser(.85, .6, 400, 9000))
both(28, impact(1.1, 4)); both(28, braam([26, 38, 45, 50, 53], .7, 4.5)); 
for i, h in enumerate((0, .25, .5)): both(30 + h, dan([26, 38, 45, 50] + ([53, 62] if i == 2 else []), .6 + .1 * (i == 2), 1.6 if i == 2 else .3)); both(30 + h, kick(1.4), .9); both(30 + h, tom(33, .6))
both(30.5, impact(1.0, 3.4)); both(30.5, shimmer(1.4, .1, 4)); both(30.5, braam([26, 38, 45, 50, 57], .6, 3.4))
t = 28.0; k = 0
while t < 33:
    c = [50, 53, 57]; both(t, tone(c[OST[k % 8]] + 24, .4, .06, 7), 1, .3 if k % 2 else .7); 
    if k % 4 == 0: both(t, kick(1), .5)
    t += .125 if t > 30 else .25; k += 1
finish(sys.argv[1])
