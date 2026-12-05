# Cinematic electronic score for the space promo, 120 bpm, A minor, 60 s.
# 0-6 mysterious drone + heartbeats + riser; 6 impact (logo); 8-22 half-time groove;
# 22-48 full beat (more layers from 30 and 38); 48-50 drop-out + riser; 50 peak; 56 final hit.
import numpy as np, wave, sys
SR = 48000
DUR = 86.0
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
def chord_i(t): return int((t - 8) // BAR) % 4 if t >= 8 else 0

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

# ---------- intro: drone, wind, heartbeats ----------
n = N; drone = np.zeros(n)
for m, a in ((33, 1), (40, .6), (45, .5), (52, .25)):
    drone += saw(hz(m), tt_all, 12) * a * (1 + .1 * np.sin(2 * np.pi * .13 * tt_all + m))
drone = filt(drone, hi=420) * .05
denv = np.clip(tt_all / 2.0, 0, 1) * (1 - np.clip((tt_all - 6) / .2, 0, 1)) + np.clip((tt_all - 6) / .3, 0, 1) * np.clip((9 - tt_all) / 3, 0, 1) * .6
L += drone * denv; R += np.roll(drone, 300) * denv
wind = filt(rng.standard_normal(N), lo=200, hi=1800) * .025 * np.clip(tt_all / 2, 0, 1) * np.clip((8 - tt_all) / 2, 0, 1)
L += wind; R += np.roll(wind, 1777)
for at, a in ((1.0, .9), (3.0, 1.0)): both(at, thump(a))
both(3.5, riser(2.5, .3)); both(4.6, whoosh(1.4, .18))
# accelerating low pulse 4-6
t = 4.0
while t < 5.97:
    both(t, tom(33, .35 + .25 * (t - 4) / 2)); t += .25 if t < 5 else .125
both(6.0, impact(.95)); both(6.0, braam([33, 40, 45, 48], .5, 4.5)); both(6.0, kick(1.3), .8)
both(7.3, riser(.7, .3, 600, 9000)); both(7.2, whoosh(.8, .24)); both(8.0, impact(1.0, 3.0)); both(8.0, braam([33, 40, 45, 48], .45, 3.5)); both(8.0, kick(1.4), .9)

# ---------- groove ----------
K, CL, HC, HO = kick(), clap(), hat(), hat(True)
duck = np.ones(N)
def kick_at(t, g=.9):
    both(t, K, g); i0 = int(t * SR); m = min(int(.4 * SR), N - i0); tt = np.arange(m) / SR
    duck[i0:i0 + m] = np.minimum(duck[i0:i0 + m], 1 - .6 * np.exp(-tt * 9))
# energy: 8-20 groove, 20-22 build, 22 DROP, full beat to 56, 56-58 build, 58 logo hit + beat, 64 final hit, ring-out.
# Every feature gets a "DAN-DAN-DAN" accent 0.5 s after its cut (the caption lands on the third hit).
FEATURES = [8, 14, 18, 24, 28, 34, 40, 44, 48, 52, 56, 60, 64, 68, 72, 76]
ACCENTS = [11.7, 21.5]
def FULL(t): return 8.0 <= t < 30.0 or 32.0 <= t < 74.5
def GAP(t): return 74.5 <= t < 76.5
HITS = (.5, .75, 1.0)
def dan(notes, amp, length=.42):
    n = int(length * SR); tt = np.arange(n) / SR; x = np.zeros(n)
    for m in notes:
        for d in (-.1, .1): x += saw(hz(m) * 2 ** (d / 12), tt, 30)
    k = np.exp(-tt * 9); y = filt(x, hi=2400) * k + filt(x, hi=500) * (1 - k)
    env = np.minimum(tt / .004, 1) * np.exp(-tt * (5 if length > .5 else 8)) * np.minimum(1, (length - tt) / .03)
    return y / np.abs(y).max() * env * amp
t = 8.0; b = 0
while t < 74.5 - 1e-6:
    beat = b % 4
    if FULL(t):
        kick_at(t, .95)
        if beat in (1, 3): both(t, CL, .42)
    else:
        if beat == 0: kick_at(t, .8)
    t += BEAT; b += 1
t = 76.5; b = 1
while t < 81.9:
    kick_at(t, 1.0)
    if b % 2 == 1: both(t, CL, .45)
    t += BEAT; b += 1
# hats
t = 8.0; k = 0
while t < 82.0 - 1e-6:
    if GAP(t): t += BEAT / 4; k += 1; continue
    if FULL(t) or t >= 76.5:
        acc = [.5, .22, .36, .22][k % 4]
        if k % 4 == 2: both(t, HO, .15, .6)
        else: both(t, HC, .21 * acc / .5, .42 if k % 2 else .58)
    elif k % 2 == 0: both(t, HC, .13 if k % 4 else .17, .45)
    t += BEAT / 4; k += 1
# builds and fills
for i in range(16): both(30.0 + i * .125, CL, .05 + .3 * (i / 16) ** 2)
for i in range(16): both(74.0 + i * .125, CL, .05 + .3 * (i / 16) ** 2)
for f in (13.0, 39.0, 47.0, 55.0, 63.0, 71.0):
    for i in range(8): both(f + i * .125, CL, .06 + .12 * i / 8)
# bass
def bass(m, length, cut):
    n = int(length * SR); tt = np.arange(n) / SR; x = filt(saw(hz(m), tt, 30), hi=cut)
    return x * np.minimum(tt / .004, 1) * np.exp(-tt * 3) * np.minimum(1, (n - np.arange(n)) / (.01 * SR))
t = 8.0; k = 0
while t < 82.0 - 1e-6:
    r = ROOT[chord_i(t)] - 12
    if 74.5 <= t < 76.0: t += BEAT; k += 1; continue
    if FULL(t) or t >= 76.0:
        both(t, bass(r + (12 if k % 4 == 3 else 0), BEAT / 2 * .95, 900), .3); t += BEAT / 2
    else:
        if k % 4 == 0: both(t, bass(r, BEAT * 1.9, 500), .3)
        t += BEAT
    k += 1
# pad all the way, held Am at the end
padL = np.zeros(N); padR = np.zeros(N)
for bar in range(4, 42):
    t0 = bar * BAR; ch = CH[chord_i(t0)]; last = bar == 41
    n = int((4.0 if last else BAR + .5) * SR); tt = np.arange(n) / SR
    env = np.minimum(tt / .1, 1) * np.minimum(1, np.maximum(0, (n / SR - tt) / (3.0 if last else .5)))
    for m in ch + [ch[0] + 12]:
        for det, side in ((-10, 0), (10, 1)):
            add(padL if side == 0 else padR, t0, saw(hz(m) * 2 ** (det / 1200), tt, 10) * env * .016)
bright = np.clip((tt_all - 6) / 3, 0, 1) * (1 - .6 * np.clip(1 - np.abs(tt_all - 31) / 1.2, 0, 1))
pl = filt(padL, hi=700) * (1 - bright) + filt(padL, hi=3200) * bright
pr = filt(padR, hi=700) * (1 - bright) + filt(padR, hi=3200) * bright
pad_env = np.clip((tt_all - 7.5) / 1, 0, 1) * np.clip((85.8 - tt_all) / 3.5, 0, 1)
L += pl * pad_env * duck; R += pr * pad_env * duck
# arpeggio
def pluck(m, amp, bright=1.0):
    n = int(.5 * SR); tt = np.arange(n) / SR; f = hz(m)
    x = sum(np.sin(2 * np.pi * f * h * tt) / h * np.exp(-tt * (7 + 10 * h / bright)) for h in range(1, 7))
    return x * np.minimum(tt / .002, 1) * amp
PAT = [0, 2, 1, 2, 3, 2, 1, 2, 0, 2, 1, 3, 2, 1, 0, 1]
t = 8.0; k = 0
while t < 84.0 - 1e-6:
    full = FULL(t) or t >= 76.0
    if (not full and k % 2) or 74.5 <= t < 76.0: t += BEAT / 4; k += 1; continue
    ch = CH[chord_i(t)]; notes = [ch[0] + 12, ch[1] + 12, ch[2] + 12, ch[0] + 24]
    m = notes[PAT[k % 16]]; a = (.085 if full else .065) * (1.3 if k % 4 == 0 else 1) * (.6 if t >= 82 else 1)
    pan = .5 + .3 * np.sin(k * .7); x = pluck(m, a, 1.2 if full else .6)
    add(L, t, x, (1 - pan) * 1.4); add(R, t, x, pan * 1.4)
    t += BEAT / 4; k += 1
# off-beat supersaw stabs 22-48 and 50-56
def stab_run(t, end):
    while t < end:
        ch = CH[chord_i(t)]; n = int(.22 * SR); tt = np.arange(n) / SR; x = np.zeros(n)
        for m in ch:
            for d in (-15, -5, 5, 15): x += saw(hz(m + 12) * 2 ** (d / 1200), tt, 14)
        x = filt(x, hi=3800) * np.exp(-tt * 14) * .013
        add(L, t, x, 1); add(R, t + .008, x, 1); t += BEAT
stab_run(8.25, 30.0); stab_run(32.25, 74.0); stab_run(76.75, 82.0)
# DAN-DAN-DAN on every feature
for S in FEATURES:
    ch = CH[chord_i(S)]; notes = [ch[0] - 24, ch[0] - 12, ch[2] - 12, ch[0]]
    big = S in (8, 76)
    for i, h in enumerate(HITS):
        last = i == 2
        both(S + h, dan(notes if not last else notes + [ch[1]], (.5 if last else .4) * (1.15 if big else 1), .9 if last else .32))
        both(S + h, kick(1.25), .7 if last else .55)
        both(S + h, tom(ch[0] - 24 + (0 if not last else 7), .45 if last else .32))
        if last: both(S + h, impact(.3 if not big else .45, 1.6))
# single accents: "your phone doesn't show this", "easy on the battery"
for A in ACCENTS:
    ch = CH[chord_i(A)]; notes = [ch[0] - 24, ch[0] - 12, ch[2] - 12, ch[0], ch[1]]
    both(A, dan(notes, .5, .9)); both(A, kick(1.3), .75); both(A, tom(ch[0] - 17, .45)); both(A, impact(.35, 1.6)); both(A + .02, shimmer(.7, .06, int(A)))
# sfx on the cuts (whooshes into each cut, small hits on them)
for at, ln, a in ((13.3, .75, .22), (17.5, .55, .28), (23.0, 1.0, .3), (27.5, .55, .26), (39.45, .55, .28), (43.3, .75, .26), (47.5, .55, .22), (51.5, .55, .24), (55.45, .55, .26), (59.35, .7, .22), (67.5, .55, .26), (71.4, .6, .26)):
    both(at, whoosh(ln, a))
both(30.0, riser(2.0, .5, 200, 9000)); both(31.6, whoosh(.45, .3)); both(32.0, impact(1.0, 3.0)); both(32.0, braam([33, 40, 45, 48], .5, 3.5)); both(32.0, kick(1.4), .9)
both(50.85, glitch(.22)); both(51.0, riser(1.0, .2))
both(59.3, shimmer(1.1, .1, 3)); both(60.0, shimmer(.8, .07, 4))
both(62.9, whoosh(1.1, .35, False)); both(64.0, impact(.4, 1.8)); both(68.0, impact(.4, 1.8)); both(68.0, shimmer(.9, .07, 11)); both(72.0, impact(.45, 1.8)); both(72.0, shimmer(.9, .07, 12))
both(74.0, riser(2.0, .55, 200, 9000)); both(75.2, whoosh(.8, .3))
both(76.0, impact(1.0, 3.0)); both(76.0, braam([29, 36, 41, 45], .5, 4.0)); both(76.0, kick(1.4), .9); both(76.05, shimmer(.9, .08, 7))
for at, m in ((81.5, 33), (81.75, 33)): both(at, tom(m, .5))
both(81.0, riser(1.0, .25)); both(82.0, impact(1.0, 4.0)); both(82.0, braam([33, 40, 45, 48, 52], .55, 4.0)); both(82.0, kick(1.4), .9)
for t0, ch in ((76, CH[1]), (78, CH[2]), (80, CH[3]), (82, CH[0])):
    length = 2.2 if t0 < 82 else 3.9; n = int(length * SR); tt = np.arange(n) / SR; x = np.zeros(n)
    for m in ch + [ch[0] - 12]:
        for d in (-14, -6, 6, 14): x += saw(hz(m) * 2 ** (d / 1200), tt, 16)
    env = np.minimum(tt / .05, 1) * np.minimum(1, (length - tt) / (.3 if t0 < 82 else 3.2))
    x = filt(x, hi=3400) * env * .018
    add(L, t0, x); add(R, t0 + .01, x)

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
