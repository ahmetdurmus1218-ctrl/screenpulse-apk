# The questions film's score (48 s, 120 bpm, F major / D minor). times.json holds the cuts, shared with film.js.
# Each question: the drums thin out and the words tick; its answer: DAN-DAN-DAN and the whole band back in.
import numpy as np, wave, sys, json, os
T = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'times.json')))
DUR = 48.0; exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'synth.py')).read())

# ---------- the day drains away (0-5.5) ----------
both(0, impact(.8, 1.8)); both(0, tone(74, 1.5, .16, 3)); both(0, tone(81, 1.5, .1, 3))
drone = sum(saw(hz(m), tt_all, 12) * a for m, a in ((38, 1), (45, .6), (50, .4)))
drone = filt(drone, hi=500) * .06 * np.clip(tt_all / 1, 0, 1) * np.clip((5.6 - tt_all) / .3, 0, 1); L += drone; R += np.roll(drone, 400)
# a clock running faster and faster, its pitch going down with the battery
t = .5; k = 0
while t < 3.45:
    u = (t - .5) / 3; m = 86 - 24 * u
    both(t, tone(m, .2, .13, 22), 1, .35 if k % 2 else .65); both(t, hat(), .12)
    if k % 4 == 0: both(t, thump(.4))
    t += .125 if u < .6 else .0625; k += 1
both(.5, riser(3.0, .4, 200, 5000))
both(3.5, impact(1.0, 1.2)); both(3.5, tom(38, .8)); both(3.5, braam([38, 41, 45], .4, 1.0))
# "Nereye gitti?"
for i, h in enumerate((4.0, 4.25)): both(h, tom(38 - 3 * i, .7)); both(h, clap(), .35)
both(4.25, impact(.8, 1.4)); both(4.6, riser(.9, .6, 400, 9000)); both(4.9, whoosh(.65, .3))
both(5.5, impact(1.0, 3.0)); both(5.5, braam([34, 41, 46, 50], .4, 2.4))

K, CL, HC, HO = kick(), clap(), hat(), hat(True)
duck = np.ones(N)
def kick_at(t, g=.9):
    both(t, K, g); i0 = int(t * SR); m = min(int(.4 * SR), N - i0); tt = np.arange(m) / SR
    duck[i0:i0 + m] = np.minimum(duck[i0:i0 + m], 1 - .6 * np.exp(-tt * 9))
HITS = (0, .25, .5)
QS = ['q1', 'q2', 'q3', 'q4', 'q5', 'q6', 'q7']; A = T['answer']
def ASK(t): return any(T[q] <= t < T[q] + (1.5 if q == 'q6' else 1.0 if q == 'q7' else A) - 1e-6 for q in QS)
def ANS(q): return T[q] + (1.5 if q == 'q6' else 1.0 if q == 'q7' else A)
END = 46.0
t = 5.5; b = 0
while t < END - 1e-6:
    ask = ASK(t)
    kick_at(t, .7 if ask else .97)
    if int(round((t - 5.5) / BEAT)) % 2 and not ask: both(t, CL, .45)
    t += BEAT
t = 5.5; k = 0
while t < END - 1e-6:
    if not ASK(t):
        if k % 4 == 2: both(t, HO, .16, .6)
        else: both(t, HC, [.2, .09, .15, .09][k % 4], .42 if k % 2 else .58)
        if k % 8 in (3, 6): both(t, tone(98, .05, .05, 60), 1, .3)   # a wood-block-like click
    t += BEAT / 4; k += 1
t = 5.5; k = 0
while t < END - 1e-6:
    r = ROOT[chord_i(t)] - 12
    if ASK(t):
        if k % 2 == 0: both(t, bass(r, BEAT * .9, 400), .26)
    elif k % 4 != 0 or True: both(t, bass(r + (12 if k % 4 in (2, 3) else 0), BEAT / 2 * .9, 1100), .32)
    t += BEAT / 2; k += 1
padL = np.zeros(N); padR = np.zeros(N)
for bar in range(3, 24):
    t0 = bar * BAR; last = bar == 23; ch = CH[1] if last else CH[chord_i(t0)]; n = int((2.0 if last else BAR + .4) * SR); tt = np.arange(n) / SR
    env = np.minimum(tt / .06, 1) * np.minimum(1, np.maximum(0, (n / SR - tt) / (1.5 if last else .4)))
    for m in ch + [ch[0] + 12]:
        for det, side in ((-9, 0), (9, 1)): add(padL if side == 0 else padR, t0, saw(hz(m) * 2 ** (det / 1200), tt, 12) * env * .018)
openness = np.ones(N)
for q in QS:
    i0, i1 = int(T[q] * SR), int(ANS(q) * SR); openness[i0:i1] = np.linspace(.05, .5, i1 - i0)
L += (filt(padL, hi=3800) * openness + filt(padL, hi=600) * (1 - openness)) * duck; R += (filt(padR, hi=3800) * openness + filt(padR, hi=600) * (1 - openness)) * duck
PAT = [0, 2, 1, 2, 3, 2, 1, 2, 0, 2, 1, 3, 2, 1, 0, 1]
# marimba: the tune, an octave up from the fourth question on
TUNE = [0, 2, 3, 2, 1, 2, 3, 1, 0, 2, 3, 2, 4, 3, 2, 1]
t = 5.5; k = 0
while t < END - 1e-6:
    ch = CH[chord_i(t)]; ns = [ch[0], ch[1], ch[2], ch[0] + 12, ch[1] + 12]; m = ns[TUNE[k % 16]] + 12
    if ASK(t):
        if k % 2 == 0: both(t, mar(m - 12, .09), 1, .5)
    else:
        both(t, mar(m, .17 if k % 4 == 0 else .12), 1, .5 + .3 * np.sin(k * .9))
        if t >= T['q4'] and k % 2 == 0: both(t, pluck(m + 12, .06), 1, .5 - .3 * np.sin(k * .9))
    t += BEAT / 4; k += 1
# off-beat stabs in the answers
t = 5.75
while t < END:
    if not ASK(t):
        ch = CH[chord_i(t)]; n = int(.22 * SR); tt = np.arange(n) / SR; x = sum(saw(hz(m + 12) * 2 ** (d / 1200), tt, 14) for m in ch for d in (-15, -5, 5, 15))
        x = filt(x, hi=4200) * np.exp(-tt * 14) * .013; add(L, t, x); add(R, t + .008, x)
    t += BEAT
def big(at, k=1.0):
    ch = CH[chord_i(at)]; notes = [ch[0] - 24, ch[0] - 12, ch[2] - 12, ch[0]]
    for i, h in enumerate(HITS):
        last = i == 2
        both(at + h, dan(notes + ([ch[1], ch[0] + 12] if last else []), (.52 if last else .42) * k, .9 if last else .3)); both(at + h, kick(1.25), .65 if last else .5)
        both(at + h, tom(ch[0] - 24 + (7 if last else 0), .42 if last else .3))
        if last: both(at + h, impact(.34 * k, 1.6)); both(at + h, shimmer(.7, .06, int(at)))
for q in QS:
    both(T[q] - .4, whoosh(.45, .3)); both(T[q], impact(.4, 1.2))
    for i in range(4): both(T[q] + .1 * i, tone(79 + 2 * i, .12, .07, 30))      # the words come in
    both(ANS(q) - .5, riser(.5, .35, 600, 9000)); big(ANS(q))
big(6.0, 1.1); big(T['fin'], 1.15)
for a in json.loads(json.dumps(T.get('accents', []))): 
    ch = CH[chord_i(a)]; both(a, dan([ch[0] - 24, ch[0] - 12, ch[2] - 12, ch[0], ch[1]], .42, .7)); both(a, kick(1.3), .6); both(a, impact(.25, 1.2))
both(T['fin'] - .6, whoosh(.65, .35)); both(T['fin'], impact(1.0, 3.0)); both(T['fin'], braam([34, 41, 46, 50], .4, 2.6))
both(45.2, riser(.8, .4)); both(46.0, impact(1.0, 2.0)); both(46.0, braam([29, 41, 45, 48, 53], .5, 2.0)); both(46.0, kick(1.4), .9); both(46.0, shimmer(1.2, .1, 9))

finish(sys.argv[1])
