# ScreenPulse — notes for Claude

Android app (Kotlin, Jetpack Compose) that tracks screen-on/off time, battery and app
usage since the last charge, with home-screen widgets and a lock-screen notification.
The owner writes in Turkish: answer in Turkish, keep replies short and plain.

## How the owner likes to work
- For bigger UI changes, show examples (mockup images) first and wait for a choice.
  When asked for "ideas first", give a short list of options with a recommendation.
- After a change, send the new APK as a file plus the raw link:
  `https://github.com/ahmetdurmus1218-ctrl/screenpulse-apk/raw/apk-<branch>/dist/app-debug.apk`

## Build and check
- There is no Android SDK in the cloud container: CI builds every push
  (`.github/workflows/build-apk.yml`) and force-pushes `build_log.txt`, `dist/app-debug.apk`
  (and `dist/screens/`) as one commit to the branch `apk-<branch>`; nothing is committed
  back to the source branch. Get them with `git fetch origin apk-<branch>` and
  `git show FETCH_HEAD:build_log.txt` / `git archive FETCH_HEAD dist | tar -x -C <dir>`
  (the commit message names the source commit). Look for `^e: ` / `BUILD` in the log.
  Don't commit build outputs to source branches: that's what grew the repository to ~1 GB.
- Google Play: package `com.teknoweb.screenpulse` (developer name TeknoWeb). CI also builds
  the signed Play bundle `dist/app-release.aab` (+ `release_log.txt`) when the repo secret
  `UPLOAD_KEY_PASSWORD` is set; it decrypts the upload key `signing/upload-key.jks.enc`
  (openssl aes-256-cbc, pbkdf2, 600000 iterations). versionCode is CI's run number.
  Never commit the plain `.jks`. Store texts, graphics and the Play Console steps are in
  `play-store/` (texts in 18 languages: edit `play-store/tools/listings.py` and run it; the
  privacy policy is published from the public repo `teknoweb` via GitHub Pages).
- Put `[screens]` in the commit message to get Robolectric screenshots of every screen and
  widget in every language in `dist/screens/<lang>/` (`LocaleScreenshotTest`). Look at
  them (tr, de, ru, ar…) to check that texts fit.
- Put `[emulator]` in the commit message to run the app on Android 11, 15, 16 and 17 emulators
  (`.github/workflows/emulator-check.yml`, `tools/emulator_check.py`): an update over main's last
  APK, and the R8 build through its screens, notification looks and widgets. Screenshots, steps
  and crashes land in the branch `apk-check-<branch>`. The Android 11 one reports "isn't
  responding" on the 3D home page with old builds too (software graphics).
- `[film]` instead of `[emulator]`: the same emulators only film the way between the home card and the
  phone's detail view (`r8_detail_way1..3.mp4`, times in `steps.txt`), in a quarter of the time.
- If a CI job fails within seconds with no steps run, it's GitHub Actions itself
  (billing/limits), not the code.
- The same tests list every text that is cut, ends in "…" or breaks inside a word, per language:
  `dist/screens/<lang>/cut_{screens,time,watt}.txt` (empty = all fit). Check all 18 after a UI change.
  The Android 15 and 16 emulators open the real app in every language (`lang_<tag>_*.png`).
- `[screens]` also renders every screen at phone, foldable and tablet sizes (portrait and
  landscape) into `dist/devices/<device>/` (`DeviceSizeScreenshotTest`; `<screen>.png` is
  one screenful, `<screen>_full.png` the whole page) and widgets at tablet launcher cells.
- Local build without CI (when the owner says not to push yet): run
  `tools/local-build/setup.sh` once (needs `dl.google.com` allowed in the environment's
  network; the owner's personal environment `screenpulse-apk` allows it), then
  `/opt/gradle-9.3.1/bin/gradle assembleDebug` and the screenshot tests above.

## Layout of the code (app/src/main/java/com/example)
- `MainActivity.kt` — nav (`ScreenRoute`): DASHBOARD, APPS (bottom bar), CHARTS (opened
  from the phone's detail view), SETTINGS and WIDGETS (opened from the home screen, Back
  returns there).
- `ui/screens/DashboardScreen.kt` — home: header (settings gear, theme, refresh: keep it
  to three buttons), the 3D phone card, stat cards, battery card, widgets strip.
- `ui/screens/SettingsScreen.kt` — lock-screen notification, background media tracking,
  language. `PageHeader` (back + title) is shared with the widgets page.
- `ui/screens/WidgetsScreen.kt` — widget gallery: size chips, pager, "Add to home
  screen" (`requestPinAppWidget`). Previews are the real widget `RemoteViews`
  (`ScreenPulseWidgetProvider.populateWidgetViews`) at launcher size, scaled down.
- `widget/ScreenPulseWidgetProvider.kt` — the seven widget sizes (one provider class each);
  `widget/PowerWidgets.kt` — the seven Watt ones.
- `ui/screens/AnalyticsChartsScreen.kt` — four cards, each chart in 3D on a small stage;
  a tap opens `ChartDetail.kt` (full-screen view like the phone's: texts on top, the chart's
  own tabs on the right, apps below). The 3D bars / ring / batteries are drawn in Compose
  (`ui/components/Scene3D.kt`); the battery curve is `BatteryDrainChart` in a turned layer.
- `ui/screens/PowerDetail.kt`, `ui/components/PowerDial.kt` — the fifth Analytics card, "Charging power"
  (owner's choice 2026-12: the plain ring, no graph under it): the ring is the time from plugging in to now,
  coloured by the watts; a finger on it shows that moment's time, minute, watts and level. Tabs: this /
  last charge, the week's charges, on battery (blue). Recorded by `data/battery/PowerLog.kt` (table
  `power_samples`, a week; every 10 s charging, every minute on battery with the screen on) from every
  `PowerMeter.read`; where nothing was measured the ring stays empty, never a made-up value. A time asleep
  while charging (the owner's vivo stops the app for minutes with the screen off) gets its average from
  the battery's charge counter (`PowerGaps.kt`, owner's yes 2026-12); no counter, a restart or over 90 min = empty.
- `ui/components/DeviceShowcase.kt`, `ShowcaseHost.kt` — the home card's 3D phone: a
  WebView (three.js) placed *above* Compose over the card's right 60% (`PART`); Compose
  drawn there is hidden under it. Labels reach the scene through `setData` → `labels`.
  On a card wider than `FRAME_MAX_DP` (400dp, tablets) the scene frames the device in the
  card's right 400dp only, so it stays where its tap area and stand-in are.
- `ui/components/Adaptive.kt` — tablet / wide-screen layout, decided from the page's own
  width (BoxWithConstraints), never the device: under 700dp the phone layout, unchanged.

## 3D showcase
Edit `showcase/src/scene.js` (and page CSS/HTML in `showcase/build-html.js`), then
`cd showcase && npm install && npm run build`, which writes
`app/src/main/assets/showcase/index.html`. Commit the source and the built page; don't
commit `package-lock.json`. To check the card look without a phone, load the page in
Playwright (chromium with `--use-angle=swiftshader`), call `Showcase.setCardPart(...)`,
`Showcase.setData({... skipIntro: true, labels: {...}})`, `Showcase.play(0)` and screenshot.

## Tablets (update prepared 2026-11, commit "Tablet and wide-screen layouts")
- On a tablet the 3D card shows a **tablet, not a phone** (owner's decision): the app loads
  the scene as `index.html#tablet` (`isTabletDevice`: smallest display width ≥ 600dp and no
  hinge sensor, so unfolded foldables stay phones). The drawn stand-in, the detail view and
  the widgets' device still are tablets too.
- A tablet's back camera follows the brand (`tabletBack` in scene.js, like the phones'
  `buildBack`): Galaxy Tab S / Tab A & S FE, Honor Pad & Huawei MatePad, Xiaomi Pad / Redmi
  Pad, OnePlus Pad / OPPO & realme Pad, vivo & iQOO Pad, Pixel Tablet, others one lens.
- Home: from 700dp the stats sit in two columns under the device card; from 1000dp
  (tablet landscape) the card is on the left beside the battery card. Analytics: two
  columns from 700dp. Apps, Settings, Widgets: centred, at most 720dp wide.
- Phones must stay pixel-identical: compare `dist/devices/phone*` before/after a change.
- In Arabic (RTL) the card is mirrored, the 3D view too (`ShowcaseHost.mirrored`): phone left,
  texts right. The view's gravity is LEFT on purpose (the window is RTL then).
- Not done yet, ask the owner: widgets don't grow their text on big tablet cells.
- Texts that name the device have a `_tablet` twin in all 18 languages ("Your tablet",
  "reported by tablet"…), picked with `deviceString(phone, tablet)` (`isTabletDevice`).
  A new text that says "phone" needs one too ("3D phone" look → "3D tablet").
- The notification and the large widgets show a floating **tablet** on tablets: frames
  `notif_tablet_*`, `widget_tablet_{dark,light}_*`, rings `ring_t_<ff>_<kk>` (cropped to
  `RING_RECT_T`, texts `RING_TEXT_T`), all made by `node tools/device_frames.js <out> tablet`
  (SCALE=1.11) from the showcase's `Showcase.poseShot`, in the phone's box; the layouts hold
  both devices and `showDevice` picks one. Phones keep their own frames (not remade).

## Moving phone in the notification and widgets
Notifications and widgets can't redraw themselves; a ProgressBar's indeterminate animation is
the one thing they play on their own. `notif_phone_sway` / `widget_phone_sway_{dark,light}`
are animation-lists of 25 frames of the showcase phone (`res/drawable-nodpi/*.webp`, made with
`Showcase.snapshot` at turned poses in Playwright) played there and back (48 steps × 120 ms):
a slow float like the home card's, as on a wave (yaw and roll on cos θ, pitch and a ±2% size
breath on cos 2θ, so the way back is the same path). Shifted so the screen's centre stays put
(the text drawn over it can't move), so there is no up-and-down bob.
The ring turns with it: `ring_sway_00..20` (0–100% in 5% steps) are the showcase's ring
(drawScreen) warped onto each frame's screen (corners measured with the screen painted
magenta), added over the phone as `ring_layer_*` and padded to `RING_RECT`; the time and
"Ekran açık" are drawn flat in its middle by the app. A ProgressBar stretches its frames, so
every phone box keeps the phone's shape (~0.521). If the sway changes, remake all of it.
Honor and Huawei draw their own loading spinner (a ring of dots) instead of a ProgressBar's
frames: there (`ScreenPulseWidgetProvider.framesPlay`) the phone, its ring and the waves are
still images (frame `STILL_FRAME` = 12, `ring_still`, `waveBitmap`). Test screenshots:
`notification_*_still*.png` and `*_night.png` in `dist/screens/<lang>/widgets/`.
The notification channel is `screenpulse_lockscreen_v3` (lockscreenVisibility PUBLIC, for
MagicOS's lock screen); older channel IDs are deleted.
The phone notifications also have the home card's wave lines behind the phone
(`notif_waves_flow*`: an animated vector of StageBackground's waves, one path per line morphing
between two of its shapes and back, eased; written by `tools/notif_waves.py`, don't edit by
hand). It plays at the screen's rate, so it's smooth. Things that failed here: wave frames
in an animation-list (~8 fps, stepped) and a travelling wave made of 16 copies per line taking
turns (blinked at each hand-over). Keep it to one path per line, no copy switching.

## Texts
- 18 languages: `res/values` (English) and `values-{tr,de,fr,es,it,pt,ru,uk,pl,nl,ar,hi,in,zh,ja,ko,az}`.
  Every new string goes into all of them; escape `'` as `\'`.
- Turkish wording decided with the owner: "Son şarjdan bu yana" (not "Şarjdan beri").

## Decisions so far (don't undo without asking)
- "Most used apps" lives only in the 3D phone's detail view (removed from home and Analytics).
- Lock-screen notification, background media tracking and language are on the Settings page.
- Home shows a one-line widgets strip; the gallery is its own page.
- The phone in the home card shows a "Tap for details" pill under it.
- Analytics charts keep the app's own look, float in 3D and open like the phone's detail
  view; the battery curve stays a real curve (alternatives were rejected).
- `debug.keystore` is committed on purpose (same signature on every build keeps widgets).
- Widgets and notifications say only the screen-on time and "Ekran açık" (owner's choice,
  2026-12): the time big at the side and again in the sun ring on the phone's screen. No
  battery %, temperature, voltage, plug count or "since last charge" there. Only
  the large widgets (4x4, 4x2, 2x4) add one cycle line (`cycleLine`). The count there and in the
  phone's detail view (`BatteryInfo.cycleSource`, owner's choice): the phone's own ("Döngü 231"; 0 is
  no count), else the start typed in Settings plus later charging ("Döngü 307"), else the estimate
  ("Tahmini döngü ~214").
  Those three also show the device's name, small, over the time (owner's choice).
  4x1 has a small phone at its right end beside the ring (owner's choice "A", 2026-12); the other
  small ones (2x2, 2x1, 1x4) and the Watt widgets keep the ring only, no phone (owner's choice).
- `MainActivity` is `singleTask`: a widget tap must not open a second copy over the first (one Back
  leaves the app; the emulator check looks at it).
- "Watt" widgets (owner's choice, 2026-12: look "A", two boxes): the same seven sizes again
  (`widget/PowerWidgets.kt`, layouts `widget_power_*`), next to the old ones, not instead. One box: the
  watts going into the battery (yellow, "Hızlı şarj" from 10 W, "Ekstra hızlı şarj" from 25 W) or, off
  the charger, out of it (blue, "Pilden gidiyor"), with volts where there is room; the other: the sun
  ring. `PowerReading.kt` reads `CURRENT_NOW` × voltage (battery side, not the charger's watts; µA or mA
  and the sign differ by phone); nothing readable = "—", never a made-up number. The owner's vivo X300 tells
  the truth (7.33 A × 4.18 V = 30.6 W at 54% on its original 90 W charger V9082L0A1-EU, 11 V 8.2 A, starting at ~6 W when plugged in).
  Other phones with a charge pump or two cells may report half or less: `PowerCalibrator` measures what
  really arrives (charge counter, checked against the percentage × the profile's capacity) and
  `PowerMeter` multiplies by it; a factor of 0.65-1.5 counts as 1 (worn battery, another model's
  capacity in the profile). The test build shows the raw numbers and the factor under the Watt gallery. Live: every 2 s charging, 5 s on battery
  (`refreshPower`, texts only) while the screen is on and the always-on notification runs, else about
  once a minute; every second in the gallery, where "Ekran süresi / Watt" switches the kind.
- The Watt widgets have four looks (owner's choice, 2026-12: all four, picked by the user on the
  Widgets page under "Görünüm", `PowerLook`, default ring): ring of running light, waves, neon
  lightning, box filled with liquid as high as the battery. Amber into the battery, blue out of it.
  Where they showed the battery's level they show the cycles instead (`cycleLine`: "Döngü 231", else
  "Tahmini döngü ~214"; owner's choice 2026-12).
  A widget keeps the look it was added with (`PowerLooks.kt`, owner's wish 2026-12): the page's choice is
  for the next one only.
  The ring has its own layouts (`widget_power_ring_*`); the others lie in `widget_power_*`, one shown.
  The drawings are written by `tools/power_looks.py` (played by a ProgressBar, still on Honor/Huawei).
  A jagged lightning, sparks round a bolt and an electric frame were rejected.
- The home card's 3D phone is as big as the room beside the card's texts allows (`restingPlace` in
  scene.js, from `setCardPart`'s tx; owner's choice, 2026-12), its time in two rows ("3sa" / "25dk")
  filling the ring in every language; a tablet keeps its size. The waves behind it are Compose's
  (`StageBackground`): put them in mockups too.
- At start the 3D phone and its "Tap for details" pill come in together (owner's complaint, 2026-12: the
  pill came ~1.5 s later): the pill stands where the phone will rest from the first frame, and the scene
  reports its first frame only when the graphics side has drawn it (`whenDrawn`), when the turn starts too.
- Card <-> detail view (owner's video, 2026-12: the card stayed empty until the phone had landed): the
  page's stage fades over the app's card (`cover` in scene.js), and while the view changes its size
  a picture of the phone (`ShowcaseHost.holdPhone`, PixelCopy) stands over it, so it never blinks out.
- `pointerInput(Unit)` keeps the lambda of its first composition: read callbacks and values through
  `rememberUpdatedState` (the detail view opened with the app start's times, 2026-12; `PhoneTapTest`).
- One phone in the home card, never two: the drawn stand-in shows only while the 3D view is hidden
  (`onCardStateChanged`). Don't open the detail view before the scene's first frame (the page ignores
  it and the view stayed full size over the page): `card_phones` in the emulator check looks at this.
- Widgets refresh about once a minute while the screen is on and at once when it comes on, also
  with the notification off (`WidgetTickReceiver`: inexact alarm that never wakes the phone, plus
  screen-on / TIME_TICK in `ScreenPulseApplication`). Don't push an empty layout before the real one.
- Lock-screen notification: five looks to pick in Settings (plain, ring, wide, phone, large);
  the default is "phone". Its texts are shrunk to fit beside the phone (`fitText`). Android collapses notifications
  on the lock screen; it can't be forced to stay expanded (told to the owner).
- The phone in the notification and the large widgets floats slowly like the home card's
  (approved). The screen-on ring sits on the phone's screen and turns with it, drawn like the
  app's ring (gradient, the sun with rays); its texts fit inside it. The large widgets have no
  separate ring any more, their phones are bigger instead.
- The notification has the home card's wave lines under the phone, moving smoothly (approved).

## Promo video
Source in `promo/space-video/` (see its README; the recordings and music file are not in git).
What the owner asked for: no status bar (clock, network, recording pill) on any phone screen;
60 fps; big captions; music that stays strong to the end with a DAN-DAN-DAN hit on every
feature; no bright glare on the phones; no yellow outline frames. The video must stress how
ScreenPulse differs from the phone's own battery screen, in this order: 1) screen-on time from
unplug to plug ("Fişten fişe ekran süresi"), 2) on the lock screen and widgets without opening
the app, easy on the battery, 3) cycles, temperature, voltage in the app and the widget. Only
real features; don't say "Reklam yok" (ads may come later), don't name competitors, no "en iyi".
Latest versions sent: `ScreenPulse-uzay-tr-v5.mp4` and `ScreenPulse-space-en-v1.mp4` (86 s each,
same cut; the English one from the owner's English recordings). They go to YouTube and the
store listing's video field (Turkish listing / English listing).

Short cut (asked for 2026-12-25): `ScreenPulse-tr-40s.mp4`, 40 s, "Neden ScreenPulse?" with six reasons and 2.2's
new features (charging power ring, Watt widgets). Made without the owner's recordings: `PromoFrames.kt` lets the
app draw its own screens and moving widgets at 1080 px (README there). Turkish only so far.
The owner found it "the same video again" and asked for new scenarios and looks with question openings: three new films in
`promo/questions-film/` (README there), wide and upright each: "Nereye gitti?" (48 s, bright, seven questions and answers), a dark
trailer (34 s) and "Pilinin bir günü" (34 s, a day under a drawn sky). Turkish only so far. For another video: a new look, not these again.
Of the three the owner liked the wide trailer best (2026-12-25) and asked for it twice more: `cine.html` (same film, cinematic words)
and `epic.html` (every effect: tiles, lightning, sparks, shake); both share `cinema.js`.
The owner then went on with the first white trailer: `pick.html` = it plus the ring's running light, the lightning (not at the end) and
coloured captions only from "Fişten fişe" to "Watt watt"; everything else stays as it was.
Words in videos: the app's own look (Inter bold, white + the ring's blue-turquoise, amber for watts, small signs), or tall capitals
(Anton). Serif letters in grey metal were rejected ("yazılar çok kötü, uyumsuz").

## Open items (2026-12)
- Play: production access granted (2026-12-11). Release 195 ("2.1" inside the app) is being promoted
  to production; the source already says versionName 2.2 for the next build.
  2026-12-24: build 266 (2.2, bundle `dist/app-release.aab` of `apk-claude/sleepy-allen-ymnven`) given to the
  owner to upload; notes in `play-store/release-notes-2.2.txt`.
- R8 is on for release (done 2026-12-21; DEX ~22 MB -> 2.8 MB, mapping inside the .aab).
  `assembleR8test` builds the same minified code signed with the debug key as
  `com.teknoweb.screenpulse.r8test`, to install next to the Play app and check R8 broke nothing.
  Every push replaces the `apk-<branch>` files, so a later push without `[test-apk]` removes it.
  Put `[test-apk]` in the commit message and CI publishes it as `dist/app-test.apk`, named
  "ScreenPulse Test": the way to give the owner a test build without touching the installed app.
- Charge cycles follow the "Döngü Testi" 209 build the owner confirmed (fix/cycle-count-observed):
  hardware cycles only from `BatteryManager.EXTRA_CYCLE_COUNT` (Android 14+), the estimate counts
  unwatched charging, optional starting count in Settings. Don't add other cycle sources
  (dumpsys/DUMP, Wireless debugging, Shizuku, Samsung extras) without asking the owner.
- `ExampleRobolectricTest` fails on main too (WorkManager not initialised in Robolectric).
- CI only runs while this repository is public (the account's Actions billing fails for private
  repos). If a job fails in seconds with the billing message, ask the owner to make it public.
- Long sessions load slowly in the app: tell the owner when it's time to start a new session.
