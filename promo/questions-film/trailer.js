// "Cevap": the trailer. Dark, very close to the app's own screens, single words between the shots. renderAt(t), ?v=1 upright.
const V = new URLSearchParams(location.search).has('v'), W = V ? 1080 : 1920, H = V ? 1920 : 1080, BAR = V ? 0 : 138;
const film = document.getElementById('film'); film.style.cssText = `position:absolute;left:0;top:0;width:${W}px;height:${H}px;overflow:hidden;background:#000`;
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), seg = (t, a, b) => clamp((t - a) / (b - a)), lerp = (a, b, u) => a + (b - a) * u, expo = u => u >= 1 ? 1 : 1 - Math.pow(2, -10 * u), io = u => u * u * (3 - 2 * u);
const mk = (cls, parent, css = '', html = '') => { const d = document.createElement('div'); d.className = cls; d.style.cssText = css; d.innerHTML = html; parent.appendChild(d); return d; };
const cache = new Map(), waits = [];
const load = url => { if (!cache.has(url)) { const i = new Image(); i.src = url; cache.set(url, i.decode().then(() => i)); if (cache.size > 80) cache.delete(cache.keys().next().value); } return cache.get(url); };
const put = (img, url) => { if (img.dataset.u !== url) { img.dataset.u = url; waits.push(load(url).then(() => { img.src = url; return img.decode(); })); } };
const S = [];
// a word card: letters drift apart while it stands
function word(a, b, text, o = {}) {
  const s = mk('shot', film), size = (V ? o.v : o.h) || (V ? 150 : 160), n = text.split('\n').length, el = mk('t', s, `top:${H / 2 - size * .6 * n}px;font-size:${size}px;line-height:1.2;font-weight:${o.w || 600}`, text.split('\n').map(l => [...l].map(c => `<i>${c}</i>`).join('')).join('<br>')), ls = [...el.querySelectorAll('i')];
  S.push([a, b, s, u => { const d = b - a; el.style.letterSpacing = `${lerp(.0, .035, u / d)}em`; el.style.opacity = o.cut ? 1 : 1 - seg(u, d - .25, d); el.style.transform = `scale(${1 + u * .02})`; ls.forEach((l, i) => { const k = o.cut ? 1 : io(seg(u, .02 * i, .02 * i + .45)); l.style.opacity = k; l.style.filter = k < 1 ? `blur(${(1 - k) * 14}px)` : ''; }); }]);
}
// a shot of a picture w wide: the camera goes from one place to another. pose: [x, y (of the picture), px per picture px, turn, tip, roll]
function shot(a, b, w, src, from, to, o = {}) {
  const s = mk('shot', film), glow = mk('v', s, `background:radial-gradient(60% 70% at 50% 50%,${o.glow || '#12224d'},#000 100%);opacity:.6`), eye = mk('eye', s), cam = mk('cam', eye), img = document.createElement('img'); img.style.width = w + 'px'; if (o.r) img.style.borderRadius = o.r + 'px'; cam.appendChild(img);
  mk('v', s, `background:radial-gradient(${o.vig || '75% 85%'} at ${o.at || '50% 50%'},#0000 45%,#000d 100%)`); const cap = o.cap && mk('t', V ? s : film, `z-index:10;display:none;line-height:1.1;bottom:${V ? 270 : 24}px;font-size:${V ? 84 : 84}px;font-weight:800;letter-spacing:-.02em;text-shadow:0 0 50px #000,0 0 20px #000`, o.cap); s.cap = cap; if (cap && V) mk('v', s, `background:linear-gradient(0deg,#000 ${V ? 14 : 13}%,#000b 24%,#0000 ${V ? 40 : 38}%)`).after(cap);
  S.push([a, b, s, u => { const d = b - a, k = o.ease ? io(u / d) : u / d, hit = Math.exp(-u * 9) * (o.hit ?? .06), p = from.map((f, i) => lerp(f, to[i], k)), z = p[2] * (V ? o.vz || .8 : 1) * (1 + hit); window.pose = [p[0], p[1], z, p[3], p[4], p[5]]; put(img, typeof src === 'string' ? src : src(u));
    cam.style.transform = `rotateX(${p[4]}deg) rotateY(${p[3]}deg) rotateZ(${p[5]}deg) scale(${z}) translate(${-p[0]}px,${-p[1]}px)`; s.style.filter = `brightness(${o.fadeIn ? io(seg(u, 0, .6)) : 1 + hit * 2})`;
    if (cap) { const e = expo(seg(u, .5, 1.1)); cap.style.opacity = seg(u, .5, .75); cap.style.transform = `translateY(${(1 - e) * 40}px)`; } }]);
}
const seq = (dir, n, fps, first = 0) => u => `b/${dir}/${String(first + clamp(Math.floor(u * fps + 1e-6), 0, n - 1)).padStart(4, '0')}.jpg`;

// ==== the cut: 120 bpm, a hit on every shot ====
word(.4, 2.4, V ? 'Her sabah\n%100.' : 'Her sabah %100.');
word(2.6, 4.6, V ? 'Her akşam\naynı soru.' : 'Her akşam aynı soru.');
shot(4.6, 6.0, 1080, 'b/curve/0000.jpg', [330, 930, 2.3, 28, 14, -6], [760, 1160, 2.3, 24, 14, -6], { glow: '#063', fadeIn: 1 });
word(6.0, 7.5, V ? 'NEREYE\nGİTTİ?' : 'NEREYE GİTTİ?', { h: 210, v: 215, w: 800, cut: 1 });
shot(8, 11, 1080, 'b/home.jpg', [700, 830, 2.7, -26, 10, 5], [760, 840, 1.75, -12, 5, 2], { cap: V ? 'Fişten fişe,<br>dakikası dakikasına.' : 'Fişten fişe, dakikası dakikasına.', vz: .85 });
shot(11, 14, 1080, 'b/apps.jpg', [560, 640, 1.8, 24, 20, -6], [560, 1330, 1.25, 14, 16, -4], { cap: 'Uygulama uygulama.', glow: '#25104d', vz: .75 });
shot(14, 17, 1080, seq('curve', 76, 34), [380, 1000, 2.1, -24, 14, 5], [500, 1090, 1.15, -10, 7, 2], { cap: 'Saat saat.', glow: '#0a3a2c', vz: .85 });
shot(17, 20, 1080, seq('ring', 90, 30), [290, 1090, 2.1, 26, 12, -6], [440, 1130, 1.02, 10, 5, -2], { cap: 'Watt watt.', glow: '#4a2a06', vz: .92 });
// faster and faster
const wd = (d) => seq(d, 90, 30);
const M = [[20, 21, 864, wd('widget'), [430, 250, 2.3, -22, 10, 4], [430, 250, 1.9, -12, 6, 2]], [21, 22, 1080, wd('lock'), [540, 1290, 1.9, 22, 10, -4], [540, 1260, 1.55, 12, 6, -2]],
  [22, 22.5, 864, wd('watt_ring'), [260, 250, 2.6, 20, 0, -5], [260, 250, 2.3, 14, 0, -4]], [22.5, 23, 864, wd('watt_wave'), [260, 250, 2.6, -20, 0, 5], [260, 250, 2.3, -14, 0, 4]], [23, 23.5, 864, wd('watt_bolt'), [260, 250, 2.6, 20, 0, -5], [260, 250, 2.3, 14, 0, -4]], [23.5, 24, 864, wd('watt_fill'), [260, 250, 2.6, -20, 0, 5], [260, 250, 2.3, -14, 0, 4]],
  [24, 24.25, 1080, 'b/an.jpg', [540, 560, 1.7, 18, 14, -4], [540, 580, 1.7, 18, 14, -4]], [24.25, 24.5, 1080, 'b/an.jpg', [540, 2530, 1.7, -18, 14, 4], [540, 2550, 1.7, -18, 14, 4]], [24.5, 24.75, 1080, 'b/an.jpg', [540, 1540, 1.7, 18, 14, -4], [540, 1560, 1.7, 18, 14, -4]], [24.75, 25, 1080, 'b/an.jpg', [540, 2030, 1.7, -18, 14, 4], [540, 2050, 1.7, -18, 14, 4]],
  [25, 25.5, 1080, 'b/home.jpg', [770, 2245, 3, 16, 6, -3], [770, 2245, 2.7, 10, 4, -2]], [25.5, 26, 1080, 'b/home.jpg', [740, 2850, 3.2, -16, 6, 3], [740, 2850, 2.8, -10, 4, 2]]];
M.forEach(([a, b, w, src, f, t]) => shot(a, b, w, src, f, t, { hit: .1, r: w === 864 ? 65 : 0, vz: w === 864 ? .62 : .68 }));
word(26.5, 28, 'Cevap?', { h: 200, v: 170, w: 800 });
{ // the phone comes round out of the dark
  const s = mk('shot', film), back = mk('v', s, 'background:radial-gradient(45% 55% at 50% 48%,#1b3a9a,#0000 100%)'), h = mk('', s, `position:absolute;left:${W / 2 - 450}px;top:${V ? 330 : -155}px;width:900px;height:1300px`), a = document.createElement('img'), r = document.createElement('img'); a.style.cssText = r.style.cssText = 'position:absolute;left:0;top:0;width:900px'; h.append(a, r);
  const num = mk('', h, 'position:absolute;left:0;right:0;top:565px;text-align:center;font-weight:800;font-size:66px;letter-spacing:-.03em;line-height:1.05;transform:rotate(2.5deg)', '3sa<br>25dk');
  const name = mk('t', s, `font-weight:800;font-size:${V ? 150 : 190}px;letter-spacing:-.04em;line-height:1;top:${V ? 1430 : 400}px`, 'ScreenPulse'), tag = mk('t', s, `font-weight:600;font-size:${V ? 56 : 58}px;top:${V ? 1610 : 620}px`, 'Ekranının ve pilinin gerçek hikâyesi.');
  if (!V) { for (const e of [name, tag]) { e.style.left = '120px'; e.style.textAlign = 'left'; } }
  S.push([28, 34, s, u => { const n = String(clamp(Math.round(10 + 79 * io(seg(u, 0, 2.2))), 0, 89)).padStart(3, '0'); put(a, `a/hero/device_${n}.png`); put(r, `a/hero/ring_${n}.png`); num.style.opacity = seg(u, 1.9, 2.2);
    const m = V ? 0 : io(seg(u, 1.5, 2.3)); h.style.transform = `translate(${m * 560}px,${m * 45}px) scale(${lerp(1.18, V ? .95 : .82, io(seg(u, 0, 2.3))) + u * .008})`; h.style.filter = `brightness(${lerp(.05, 1, io(seg(u, 0, 1.6)))})`; back.style.opacity = io(seg(u, .3, 2)); back.style.transform = `translateX(${m * 560}px)`;
    const e = expo(seg(u, 2, 2.6)); name.style.opacity = seg(u, 2, 2.15); name.style.transform = `scale(${lerp(1.25, 1, e) + u * .004})`; name.style.transformOrigin = V ? '50% 50%' : '0 50%'; const g = expo(seg(u, 2.5, 3.1)); tag.style.opacity = seg(u, 2.5, 2.7); tag.style.transform = `translateY(${(1 - g) * 30}px)`; s.style.opacity = 1 - io(seg(u, 5.3, 5.95)); }]);
}
if (BAR) for (const y of ['top:0', 'bottom:0']) mk('', film, `position:absolute;left:0;right:0;${y};height:${BAR}px;background:#000;z-index:9`);
window.renderAt = async t => { for (const [a, b, s, f] of S) { const on = t >= a - 1e-6 && t < b - 1e-6; s.style.display = on ? 'block' : 'none'; if (s.cap) s.cap.style.display = s.style.display; if (on) f(t - a); } while (waits.length) await Promise.all(waits.splice(0)); await new Promise(r => requestAnimationFrame(r)); return true; };
await Promise.all([...document.fonts].map(f => f.load())); window.DURATION = 34; window.ready = true;
