// node render.js <h|v> <out.mp4> [page.html] [music.wav]: 60 fps, four browsers, each its own stretch of the film; then the music.
const { chromium } = require('playwright'), http = require('http'), fs = require('fs'), path = require('path'), { spawn, execFileSync } = require('child_process');
const [dir, out, page = 'index.html', music = 'music.wav'] = process.argv.slice(2), v = dir === 'v', FF = process.env.SP_FFMPEG || 'ffmpeg', N = 4, FPS = 60, tmp = out + '.parts';
(async () => {
  const srv = http.createServer((q, r) => { const p = path.join(__dirname, decodeURIComponent(q.url.split('?')[0])); if (!fs.existsSync(p)) { console.log('404', p); r.writeHead(404); return r.end(); } r.writeHead(200, { 'Content-Type': { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.woff': 'font/woff', '.png': 'image/png', '.jpg': 'image/jpeg' }[path.extname(p)] || 'application/octet-stream' }); fs.createReadStream(p).pipe(r); }).listen(0);
  fs.mkdirSync(tmp, { recursive: true }); const size = v ? { width: 1080, height: 1920 } : { width: 1920, height: 1080 }, t0 = Date.now(); let done = 0;
  const open = async () => { const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] }), p = await b.newPage({ viewport: size }); p.on('pageerror', e => { console.log('ERR', e.message); process.exit(1); }); await p.goto(`http://127.0.0.1:${srv.address().port}/${page}${v ? '?v=1' : ''}`); await p.waitForFunction(() => window.ready); return [b, p]; };
  const [b0, p0] = await open(), total = Math.round(await p0.evaluate(() => window.DURATION) * FPS); await b0.close();
  const STEP = 120, parts = Array.from({ length: Math.ceil(total / STEP) }, (_, i) => i), queue = [...parts]; const name = i => `${tmp}/${String(i).padStart(3, '0')}.mp4`;
  await Promise.all(Array.from({ length: N }, async () => { const [b, p] = await open(); let i;
    while ((i = queue.shift()) !== undefined) { if (fs.existsSync(name(i))) { done += STEP; continue; }
      const ff = spawn(FF, ['-y', '-loglevel', 'error', '-f', 'image2pipe', '-c:v', 'mjpeg', '-r', FPS, '-i', '-', '-c:v', 'libx264', '-preset', 'medium', '-crf', '17', '-threads', '2', '-vf', 'scale=in_range=full:out_range=tv:out_color_matrix=bt709,format=yuv420p', '-color_primaries', 'bt709', '-color_trc', 'bt709', '-colorspace', 'bt709', name(i) + '.tmp.mp4'], { stdio: ['pipe', 'inherit', 'inherit'] });
      for (let f = i * STEP; f < Math.min(total, (i + 1) * STEP); f++) { await p.evaluate(t => window.renderAt(t), f / FPS); if (!ff.stdin.write(await p.screenshot({ type: 'jpeg', quality: 96 }))) await new Promise(r => ff.stdin.once('drain', r)); done++; }
      ff.stdin.end(); await new Promise((r, j) => ff.on('close', c => c ? j(new Error('ffmpeg ' + c)) : r())); fs.renameSync(name(i) + '.tmp.mp4', name(i)); console.log(`${done}/${total}  ${((Date.now() - t0) / 1000).toFixed(0)} s`); }
    await b.close(); }));
  fs.writeFileSync(tmp + '/list.txt', parts.map(i => `file '${path.resolve(name(i))}'`).join('\n'));
  execFileSync(FF, ['-y', '-loglevel', 'error', '-f', 'concat', '-safe', '0', '-i', tmp + '/list.txt', '-i', path.resolve(music), '-map', '0:v', '-map', '1:a', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '256k', '-t', String(total / FPS), '-movflags', '+faststart', out]); srv.close(); console.log('ok', out);
})();
