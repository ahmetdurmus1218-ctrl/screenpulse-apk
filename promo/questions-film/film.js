// "Nereye gitti?": the questions film. Every frame is a pure function of time: renderAt(t).
// Plain DOM: each scene is a full-screen colour; a question fills it, shrinks to a heading, and its answer
// is lifted out of the phone's screen (the app's own pictures). ?v=1: upright, 1080x1920.
const T = await (await fetch('times.json')).json();
const V = new URLSearchParams(location.search).has('v'), W = V ? 1080 : 1920, H = V ? 1920 : 1080;
const film = document.getElementById('film'); film.style.cssText = `position:absolute;left:0;top:0;width:${W}px;height:${H}px;overflow:hidden;background:#0b0f1a`;
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), seg = (t, a, b) => clamp((t - a) / (b - a)), lerp = (a, b, u) => a + (b - a) * u;
const E = { out: u => 1 - Math.pow(1 - u, 3), expo: u => u >= 1 ? 1 : 1 - Math.pow(2, -10 * u), io: u => u < .5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2, in: u => u * u * u,
  back: u => { const c = 1.5; return 1 + (c + 1) * Math.pow(u - 1, 3) + c * Math.pow(u - 1, 2); } };
const mk = (cls, parent, css = '', html = '') => { const d = document.createElement('div'); d.className = cls; d.style.cssText = css; d.innerHTML = html; parent.appendChild(d); return d; };
const pad = (n, k = 4) => String(n).padStart(k, '0');

// ---- pictures: shown only when decoded ----
const cache = new Map(), waits = [];
function load(url) { if (!cache.has(url)) { const i = new Image(); i.src = url; cache.set(url, i.decode().then(() => i)); if (cache.size > 160) cache.delete(cache.keys().next().value); } return cache.get(url); }
function put(img, url) { if (img.dataset.u !== url) { img.dataset.u = url; waits.push(load(url).then(() => { img.src = url; return img.decode(); })); } }
const frame = (dir, u, n, fps = 30, first = 0) => `a/${dir}/${pad(first + clamp(Math.floor(u * fps + 1e-6), 0, n - 1))}.jpg`;

// ---- a phone: a dark slab with real edges, its screen, and parts of the screen that can be lifted out ----
class Phone {
  constructor(stage, lifts = []) {
    this.el = mk('ph', stage);
    for (let i = 9; i >= 0; i--) mk('slab', this.el, `transform:translateZ(${-i * 8}px);background:${i === 0 ? '#0a0c12' : i === 9 ? '#141823' : i % 9 < 2 ? '#3a4152' : '#262b38'}`);
    this.scr = mk('scr', this.el); this.img = document.createElement('img'); this.scr.appendChild(this.img); this.dim = mk('dim', this.scr);
    this.lifts = lifts.map(([x, y, w, h, r = 75]) => { const e = mk('lift', this.el, `left:${30 + x}px;top:${30 + y}px;width:${w}px;height:${h}px;border-radius:${r}px`); const im = document.createElement('img'); im.style.cssText = `left:${-x}px;top:${-y}px`; e.appendChild(im); return { e, im, x, y, w, h }; });
  }
  at(x, y, s, ry = 0, rx = 0, rz = 0) { this.el.style.transform = `translate3d(${x}px,${y}px,0) scale3d(${s},${s},${s}) rotateX(${rx}deg) rotateY(${ry}deg) rotateZ(${rz}deg)`; }
  show(url, scroll = 0, dim = 0) { this.scroll = scroll; put(this.img, url); this.img.style.transform = `translateY(${-scroll}px)`; this.dim.style.opacity = dim * .72; this.url = url; }
  // k 0..1: from its place in the screen to (dx, dy) away, z nearer, s times as big
  lift(i, k, dx, dy, z, s, tilt = 0) {
    const l = this.lifts[i], a = E.back(k); put(l.im, this.url); l.e.style.display = k > 0 ? '' : 'none';
    l.e.style.transform = `translate3d(${dx * a}px,${dy * a - this.scroll}px,${4 + z * a}px) scale(${lerp(1, s, a)}) rotateZ(${tilt * a}deg)`;
    l.e.style.boxShadow = `0 ${50 * k}px ${110 * k}px rgba(2,6,20,${.55 * k}),0 0 0 ${3 * k}px rgba(255,255,255,${.14 * k})`;
  }
}

// ---- words ----
const PX = V ? 70 : 120;
class Question { // fills the screen word by word, then steps back to be the heading. text: [wide, upright]
  constructor(sc, text) {
    const lines = text[V ? 1 : 0].split('\n'); this.n = lines.length;
    this.el = mk('q', sc, 'font-size:100px;white-space:nowrap;left:0;top:0', lines.map(l => l.split(' ').map(w => `<span class="w"><i>${w}</i></span>`).join(' ')).join('<br>'));
    this.ws = [...this.el.querySelectorAll('i')];
  }
  at(u, away) { // away: when it steps back
    if (!this.h) { this.size = Math.min((V ? 950 : 1640) / this.el.offsetWidth * 100, (V ? 900 : 780) / this.n / 1.05, V ? 200 : 290); this.el.style.fontSize = this.size + 'px'; this.h = this.el.offsetHeight; }
    const p = E.io(seg(u, away - .12, away + .38)), k = (V ? 72 : 62) / this.size;
    this.ws.forEach((w, i) => { const a = E.expo(seg(u, .1 + i * .1, .55 + i * .1)); w.style.transform = `translateY(${(1 - a) * 118}%) rotate(${(1 - a) * 7}deg)`; });
    this.el.style.transform = `translate(${PX}px,${lerp((H - this.h) / 2 - (V ? 60 : 0), 150, p)}px) scale(${lerp(1 + .03 * seg(u, 0, away), k, p)})`; this.el.style.opacity = lerp(1, .85, p);
    return p;
  }
}
class Answer { // big, its key words in a white box that is drawn under them
  constructor(sc, html, color, y, size = V ? 118 : 116, w = V ? 960 : 900) { this.el = mk('a', sc, `left:${PX}px;top:${y}px;font-size:${size}px;width:${w}px;--c:${color}`, html.replace(/\[(.*?)\]/g, '<span class="hl"><b>$1</b><i>$1</i></span>')); this.hl = [...this.el.querySelectorAll('.hl')]; }
  at(u, a, out = 99) { const k = seg(u, a, a + .1), p = E.back(seg(u, a, a + .32)); this.el.style.opacity = k * (1 - seg(u, out, out + .15)); this.el.style.transform = `translateY(${(1 - p) * 60}px) scale(${lerp(.92, 1, p)})`; this.el.style.transformOrigin = '0 50%';
    this.hl.forEach((h, i) => { const b = E.expo(seg(u, a + .25 + i * .25, a + .7 + i * .25)); h.style.setProperty('--k', b); }); }
}
const pop = (el, u, a, from = .7, o = 1) => { const k = seg(u, a, a + .1), p = E.back(seg(u, a, a + .34)); el.style.opacity = k * o; el.style.transform = `scale(${lerp(from, 1, p)})`; };
const sub = (sc, y, html, size = V ? 50 : 46, w = V ? 940 : 760) => mk('sub', sc, `left:${PX}px;top:${y}px;font-size:${size}px;width:${w}px;transform-origin:0 50%`, html);
const pill = (sc, x, y, html, size = 40, css = '') => mk('pill', sc, `left:${x}px;top:${y}px;font-size:${size}px;padding:.45em .9em;transform-origin:0 50%;${css}`, html);
class Pen { // a loop drawn round something, as by hand; in the phone's own coordinates
  constructor(phone, i, x, y, w, h) { const l = phone.lifts[i]; this.s = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); this.s.setAttribute('class', 'pen'); const P = (px, py) => `${(px + 60) / 120 * w},${(py + 60) / 120 * h}`;
    this.s.style.cssText = `left:${x - l.x}px;top:${y - l.y}px;width:${w}px;height:${h}px`; this.s.innerHTML = `<path pathLength="1" stroke-width="10" stroke-dasharray="1 2" d="M${P(-30, -46)} C${P(10, -62)} ${P(58, -44)} ${P(56, 4)} C${P(54, 48)} ${P(8, 58)} ${P(-26, 48)} C${P(-62, 38)} ${P(-64, -22)} ${P(-34, -43)} C${P(-14, -57)} ${P(14, -56)} ${P(30, -46)}"/>`; this.p = this.s.firstChild; l.e.appendChild(this.s); }
  at(k) { this.p.style.strokeDashoffset = 1 - E.io(k); this.s.style.opacity = k > 0 ? 1 : 0; }
}
function scene(bg) { const sc = mk('sc', film, `background:${bg}`); const d = [0, 1, 2].map(() => mk('deco', sc)); const st = mk('stage', sc);
  sc.move = u => d.forEach((e, i) => { const r = (V ? 1500 : 1250) + i * 480 + 60 * Math.sin(u * .7 + i) + u * 26; e.style.cssText += `;left:${V ? 50 : 73}%;top:${V ? 68 : 52}%;width:${r}px;height:${r}px;opacity:${.13 - i * .035}`; }); return [sc, st]; }
const CX = V ? 540 : 1390, CY = V ? 1440 : 545, PS = V ? .47 : .395, AY = V ? 420 : 400;
const enter = u => E.expo(seg(u, 0, .75));

// ==== scenes ====
const S = [];
{ // the day: the whole screen is the battery
  const [sc] = scene('#0b0f1a'); sc.querySelectorAll('.deco').forEach(d => d.remove());
  const NS = 'http://www.w3.org/2000/svg', svg = document.createElementNS(NS, 'svg'); svg.setAttribute('width', W); svg.setAttribute('height', H); svg.style.cssText = 'position:absolute;left:0;top:0';
  svg.innerHTML = '<defs><linearGradient id="lg" x1="0" y1="0" x2="0" y2="1"><stop offset="0"/><stop offset="1"/></linearGradient></defs><path opacity=".45"/><path fill="url(#lg)"/>'; sc.appendChild(svg);
  const [p1, p2] = svg.querySelectorAll('path'), [g1, g2] = svg.querySelectorAll('stop');
  const cx = 'position:absolute;left:0;right:0;text-align:center;font-weight:800;letter-spacing:-.03em;line-height:1;font-variant-numeric:tabular-nums;';
  const clock = mk('', sc, cx + `top:${V ? 420 : 150}px;font-size:${V ? 90 : 76}px;letter-spacing:0;font-weight:700`), num = mk('', sc, cx + `top:${V ? 680 : 290}px;font-size:${V ? 350 : 480}px`), q = mk('', sc, cx + `top:${V ? 1150 : 790}px;font-size:${V ? 160 : 190}px`, 'Nereye gitti?');
  const COL = [[1, 0x2e, 0xd5, 0x8b], [.6, 0xe9, 0xb9, 0x2f], [.28, 0xff, 0x4f, 0x45]];
  const mix = (p, d = 1) => { const i = p > .6 ? 0 : 1, a = COL[i], b = COL[i + 1], k = clamp((a[0] - p) / (a[0] - b[0])); return `rgb(${[1, 2, 3].map(j => Math.round(lerp(a[j], b[j], k) * d)).join()})`; };
  S.push([0, sc, u => {
    const k = E.io(seg(u, .5, 3.5)) * .55 + seg(u, .5, 3.5) * .45, pct = lerp(1, .28, k), min = Math.round(lerp(420, 1205, k)), y0 = H * (1 - lerp(.03, 1, pct)) + (V ? 0 : 0);
    const path = (ph, a, off) => { let d = `M0,${H}`; for (let x = 0; x <= W; x += 24) d += `L${x},${(y0 + off + a * Math.sin(x / 210 + u * 3 + ph) + a * .5 * Math.sin(x / 97 - u * 4.1 + ph)).toFixed(1)}`; return d + `L${W},${H}Z`; };
    const amp = lerp(6, 24, Math.sin(Math.PI * seg(u, .3, 4))); p1.setAttribute('d', path(2, amp * 1.3, -16)); p2.setAttribute('d', path(0, amp, 0));
    p1.setAttribute('fill', mix(pct)); g1.setAttribute('stop-color', mix(pct)); g2.setAttribute('stop-color', mix(pct, .62));
    clock.textContent = `${pad(Math.floor(min / 60), 2)}:${pad(min % 60, 2)}`; num.textContent = '%' + Math.round(pct * 100);
    const hit = u >= 3.5 ? Math.exp(-(u - 3.5) * 7) : u < .4 ? Math.exp(-u * 8) : 0; num.style.transform = `translate(${Math.sin(u * 90) * hit * 9}px,${Math.cos(u * 77) * hit * 7}px) scale(${1 + hit * .1})`;
    pop(q, u, 4.0, 1.6); const out = E.in(seg(u, 5.05, 5.5)); sc.style.transform = `scale(${1 + out * .25})`;
  }]);
}
const hero = (st, css) => { const h = mk('', st, 'position:absolute;width:900px;height:1300px;' + css); const a = document.createElement('img'), b = document.createElement('img'); a.style.cssText = b.style.cssText = 'position:absolute;left:0;top:0;width:900px'; h.append(a, b);
  h.at = k => { const n = pad(clamp(Math.round(k), 0, 89), 3); put(a, `a/hero/device_${n}.png`); put(b, `a/hero/ring_${n}.png`); }; return h; };
{ // ask ScreenPulse
  const [sc, st] = scene('linear-gradient(140deg,#4c7dff,#2146e6)'); const h = hero(st, V ? 'left:90px;top:640px' : 'left:1010px;top:-110px');
  const a = mk('a', sc, `left:${PX}px;top:${V ? 230 : 330}px;font-size:${V ? 138 : 168}px;line-height:1.02`, "ScreenPulse'a<br>sor."), s = sub(sc, V ? 550 : 730, 'Ekranını ve pilini senin yerine izler.', V ? 50 : 50);
  S.push([T.hero, sc, u => { h.at(u * 60); const p = E.expo(seg(u, 0, .9)); h.style.transform = `translateX(${(1 - p) * 700}px) scale(${lerp(.85, V ? 1 : 1.02, p) + u * .012}) rotate(${(1 - p) * 14}deg)`; pop(a, u, .5, .8); a.style.transformOrigin = '0 50%'; pop(s, u, 1.0, .9); }]);
}
{ // 1: how long was the screen on
  const C = '#2146e6', [sc, st] = scene('linear-gradient(140deg,#3b6bff,#1d3fd8)'), q = new Question(sc, ['Ekranım kaç\nsaat açık kaldı?', 'Ekranım kaç\nsaat açık\nkaldı?']);
  const p = new Phone(st, [[43, 364, 994, 1078], [43, 1480, 482, 376], [556, 1480, 481, 376]]), pen = new Pen(p, 0, 600, 615, 395, 400);
  const a = new Answer(sc, '[3sa 25dk]', C, AY, V ? 190 : 176), s = sub(sc, AY + (V ? 240 : 225), 'Fişten çektiğin andan beri,<br>dakikası dakikasına.'), pl = pill(sc, PX, AY + (V ? 378 : 400), 'Fişten fişe ekran süresi', V ? 42 : 40);
  S.push([T.q1, sc, u => {
    const v = u - T.answer, e = enter(v + .25); q.at(u, T.answer - .15); p.at(lerp(CX + 900, CX, e), CY + 8 * Math.sin(u * 1.5), PS, lerp(-60, -17, e) + u * 1.2, 4, 1.5); p.show('a/home.jpg', 0, seg(v, .45, .8));
    p.lift(0, seg(v, .5, .95), 0, V ? -115 : -47, 160, V ? 1.4 : 1.55); p.lift(1, seg(v, 1.3, 1.7), V ? -110 : -160, V ? 134 : 390, 170, V ? 1.4 : 1.55, -1); p.lift(2, seg(v, 1.5, 1.9), V ? 110 : 160, V ? 134 : 390, 170, V ? 1.4 : 1.55, 1);
    pen.at(seg(v, .95, 1.45)); a.at(v, 0); const m = Math.round(205 * E.out(seg(v, .05, .8))); for (const c of a.hl[0].children) c.textContent = `${Math.floor(m / 60)}sa ${m % 60}dk`; pop(s, v, .5, .92); pop(pl, v, 2.0, .8);
  }]);
}
{ // 2: which app
  const C = '#5a2be0', [sc, st] = scene('linear-gradient(140deg,#8a5bff,#5325d6)'), q = new Question(sc, ['En çok hangi\nuygulamada?', 'En çok hangi\nuygulamada?']);
  const p = new Phone(st, [0, 1, 2, 3, 4].map(i => [43, 503 + 284 * i, 994, 257]));
  const a = new Answer(sc, 'Hepsi sırayla, [süresiyle.]', C, AY, V ? 122 : 132, V ? 960 : 860), s = sub(sc, AY + (V ? 305 : 335), 'Hangi uygulama ne kadar<br>açık kaldı, tek listede.');
  S.push([T.q2, sc, u => {
    const v = u - T.answer, e = enter(v + .25); q.at(u, T.answer - .15); p.at(CX + (V ? 0 : 20), lerp(CY + 1500, CY, e) + 8 * Math.sin(u * 1.5), PS, lerp(30, -20, e) + u * 1.5, 6, 2); p.show('a/apps.jpg', 0, seg(v, .4, .7));
    for (let i = 0; i < 5; i++) p.lift(i, seg(v, .45 + i * .14, .85 + i * .14), (i - 2) * -14, V ? -160 + (i - 2) * 138 : -27 + (i - 2) * 177, 160, V ? 1.5 : 1.62);
    a.at(v, 0); pop(s, v, .6, .92);
  }]);
}
{ // 3: when did the battery fall
  const C = '#0a8f6a', [sc, st] = scene('linear-gradient(140deg,#17c08d,#08805e)'), q = new Question(sc, ['Pil ne zaman,\nne kadar düştü?', 'Pil ne zaman,\nne kadar\ndüştü?']);
  const p = new Phone(st, [[0, 770, 850, 710, 50]]);
  const a = new Answer(sc, 'Parmağını sür, [o arayı gör.]', C, AY, V ? 122 : 132, V ? 960 : 880), s = sub(sc, AY + (V ? 305 : 335), 'Günün her saati eğride.');
  S.push([T.q3, sc, u => {
    const v = u - T.answer, e = enter(v + .25); q.at(u, T.answer - .15); p.at(lerp(CX + 900, CX + (V ? 0 : 40), e), CY + 8 * Math.sin(u * 1.4), PS, lerp(60, 13, e) - u, 4, -1.5); p.show(frame('curve', v - .75, 76, 38), 0, seg(v, .4, .7));
    p.lift(0, seg(v, .45, .9), V ? 115 : 130, V ? -162 : 60, 160, V ? 2 : 1.95); a.at(v, 0); pop(s, v, .6, .92);
  }]);
}
{ // 4: is it really charging fast
  const C = '#e0590f', [sc, st] = scene('linear-gradient(140deg,#ff9d3a,#ee5f17)'), q = new Question(sc, ['Gerçekten hızlı\nmı doluyor?', 'Gerçekten hızlı\nmı doluyor?']);
  const p = new Phone(st, [[25, 655, 760, 850, 60], [40, 1580, 1000, 232, 60]]);
  const n = pill(sc, PX, AY - (V ? 85 : 78), 'YENİ', V ? 34 : 32, 'letter-spacing:.12em'), a = new Answer(sc, 'Kaç watt aldığını [canlı gör.]', C, AY, V ? 122 : 132, V ? 960 : 880), a2 = new Answer(sc, 'Her anın [wattı burada.]', C, AY, V ? 122 : 132, V ? 960 : 880), s = sub(sc, AY + (V ? 305 : 335), 'Takıldığı andan şimdiye kadar.<br>Parmağını halkada gezdir.');
  S.push([T.q4, sc, u => {
    const v = u - T.answer, e = enter(v + .25); q.at(u, T.answer - .15); p.at(CX + (V ? 0 : 30), lerp(CY - 1500, CY, e) + 8 * Math.sin(u * 1.3), PS, lerp(-30, -14, e) + u * 1.2, 5, 1.5); p.show(frame('ring', v - 1.35, 136, 52), 0, seg(v, .4, .7));
    p.lift(0, seg(v, .45, .9), V ? 135 : 160, V ? -270 : -224, 160, V ? 1.9 : 1.8); p.lift(1, seg(v, 2.5, 2.9), V ? 0 : 25, V ? 136 : 225, 170, V ? 1.7 : 1.65);
    pop(n, v, 0, .6); a.at(v, 0, 1.4); a2.at(v, 1.5); pop(s, v, 1.75, .92);
  }]);
}
{ // 5: the battery's state
  const C = '#0b6fa8', [sc, st] = scene('linear-gradient(140deg,#22b3d9,#0a639b)'), q = new Question(sc, ['Pilimin\ndurumu ne?', 'Pilimin\ndurumu ne?']);
  const p = new Phone(st, [[554, 2744, 429, 232, 60], [556, 2102, 427, 286, 60], [554, 2484, 429, 232, 60]]), pen = new Pen(p, 0, 572, 2822, 135, 88);
  const a = new Answer(sc, '[Döngü,] sıcaklık, voltaj.', C, AY, V ? 122 : 132, V ? 960 : 880), s = sub(sc, AY + (V ? 305 : 335), 'Kaç kez dolup boşaldı,<br>şu an kaç derece, sağlığı nasıl.');
  S.push([T.q5, sc, u => {
    const v = u - T.answer, e = enter(v + .25); q.at(u, T.answer - .15); p.at(lerp(CX + 900, CX + (V ? 0 : 60), e), CY + 8 * Math.sin(u * 1.5), PS, lerp(-60, -15, e) + u, 4, 1); p.show('a/home.jpg', lerp(300, 1270, E.io(seg(v, -.15, .55))), seg(v, .5, .75));
    const o = V ? -229 : -204, y = V ? [-637, -539, 365] : [-481, -347, 591]; p.lift(1, seg(v, .5, .9), o - 40, y[0], 160, 2.5, -1); p.lift(0, seg(v, 1, 1.4), o + 40, y[1], 170, 2.5, 1); p.lift(2, seg(v, 1.5, 1.9), o - 40, y[2], 160, 2.5, -1);
    pen.at(seg(v, 1.4, 1.85)); a.at(v, 0); pop(s, v, .7, .92);
  }]);
}
{ // 6: must I open the app each time? No: widgets, the lock screen
  const C = '#2b2f7a', [sc, st] = scene('linear-gradient(140deg,#343a96,#14183f)'), q = new Question(sc, ['Her seferinde uygulamayı\nmı açacağım?', 'Her seferinde\nuygulamayı mı\naçacağım?']);
  const no = mk('a', sc, `left:0;right:0;top:${V ? 720 : 330}px;text-align:center;font-size:${V ? 330 : 420}px;line-height:1`, 'Hayır.');
  const wall = mk('', st, `position:absolute;left:50%;top:50%;width:0;height:0;transform-style:preserve-3d`), cols = [];
  const LIST = [['widget@', 864, 496], ['watt_wave@', 864, 496], ['widget_4x4_dark', 864, 994], ['watt_ring@', 864, 496], ['watt_bolt@', 864, 496], ['watt_fill_4x4_dark_charging', 864, 994], ['watt_fill@', 864, 496], ['widget_4x1_dark', 864, 248], ['watt_ring_4x4_dark_battery', 864, 994], ['watt_wave_4x1_dark_charging', 864, 248]];
  for (let c = 0; c < 5; c++) { const col = mk('', wall, 'position:absolute;top:0'); col.style.left = (c - 2.5) * 920 + 'px'; let y = 0; const it = []; for (let r = 0; r < 9; r++) { const [n, w, h] = LIST[(r * 3 + c * 7) % LIST.length]; const e = mk('wg', col, `left:0;top:${y}px;width:${w}px;height:${h}px;border-radius:65px`); const im = document.createElement('img'); e.appendChild(im); it.push([im, n]); y += h + 56; } cols.push([col, y, it]); }
  const veil = mk('', sc, `position:absolute;inset:0;background:${V ? 'linear-gradient(180deg,#191d4df5 24%,#191d4d00 48%)' : 'linear-gradient(90deg,#191d4df2 34%,#191d4d00 72%)'}`), st2 = mk('stage', sc);
  const p = new Phone(st2, [[40, 1010, 1000, 515, 60]]);
  const a = new Answer(sc, '[Widget\'ta.]', C, V ? 320 : 330, V ? 140 : 150, V ? 960 : 900), b = new Answer(sc, '[Kilit ekranında.]', C, V ? 510 : 525, V ? 122 : 128, V ? 980 : 980), s = pill(sc, PX, V ? 700 : 735, 'Pili yormadan.', V ? 50 : 50, 'background:#1fbf75'), s0 = sub(sc, V ? 230 : 240, 'Uygulamayı açmadan', V ? 54 : 52);
  S.push([T.q6, sc, u => {
    const v = u - 1.5, g = seg(v, .85, 1.25); q.el.style.display = v < 0 ? '' : 'none'; q.at(u, 9);
    const k = seg(v, 0, .08), hit = v >= 0 ? Math.exp(-v * 9) : 0; no.style.opacity = k * (1 - seg(v, .8, .95)); no.style.transform = `translate(${Math.sin(u * 90) * hit * 12}px,0) scale(${(1 + .35 * hit) * (1 + E.in(seg(v, .7, .95)) * .5)})`;
    const on = E.expo(seg(v, .85, 1.7)); st.style.opacity = g; veil.style.opacity = g; st2.style.opacity = seg(v, 2.4, 2.5);
    wall.style.transform = `translate3d(${V ? 260 : 420}px,${V ? 420 : 0}px,${lerp(-2600, -500, on) + v * 40}px) rotateX(38deg) rotateZ(-24deg) scale(.62)`;
    if (g > 0) cols.forEach(([col, h, it], c) => { col.style.transform = `translateY(${-h / 2 + (c % 2 ? 1 : -1) * (v * 130 - 300)}px)`; it.forEach(([im, n]) => put(im, n.endsWith('@') ? frame(n.slice(0, -1), v, 135) : `a/w/${n}.jpg`)); });
    const e = enter(v - 2.4); p.at(lerp(CX + 900, CX + 40, e), CY + 8 * Math.sin(u * 1.5), PS, lerp(-60, -15, e) + v, 4, 1.5); if (v > 2.3) { p.show(frame('lock', v - 2.4, 135), 0, seg(v, 2.8, 3.1) * .7); p.lift(0, seg(v, 2.85, 3.25), V ? 0 : -60, V ? 0 : 44, 160, V ? 1.8 : 1.65); } else p.lift(0, 0, 0, 0, 0, 1);
    pop(s0, v, 1.1, .92); a.at(v, 1.5); b.at(v, 2.5); pop(s, v, 3.5, .7);
  }]);
}
{ // 7: my data
  const C = '#0d1b2a', [sc] = scene('#eef3ff'); sc.style.color = C; sc.querySelectorAll('.deco').forEach(d => d.style.borderColor = '#2146e6'); const q = new Question(sc, ['Peki verilerim?', 'Peki\nverilerim?']);
  const a = mk('a', sc, `left:0;right:0;text-align:center;top:${V ? 700 : 330}px;font-size:${V ? 170 : 210}px;line-height:1.02;color:#0d1b2a`, V ? 'Telefonunda<br>kalır.' : 'Telefonunda kalır.');
  const row = mk('', sc, `position:absolute;left:0;right:0;top:${V ? 1130 : 660}px;display:flex;gap:${V ? 30 : 32}px;align-items:center;justify-content:center;flex-direction:${V ? 'column' : 'row'}`);
  const ch = ['İnternet izni yok', 'Hesap gerekmez', 'Tamamen çevrimdışı'].map(t => mk('pill', row, `position:static;font-size:${V ? 54 : 50}px;padding:.45em .9em;background:#2146e6`, t));
  S.push([T.q7, sc, u => { const v = u - 1, o = seg(u, .88, 1); q.at(u, 9); q.el.style.opacity = 1 - o; pop(a, v, 0, 1.35); ch.forEach((c, i) => pop(c, v, .5 + i * .2, .6)); }]);
}
{ // the end
  const [sc, st] = scene('linear-gradient(140deg,#4c7dff,#2146e6)'), h = hero(st, V ? 'left:90px;top:700px' : 'left:950px;top:-110px'), f = mk('', film, 'position:absolute;inset:0;background:#000;opacity:0;z-index:9');
  const ic = mk('', sc, `position:absolute;left:${PX}px;top:${V ? 190 : 225}px;width:${V ? 170 : 170}px;height:170px;transform-origin:0 50%`, '<img src="a/icon.png" style="width:100%;border-radius:40px;box-shadow:0 20px 50px #0006">');
  const a = mk('a', sc, `left:${PX}px;top:${V ? 390 : 425}px;font-size:${V ? 160 : 168}px;line-height:1;transform-origin:0 50%`, 'ScreenPulse'), s = new Answer(sc, 'Sen sor, <span style="margin-left:.12em"></span>[o söylesin.]', '#2146e6', V ? 575 : 625, V ? 84 : 84);
  const three = mk('', h, 'position:absolute;left:0;right:0;top:565px;text-align:center;font-weight:800;font-size:66px;letter-spacing:-.03em;line-height:1.05;transform:rotate(2.5deg)', '3sa<br>25dk');
  S.push([T.fin, sc, u => { h.at(20 + u * 58); three.style.opacity = seg(u, 1.15, 1.4); const p = E.expo(seg(u, 0, .9)); h.style.transform = `translateX(${(1 - p) * 700}px) scale(${1.02 + u * .01})`; pop(ic, u, 0, .4); pop(a, u, .25, .8); s.at(u, .5); const hit = u >= 3 ? Math.exp(-(u - 3) * 6) : 0; ic.style.transform += ` scale(${1 + hit * .18})`; f.style.opacity = E.io(seg(u, 4.35, 4.95)); film.fade = f; }]);
}

window.renderAt = async t => {
  let i = S.length - 1; while (i > 0 && S[i][0] > t + 1e-6) i--;
  S.forEach(([a, sc], j) => { sc.style.display = j === i || (j === i - 1 && t - S[i][0] < .5) ? 'block' : 'none'; sc.style.zIndex = j === i ? 2 : 1; });
  if (film.fade) film.fade.style.opacity = 0;
  const [a, sc, f] = S[i], u = t - a, w = i ? E.io(seg(u, -.12, .45)) : 1;
  if (i && u < .5) { const [b, , g] = S[i - 1]; g(t - b); S[i - 1][1].move?.(t - b); }
  sc.style.clipPath = w < 1 ? `circle(${w * 118}% at ${i % 2 ? 78 : 22}% ${i % 2 ? 80 : 25}%)` : '';
  f(u); sc.move(u);
  while (waits.length) await Promise.all(waits.splice(0));
  await new Promise(r => requestAnimationFrame(r)); return true;
};
await document.fonts.ready; await Promise.all([...document.fonts].map(f => f.load()));
window.DURATION = T.end; window.ready = true;
