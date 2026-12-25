// "Pilinin bir günü": one day under one sky, from unplugging in the morning to plugging in at night; the app's sun crosses it. renderAt(t), ?v=1 upright.
const V = new URLSearchParams(location.search).has('v'), W = V ? 1080 : 1920, H = V ? 1920 : 1080;
const film = document.getElementById('film'); film.style.cssText = `position:absolute;left:0;top:0;width:${W}px;height:${H}px;overflow:hidden`;
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), seg = (t, a, b) => clamp((t - a) / (b - a)), lerp = (a, b, u) => a + (b - a) * u, expo = u => u >= 1 ? 1 : 1 - Math.pow(2, -10 * u), io = u => u * u * (3 - 2 * u), back = u => 1 + 2.5 * Math.pow(u - 1, 3) + 1.5 * Math.pow(u - 1, 2);
const mk = (cls, parent, css = '', html = '') => { const d = document.createElement('div'); d.className = cls; d.style.cssText = css; d.innerHTML = html; parent.appendChild(d); return d; };
const cache = new Map(), waits = [];
const load = url => { if (!cache.has(url)) { const i = new Image(); i.src = url; cache.set(url, i.decode().then(() => i)); if (cache.size > 80) cache.delete(cache.keys().next().value); } return cache.get(url); };
const put = (img, url) => { if (img.dataset.u !== url) { img.dataset.u = url; waits.push(load(url).then(() => { img.src = url; return img.decode(); })); } };
let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const key = (list, t) => { let i = 0; while (i < list.length - 2 && t > list[i + 1][0]) i++; const [a, x] = list[i], [b, y] = list[i + 1], k = seg(t, a, b); return Array.isArray(x) ? x.map((v, j) => lerp(v, y[j], k)) : lerp(x, y, k); };
const hex = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)), rgb = c => `rgb(${c.map(Math.round).join()})`;

// ---- when: film time -> clock, battery, screen time ----
const C = [3.5, 8, 12.5, 17.5, 22, 26.5, 30]; // unplugged, on the way, lunch, going home, the evening's charge, the day's sum, the name
const CLOCK = [[0, 395], [3.5, 425], [6.4, 425], [8.6, 505], [11, 520], [13.4, 861], [16.4, 863], [18.1, 1022], [20.4, 1025], [22.6, 1205], [26.3, 1223], [34, 1330]];
const PCT = [[0, 100], [6.4, 100], [8.6, 95], [11, 95], [13.4, 52], [16.4, 52], [18.1, 43], [20.4, 43], [22.6, 28], [22.8, 28], [26.3, 61], [30, 82]];
// ---- the sky ----
const SKY = [[0, '#27306e', '#f2937b'], [4, '#4a74d8', '#ffd2a1'], [8.5, '#3b8df0', '#bfe6ff'], [13, '#1f7ae8', '#9fdcff'], [17, '#2f74d8', '#ffe0a6'], [19, '#5a4fb8', '#ff9a63'], [22, '#1c2360', '#a04f8e'], [24, '#0a1030', '#28327a'], [34, '#070b22', '#1d2a6e']].map(([t, a, b]) => [t, [...hex(a), ...hex(b)]]);
const NS = 'http://www.w3.org/2000/svg', sky = document.createElementNS(NS, 'svg'); sky.setAttribute('class', 'sky'); sky.setAttribute('width', W); sky.setAttribute('height', H); film.appendChild(sky);
const GY = H - (V ? 330 : 190); // where the ground begins
let stars = ''; for (let i = 0; i < 130; i++) stars += `<circle cx="${(rnd() * W).toFixed()}" cy="${(rnd() * GY * .85).toFixed()}" r="${(1 + rnd() * 2.2).toFixed(1)}" opacity="${(.3 + rnd() * .7).toFixed(2)}"/>`;
const cloud = (x, y, s) => `<g transform="translate(${x},${y}) scale(${s})"><circle cx="0" cy="0" r="46"/><circle cx="58" cy="-22" r="62"/><circle cx="128" cy="-4" r="50"/><rect x="-46" y="-2" width="224" height="48" rx="24"/></g>`;
let clouds = ''; for (let i = 0; i < 9; i++) clouds += cloud(i * 430 + rnd() * 160, 120 + rnd() * GY * .5, .6 + rnd() * .8);
const hills = (amp, base, f, n) => { let d = `M0,${H + 50}`; for (let x = 0; x <= 5200; x += 40) d += `L${x},${(base - amp * (Math.sin(x / f + n) + .5 * Math.sin(x / f * 2.3 + n * 2))).toFixed(1)}`; return d + `L5200,${H + 50}Z`; };
let town = '', lights = ''; for (let x = 0; x < 5200;) { const w = 90 + rnd() * 110, h = 70 + rnd() * (V ? 260 : 190), y = GY + 60 - h; town += `<rect x="${x.toFixed()}" y="${y.toFixed()}" width="${w.toFixed()}" height="${H - y}" rx="10"/>`; if (rnd() > .6) town += `<rect x="${(x + w / 2 - 3).toFixed()}" y="${(y - 34).toFixed()}" width="6" height="40"/>`; for (let wy = y + 22; wy < GY + 40; wy += 36) for (let wx = x + 18; wx < x + w - 24; wx += 32) if (rnd() > .42) lights += `<rect x="${wx.toFixed()}" y="${wy.toFixed()}" width="15" height="19" rx="3" opacity="${(.5 + rnd() * .5).toFixed(2)}"/>`; x += w + (rnd() > .7 ? 60 : 8); }
let rays = ''; for (let i = 0; i < 8; i++) rays += `<line x1="0" y1="-92" x2="0" y2="-128" transform="rotate(${i * 45})"/>`;
sky.innerHTML = `<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0"/><stop offset="1"/></linearGradient></defs><rect width="${W}" height="${H}" fill="url(#g)"/><g id="st" fill="#fff">${stars}</g>
<path id="arc" fill="none" stroke="#fff" stroke-opacity=".35" stroke-width="4" stroke-dasharray="2 20" stroke-linecap="round"/><g id="sun"><circle r="150" fill="#ffd54f" opacity=".16"/><circle r="70" fill="#ffd54f"/><g stroke="#ffd54f" stroke-width="13" stroke-linecap="round">${rays}</g></g>
<g id="moon"><circle r="64" fill="#f3f0ff"/><circle cx="-18" cy="-14" r="13" fill="#d9d4f5"/><circle cx="20" cy="18" r="9" fill="#d9d4f5"/></g><g id="cl" fill="#fff">${clouds}</g><path id="h1" d="${hills(46, GY + 10, 330, 1)}"/><g id="tw">${town}</g><g id="li" fill="#ffd98a">${lights}</g><path id="h2" d="${hills(20, GY + (V ? 180 : 120), 260, 4)}"/>`;
const $ = i => sky.querySelector('#' + i), [s1, s2] = sky.querySelectorAll('stop');
const sunAt = k => [lerp(-.06, 1.06, k) * W, GY + 40 - Math.sin(Math.PI * clamp(k, -.1, 1.1)) * (V ? GY * .9 : GY * .93)];
{ let d = ''; for (let i = 0; i <= 60; i++) { const [x, y] = sunAt(i / 60); d += (i ? 'L' : 'M') + x.toFixed(1) + ',' + y.toFixed(1); } $('arc').setAttribute('d', d); }
function drawSky(t) {
  const c = key(SKY, t), night = seg(t, 20.5, 24), dusk = seg(t, 17, 22); s1.setAttribute('stop-color', rgb(c.slice(0, 3))); s2.setAttribute('stop-color', rgb(c.slice(3)));
  const k = seg(t, 1.5, 21.5) * .98 + .02, [x, y] = sunAt(k); $('sun').setAttribute('transform', `translate(${x},${y}) rotate(${t * 9}) scale(${V ? .9 : 1})`); $('sun').style.opacity = 1 - seg(t, 21, 22);
  $('moon').setAttribute('transform', `translate(${W * (V ? .84 : .93)},${lerp(GY + 100, V ? 170 : 130, io(seg(t, 21.5, 25)))})`); $('st').style.opacity = Math.max(1 - seg(t, 0, 3), night); $('arc').style.opacity = 1 - night;
  $('cl').setAttribute('transform', `translate(${-t * 34},0)`); $('cl').style.opacity = lerp(.5, .1, night) * lerp(.5, 1, seg(t, 0, 5)); const tint = (a, b) => rgb(hex(a).map((v, i) => lerp(v, hex(b)[i], dusk)));
  $('h1').setAttribute('fill', tint('#4f8fd6', '#1f2766')); $('tw').setAttribute('fill', tint('#2f62b8', '#151b4d')); $('h2').setAttribute('fill', tint('#1c3f86', '#0b1030')); $('h1').setAttribute('transform', `translate(${-t * 26},0)`); for (const i of ['tw', 'li']) $(i).setAttribute('transform', `translate(${-t * 55},0)`); $('h2').setAttribute('transform', `translate(${-t * 95},0)`); $('li').style.opacity = seg(t, 18.5, 22);
}
// a soft shade behind the words, so they read on every sky
mk('b', film, `inset:0;background:${V ? 'linear-gradient(180deg,#0a163c70,#0a163c26 45%,#0a163c00 62%)' : 'linear-gradient(90deg,#0a163c66,#0a163c26 45%,#0a163c00 65%)'}`);

// ---- the clock and the battery, always there ----
const PX = V ? 70 : 120, hud = mk('hud', film, `left:${PX}px;top:${V ? 150 : 110}px;font-size:${V ? 92 : 84}px`, '<span></span><span class="bat"><i></i></span><span></span>'), [hc, , hp] = hud.children, hb = hud.querySelector('i');
const S = []; const pop = (e, u, a, o = '0 50%') => { const k = back(seg(u, a, a + .4)); e.style.opacity = seg(u, a, a + .12); e.style.transform = `translateY(${(1 - k) * 50}px) scale(${lerp(.86, 1, k)})`; e.style.transformOrigin = o; };
function chapter(i, title, text, card, w, h, draw, r = 50) {
  const s = mk('b', film, 'inset:0'), a = mk('b h', s, `left:${PX}px;top:${V ? 300 : 290}px;font-size:${V ? 128 : 130}px;width:${V ? 960 : 900}px`, title), b = mk('b s', s, `left:${PX}px;top:${V ? 300 + 138 * title.split('<br>').length + 25 : 290 + 140 * title.split('<br>').length + 30}px;font-size:${V ? 52 : 50}px;width:${V ? 940 : 800}px`, text);
  const c = mk('card', s, `left:${V ? (W - w) / 2 : 1400 - w / 2}px;top:${V ? 1190 - h / 2 : 480 - h / 2}px;width:${w}px;height:${h}px;border-radius:${r}px`), im = document.createElement('img'); im.style.cssText = card; c.appendChild(im);
  S.push([C[i], C[i + 1], s, u => { const d = C[i + 1] - C[i]; pop(a, u, .25); pop(b, u, .75); const k = back(seg(u, .5, 1)); c.style.opacity = seg(u, .5, .65); c.style.transform = `perspective(1800px) translateY(${(1 - k) * 260 + 8 * Math.sin(u * 1.6)}px) rotateY(${V ? 0 : -9 + u}deg) rotateX(${(1 - k) * 30 + 3}deg) scale(${lerp(.7, 1, k)})`; put(im, draw(u)); const out = seg(u, d - .3, d); s.style.opacity = 1 - out; s.style.transform = `translateX(${-out * out * 160}px)`; }]);
}
{ const s = mk('b', film, 'inset:0'), a = mk('b h', s, `left:${PX}px;top:${V ? 620 : 330}px;font-size:${V ? 185 : 220}px`, V ? 'Pilinin<br>bir günü<br>nasıl<br>geçiyor?' : 'Pilinin bir günü<br>nasıl geçiyor?'); S.push([0, 3.5, s, u => { pop(a, u, .4); s.style.opacity = 1 - seg(u, 3.15, 3.5); }]); }
const f4 = n => String(n).padStart(4, '0'), run = (d, n, fps) => u => `b/${d}/${f4(clamp(Math.floor(Math.max(0, u) * fps + 1e-6), 0, n - 1))}.jpg`;
const NW = V ? 940 : 860, NH = Math.round(NW * 515 / 1000), full = 'left:0;top:0;width:100%;height:100%';
chapter(0, 'Fişten çektin.', 'ScreenPulse sayacı<br>o an başlatır.', full, NW, NH, () => 'b/day/note_0.jpg', 56);
chapter(1, 'Yoldasın.', 'Ekran süren kilit ekranında.<br>Uygulamayı açman gerekmez.', full, NW, NH, () => 'b/day/note_18.jpg', 56);
{ const w = V ? 940 : 860, k = w / 850; chapter(2, 'Öğle arası<br>uzadı.', 'Pilin en çok nerede düştüğünü<br>eğride parmağınla görürsün.', `left:0;top:${-770 * k}px;width:${1080 * k}px`, w, Math.round(710 * k), u => run('noon', 76, 34)(u - 1.3)); }
chapter(3, 'Eve dönüş.', 'Ana ekrana bir bakış yeter.<br>Widget pili yormaz.', full, V ? 940 : 860, Math.round((V ? 940 : 860) * 496 / 864), () => 'b/day/widget_148.jpg', 70);
chapter(4, 'Fişe taktın.', 'Kaç watt ile dolduğunu<br>canlı izlersin.', full, V ? 940 : 860, Math.round((V ? 940 : 860) * 496 / 864), run('watt_bolt', 90, 30), 70);
{ // the day in three numbers
  const s = mk('b', film, 'inset:0'), a = mk('b h', s, `left:${PX}px;top:${V ? 260 : 170}px;font-size:${V ? 150 : 150}px`, V ? 'İşte günün<br>özeti.' : 'İşte günün özeti.'), row = mk('b', s, `left:${PX}px;right:${PX}px;top:${V ? 585 : 430}px;display:flex;gap:${V ? 44 : 60}px;flex-direction:${V ? 'column' : 'row'};justify-content:space-between`);
  const ch = [['3sa 25dk', 'ekran açık kaldı'], ['57', 'kez kilit açtın'], ['%72', 'pil harcadın']].map(([n, l]) => mk('chip', row, `font-size:${V ? 150 : 165}px${V ? ';text-align:left' : ''}`, `<b style="font-weight:800">${n}</b><small>${l}</small>`));
  S.push([C[5], C[6], s, u => { pop(a, u, .2); ch.forEach((c, i) => pop(c, u, .5 + i * .25, '50% 50%')); const m = Math.round(205 * expo(seg(u, .5, 1.6))); ch[0].firstChild.textContent = `${Math.floor(m / 60)}sa ${m % 60}dk`; ch[1].firstChild.textContent = Math.round(57 * expo(seg(u, .75, 1.7))); ch[2].firstChild.textContent = '%' + Math.round(72 * expo(seg(u, 1, 1.9))); s.style.opacity = 1 - seg(u, 3.2, 3.5); }]);
}
{ const s = mk('b', film, 'inset:0;text-align:center'), i = mk('b', s, `left:${W / 2 - 100}px;top:${V ? 560 : 170}px;width:200px`, '<img src="a/icon.png" style="width:100%;border-radius:46px;box-shadow:0 30px 70px #0008">'), a = mk('b h', s, `left:0;right:0;top:${V ? 830 : 410}px;font-size:${V ? 172 : 210}px`, 'ScreenPulse'), b = mk('b s', s, `left:0;right:0;top:${V ? 1060 : 665}px;font-size:${V ? 58 : 62}px`, 'Pilinin her gününü bil.');
  S.push([C[6], 34, s, u => { pop(i, u, .0, '50% 50%'); pop(a, u, .25, '50% 50%'); pop(b, u, .5, '50% 50%'); }]); }
const end = mk('b', film, 'inset:0;background:#000');
window.renderAt = async t => {
  drawSky(t); const m = Math.round(key(CLOCK, t)), p = Math.round(key(PCT, t)); hc.textContent = `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`; hp.textContent = '%' + p; hb.style.width = p * .74 + 'px'; hb.style.background = t > 22.7 ? '#4ade80' : p < 35 ? '#ff6b5e' : '#fff'; hud.style.opacity = seg(t, 3.3, 3.7) * (1 - seg(t, 26.1, 26.5));
  for (const [a, b, s, f] of S) { const on = t >= a - 1e-6 && t < b - 1e-6; s.style.display = on ? 'block' : 'none'; if (on) f(t - a); }
  end.style.opacity = io(seg(t, 33.3, 33.95)); while (waits.length) await Promise.all(waits.splice(0)); await new Promise(r => requestAnimationFrame(r)); return true; };
await Promise.all([...document.fonts].map(f => f.load())); window.DURATION = 34; window.ready = true;
