# The three films' instruments and the last mix, played in numpy. A score sets DUR (seconds), then exec()s this file.
SR = 48000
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
CH = [[58, 62, 65], [57, 60, 65], [55, 60, 64], [57, 62, 65]]   # Bb F C Dm: brighter than the space films
ROOT = [46, 41, 48, 50]
def chord_i(t): return int((t - 6) // BAR) % 4 if t >= 6 else 3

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
def tone(m, length, amp, dec=8, h=(1, .35, .12)):
    n = int(length * SR); tt = np.arange(n) / SR
    return sum(a * np.sin(2 * np.pi * hz(m) * (i + 1) * tt) for i, a in enumerate(h)) * np.exp(-tt * dec) * np.minimum(tt / .002, 1) * amp
def dan(notes, amp, length=.42):
    n = int(length * SR); tt = np.arange(n) / SR; x = np.zeros(n)
    for m in notes:
        for d in (-.1, .1): x += saw(hz(m) * 2 ** (d / 12), tt, 30)
    k = np.exp(-tt * 9); y = filt(x, hi=2400) * k + filt(x, hi=500) * (1 - k)
    env = np.minimum(tt / .004, 1) * np.exp(-tt * (5 if length > .5 else 8)) * np.minimum(1, (length - tt) / .03)
    return y / np.abs(y).max() * env * amp
def bass(m, length, cut):
    n = int(length * SR); tt = np.arange(n) / SR; x = filt(saw(hz(m), tt, 30), hi=cut)
    return x * np.minimum(tt / .004, 1) * np.exp(-tt * 3) * np.minimum(1, (n - np.arange(n)) / (.01 * SR))
def pluck(m, amp, bright=1.0):
    n = int(.5 * SR); tt = np.arange(n) / SR; f = hz(m)
    x = sum(np.sin(2 * np.pi * f * h * tt) / h * np.exp(-tt * (7 + 10 * h / bright)) for h in range(1, 7))
    return x * np.minimum(tt / .002, 1) * amp
def mar(m, a): return tone(m, .5, a, 9, (1, 0, 0, .3, 0, 0, 0, 0, .06))
def finish(path):
    global L, R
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
