#!/bin/bash
# Everything the films show, from the app itself: bash make-pictures.sh <work dir>   (needs the local Android build, see CLAUDE.md)
# 1080 px wide -> a/ (questions film), 2160 px -> b/ (trailer, day). About 15 minutes.
set -e; HERE=$(cd "$(dirname "$0")" && pwd); ROOT=$HERE/../..; W=$(mkdir -p "$1" && cd "$1" && pwd); T=$ROOT/app/src/test/java/com/example; SPACE=$HERE/../space-video
trap 'rm -f "$T/PromoFilm.kt" "$T/PromoFrames.kt"' EXIT
draw() { # <dpi> <out> <frames>
  sed "s/432dpi/$1dpi/g" "$HERE/PromoFilm.kt" > "$T/PromoFilm.kt"; sed "s/432dpi/$1dpi/g" "$SPACE/PromoFrames.kt" > "$T/PromoFrames.kt"
  (cd "$ROOT" && PROMO_OUT=$2 PROMO_FRAMES=$3 /opt/gradle-9.3.1/bin/gradle -I "$HERE/tests.init.gradle.kts" testDebugUnitTest --tests '*PromoFilm*' --tests '*PromoFrames.watt*' --tests '*PromoFrames.phoneWidget' --tests '*PromoFrames.notification' -Proborazzi.test.record=true); }
draw 432 "$W/one" 135; draw 864 "$W/two" 90
for i in 0 1 2; do node "$HERE/turn-phone.js" "$W/phone" $i 3 & done; wait
node "$HERE/lock.js" "$W/lock1.png" 1; node "$HERE/lock.js" "$W/lock2.png" 2; cp -r "$SPACE/fonts" "$HERE/"
# <widgets>: dist/screens/tr/widgets of a [screens] build, or of LocaleScreenshotTest run here
python3 -I "$HERE/prepare.py" "$W/one" "$W/one" "${WIDGETS:?set WIDGETS to dist/screens/tr/widgets}" "$W/phone" "$ROOT/play-store/store-graphics/icon-512.png" "$W/lock1.png"
python3 -I "$HERE/prepare.py" "$W/two" "$W/two" - - - "$W/lock2.png"
