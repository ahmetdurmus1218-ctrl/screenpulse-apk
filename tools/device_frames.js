// Renders the frames of the notification / widget float from the 3D showcase (needs a
// build of showcase: app/src/main/assets/showcase/index.html) with Playwright's Chromium.
//   node tools/device_frames.js <outDir> [tablet|phone] [k0,k1,...]
// Writes <outDir>/<set>_<kk>.png: notif (135x260, dark finish), widget_dark and
// widget_light (219x420), ring_<ff>_<kk> (219x420, the ring alone, ff = 0..20 → 0..100%).
// The float, as on a slow wave: yaw and roll on cos θ, pitch and a ±2% breath on cos 2θ,
// θ = π·k/24 for the 25 frames (played there and back, so the way back is the same path).
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const page = path.join(__dirname, '../app/src/main/assets/showcase/index.html');
const [out, kind = 'tablet', only] = process.argv.slice(2);
const FRAMES = only ? only.split(',').map(Number) : [...Array(25).keys()];
const POSE = (k) => {
  const t = Math.PI * k / 24, c1 = Math.cos(t), c2 = Math.cos(2 * t);
  return { rx: 0.05 + 0.04 * c2, ry: -0.3 + 0.1 * c1, rz: 0.06 * c1, s: SCALE * (1 + 0.02 * c2) };
};
let SCALE = Number(process.env.SCALE || 1);
(async () => {
  fs.mkdirSync(out, { recursive: true });
  const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage({ viewport: { width: 400, height: 600 } });
  p.on('pageerror', (e) => console.log('PAGE ERROR', e.message));
  await p.goto('file://' + page + (kind === 'tablet' ? '#tablet' : ''));
  await p.waitForFunction(() => !!window.Showcase);
  const save = async (name, opts) => {
    const url = await p.evaluate((o) => Showcase.poseShot(o), opts);
    fs.writeFileSync(path.join(out, name + '.png'), Buffer.from(url.split(',')[1], 'base64'));
  };
  const two = (n) => String(n).padStart(2, '0');
  const sets = (process.env.SETS || 'notif,widget_dark,widget_light,ring').split(',');
  for (const set of sets) {
    const light = set === 'widget_light';
    await p.evaluate((l) => Showcase.setData({ light: l, finish: l ? 'white' : 'graphite', brand: '', family: 'GENERIC' }), light);
    const [w, h] = set === 'notif' ? [135, 260] : [219, 420];
    for (const k of FRAMES) {
      if (set === 'ring') for (let f = 0; f <= 20; f++) await save(`ring_${two(f)}_${two(k)}`, { w, h, ...POSE(k), part: 'ring', frac: f / 20 });
      else await save(`${set}_${two(k)}`, { w, h, ...POSE(k) });
    }
  }
  await b.close();
})();
