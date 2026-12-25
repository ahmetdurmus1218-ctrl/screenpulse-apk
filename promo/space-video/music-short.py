# The short cut's score (40 s, 120 bpm, A minor), from music.py's instruments: 0-2 riser, 2 the logo's hit,
# 4 the beat drops and stays, a DAN-DAN-DAN 0.5 s after every cut of short.js, 33-34 build, 34 logo, 38 last hit.
import numpy as np, wave, sys
SR = 48000
DUR = 40.0
N = int(SR * DUR)
BEAT = 0.5; BAR = 2.0
L = np.zeros(N); R = np.zeros(N)
rng = np.random.default_rng(5)
tt_all = np.arange(N) / SR
def hz(m): return 440 * 2 ** ((m - 69) / 12)
def add(buf, at, x, gain=1.0):
    i0 = int(round(at * SR))
    if i0 >= N or i0 + len(x) <= 0: return
    j0 = max(0, -i0); i0 = max(0, i0); n = min(len(x) - j0, N - i0)
    buf[i0:i0 + n] += x[j0:j0 + n] * gain
def both(at, x, g=1.0, pan=0.5):
    add(L, at, x, g * min(1, 2 * (1 - pan))); add(R, at, x, g * min(1, 2 * pan))
def filt(x, lo=None, hi=None):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    if lo: X *= 1 / np.sqrt(1 + (lo / np.maximum(f, 1)) ** 4)
    if hi: X *= 1 / np.sqrt(1 + (f / hi) ** 4)
    return np.fft.irfft(X, len(x))
def saw(f, tt, maxh=None):
    maxh = maxh or max(1, int(9000 / f))
    return sum(np.sin(2 * np.pi * f * h * tt) / h for h in range(1, maxh + 1))
CH = [[57, 60, 64], [53, 57, 60], [48, 52, 55], [55, 59, 62]]   # Am F C G
ROOT = [45, 41, 48, 43]
def chord_i(t): return int((t - 4) // BAR) % 4 if t >= 4 else 0

# ---------- sound design pieces ----------
def kick(punch=1.0):
    n = int(.4 * SR); tt = np.arange(n) / SR
    f = 46 + 130 * np.exp(-tt * 30); x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 6.5)
    return np.tanh(x * 1.6 * punch) + .2 * filt(rng.standard_normal(n), lo=2500) * np.exp(-tt * 200)
def clap():
    n = int(.35 * SR); tt = np.arange(n) / SR; x = filt(rng.standard_normal(n), lo=900, hi=7000)
    env = sum(np.where(tt >= d, np.exp(-(tt - d) * 70), 0) for d in (0, .01, .021)) * .5 + np.where(tt >= .03, np.exp(-(tt - .03) * 12), 0)
    return x * env / np.abs(x).max()
def hat(o=False):
    n = int((.32 if o else .06) * SR); tt = np.arange(n) / SR; x = filt(rng.standard_normal(n), lo=7500)
    return x / np.abs(x).max() * np.exp(-tt * (8 if o else 75))
def tom(m=40, amp=1):
    n = int(1.2 * SR); tt = np.arange(n) / SR; f = hz(m) * (1 + .6 * np.exp(-tt * 18))
    body = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 3.2)
    return (np.tanh(body * 1.4) + .25 * filt(rng.standard_normal(n), lo=200, hi=2000) * np.exp(-tt * 20)) * amp
def impact(amp, length=2.6):
    n = int(length * SR); tt = np.arange(n) / SR
    f = 28 + 70 * np.exp(-tt * 7); boom = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 1.8)
    crack = filt(rng.standard_normal(n), lo=1500) * np.exp(-tt * 9) * .5
    crash = filt(rng.standard_normal(n), lo=4000) * np.exp(-tt * 1.6) * .22
    return (np.tanh(boom * 1.3) + crack + crash) * amp
def braam(notes, amp, length=4.0):
    n = int(length * SR); tt = np.arange(n) / SR; x = np.zeros(n)
    for m in notes:
        for d in (-.12, 0, .12): x += saw(hz(m) * 2 ** (d / 12), tt, 40)
    bright = filt(x, hi=1600); dark = filt(x, hi=260)
    k = np.exp(-tt * 1.4); y = bright * k + dark * (1 - k)
    env = np.minimum(tt / .015, 1) * np.exp(-tt * .55) * np.minimum(1, (length - tt) / .4)
    return y / np.abs(y).max() * env * amp
def riser(length, amp, f0=300, f1=6000):
    n = int(length * SR); tt = np.arange(n) / SR; x = rng.standard_normal(n); out = np.zeros(n); seg = int(.04 * SR)
    for i in range(0, n, seg):
        c = f0 * (f1 / f0) ** (i / n); y = filt(x[i:i + seg * 2], lo=c, hi=c * 2.5)[:min(seg, n - i)]; out[i:i + len(y)] = y
    tone = np.sin(2 * np.pi * np.cumsum(120 * (16 ** (tt / length))) / SR) * .3
    e = (tt / length) ** 2.2 * np.minimum(1, (length - tt) / .015)
    return (out / (np.abs(out).max() + 1e-9) + tone) * e * amp
def whoosh(length, amp, up=True):
    n = int(length * SR); tt = np.arange(n) / SR; x = rng.standard_normal(n); out = np.zeros(n); seg = int(.02 * SR)
    for i in range(0, n, seg):
        u = i / n; c = (500 * 14 ** u) if up else (7000 / 14 ** u); y = filt(x[i:i + seg * 2], lo=c * .6, hi=c * 1.8)[:min(seg, n - i)]; out[i:i + len(y)] = y
    e = np.sin(np.pi * np.clip(tt / length, 0, 1)) ** (3 if up else 2)
    if up: e *= (tt / length) ** .6
    return out / (np.abs(out).max() + 1e-9) * e * amp
def thump(amp):
    out = np.zeros(int(.7 * SR))
    for d, a in ((0, 1.0), (.25, .7)):
        n = int(.4 * SR); tt = np.arange(n) / SR; f = 70 * np.exp(-tt * 7) + 38
        x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 9) * np.minimum(tt / .003, 1) * a
        i0 = int(d * SR); out[i0:i0 + n] += x
    return np.tanh(out * 1.5) * amp
def shimmer(length, amp, seed=1):
    r = np.random.default_rng(seed); n = int(length * SR); x = np.zeros(n)
    for _ in range(int(length * 40)):
        at = r.random() * length; m = r.choice([81, 84, 88, 91, 93, 96, 100]); k = int(.25 * SR); tt = np.arange(k) / SR
        y = np.sin(2 * np.pi * hz(m) * tt) * np.exp(-tt * 18) * np.minimum(tt / .002, 1); i0 = int(at * SR); y = y[:max(0, n - i0)]; x[i0:i0 + len(y)] += y * r.random()
    return x / (np.abs(x).max() + 1e-9) * np.minimum(1, np.arange(n) / SR / (length * .5)) * amp
def glitch(amp):
    n = int(.34 * SR); out = np.zeros(n); sl = int(.042 * SR)
    src = np.sign(np.sin(2 * np.pi * 220 * np.arange(sl) / SR)) * .5 + filt(rng.standard_normal(sl), lo=2000) * .6
    for i in range(0, n - sl, sl): out[i:i + sl] = src * (1 if (i // sl) % 2 == 0 else .5) * np.linspace(1, .3, sl)
    return np.round(out * 6) / 6 * amp

# ---------- intro ----------
drone = np.zeros(N)
for m, a in ((33, 1), (40, .6), (45, .5), (52, .25)): drone += saw(hz(m), tt_all, 12) * a * (1 + .1 * np.sin(2 * np.pi * .13 * tt_all + m))
drone = filt(drone, hi=420) * .06 * np.clip(tt_all / .4, 0, 1) * np.clip((5 - tt_all) / 1.5, 0, 1)
L += drone; R += np.roll(drone, 300)
both(0.0, impact(.45, 1.6)); both(0.0, riser(2.0, .4)); both(.9, whoosh(1.1, .22))
t = .5
while t < 1.97: both(t, tom(33, .3 + .3 * t / 2)); t += .25 if t < 1.25 else .125
both(2.0, impact(1.0)); both(2.0, braam([33, 40, 45, 48], .55, 3.5)); both(2.0, kick(1.3), .85); both(2.5, kick(1.2), .6); both(2.5, tom(40, .45))
both(3.0, riser(1.0, .4, 500, 9000)); both(3.2, whoosh(.8, .26))
for i in range(8): both(3.0 + i * .125, clap(), .05 + .25 * (i / 8) ** 2)
both(4.0, impact(1.0, 3.0)); both(4.0, braam([33, 40, 45, 48], .45, 3.0)); both(4.0, kick(1.4), .9)

# ---------- groove ----------
K, CL, HC, HO = kick(), clap(), hat(), hat(True)
duck = np.ones(N)
def kick_at(t, g=.9):
    both(t, K, g); i0 = int(t * SR); m = min(int(.4 * SR), N - i0); tt = np.arange(m) / SR
    duck[i0:i0 + m] = np.minimum(duck[i0:i0 + m], 1 - .6 * np.exp(-tt * 9))
FEATURES = [4, 10, 16, 20, 24, 28, 31, 34]   # the cuts of short.js
ACCENTS = [7.7, 13.75, 21.75]
FILLS = [9.0, 15.0, 19.0, 23.0, 27.0, 30.0]
HITS = (.5, .75, 1.0)
def ON(t): return 4.0 <= t < 33.5 or 34.0 <= t < 38.0
def dan(notes, amp, length=.42):
    n = int(length * SR); tt = np.arange(n) / SR; x = np.zeros(n)
    for m in notes:
        for d in (-.1, .1): x += saw(hz(m) * 2 ** (d / 12), tt, 30)
    k = np.exp(-tt * 9); y = filt(x, hi=2400) * k + filt(x, hi=500) * (1 - k)
    env = np.minimum(tt / .004, 1) * np.exp(-tt * (5 if length > .5 else 8)) * np.minimum(1, (length - tt) / .03)
    return y / np.abs(y).max() * env * amp
t = 4.0; b = 0
while t < 38.0 - 1e-6:
    if ON(t):
        kick_at(t, .97)
        if b % 2: both(t, CL, .43)
    t += BEAT; b += 1
t = 4.0; k = 0
while t < 38.0 - 1e-6:
    if ON(t):
        if k % 4 == 2: both(t, HO, .15, .6)
        else: both(t, HC, [.21, .092, .15, .092][k % 4], .42 if k % 2 else .58)
    t += BEAT / 4; k += 1
for f in FILLS:
    for i in range(8): both(f + i * .125, CL, .06 + .12 * i / 8)
for i in range(16): both(33.0 + i * .0625, CL, .05 + .3 * (i / 16) ** 2)
def bass(m, length, cut):
    n = int(length * SR); tt = np.arange(n) / SR; x = filt(saw(hz(m), tt, 30), hi=cut)
    return x * np.minimum(tt / .004, 1) * np.exp(-tt * 3) * np.minimum(1, (n - np.arange(n)) / (.01 * SR))
t = 4.0; k = 0
while t < 38.0 - 1e-6:
    if ON(t): both(t, bass(ROOT[chord_i(t)] - 12 + (12 if k % 4 == 3 else 0), BEAT / 2 * .95, 900), .32)
    t += BEAT / 2; k += 1
padL = np.zeros(N); padR = np.zeros(N)
for bar in range(1, 20):
    t0 = bar * BAR; last = bar == 19; ch = CH[0] if last else CH[chord_i(t0)]
    n = int((2.0 if last else BAR + .5) * SR); tt = np.arange(n) / SR
    env = np.minimum(tt / .1, 1) * np.minimum(1, np.maximum(0, (n / SR - tt) / (1.6 if last else .5)))
    for m in ch + [ch[0] + 12]:
        for det, side in ((-10, 0), (10, 1)): add(padL if side == 0 else padR, t0, saw(hz(m) * 2 ** (det / 1200), tt, 10) * env * .017)
L += filt(padL, hi=3200) * duck; R += filt(padR, hi=3200) * duck
def pluck(m, amp, bright=1.0):
    n = int(.5 * SR); tt = np.arange(n) / SR; f = hz(m)
    x = sum(np.sin(2 * np.pi * f * h * tt) / h * np.exp(-tt * (7 + 10 * h / bright)) for h in range(1, 7))
    return x * np.minimum(tt / .002, 1) * amp
PAT = [0, 2, 1, 2, 3, 2, 1, 2, 0, 2, 1, 3, 2, 1, 0, 1]
t = 4.0; k = 0
while t < 39.0 - 1e-6:
    if ON(t) or t >= 38.0:
        ch = CH[0] if t >= 38 else CH[chord_i(t)]; notes = [ch[0] + 12, ch[1] + 12, ch[2] + 12, ch[0] + 24]
        # an octave higher from the Watt scenes on: the energy keeps growing
        m = notes[PAT[k % 16]] + (12 if t >= 24 and k % 8 >= 4 else 0); a = .088 * (1.3 if k % 4 == 0 else 1) * (.6 if t >= 38 else 1)
        pan = .5 + .3 * np.sin(k * .7); x = pluck(m, a, 1.2); add(L, t, x, (1 - pan) * 1.4); add(R, t, x, pan * 1.4)
    t += BEAT / 4; k += 1
def stab_run(t, end):
    while t < end:
        ch = CH[chord_i(t)]; n = int(.22 * SR); tt = np.arange(n) / SR; x = np.zeros(n)
        for m in ch:
            for d in (-15, -5, 5, 15): x += saw(hz(m + 12) * 2 ** (d / 1200), tt, 14)
        x = filt(x, hi=3800) * np.exp(-tt * 14) * .013
        add(L, t, x, 1); add(R, t + .008, x, 1); t += BEAT
stab_run(4.25, 33.5); stab_run(34.25, 38.0)
for S in FEATURES:
    ch = CH[chord_i(S)]; notes = [ch[0] - 24, ch[0] - 12, ch[2] - 12, ch[0]]; big = S in (4, 34)
    for i, h in enumerate(HITS):
        last = i == 2
        both(S + h, dan(notes if not last else notes + [ch[1]], (.5 if last else .4) * (1.15 if big else 1), .9 if last else .32))
        both(S + h, kick(1.25), .7 if last else .55); both(S + h, tom(ch[0] - 24 + (0 if not last else 7), .45 if last else .32))
        if last: both(S + h, impact(.3 if not big else .45, 1.6))
for A in ACCENTS:
    ch = CH[chord_i(A)]; both(A, dan([ch[0] - 24, ch[0] - 12, ch[2] - 12, ch[0], ch[1]], .5, .9)); both(A, kick(1.3), .75); both(A, tom(ch[0] - 17, .45)); both(A, impact(.35, 1.6)); both(A + .02, shimmer(.7, .06, int(A)))
for S in FEATURES[1:-1]: both(S - .5, whoosh(.55, .28)); both(S, impact(.32, 1.5))
both(17.25, dan([57, 64, 69], .3, .5)); both(16.6, shimmer(1.0, .08, 3))   # the fourth look
both(31.0, shimmer(.9, .08, 11))
both(33.0, riser(1.0, .9, 200, 9000)); both(33.3, whoosh(.7, .32)); both(34.0, impact(1.0, 3.0)); both(34.0, braam([29, 36, 41, 45], .5, 3.5)); both(34.0, kick(1.4), .9); both(34.05, shimmer(.9, .08, 7))
for at in (37.5, 37.75): both(at, tom(33, .5))
both(37.0, riser(1.0, .28)); both(38.0, impact(1.0, 2.0)); both(38.0, braam([33, 40, 45, 48, 52], .55, 2.0)); both(38.0, kick(1.4), .9)

# ---------- reverb + master ----------
irn = int(2.4 * SR); ir = rng.standard_normal(irn) * np.exp(-np.arange(irn) / SR * 2.4); ir[:int(.015 * SR)] = 0; ir /= np.sqrt((ir ** 2).sum())
def conv(x, h):
    n_ = 1 << int(np.ceil(np.log2(len(x) + len(h)))); return np.fft.irfft(np.fft.rfft(x, n_) * np.fft.rfft(h, n_), n_)[:len(x)]
L = L + .22 * conv(filt(L, lo=250), ir); R = R + .22 * conv(filt(R, lo=250), np.roll(ir, 211))
fade = np.minimum(1, tt_all / .03) * np.clip((DUR - tt_all) / .6, 0, 1)
L *= fade; R *= fade
g = 1.7 / max(np.abs(L).max(), np.abs(R).max())
L = np.tanh(L * g) * .9; R = np.tanh(R * g) * .9
m = max(np.abs(L).max(), np.abs(R).max()) / .93; L /= m; R /= m
with wave.open(sys.argv[1], 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.clip(np.stack([L, R], 1), -1, 1) * 32767).astype('<i2').tobytes())
print('ok')
