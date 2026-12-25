// The 40 s cut ("Neden ScreenPulse?", ?cut=40): six reasons, with the 2.2 screens drawn by the app itself
// (PromoFrames.kt → prepare-short.py → short/). Everything it needs of main.js comes in through build().
//  0 title · 4 plug to plug · 10 charging power · 16 Watt widgets · 20 lock screen + widget · 24 battery · 28 and more · 31 privacy · 34 logo
export const DURATION = 40;
export function speedAt(t, { seg, lerp, E }) {
  if (t < 2) return 60 + 520 * Math.pow(t / 2, 2);
  if (t < 3.3) return 2;
  if (t < 4) return 2 + 420 * E.inC(seg(t, 3.3, 4));
  if (t < 5) return lerp(300, 3, E.outC(seg(t, 4, 5)));
  if (t < 33.2) return 3;
  if (t < 34) return 1.5 + 420 * E.inC(seg(t, 33.2, 34));
  return lerp(300, 1.5, E.outC(seg(t, 34, 35)));
}

const T = {
  title: 'Neden ScreenPulse?', titleSub: '6 iyi sebep',
  plug: ['NEDEN 1', 'Fişten fişe ekran süresi.'],
  ring: ['NEDEN 2 · YENİ', 'Kaç watt aldığını\ncanlı gör.'], ring2: 'Parmağını gezdir,\nşarjın her anını gör.',
  watt: ['NEDEN 3 · YENİ', 'Watt widget\'ları'], wattSub: '4 hareketli görünüm · 7 boyut',
  lock: ['NEDEN 4', 'Uygulamayı açmadan gör.'], lockEco: 'Pili yormaz',
  batt: ['NEDEN 5', 'Döngü, sıcaklık, voltaj.'],
  more: 'Ve dahası: akıllı analiz raporları.',
  priv: ['NEDEN 6'],
};

export function build(c) {
  const { V3, HIT0, ACC, E, TXT, clamp, seg, lerp, shake, camera, phones, Card, cards, logo, setReveal, spark, pulseLayers, pulseMat, ringMat, ringMesh, beacon, logoGlow,
    shockAt, burst, burstU, bloom, fx, wordEl, sloganEl, caption, bottomText, sweep, flare, orbit, pop, showPlanet, plugScene, privacy, finale } = c;
  const $ = id => document.getElementById(id);
  TXT.ring = T.ring; TXT.batt = T.batt;
  // the reused scenes carry this cut's numbers
  $('plE').querySelector('.pill').textContent = T.plug[0]; $('plT').textContent = T.plug[1];
  const el = (css, html, parent = $('ov')) => { const d = document.createElement('div'); d.style.cssText = css; d.innerHTML = html; parent.appendChild(d); return d; };
  const CTR = 'position:absolute;left:0;right:0;text-align:center;opacity:0;';
  const title = el(CTR + 'top:700px;font-size:128px;font-weight:800;color:#fff;letter-spacing:-.02em;text-shadow:0 0 50px rgba(110,150,255,.7),0 4px 18px rgba(0,0,0,.6)', T.title);
  const titleSub = el(CTR + 'top:872px;', `<span class="pill">${T.titleSub.toLocaleUpperCase('tr')}</span>`);
  const wE = el(CTR + 'top:54px;', `<span class="pill">${T.watt[0]}</span>`), wT = el(CTR + 'top:116px;font-size:84px;font-weight:700;color:#fff;letter-spacing:-.02em;text-shadow:0 0 34px rgba(110,150,255,.45),0 4px 18px rgba(0,0,0,.65)', T.watt[1]);
  const wS = el(CTR + 'top:952px;font-size:52px;font-weight:700;color:#ffc861;text-shadow:0 0 30px rgba(255,190,80,.5),0 4px 16px rgba(0,0,0,.7)', T.wattSub);
  const lE = el(CTR + 'top:42px;', `<span class="pill">${T.lock[0]}</span>`), lT = el(CTR + 'top:100px;font-size:76px;font-weight:700;color:#fff;letter-spacing:-.02em;text-shadow:0 0 34px rgba(110,150,255,.45),0 4px 18px rgba(0,0,0,.65)', T.lock[1]);
  const side = 'position:absolute;top:470px;width:400px;font-size:50px;font-weight:700;line-height:1.08;color:#fff;opacity:0;text-shadow:0 0 30px rgba(110,150,255,.5),0 4px 16px rgba(0,0,0,.7);';
  const small = s => `<small style="display:block;font-size:26px;letter-spacing:.25em;margin-bottom:12px;color:#9fc0ff">${s}</small>`;
  const lL = el(side + 'left:80px;text-align:right', small('ANA EKRAN') + 'Widget'), lR = el(side + 'right:80px;text-align:left', small('KİLİT EKRANI') + 'Canlı bildirim');
  const eco = el(CTR + 'top:962px;', $('eco').outerHTML.replace(/id="eco"/, 'style="display:inline-flex;align-items:center;gap:20px;font-size:48px;font-weight:700;color:#eafff2;padding:14px 40px;border-radius:999px;border:2px solid rgba(90,225,150,.8);background:rgba(20,80,50,.6);box-shadow:0 0 40px rgba(60,220,130,.45)"').replace(/<span id="ecoT">.*?<\/span>/, `<span>${T.lockEco}</span>`));
  const pE = el(CTR + 'top:110px;', `<span class="pill">${T.priv[0]}</span>`);
  const all = [title, titleSub, wE, wT, wS, lE, lT, lL, lR, eco, pE];
  const fade = (e, k) => { e.style.opacity = +e.style.opacity * k; };

  const LOOKS = ['ring', 'wave', 'bolt', 'fill'];
  for (const l of LOOKS) { const k = cards['s_' + l] = new Card(`short/watt_${l}/0001.jpg`, 496 / 864, 2.0, .15); k.u.uAccent.value.set(0x24367c); k.glow.material.color.set(0xff9a30); } // no bright frame round them (owner)
  const AN = [['pattern', 0x4d7cff], ['curve', 0x2fd68b], ['charge', 0x4d7cff], ['ratio', 0x8fa3ff], ['power', 0x4d7cff]];
  for (const [n, col] of AN) { const k = cards['a_' + n] = new Card(`short/card_${n}.png`, 464 / 994, 2.0, .11); k.u.uAccent.value.set(col); k.glow.material.color.set(col); }
  const at = (dir, u, n, fps = 30) => `short/${dir}/${String(clamp(1 + Math.floor(u * fps + 1e-6), 1, n)).padStart(4, '0')}.jpg`;

  function opening(t) { // the logo flies in, hits, and asks the question
    const D = t < 2 ? 6.6 + 420 * Math.pow(1 - t / 2, 2.2) : t < 3.3 ? lerp(6.6, 6.2, E.outQ(seg(t, 2, 3.3))) : lerp(6.2, -1.5, E.inC(seg(t, 3.3, 4)));
    const hit = t >= 2 ? Math.exp(-(t - 2) * 3.2) : 0, near = seg(D, 60, 9);
    logo.visible = true; logo.position.set(0, .55 * near, -D); logo.rotation.set(0, lerp(-.5, .1, E.ioS(seg(t, 1, 3.4))), 0); logo.scale.setScalar(.9); setReveal(1);
    pulseLayers.forEach((m, i) => { m.opacity = (i === pulseLayers.length - 1 ? 1 : .16 * (1 - (pulseLayers.length - 1 - i) / 9)) * clamp(near * 1.4 + .15); });
    pulseMat.color.setScalar(.96 + hit * .04); ringMat.opacity = clamp(near * 1.2) * (1 - seg(t, 3.5, 3.9)); ringMesh.scale.setScalar(t > 3.3 ? lerp(1, 1.6, E.inC(seg(t, 3.3, 4))) : 1);
    beacon.material.opacity = (1 - near) * .9; beacon.scale.setScalar(.06 + seg(t, 0, 2) * .08);
    logoGlow.material.opacity = near * (.26 + hit * .18); logoGlow.material.color.set(0x4d74ff);
    camera.position.copy(shake(t, hit * .05)); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, 0, -10)); camera.updateMatrixWorld();
    showPlanet(new V3(0, -430, -420), 10, lerp(-17, -14.5, seg(t, 0, 4)), t, .8);
    shockAt(0, logo.position.clone().add(new V3(0, 0, .05)), t, 2, 1.1, 13, 0x9ab8ff); shockAt(1, logo.position.clone().add(new V3(0, 0, .05)), t, 2.12, 1.4, 8, 0x5d7dff);
    fx.uniforms.uFlash.value = (t >= 2 ? .18 * Math.exp(-(t - 2) * 12) : 0) + (t > 3.8 ? .35 * E.inQ(seg(t, 3.8, 4)) : 0);
    fx.uniforms.uRadial.value = t < 2 ? .1 * seg(t, .3, 2) : E.inC(seg(t, 3.3, 4)) * .28; fx.uniforms.uCA.value = .0015 + hit * .006;
    bloom.strength = .9 + hit * .3;
    pop(title, t, 2, 1.35); pop(titleSub, t, 2.5, 1.3);
    const out = seg(t, 3.45, 3.85); for (const e of [title, titleSub]) { fade(e, 1 - out); if (out) { e.style.transform = `scale(${1 + out * .6})`; e.style.filter = `blur(${out * 12}px)`; } }
    fx.uniforms.uFade.value = 1 - seg(t, 0, .35);
  }
  opening.quiet = true;

  function ring(t, S) { // charging power: the watts now, then a finger along the ring (6 s)
    const u = t - S, ph = phones[0], spin = lerp(1.75, -.2, E.outBack(seg(u, 0, 1.0))), out = E.inC(seg(u, 5.5, 6));
    ph.place(.78, .025 * Math.sin(u * 1.3), 0, spin + .1 * Math.sin(u * .5), .02, 0);
    ph.show(at('ring', Math.max(0, u - 3.05), 136, 50), { accent: 0xff9a30, glow: .3 });
    const k = E.ioS(seg(u, 1.4, 2.9)), far = new V3(.3, 0, 0), close = new V3(.36, .16, 0);
    orbit(far.lerp(close, k), lerp(4.0, 3.15, k) - .15 * seg(u, 2.9, 5.5) - out * 1.6, lerp(.1, -.03, seg(u, 0, 5.5)), .04);
    burst.visible = u < 1.3; burst.position.copy(ph.g.position); burstU.uP.value = seg(u, 0, 1.3); burstU.uC.value.set(0xffb04a);
    fx.uniforms.uFlash.value = .4 * Math.exp(-u * 8); fx.uniforms.uDir.value.set((1 - seg(u, 0, .35)) * .05, 0); fx.uniforms.uRadial.value = out * .25;
    if (TXT.ring[1] !== T.ring[1] && u < 3.1) TXT.ring = T.ring;
    if (u < 3.25) { TXT.ring = T.ring; caption('ring', 'L', u, .5, 3.2, ACC.amber); } else { TXT.ring = [T.ring[0], T.ring2]; caption('ring', 'L', u - 2.75, .5, 2.75, ACC.amber); }
  }

  function watts(t, S) { // the four looks, one per hit (4 s)
    const u = t - S, out = E.inC(seg(u, 3.5, 4));
    LOOKS.forEach((l, i) => {
      const k = cards['s_' + l], h = [.5, .75, 1.0, 1.25][i] - .3, a = E.outBack(seg(u, h, h + .5)), sx = i % 2 ? 1 : -1, sy = i < 2 ? 1 : -1;
      if (u < h) return;
      k.g.visible = true; k.src = at('watt_' + l, u, 134); k.u.uOpacity.value = clamp(seg(u, h, h + .15)); k.glow.material.opacity = .22;
      k.g.position.set(sx * (1.03 + out * 2.2), -.07 + sy * (.56 + out * .8) + .02 * Math.sin(u * 1.5 + i * 1.7), lerp(-6, 0, a) + out * 2);
      k.g.rotation.set(.05 * Math.sin(u * 1.1 + i * 2) - sy * .04, -sx * (.16 + .5 * (1 - a)) + .03 * Math.sin(u + i), 0);
    });
    camera.position.set(.12 * Math.sin(u * .8), 0, lerp(5.95, 5.6, E.ioS(seg(u, 0, 4)))); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, 0, 0));
    fx.uniforms.uFlash.value = .3 * Math.exp(-u * 8); fx.uniforms.uRadial.value = .2 * (1 - seg(u, 0, .45)) + out * .25;
    pop(wE, u, .1, 1.3); pop(wT, u, .2, 1.12); pop(wS, u, HIT0 + 1.0, 1.25);
    [wE, wT, wS].forEach(e => fade(e, 1 - seg(u, 3.5, 3.85)));
  }

  function lock(t, S) { // widget on the home screen, notification on the lock screen (4 s)
    const u = t - S, a = phones[0], b = phones[1], out = E.inC(seg(u, 3.5, 4)), k = E.outBack(seg(u, 0, .9)), y = -.17;
    a.place(lerp(-3, -.7, k), y + .03 * Math.sin(u * 1.2), 0, lerp(.45, .24, seg(u, 0, 4)), 0, 0); b.place(lerp(3, .7, k), y + .03 * Math.sin(u * 1.2 + 1), 0, -lerp(.45, .24, seg(u, 0, 4)), 0, 0);
    a.show(at('homescreen', u, 134), { accent: 0x3a5cff }); b.show(at('lockscreen', u, 134), { accent: 0x5a4dff });
    camera.position.set(0, .02, lerp(5.9, 5.35, E.outC(seg(u, 0, 3.5))) - out * 3); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, .02, 0)); camera.updateMatrixWorld();
    showPlanet(new V3(40, -440, -430), 26, -15, t, .8);
    fx.uniforms.uFlash.value = .3 * Math.exp(-u * 8); fx.uniforms.uDir.value.set((1 - seg(u, 0, .35)) * .05, 0); fx.uniforms.uRadial.value = out * .25;
    pop(lE, u, .1, 1.3); pop(lT, u, .2, 1.12); pop(lL, u, HIT0, 1.3); pop(lR, u, HIT0 + .25, 1.3); pop(eco, u, 1.75, 1.35);
    [lE, lT, lL, lR, eco].forEach(e => fade(e, 1 - seg(u, 3.5, 3.85)));
  }

  function batt(t, S) { // the home page scrolls down to its battery card (4 s)
    const u = t - S, ph = phones[0], k = E.outC(seg(u, 0, 1.4)), out = E.inC(seg(u, 3.55, 4));
    ph.place(-.85, .03 * Math.sin(u * 1.2), 0, lerp(.6, .2, k), lerp(-.5, -.03, k), 0);
    ph.show(at('home', u, 240, 60), { accent: 0x15804a, glow: .24 });
    const z = E.ioS(seg(u, .9, 2.6)); orbit(new V3(lerp(-.4, -.45, z), .03, 0), lerp(3.9, 2.75, z) - out * 1.4, -.08, .05);
    fx.uniforms.uRadial.value = .2 * (1 - seg(u, 0, .45)) + out * .2; fx.uniforms.uFlash.value = .35 * Math.exp(-u * 8);
    caption('batt', 'R', u, .7, 3.6, ACC.green);
  }

  function more(t, S) { // the analytics cards, flown past (3 s)
    const u = t - S, L = [['power', 1.55, -.42, -2.0, -.42], ['ratio', -1.6, .42, -4.4, .4], ['charge', 1.55, .42, -6.6, -.4], ['curve', -1.55, -.4, -8.8, .4], ['pattern', 0, .05, -11.8, 0]];
    for (const [n, x, y, z, yaw] of L) { const k = cards['a_' + n]; k.g.visible = true; k.u.uOpacity.value = 1; k.g.position.set(x, y + .04 * Math.sin(u * 1.5 + x), z); k.g.rotation.set(.04 * Math.sin(u + z), yaw, 0); }
    const z = u < 2.4 ? lerp(3.2, -8.3, E.ioS(seg(u, -.25, 2.4))) : lerp(-8.3, -11.2, E.inC(seg(u, 2.4, 3)));
    const x = .3 * Math.sin(u * 2) * (1 - seg(u, 1.8, 2.4)); camera.position.set(x, .05, z); camera.up.set(0, 1, 0); camera.lookAt(new V3(x * .3, .02, z - 6));
    fx.uniforms.uRadial.value = .2 * (1 - seg(u, 0, .4)) + E.inC(seg(u, 2.4, 3)) * .22; fx.uniforms.uFlash.value = .28 * Math.exp(-u * 8);
    bottomText(T.more, u, HIT0 + .25, 2.75, '#fff', 940);
  }

  function priv(t, S) { // main.js's privacy scene, 3 s long: from 2 s on it plays its way out faster
    const u = t - S; privacy(u < 2 ? t : S + 2 + (u - 2) * 2, S);
    pop(pE, u, .15, 1.3); fade(pE, 1 - seg(u, 2.3, 2.7));
  }

  // the logo at the end, 6 s: main.js's finale, its last hit at 4 s and then the fade
  function end(t, S) {
    const u = t - S, hit = u >= 4 ? Math.exp(-(u - 4) * 3.5) : 0; finale(t, S);
    if (u >= 4) { shockAt(1, logo.position.clone().add(new V3(0, 0, .05)), t, S + 4, 1.3, 12, 0xa48bff); fx.uniforms.uFlash.value += .14 * hit * hit; bloom.strength += hit * .2; }
    const k = E.ioS(seg(u, 5.2, 5.95)); fx.uniforms.uFade.value = k; fade(wordEl, 1 - k); fade(sloganEl, 1 - k);
  }

  const wrap = f => { const g = (t, S) => { all.forEach(e => { e.style.opacity = 0; }); f(t, S); }; g.quiet = f.quiet; return g; };
  return { FIRST: 4, ACCENTS: [7.7, 13.75, 21.75, 38],
    SCENES: [[0, 4, opening], [4, 10, plugScene], [10, 16, ring], [16, 20, watts], [20, 24, lock], [24, 28, batt], [28, 31, more], [31, 34, priv], [34, 40.1, end]].map(([a, b, f]) => [a, b, wrap(f)]) };
}
