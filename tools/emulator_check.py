"""Drives the app on a running emulator (see .github/workflows/emulator-check.yml).
usage: emulator_check.py <dir with old.apk new.apk r8.apk> <out dir>"""
import os, re, subprocess, sys, time
APKS, OUT = sys.argv[1], sys.argv[2]
os.makedirs(OUT, exist_ok=True)
LOG = open(f'{OUT}/steps.txt', 'w')
W, H = 1080, 2340

def say(s): print(s, flush=True); LOG.write(s + '\n'); LOG.flush()
def adb(*a, t=60):
    try:
        r = subprocess.run(['adb', *a], capture_output=True, timeout=t); return (r.stdout + r.stderr).decode('utf8', 'replace').strip()
    except subprocess.TimeoutExpired: return 'TIMEOUT'
def sh(c, t=60): return adb('shell', c, t=t)
n = 0
def shot(name):
    global n; n += 1
    with open(f'{OUT}/{n:02d}_{name}.png', 'wb') as f: subprocess.run(['adb', 'exec-out', 'screencap', '-p'], stdout=f, timeout=60)
def nodes():
    for _ in range(3):
        sh('rm -f /sdcard/u.xml'); sh('uiautomator dump /sdcard/u.xml', t=40)
        x = sh('cat /sdcard/u.xml')
        if '<hierarchy' in x: return re.findall(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    return []
def tap(label, wait=3, last=False, scroll=0):
    for i in range(scroll + 1):
        hit = [m for m in nodes() if label.lower() in (m[0].lower(), m[1].lower())]
        if hit:
            m = hit[-1 if last else 0]; x, y = (int(m[2]) + int(m[4])) // 2, (int(m[3]) + int(m[5])) // 2
            sh(f'input tap {x} {y}'); time.sleep(wait); say(f'  tap "{label}" at {x},{y}'); return True
        if i < scroll: sh('input swipe 540 1700 540 700 400'); time.sleep(1.5)
    say(f'  NOT FOUND "{label}"; on screen: ' + ' | '.join(sorted({m[0] or m[1] for m in nodes()} - {''}))[:600]); return False
def launch(pkg, wait=14): say('launch: ' + sh(f'am start -W -n {pkg}/com.example.MainActivity').replace('\n', ' ')[-160:]); time.sleep(wait)
def alive(pkg, where): say(f'{where}: process {"alive" if sh(f"pidof {pkg}") else "NOT RUNNING"}')
def grant(pkg):
    sh(f'appops set {pkg} GET_USAGE_STATS allow'); sh(f'pm grant {pkg} android.permission.POST_NOTIFICATIONS')
def home(): sh('input keyevent HOME'); time.sleep(4)
def shade(name):
    sh('cmd statusbar expand-notifications'); time.sleep(4); shot(name); sh('cmd statusbar collapse'); time.sleep(2)
def notif(pkg):
    d = sh('dumpsys notification --noredact')
    say(f'  notification of {pkg}: {"shown" if re.search(r"NotificationRecord[^\n]*pkg=" + re.escape(pkg) + r"\b", d) else "NONE"}')
def pin(size, name):
    if tap(size, 2):
        if not any(m[0] == 'Add to home screen' for m in nodes()): sh('input swipe 540 1500 540 1000 300'); time.sleep(2)
        if tap('Add to home screen', 4, last=True):
            time.sleep(3); shot(name)
            tap('Add automatically', 3) or tap('Add to home screen', 3, last=True)
def card_phones(pkg, name):
    # The home card must show one phone. The check that the 3D one is really drawn runs 3-13s after
    # the start; closing the detail view just then once left the drawn stand-in behind it.
    say(f'== the card after the detail view, {name}')
    for wait in (2, 6, 20):  # 20: the 3D phone is up by then, also without a graphics chip
        sh(f'am force-stop {pkg}'); launch(pkg, wait); sh('input tap 800 700'); time.sleep(2.5)
        sh('input keyevent BACK'); time.sleep(6)
        # A tap before the scene's first frame opens nothing, and Back leaves the app.
        if pkg not in sh('dumpsys window | grep mCurrentFocus'): say(f'  {wait}s: the tap opened nothing'); launch(pkg, 6)
        shot(f'{name}_card_after_{wait}s')
def watts():
    return [m[0] for m in nodes() if re.search(r'\d[.,]\d W$|^\u2014$|\d V$', m[0])]
def widgets(pkg): say(f'  widgets bound: {len(re.findall(re.escape(pkg) + r"/com\.example\.widget", sh("dumpsys appwidget")))}')
def open_detail():
    # At the top of a fresh home page. The app's log says when the 3D phone is there and when its
    # detail view is (the page's texts don't always show in a uiautomator dump).
    def lines(what): return adb('logcat', '-d', '-s', 'ScreenPulse', t=120).count(what)
    before = {w: lines(w) for w in ('3D phone drawn', 'detail view shown')}
    def seen(what): return lines(what) > before[what]
    launch(P, 10)
    for i in range(30):
        if seen('3D phone drawn'): break
        time.sleep(4)
    time.sleep(4)
    for i in range(3):
        sh('input tap 800 700')
        for j in range(6):
            time.sleep(2)
            if seen('detail view shown'): time.sleep(4); return True
    say('  the detail view never opened'); return False
def film_way(times):
    # Films of the phone's way into the detail view and back: it must never blink out of the card.
    sh(f'am force-stop {P}')
    if not open_detail(): shot('r8_no_detail'); return
    shot('r8_detail'); alive(P, 'detail view'); tap('Cycles', 4); shot('r8_detail_cycles')
    sh('input keyevent BACK'); time.sleep(8); shot('r8_detail_back')
    for i in range(times):
        sh('screenrecord --time-limit 22 --bit-rate 8000000 /sdcard/d.mp4 & sleep 3; input tap 800 700; sleep 9; input keyevent BACK; sleep 9; wait', t=90)
        adb('pull', '/sdcard/d.mp4', f'{OUT}/r8_detail_way{i + 1}.mp4')
        if P not in sh('dumpsys window | grep mCurrentFocus'): say('  the film is of nothing: the detail view was not open'); launch(P, 30)
    say('  ' + '\n  '.join(re.findall(r'ScreenPulse: (.*)', adb('logcat', '-d', '-s', 'ScreenPulse', t=120))[-24:]))
def end():
    crash = adb('logcat', '-b', 'crash', '-d'); full = adb('logcat', '-d', t=120)
    open(f'{OUT}/crash.txt', 'w').write(crash)
    open(f'{OUT}/app_log.txt', 'w').write('\n'.join(l for l in full.split('\n') if re.search(r'(?i:screenpulse)|com\.example|AndroidRuntime|RemoteViews|AppWidget|System\.err|ANR in', l))[-400000:])
    say('== crashes: ' + str(len(re.findall(r'FATAL EXCEPTION', crash))) + ' (ours: ' + str(crash.count('Process: com.teknoweb')) + '), ANR: ' + str(len(re.findall(r'ANR in com\.teknoweb', full))))
def battery(*steps):
    for s in steps: sh(f'dumpsys battery {s}'); time.sleep(3)

for k in ('window_animation_scale', 'transition_animation_scale'): sh(f'settings put global {k} 0')
sh('settings put global hide_error_dialogs 1')  # a slow emulator's "isn't responding" box would block the rest
sh('settings put system screen_off_timeout 1800000'); sh('input keyevent 82'); adb('logcat', '-c'); adb('logcat', '-b', 'crash', '-c')
say(sh('getprop ro.build.version.release'))

if os.environ.get('MODE') == 'film':  # "[film]": only the way between the card and the detail view
    P = 'com.teknoweb.screenpulse.r8test'
    say('install: ' + adb('install', f'{APKS}/r8.apk', t=180)[-40:]); grant(P); battery('unplug', 'set level 60')
    film_way(3); end(); sys.exit()

say('== update over the old build')
P = 'com.teknoweb.screenpulse'
say('install old: ' + adb('install', f'{APKS}/old.apk', t=180)[-40:]); grant(P)
battery('unplug', 'set level 70'); launch(P); shot('old_home')
if tap('Settings'): shot('old_settings'); tap('Always on', 5); sh('input keyevent BACK'); time.sleep(2)
if tap('Widgets', scroll=3): pin('4x2', 'old_pin'); home(); launch(P, 5); pin('4x4', 'old_pin4')
home(); shot('old_launcher'); shade('old_shade'); notif(P); widgets(P)
card_phones(P, 'old'); home()
say('update: ' + adb('install', '-r', f'{APKS}/new.apk', t=180)[-40:]); time.sleep(12)
home(); shot('new_launcher_before_opening'); widgets(P)
sh('input swipe 900 1500 200 1500 150'); time.sleep(4); shot('new_widget_before_opening'); home(); shade('new_shade_before_opening'); notif(P); say('  version: ' + sh(f'dumpsys package {P} | grep -m1 versionCode'))
launch(P); shot('new_home'); alive(P, 'after update'); home(); time.sleep(5); sh('input swipe 900 1500 200 1500 150'); time.sleep(4); shot('new_launcher'); shade('new_shade'); notif(P)
adb('uninstall', P)

say('== the R8 build')
P = 'com.teknoweb.screenpulse.r8test'
say('install: ' + adb('install', f'{APKS}/r8.apk', t=180)[-40:]); grant(P)
battery('unplug', 'set level 60'); launch(P); shot('r8_home'); alive(P, 'first start')
battery('set ac 1', 'set level 65', 'set level 100', 'set level 60', 'set level 100', 'unplug', 'set level 96'); time.sleep(5)
if tap('Settings'):
    tap('Always on', 6); shot('r8_settings')
    for look in ('Plain', 'Ring', 'Wide', '3D phone', 'Large'):
        if tap(look, 5): shade('r8_notif_' + look.replace(' ', '_')); notif(P)
    sh('input keyevent BACK'); time.sleep(3)
card_phones(P, 'r8')
# Opened from the launcher, left, opened again from a widget: one Back must leave the app.
sh(f'am force-stop {P}'); sh(f'monkey -p {P} -c android.intent.category.LAUNCHER 1'); time.sleep(8); home()
launch(P, 6); sh('input keyevent BACK'); time.sleep(3)
say('  one Back after a widget tap: ' + ('STILL IN THE APP' if P in sh('dumpsys window | grep mCurrentFocus') else 'left the app'))
launch(P, 5); sh('input swipe 540 1700 540 700 400'); time.sleep(2); shot('r8_home_lower')
if tap('Widgets', scroll=3):
    shot('r8_widgets')
    # Home after each one: Pixel's launcher on Android 16+ crashes by itself ("Can't find space
    # to add the item") when several wait for it and need more than one new page.
    for s in ('2x1', '4x2', '4x4', '2x4'):
        pin(s, 'r8_pin_' + s); home(); launch(P, 4)
    if tap('Watt', 4):
        shot('r8_watt_gallery')
        for _ in range(4): say(f'  gallery watts {watts()}')
        for name in ('Wave', 'Lightning', 'Battery', 'Ring'):
            if tap(name, 3): shot('r8_look_' + name)
        pin('4x2', 'r8_pin_watt'); home(); launch(P, 4)
        # One of each look: every widget keeps the one it was added with.
        for name in ('Wave', 'Lightning', 'Battery'):
            if tap(name, 2): pin('2x1', 'r8_pin_watt_' + name); home(); launch(P, 4)
    sh('input keyevent BACK'); time.sleep(2)
alive(P, 'after widgets'); home(); time.sleep(4); shot('r8_launcher'); widgets(P)
sh('input swipe 200 1500 900 1500 150'); time.sleep(3); shot('r8_launcher2')
sh('input swipe 200 1500 900 1500 150'); time.sleep(3); shot('r8_launcher3')

say('== the Watt widgets, notification on: every few seconds')
def to_watts():
    home()
    for i in range(5):
        if watts(): return True
        sh('input swipe 900 1500 200 1500 150'); time.sleep(2)
    say('  no Watt widget on the launcher'); return False
if to_watts():
    shot('r8_watt_battery'); level = 90
    for state in ('set ac 1', 'set status 2', 'set status 3'):
        battery(state)
        for _ in range(4): sh(f'dumpsys battery set level {level}'); level -= 1; time.sleep(7); say(f'  level {level + 1}'); say(f'  {state}: {sh("date +%T")} {watts()}')
        shot('r8_watt_' + state.replace(' ', '_'))
    battery('set ac 0', 'set status 3')
    # Another look picked in the app must leave the ones on the launcher as they are: every page
    # before, after and a minute later; two pictures each to see them move.
    def pages(when):
        home(); sh('input swipe 200 1500 900 1500 150'); time.sleep(2); sh('input swipe 200 1500 900 1500 150'); time.sleep(2)
        for page in range(4):
            if watts(): shot(f'r8_looks_{when}_page{page}_1'); time.sleep(1); shot(f'r8_looks_{when}_page{page}_2')
            sh('input swipe 900 1500 200 1500 150'); time.sleep(2)
    battery('set ac 1', 'set status 2'); time.sleep(3); pages('before'); launch(P, 5)
    if tap('Widgets', 4, scroll=3) and tap('Watt', 3) and tap('Wave', 4): pages('after'); time.sleep(70); pages('later')
    battery('set ac 0', 'set status 3')

say('== widgets without the notification')
def shown():
    return sorted({m[0] for m in nodes() if re.fullmatch(r'(\d+h )?\d+m|\d+h|…', m[0])})
def follow(minutes, every=20):
    for _ in range(minutes * 60 // every):
        say(f'  {sh("date +%T")} widgets say {shown()} process {"alive" if sh(f"pidof {P}") else "gone"}'); time.sleep(every)
launch(P, 6)
for _ in range(3): sh('input swipe 540 700 540 1900 200'); time.sleep(1)  # the header is at the top
if tap('Settings'): tap('Off', 5); shot('r8_mode_off'); sh('input keyevent BACK'); time.sleep(2)
home(); notif(P); say('  alarm: ' + ' / '.join(l.strip() for l in sh(f'dumpsys alarm | grep -A4 "WidgetTickReceiver"').split('\n')[:6])[:500])
say('  standby bucket: ' + sh(f'am get-standby-bucket {P}'))
say('process alive'); follow(3)
sh(f'am kill {P}'); say('process killed'); follow(3)
sh('input keyevent 223'); time.sleep(100); before = sh('date +%T'); sh('input keyevent 224'); time.sleep(1); sh('wm dismiss-keyguard'); time.sleep(1)
say(f'  screen on again at {before}'); follow(1, 10); shot('r8_mode_off_after_screen_on')
say('  alarm: ' + sh('dumpsys alarm | grep -A2 "WidgetTickReceiver"').replace('\n', ' ')[:400])
launch(P, 8)
if tap('Apps', 6): shot('r8_apps'); tap('Summary', 6)
film_way(1)

say('== the charging power ring in Analytics')
sh(f'am force-stop {P}'); battery('set ac 1', 'set status 2'); launch(P, 45)
for _ in range(4):  # the 3D phone may still be loading: tap until its detail view is there
    sh('input tap 800 700'); time.sleep(8)
    if any('Full analytics' in m[0] for m in nodes()): break
full = [m[0] for m in nodes() if 'Full analytics' in m[0]]
if full: tap(full[0], 8)
def finger(name):
    mid = [m for m in nodes() if m[0] == 'Watt']
    if not mid: say('  no ring on the page'); return
    x, y = (int(mid[0][2]) + int(mid[0][4])) // 2, int(mid[0][3])
    # On the left of the ring, along to its top, lifted.
    sh(f'input motionevent DOWN {x - 335} {y}'); time.sleep(1); shot(name)
    sh(f'input motionevent MOVE {x - 240} {y - 240}'); time.sleep(1); shot(name + '_moved')
    say('  under the finger: ' + ' | '.join(m[0] for m in nodes() if m[0])[:500]); sh(f'input motionevent UP {x - 240} {y - 240}'); time.sleep(1)
    say('  lifted: ' + ' | '.join(m[0] for m in nodes() if m[0])[:500])
if full and tap('Charging power', 5, scroll=4):
    shot('r8_ring_live'); finger('r8_ring_finger')
    if tap('Charges', 3):
        shot('r8_ring_list'); rows = [m[0] for m in nodes() if re.search(r'\d:\d\d → ', m[0])]; say(f'  charges: {rows}')
        # An earlier one has its whole ring filled: the finger finds other moments there.
        if rows and tap(rows[-1], 4): shot('r8_ring_old'); finger('r8_ring_old_finger')
    if tap('On battery', 3): shot('r8_ring_battery'); say('  on battery: ' + ' | '.join(m[0] for m in nodes() if m[0])[:500])
    sh('input keyevent BACK'); time.sleep(3); shot('r8_ring_closed')
else: shot('r8_analytics')
alive(P, 'the ring'); battery('set ac 0', 'set status 3')
sh(f'am force-stop {P}'); launch(P, 8); alive(P, 'after a force stop')
sh('input keyevent 26'); time.sleep(4); sh('input keyevent 26'); time.sleep(4); shot('r8_lockscreen')

# The real app in every language, split over two of the emulators (per-app languages: Android 13+).
TOUR = {'35': 'tr de fr es it pt ru uk pl', '36': 'nl ar hi in zh ja ko az en'}.get(sh('getprop ro.build.version.sdk'), '').split()
if TOUR: say('== every language')
for tag in TOUR:
    sh(f'am force-stop {P}'); sh(f'cmd locale set-app-locales {P} --user 0 --locales {tag}')
    launch(P, 20); shot(f'lang_{tag}_home'); sh(f'input tap {280 if tag == "ar" else 800} 700'); time.sleep(6); shot(f'lang_{tag}_detail')
    sh('input keyevent BACK'); time.sleep(6); shot(f'lang_{tag}_back'); alive(P, tag)

end()
