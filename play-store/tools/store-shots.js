// Play Store phone screenshots (1080x1920) from phone captures: node store-shots.js <shots dir> <out dir> [tr,en]
// <shots dir> holds home/detail/charts/apps/battery.jpg and the cropped notif-card.png / widget-card.png.
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
const dir = process.argv[2], outDir = process.argv[3], langs = (process.argv[4] || 'tr,en').split(',');
const img = f => 'data:image/' + (f.endsWith('png') ? 'png' : 'jpeg') + ';base64,' + fs.readFileSync(path.join(dir, f)).toString('base64');
const T = {
  tr: [
    ['Son şarjdan bu yana her şey tek bakışta', 'Ekran açık/kapalı süresi, pil ve kilit açma', 'home.jpg'],
    ['3D telefona dokun, ayrıntıları gör', 'Ekran, pil, döngü ve uygulamalar', 'detail.jpg'],
    ['Ekran süresi ve pil grafikleri', 'Saat, gün, hafta ve ay', 'charts.jpg'],
    ['Hangi uygulama ne kadar kullanıldı?', 'Son şarjdan bu yana uygulama kullanımı', 'apps.jpg'],
    ['Pil sağlığı, sıcaklık ve döngü', 'Voltaj, harcanan pil ve şarj sayısı', 'battery.jpg'],
    ['Kilit ekranında ve ana ekranda', 'Hareketli bildirim ve widget\'lar', null],
  ],
  en: [
    ['Everything since your last charge, at a glance', 'Screen on/off time, battery and unlocks', 'home.jpg'],
    ['Tap the 3D phone for details', 'Screen, battery, cycles and apps', 'detail.jpg'],
    ['Screen time and battery charts', 'By hour, day, week and month', 'charts.jpg'],
    ['See which apps you use most', 'App usage since your last charge', 'apps.jpg'],
    ['Battery health, temperature and cycles', 'Voltage, battery used and charges', 'battery.jpg'],
    ['On your lock screen and home screen', 'Live notification and widgets', null],
  ],
};
const css = `
*{box-sizing:border-box}html,body{margin:0;width:1080px;height:1920px;overflow:hidden}
body{font-family:Roboto,'Segoe UI',system-ui,sans-serif;color:#fff;
 background:radial-gradient(90% 60% at 50% 30%,#17306b 0%,#0a1230 45%,#05070d 100%)}
.head{position:absolute;left:70px;right:70px;top:80px;text-align:center}
h1{font-size:68px;line-height:1.12;font-weight:800;margin:0;letter-spacing:-1px}
p{font-size:36px;color:#b9c6ec;margin:22px 0 0;font-weight:500}
.shot{position:absolute;left:50%;transform:translateX(-50%);top:395px;width:672px;border-radius:52px;
 border:3px solid rgba(150,175,255,.35);box-shadow:0 30px 90px rgba(0,0,0,.6),0 0 80px rgba(70,110,255,.25);overflow:hidden}
.shot img{display:block;width:100%}
.cards{position:absolute;left:60px;right:60px;top:560px;display:flex;flex-direction:column;gap:70px;align-items:center}
.card{width:960px;border-radius:44px;overflow:hidden;box-shadow:0 30px 90px rgba(0,0,0,.6),0 0 60px rgba(70,110,255,.22);border:2px solid rgba(150,175,255,.25)}
.card img{display:block;width:100%}
.lbl{font-size:30px;color:#8fa3d9;font-weight:600;letter-spacing:2px;text-transform:uppercase;margin-bottom:-40px}`;
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 1080, height: 1920 } });
  for (const lang of langs) {
    // A screen whose capture is missing is left out; the rest keep their order.
    const list = T[lang].filter(([, , f]) => !f || fs.existsSync(path.join(dir, f)));
    for (let i = 0; i < list.length; i++) {
      const [h, s, f] = list[i];
      const body = f
        ? `<div class="shot"><img src="${img(f)}"></div>`
        : `<div class="cards"><div class="card" style="border-radius:54px"><img src="${img('notif-card.png')}"></div><div class="card" style="border-radius:50px"><img src="${img('widget-card.png')}"></div></div>`;
      await p.setContent(`<html><head><style>${css}</style></head><body><div class="head"><h1>${h}</h1><p>${s}</p></div>${body}</body></html>`);
      await p.waitForTimeout(200);
      await p.screenshot({ path: path.join(outDir, `phone-${i + 1}${lang === 'en' ? '-en' : ''}.png`) });
    }
  }
  await b.close();
})();
