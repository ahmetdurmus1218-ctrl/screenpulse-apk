# ScreenPulse — notes for Claude

Android app (Kotlin, Jetpack Compose) that tracks screen-on/off time, battery and app
usage since the last charge, with home-screen widgets and a lock-screen notification.
The owner writes in Turkish: answer in Turkish, keep replies short and plain.

## How the owner likes to work
- For bigger UI changes, show examples (mockup images) first and wait for a choice.
  When asked for "ideas first", give a short list of options with a recommendation.
- After a change, send the new APK as a file plus the raw link:
  `https://github.com/ahmetdurmus1218-ctrl/screenpulse-apk/raw/<branch>/dist/app-debug.apk`

## Build and check
- There is no Android SDK in the cloud container: CI builds every push
  (`.github/workflows/build-apk.yml`) and commits `build_log.txt` and
  `dist/app-debug.apk` back to the branch as "CI build log + APK [skip ci]".
  Pull after CI before the next commit. Look for `^e: ` / `BUILD` in `build_log.txt`.
- Put `[screens]` in the commit message to get Robolectric screenshots of every screen and
  widget in every language in `dist/screens/<lang>/` (`LocaleScreenshotTest`). Look at
  them (tr, de, ru, ar…) to check that texts fit.
- If a CI job fails within seconds with no steps run, it's GitHub Actions itself
  (billing/limits), not the code.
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
- `widget/ScreenPulseWidgetProvider.kt` — the seven widget sizes (one provider class each).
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
- Home: from 700dp the stats sit in two columns under the device card; from 1000dp
  (tablet landscape) the card is on the left beside the battery card. Analytics: two
  columns from 700dp. Apps, Settings, Widgets: centred, at most 720dp wide.
- Phones must stay pixel-identical: compare `dist/devices/phone*` before/after a change.
- Not done yet, ask the owner: in Arabic (RTL) the Compose texts move right but the 3D
  view stays on the right (also on phones); widgets don't grow their text on big tablet
  cells; texts that say "phone" ("reported by phone", "Your phone") also show on tablets.

## Texts
- 18 languages: `res/values` (English) and `values-{tr,de,fr,es,it,pt,ru,uk,pl,nl,ar,hi,in,zh,ja,ko,az}`.
  Every new string goes into all of them; escape `'` as `\'`.
- Turkish wording decided with the owner: "Son şarjdan bu yana" (not "Şarjdan beri").

## Decisions so far (don't undo without asking)
- "Most used apps" lives only in the 3D phone's detail view (removed from home and Analytics).
- Lock-screen notification, background media tracking and language are on the Settings page.
- Home shows a one-line widgets strip; the gallery is its own page.
- The phone in the home card shows a "Tap for details" pill under it.
- `debug.keystore` is committed on purpose (same signature on every build keeps widgets).
