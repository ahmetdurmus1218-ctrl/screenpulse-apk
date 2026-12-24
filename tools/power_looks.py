# Writes res/drawable/power_*.xml, the moving parts of the Watt widgets' four looks
# (run: python3 tools/power_looks.py): ring, wave, lightning, filling battery, each in amber
# (_in: into the battery) and blue (_out: out of it).
# power_<part>_<way> is the still vector (Honor, Huawei), power_<part>_move_<way> plays it.
# Everything repeats without a jump: a wave is two periods long and slides by exactly one.
import math, os
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app/src/main/res/drawable')
NOTE = '<!-- Written by tools/power_looks.py, don\'t edit by hand. -->'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
COLORS = {'in': dict(line='FFB72E', deep='FF7A1F', top='FFD666', spark='FFF1B8'),
          'out': dict(line='2FC0DA', deep='1C5FB8', top='8FE6F2', spark='D6F8FC')}

def save(name, xml):
    open(os.path.join(OUT, name + '.xml'), 'w').write('<?xml version="1.0" encoding="utf-8"?>\n' + NOTE + '\n' + xml.strip() + '\n')

def anim(prop, a, b, ms, extra=''):
    return (f'<objectAnimator android:duration="{ms}" android:interpolator="@android:interpolator/linear" android:propertyName="{prop}" '
            f'android:repeatCount="infinite" android:valueFrom="{a:g}" android:valueTo="{b:g}" android:valueType="floatType"{extra} />')

def moving(part, way, w, h, body, targets, aapt=False):
    save(f'power_{part}_{way}', f'''<vector {NS}{' xmlns:aapt="http://schemas.android.com/aapt"' if aapt else ''}
    android:width="{w}dp" android:height="{h}dp" android:viewportWidth="{w}" android:viewportHeight="{h}">
{body}
</vector>''')
    t = '\n'.join(f'''    <target android:name="{n}">
        <aapt:attr name="android:animation">
            <set>{''.join(a)}</set>
        </aapt:attr>
    </target>''' for n, a in targets)
    save(f'power_{part}_move_{way}', f'''<animated-vector {NS} xmlns:aapt="http://schemas.android.com/aapt"
    android:drawable="@drawable/power_{part}_{way}">
{t}
</animated-vector>''')

def stroke(d, color, width, alpha=1.0, extra=''):
    return (f'<path android:pathData="{d}" android:strokeColor="#{color}" android:strokeWidth="{width:g}" '
            f'android:strokeAlpha="{alpha:g}" android:strokeLineCap="round" android:strokeLineJoin="round"{extra} />')

W = 160  # one period of every wave
def wave(y, amp, phase, second=0.0):
    pts = [(x, y + amp * math.sin(2 * math.pi * x / W + phase) + second * math.sin(4 * math.pi * x / W + phase * 2)) for x in range(-W, W + 9, 8)]
    return 'M' + 'L'.join(f'{x},{v:.2f}' for x, v in pts)

BOLT = [(1.5, -8), (-5, 1.2), (-.6, 1.2), (-1.8, 8), (5, -1.6), (.6, -1.6)]
def bolt(cx, cy, s): return 'M' + 'L'.join(f'{cx + x * s:.2f},{cy + y * s:.2f}' for x, y in BOLT) + 'Z'
def circle(cx, cy, r): return f'M{cx - r:.2f},{cy:.2f}a{r},{r} 0 1,0 {2 * r},0a{r},{r} 0 1,0 {-2 * r},0'

for way, c in COLORS.items():
    # The wave: five strands, each with a spark running along it.
    body, targets = [], []
    for i in range(5):
        d = wave(13 + i * 9, 7 - i * .6, i * .55, 1.6)
        # A soft glint, no wider than its line: a faint tail and a brighter head.
        glint = lambda name, start, width, alpha: stroke(d, c['spark'], width, alpha, f' android:name="{name}{i}" android:trimPathStart="{start + i * .09:g}" android:trimPathEnd="{.05 + i * .09:g}"')
        fine = 2.1 - i * .25
        sparks = glint('t', .005, fine, .28) + '\n        ' + glint('s', .032, fine * .8, .6 - i * .06)
        body.append(f'    <group android:name="g{i}">\n        {stroke(d, c["line"], 5.5, .10)}\n        {stroke(d, c["line"], 2.1 - i * .25, .95 - i * .14)}\n        {sparks}\n    </group>')
        ms = 4600 + i * 600
        targets.append((f'g{i}', [anim('translateX', 0, W, ms)]))
        a = .02 + i * .09
        for name, lag in (('t', -.015), ('s', .012)):
            targets.append((f'{name}{i}', [anim('trimPathStart', a + lag, a + lag + .5, ms), anim('trimPathEnd', a + .03, a + .53, ms)]))
    moving('wave', way, W, 64, '\n'.join(body), targets)

    # The filling battery's surface; the rest of the liquid is power_fill_<way>, right under it.
    front, back = wave(7.2, 2.8, 0), wave(5.2, 2.8, 1.9)
    close = f'L{W + 8},13L{-W},13Z'
    moving('crest', way, W, 12, f'''    <group android:name="back">
        <path android:pathData="{back}{close}" android:fillColor="#{c['line']}" android:fillAlpha="0.165" />
    </group>
    <group android:name="front">
        <path android:pathData="{front}{close}" android:fillColor="#{c['line']}" android:fillAlpha="0.30" />
        {stroke(front, c['line'], 4.5, .25)}
        {stroke(front, c['top'], 1.5, .95)}
    </group>''', [('back', [anim('translateX', 0, W, 6500)]), ('front', [anim('translateX', 0, W, 4000)])])
    save(f'power_fill_{way}', f'''<shape {NS}>
    <gradient android:angle="270" android:startColor="#6A{c['line']}" android:endColor="#28{c['deep']}" />
    <corners android:bottomLeftRadius="16dp" android:bottomRightRadius="16dp" />
</shape>''')

    # The lightning: a glowing outline with two lights running round it.
    d = bolt(8, 11, 1)
    run = lambda n, off: stroke(d, c['spark'], .9, 1, f' android:name="{n}" android:trimPathStart="0" android:trimPathEnd="0.13" android:trimPathOffset="{off}"')
    moving('neon', way, 16, 22, f'''    <path android:name="body" android:pathData="{d}" android:fillColor="#{c['line']}" android:fillAlpha="0.14" />
    {stroke(d, c['line'], 3.4, .10)}
    {stroke(d, c['line'], 2, .20)}
    {stroke(d, c['line'], .65)}
    {run('a', 0)}
    {run('b', .5)}''', [
        ('body', [anim('fillAlpha', .07, .22, 1500, ' android:repeatMode="reverse"')]),
        ('a', [anim('trimPathOffset', 0, 1, 5200)]), ('b', [anim('trimPathOffset', .5, 1.5, 5200)])])

    # The ring: two comets chasing each other.
    R, SW = 42, 7.5
    deg = math.pi / 180
    pt = lambda a, r=R: f'{50 + r * math.cos(a * deg):.2f},{50 + r * math.sin(a * deg):.2f}'
    arcs = f'M{pt(0)}A{R},{R} 0 0,1 {pt(100)}M{pt(180)}A{R},{R} 0 0,1 {pt(280)}'
    stops = [(0, '00' + c['line']), (.14, '48' + c['line']), (.25, 'E6' + c['line']), (.278, 'FF' + c['spark']), (.2785, '00' + c['line']),
             (.5, '00' + c['line']), (.64, '48' + c['line']), (.75, 'E6' + c['line']), (.778, 'FF' + c['spark']), (.7785, '00' + c['line']), (1, '00' + c['line'])]
    items = '\n'.join(f'                    <item android:offset="{o:g}" android:color="#{k}" />' for o, k in stops)
    heads = '\n'.join(f'''        <path android:pathData="{circle(50 + R * math.cos(a * deg), 50 + R * math.sin(a * deg), 7.6)}" android:fillColor="#{c['line']}" android:fillAlpha="0.28" />
        <path android:pathData="{circle(50 + R * math.cos(a * deg), 50 + R * math.sin(a * deg), SW / 2)}" android:fillColor="#{c['spark']}" />''' for a in (100, 280))
    moving('spin', way, 100, 100, f'''    <path android:pathData="{circle(50, 50, R)}" android:strokeColor="#{c['line']}" android:strokeWidth="{SW}" android:strokeAlpha="0.18" />
    <group android:name="turn" android:pivotX="50" android:pivotY="50">
        <path android:pathData="{arcs}" android:strokeWidth="{SW}">
            <aapt:attr name="android:strokeColor">
                <gradient android:type="sweep" android:centerX="50" android:centerY="50">
{items}
                </gradient>
            </aapt:attr>
        </path>
{heads}
    </group>''', [('turn', [anim('rotation', 0, 360, 5000)])], aapt=True)

# Bubbles rising in the liquid while charging.
body, targets = [], []
for i, (x, r, ms) in enumerate([(9, 1.3, 4200), (27, 2, 5200), (17, 1.1, 3600), (33, 1.5, 4700), (22, 1.7, 6100)]):
    body.append(f'    <group android:name="b{i}" android:translateY="{-(i * 23) % 60}">\n        <path android:pathData="{circle(x, 4, r)}" android:fillColor="#FFF1B8" android:fillAlpha="0.55" />\n    </group>')
    targets.append((f'b{i}', [anim('translateY', 66, -8, ms, f' android:startOffset="{i * 700}"')]))
moving('bubbles', 'in', 40, 64, '\n'.join(body), targets)
