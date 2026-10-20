// Inlines the bundled scene into one offline HTML page the app loads from its assets.
const fs = require('fs');
const path = require('path');
const js = fs.readFileSync(path.join(__dirname, 'dist/scene.js'), 'utf8').replace(/<\/script/g, '<\\/script');
const html = `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
html{margin:0;height:100%;background:transparent}
body{margin:0;height:100%;overflow:hidden;background:transparent}
/* The stage is its own layer so the detail view can grow it from the card to the screen. */
#stage{position:absolute;left:0;top:0;width:100%;height:100%;border-radius:28px;background:radial-gradient(120% 90% at 70% 40%,#0e1b3a 0%,#070b16 55%,#05070d 100%)}
body.light #stage{background:radial-gradient(120% 90% at 70% 40%,#d9e4ff 0%,#eef2fb 55%,#f6f8fc 100%)}
canvas{position:absolute;left:0;top:0;display:block;width:100%;height:100%}
</style></head><body><div id="stage"></div><canvas id="c"></canvas><script>${js}</script></body></html>`;
const out = path.join(__dirname, '../app/src/main/assets/showcase/index.html');
fs.writeFileSync(out, html);
console.log('wrote', out, html.length, 'bytes');
