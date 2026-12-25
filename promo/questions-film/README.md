# Three promo films (2026-12-25, Turkish)

Made because the owner found the 40 s space cut "the same video again" and asked for new scenarios, looks and cuts, with
questions at the start. No recordings needed: the app draws its own screens (`PromoFilm.kt`, `../space-video/PromoFrames.kt`).

| film | page | score | look |
|---|---|---|---|
| "Nereye gitti?" 48 s | `index.html`, `film.js` | `music.py` (`times.json`: the cuts, shared) | bright colours; seven questions fill the screen, each answer is lifted out of the phone |
| Trailer, 34 s | `trailer.html`, `trailer.js` | `music-trailer.py` | dark cinema, very close to the screens, faster and faster |
| "Pilinin bir günü" 34 s | `day.html`, `day.js` | `music-day.py` | one day under one drawn sky, from unplugging to plugging in |

Every page has `window.renderAt(t)` (a pure function of time) and an upright version, `?v=1` (1080x1920).

    WIDGETS=<dist/screens/tr/widgets> bash make-pictures.sh <work dir>     # a/, b/, fonts/ (not in git)
    python3 music.py music.wav; python3 music-trailer.py music-trailer.wav; python3 music-day.py music-day.wav
    node render.js h soru.mp4                                              # v: upright
    node render.js h fragman.mp4 trailer.html music-trailer.wav
    node render.js h gun.mp4 day.html music-day.wav
    PAGE=day.html node still.js out h 5 14 25                              # single frames to look at first

## The trailer with cinema titles, and with every effect (wide only)

The owner liked the wide trailer best and asked for its words to be "cinematic", and for a try with full effects.
The first try, serif capitals in grey metal (Cinzel), was rejected: "colour and letters don't suit the app". Now two letterings:
the app's own look (the owner's choice: Inter, sentence case, white with the ring's blue-turquoise on one word, amber on watts, a small
sign before each caption) and, with `?yazi=3` after the page's name, tall trailer capitals (Anton; the owner liked it too).
`cinema.js` (three.js): `Title` = letters as thin solids (a light running along them), `Mix` = the last look
(bloom, long blue lens streaks, shake, shock wave, zoom blur, glitch, grain), `Words` = the trailer's texts, shared by:
- `cine.html`: the trailer untouched, `trailer.js` underneath, only its words replaced (same score).
- `epic.html`, `epic.js`: the same seconds shot again in 3D: screens build themselves out of tiles and burst, cards rise out
  of the list, light runs round the ring, lightning on the watts, "Cevap?" gathers out of light; five captions more in the
  fast part; `music-epic.py` = the same score plus glass, electricity, metal and deep drops.

    sh cinema-lib.sh                                                       # three.js, opentype.js, the font (not in git)
    python3 music-epic.py music-epic.wav
    node render.js h fragman-sinematik.mp4 cine.html music-trailer.wav
    node render.js h fragman-tam-efekt.mp4 epic.html music-epic.wav

Chosen in the end (2026-12-25): the first white-lettered trailer (`trailer.html`) with three things out of `epic.html`, in `pick.html`:
a light going round the ring (8-11 s), lightning from the watts to the end of the fast part (17-26 s, never on the phone at the end),
and the coloured captions with signs only from "Fişten fişe" to "Watt watt". Nothing else may change: its other frames equal
`trailer.html`'s. `pick.html?alt` adds white captions in the fast part.

    node render.js h fragman.mp4 pick.html music-trailer.wav

The effects film's grain makes it ~280 MB; for sending (under 20 MB): `-vf hqdn3d=2.5:2:4:4 -c:v libx264 -b:v 4150k -maxrate 9000k
-bufsize 12000k -aq-mode 3`, two passes, `-c:a aac -b:a 224k`. The score was raised to the others' loudness first:
`-af volume=2.6dB,alimiter=limit=0.94:attack=2:release=60:level=0`.

A film takes 5-10 minutes on 4 cores. `render.js` keeps its 2 s parts in `<out>.parts`: delete the ones whose scenes changed
and run it again.

The numbers tell one day, keep them together: unplugged 07:05 at 100 %, 28 % at 20:05, 3 h 25 min screen on, most of the
battery gone around lunch (`day()` in PromoFilm.kt), the curve at lunch must not show the evening (`curveNoon`). The app icons in
the list are drawn stand-ins (`tile` in prepare.py): a test machine has no real ones.
