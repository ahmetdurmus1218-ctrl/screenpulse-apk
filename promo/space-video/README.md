# ScreenPulse promo video ("space" style)

86 s, 1920×1080, 60 fps. Every frame is a pure function of time: `window.renderAt(t)` in
`main.js` (three.js scene + DOM captions in `index.html`), rendered by `render-pc.js`
(Playwright + ffmpeg-static) and joined with the music.

Not in git (too big): `rec/c1.mp4`, `rec/c2.mp4`, `rec/c3.mp4` (the owner's screen recordings,
1080×2344) and `music.flac`. They are in the zip sent to the owner (`ScreenPulse-video-pc.zip`).
The music can be remade with `python3 music.py music.wav` (numpy).

Run: `npm install && npx playwright install chromium && node render-pc.js tr 2`
(or double-click `BASLAT-Windows.bat` / `BASLAT-Mac.command`). It cuts the recordings into
`frames/<scene>/` (status bar painted over), renders 120-frame parts into `parcalar_tr/`
(resumable) and writes `ScreenPulse-tr.mp4`. Needs a graphics card; on a CPU-only machine
(SwiftShader) it takes ~1.5 h.

Timeline (`SCENES` in main.js; the music in music.py follows the same cut times):
0 opening · 8 FARK 01 plug-to-plug screen time · 14 home · 18 FARK 02 lock screen + widget,
"Pili yormaz" · 24 FARK 03 battery info · 28 FARK 03 large widget · 32 "Ve dahası…" ·
34 detail · 40 analytics cards · 44 patterns · 48 curve · 52 charges · 56 ratio · 60 apps ·
64 7/5/18 stats · 68 privacy · 72 recap of the 3 differences · 76 logo finale.
Each feature's caption lands on a DAN-DAN-DAN hit 0.5/0.75/1.0 s after its cut.

`tex/`: cards cropped from the recordings, the owner's widget / notification screenshots
(status bar painted over) and the large 4x4 widget. English (`?lang=en`): cards in `tex_en/`,
`tex/en-widget.jpg`, `tex/en-notif.jpg`, `tex/widget4_en.png` (the 4x4 from the in-app widget
gallery); frames from the English recordings `rec_en/e1..e3.mp4` (not in git) with
`extract_en.sh`, after which the phone's grey side-bar handles on the right edge
(x 1046+, y 130-320 and 405-735) were painted over. render-pc.js only does Turkish.

## The short cut (40 s, Turkish, 2.2's features): "Neden ScreenPulse?"
`?cut=40`: `short.js` holds its scenes and times, on main.js's engine (space, phones, cards, captions).
0 title · 4 NEDEN 1 plug to plug · 10 NEDEN 2 charging power, a finger on the ring · 16 NEDEN 3 the four Watt
widget looks · 20 NEDEN 4 lock screen + widget, "Pili yormaz" · 24 NEDEN 5 cycles, temperature, voltage ·
28 analytics cards · 31 NEDEN 6 privacy · 34 logo.

No recordings needed: the app draws its own screens (1080 wide, moving widgets included) with the
screenshot tests' sample numbers. Not in git: `short/` and `music-short.wav`. To remake them, from the repo root:

    tools/local-build/setup.sh
    cp promo/space-video/PromoFrames.kt app/src/test/java/com/example/      # don't commit it there
    PROMO_OUT=/tmp/promo PROMO_FRAMES=135 /opt/gradle-9.3.1/bin/gradle testDebugUnitTest --tests '*PromoFrames*' -Proborazzi.test.record=true
    rm app/src/test/java/com/example/PromoFrames.kt
    cd promo/space-video && python3 prepare-short.py /tmp/promo && python3 music-short.py music-short.wav
    SP_HEADLESS=1 node render-pc.js tr 4 40      # a cloud container with 4 cores: about 10-15 min

`tex/short-{home,lock}.jpg` are `short-screens.html?s=home|lock` at 1080x2344. If the app's layout changes, check
the crops in `prepare-short.py` (analytics cards, the scroll to the battery card) and `RING_Y` in PromoFrames.kt.
