// ScreenPulse tanıtım videosu: bilgisayarın ekran kartıyla render.
// Kullanım: node render-pc.js [dil=tr] [paralel=2]
// 1) Kayıtlardan kareleri çıkarır (bir kez), 2) her kareyi çizer, 3) müzikle birleştirir.
// Kısa (40 s) kurgu: node render-pc.js tr 4 40 (short/ ve music-short.wav hazır olmalı, bkz. README)
// Yarıda kalırsa tekrar çalıştırın: biten parçaları atlar.
const { chromium } = require('playwright');
const ffmpeg = process.env.SP_FFMPEG || require('ffmpeg-static');
const { spawn, spawnSync } = require('child_process');
const http = require('http');
const fs = require('fs');
const path = require('path');

const ROOT = __dirname;
const LANG = process.argv[2] || 'tr';
const WORKERS = Math.max(1, +(process.argv[3] || 2));
const SHORT = process.argv[4] === '40';
const FPS = 60, DURATION = SHORT ? 40 : 86, CH = 120;
const TOTAL = +(process.env.SP_FRAMES || DURATION * FPS); // SP_FRAMES: only for a quick test
const OUT = path.join(ROOT, `ScreenPulse-${LANG}${SHORT ? '-40s' : ''}.mp4`);
const CHUNKS = path.join(ROOT, `parcalar_${LANG}${SHORT ? '_40' : ''}`);

function run(args) {
  const r = spawnSync(ffmpeg, ['-v', 'error', '-y', ...args], { stdio: 'inherit' });
  if (r.status !== 0) throw new Error('ffmpeg hata verdi: ' + args.join(' '));
}

// ---- 1) screen recordings -> 60 fps frames, status bar painted over ----
const SCENES = [
  ['home', 'c1', 0.0, 2.3, 4, 'row'], ['detail', 'c1', 2.3, 7.9, 6, 'row'], ['pattern', 'c1', 12.9, 17.0, 4, 'row'],
  ['curve', 'c1', 23.8, 28.3, 4, 'row'], ['charge', 'c3', 1.0, 5.5, 4, 'row'], ['ratio', 'c3', 9.0, 13.5, 4, 'row'],
  ['apps', 'c3', 16.0, 20.5, 4, 'row'], ['info', 'c3', 26.0, 30.0, 4, 'col'],
];
function extractFrames() {
  for (const [id, clip, a, b, dur, mode] of SCENES) {
    const dir = path.join(ROOT, 'frames', id), need = dur * FPS;
    if (fs.existsSync(dir) && fs.readdirSync(dir).filter(f => f.endsWith('.jpg')).length >= need) continue;
    fs.rmSync(dir, { recursive: true, force: true }); fs.mkdirSync(dir, { recursive: true });
    const len = b - a, f = dur / len;
    const src = mode === 'row'
      ? 'crop=1080:3:0:146,scale=1080:146,boxblur=luma_radius=30:luma_power=3:chroma_radius=15:chroma_power=3'
      : 'crop=8:146:0:0,scale=1080:146';
    console.log('Kareler çıkarılıyor:', id);
    run(['-ss', String(a), '-t', String(len), '-i', path.join(ROOT, 'rec', clip + '.mp4'), '-filter_complex',
      `[0:v]setpts=${f}*(PTS-STARTPTS),fps=60,split[a][b];[b]${src},format=rgba,geq=r='r(X,Y)':g='g(X,Y)':b='b(X,Y)':a='if(lt(Y,116),255,255*(146-Y)/30)'[p];[a][p]overlay=0:0`,
      '-q:v', '3', path.join(dir, '%04d.jpg')]);
  }
}

// ---- small static file server for the page ----
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.json': 'application/json', '.png': 'image/png', '.jpg': 'image/jpeg', '.otf': 'font/otf' };
function serve() {
  return new Promise(res => {
    const srv = http.createServer((req, rsp) => {
      const p = path.join(ROOT, decodeURIComponent(req.url.split('?')[0]));
      if (!p.startsWith(ROOT) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { rsp.writeHead(404); rsp.end(); return; }
      rsp.writeHead(200, { 'Content-Type': TYPES[path.extname(p)] || 'application/octet-stream' }); fs.createReadStream(p).pipe(rsp);
    });
    srv.listen(0, '127.0.0.1', () => res(srv));
  });
}

// ---- 2) render ----
async function openPage(browser, port) {
  const page = await browser.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
  page.on('pageerror', e => { if (!/404|Failed to fetch|decode/i.test(e.message)) console.log('sayfa hatası:', e.message); });
  await page.goto(`http://127.0.0.1:${port}/index.html?lang=${LANG}${SHORT ? '&cut=40' : ''}`);
  await page.waitForFunction(() => window.ready, null, { timeout: 120000 });
  await page.evaluate(async () => { await window.ready; await Promise.all([...document.fonts].map(f => f.load().catch(() => {}))); });
  return page;
}
async function renderChunks(page, wi) {
  for (let c = wi; c * CH < TOTAL; c += WORKERS) {
    const final = path.join(CHUNKS, `c${String(c).padStart(3, '0')}.mp4`), tmp = final + '.part.mp4';
    if (fs.existsSync(final)) continue;
    const ff = spawn(ffmpeg, ['-y', '-loglevel', 'error', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'mjpeg', '-i', '-',
      '-c:v', 'libx264', '-preset', 'medium', '-crf', '16', '-pix_fmt', 'yuv420p', tmp]);
    ff.stderr.on('data', d => process.stderr.write(d));
    for (let f = c * CH; f < Math.min(TOTAL, (c + 1) * CH); f++) {
      await page.evaluate(t => window.renderAt(t), f / FPS);
      const buf = await page.screenshot({ type: 'jpeg', quality: 94 });
      if (!ff.stdin.write(buf)) await new Promise(r => ff.stdin.once('drain', r));
    }
    ff.stdin.end(); await new Promise(r => ff.on('close', r)); fs.renameSync(tmp, final);
    const done = fs.readdirSync(CHUNKS).filter(f => /^c\d+\.mp4$/.test(f)).length;
    console.log(`Parça ${done}/${Math.ceil(TOTAL / CH)} bitti`);
  }
}

(async () => {
  if (!SHORT) extractFrames();
  fs.mkdirSync(CHUNKS, { recursive: true });
  const srv = await serve(), port = srv.address().port;
  // a visible window, so the browser uses the graphics card (headless may fall back to the CPU)
  const launch = () => chromium.launch({
    headless: !!process.env.SP_HEADLESS, executablePath: process.env.SP_CHROME || undefined,
    args: [...(process.env.SP_HEADLESS ? ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] : []),'--ignore-gpu-blocklist', '--enable-gpu-rasterization', '--disable-renderer-backgrounding',
      '--disable-background-timer-throttling', '--disable-backgrounding-occluded-windows'],
  });
  // without a graphics card a browser of its own per worker is faster (each draws on its own CPU cores)
  const browsers = [await launch()], pages = [];
  for (let i = 0; i < WORKERS; i++) { if (i && process.env.SP_HEADLESS) browsers.push(await launch()); pages.push(await openPage(browsers[browsers.length - 1], port)); }
  const gpu = await pages[0].evaluate(() => { const gl = document.createElement('canvas').getContext('webgl'); const x = gl && gl.getExtension('WEBGL_debug_renderer_info'); return x ? gl.getParameter(x.UNMASKED_RENDERER_WEBGL) : 'bilinmiyor'; });
  console.log('Ekran kartı:', gpu);
  if (/swiftshader|llvmpipe|software/i.test(gpu)) console.log('UYARI: ekran kartı kullanılamadı, render yavaş olacak.');
  console.log('Render başladı. Açılan pencereleri küçültmeyin; bilgisayar uykuya geçmesin.');
  const t0 = Date.now();
  await Promise.all(pages.map((p, i) => renderChunks(p, i)));
  for (const b of browsers) await b.close(); srv.close();
  console.log(`Render bitti (${((Date.now() - t0) / 60000).toFixed(1)} dk). Müzikle birleştiriliyor...`);

  // ---- 3) join + music ----
  const files = fs.readdirSync(CHUNKS).filter(f => /^c\d+\.mp4$/.test(f)).sort();
  if (files.length !== Math.ceil(TOTAL / CH)) throw new Error('Eksik parça var, tekrar çalıştırın.');
  const list = path.join(CHUNKS, 'liste.txt');
  fs.writeFileSync(list, files.map(f => `file '${path.join(CHUNKS, f).replace(/\\/g, '/').replace(/'/g, "'\\''")}'`).join('\n'));
  run(['-f', 'concat', '-safe', '0', '-i', list, '-i', path.join(ROOT, SHORT ? 'music-short.wav' : fs.existsSync(path.join(ROOT, 'music.flac')) ? 'music.flac' : 'music.wav'), '-map', '0:v', '-map', '1:a',
    '-c:v', 'libx264', '-preset', 'slow', '-crf', '20', '-pix_fmt', 'yuv420p', '-r', '60',
    '-c:a', 'aac', '-b:a', '256k', '-shortest', '-movflags', '+faststart', OUT]);
  console.log('HAZIR:', OUT);
})().catch(e => { console.error('HATA:', e.message); process.exit(1); });
