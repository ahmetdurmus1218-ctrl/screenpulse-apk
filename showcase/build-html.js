// Inlines the bundled scene into one offline HTML page the app loads from its assets.
const fs = require('fs');
const path = require('path');
const js = fs.readFileSync(path.join(__dirname, 'dist/scene.js'), 'utf8').replace(/<\/script/g, '<\\/script');
const html = `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,minimum-scale=1,maximum-scale=1,user-scalable=no">
<style>
html{margin:0;height:100%;background:transparent}
body{margin:0;height:100%;overflow:hidden;background:transparent}
/* The stage is its own layer so the detail view can grow it from the card to the screen. */
#stage{position:absolute;left:0;top:0;width:100%;height:100%;border-radius:28px;background:radial-gradient(120% 90% at 70% 40%,#0e1b3a 0%,#070b16 55%,#05070d 100%)}
body.light #stage{background:radial-gradient(120% 90% at 70% 40%,#d9e4ff 0%,#eef2fb 55%,#f6f8fc 100%)}
canvas{position:absolute;left:0;top:0;display:block;width:100%;height:100%}
/* In the card the app draws the stage; it appears here only for the detail view. */
body.card #stage{display:none}
body.card.detail #stage{display:block}
/* Detail view texts and controls (over the scene, same layer as the phone). */
#ui{position:absolute;inset:0;opacity:0;pointer-events:none;font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;color:#f1f4fa;--dim:#aab3c8}
body.light #ui{color:#0e1220;--dim:#4e5668}
#copy{position:absolute;left:24px;right:24px;top:calc(var(--top,0px) + 26px)}
#copy.in{animation:copyIn .5s cubic-bezier(.2,.8,.2,1) both}
@keyframes copyIn{from{opacity:0;transform:translateY(10px)}to{opacity:1;transform:none}}
#eyebrow{font-size:11px;font-weight:700;letter-spacing:.28em;text-transform:uppercase}
#value{font-size:44px;font-weight:800;letter-spacing:-.01em;margin:.12em 0 .1em;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#text{font-size:14px;line-height:1.45;color:var(--dim);white-space:pre-line;max-height:7.25em;overflow:hidden;max-width:34em}
#ctrls{position:absolute;right:12px;top:50%;transform:translateY(-50%);display:flex;flex-direction:column;align-items:flex-end;gap:4px}
#ctrls button{display:flex;align-items:center;gap:9px;background:none;border:0;padding:10px 6px;color:var(--dim);font:700 10px system-ui,sans-serif;letter-spacing:.1em;text-transform:uppercase;text-align:right}
#ctrls span{display:block;overflow:hidden;overflow-wrap:anywhere;line-height:1.25}
#ctrls button i{flex:none}
#ctrls button i{width:8px;height:8px;border-radius:50%;border:1.5px solid var(--dim);transition:all .3s}
#ctrls button[aria-pressed="true"]{color:inherit}
#ctrls button[aria-pressed="true"] i{width:10px;height:10px;background:var(--c);border-color:var(--c);box-shadow:0 0 12px var(--c)}
#bar{position:absolute;left:18px;right:18px;bottom:calc(var(--bottom,0px) + 18px);display:flex;justify-content:space-between;gap:10px}
#bar button{font:700 12px system-ui,sans-serif;letter-spacing:.06em;color:inherit;border-radius:999px;padding:13px 18px;white-space:nowrap;overflow:hidden;min-width:0;max-width:62%;border:1px solid rgba(127,138,166,.35);background:rgba(127,138,166,.10)}
#more{border-color:var(--c,#5b8cff)!important;background:color-mix(in srgb,var(--c,#5b8cff) 18%,transparent)!important}
/* "Tap for details" under the phone in the card (placed by the scene). */
#tap{position:absolute;left:0;top:0;display:flex;align-items:center;gap:8px;padding:7px 13px 7px 10px;border-radius:999px;font:600 12px system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;color:#f1f4fa;background:rgba(91,140,255,.16);border:1px solid rgba(91,140,255,.5);max-width:calc(100vw - 12px);box-sizing:border-box;line-height:1.25;opacity:0;pointer-events:none;will-change:transform}
body.light #tap{color:#0e1220;background:rgba(47,91,255,.10);border-color:rgba(47,91,255,.4)}
#tap i{flex:none;width:8px;height:8px;border-radius:50%;background:#5b8cff;animation:tapPulse 1.8s ease-out infinite}
#tap span::after{content:" ›";font-weight:700}
@keyframes tapPulse{0%{box-shadow:0 0 0 0 rgba(91,140,255,.6)}100%{box-shadow:0 0 0 10px rgba(91,140,255,0)}}
body.detail #tap{display:none}
</style></head><body><div id="stage"></div><canvas id="c"></canvas>
<div id="tap" dir="auto"><i></i><span></span></div>
<div id="ui"><div id="copy"><div id="eyebrow" dir="auto"></div><div id="value" dir="auto"></div><div id="text" dir="auto"></div></div>
<div id="ctrls"></div><div id="bar"><button id="close"></button><button id="more"></button></div></div><script>${js}</script></body></html>`;
const out = path.join(__dirname, '../app/src/main/assets/showcase/index.html');
fs.writeFileSync(out, html);
console.log('wrote', out, html.length, 'bytes');
