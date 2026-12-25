// ScreenPulse "space" promo: every frame is a pure function of t (renderAt(t)), rendered by render.js.
import * as THREE from 'three';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { ShaderPass } from 'three/addons/postprocessing/ShaderPass.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import * as SHORT from './short.js';

const W = 1920, H = 1080;
const LANG = new URLSearchParams(location.search).get('lang') || 'tr';
const CUT = new URLSearchParams(location.search).get('cut') || '86'; // '40': the short cut (short.js)
const V3 = THREE.Vector3;

const TXT = {
  tr: {
    home: ['FARK 01 · ANA EKRAN', 'Son şarjdan bu yana, tek bakışta.'],
    plug: ['FARK 01', 'Fişten fişe ekran süresi.', 'EKRAN AÇIK', 'Fişten çektiğin an', 'Fişe taktığın an', 'Telefonun bunu sana göstermez.'],
    lw: ['FARK 02', 'Kilit ekranında ve widget\'ta.', ['ANA EKRAN', 'Widget'], ['KİLİT EKRANI', 'Canlı bildirim'], 'Uygulamayı açmadan, her an gözünün önünde.', 'Pili yormaz'],
    widget4: ['FARK 03 · WIDGET', 'Widget\'ta da: döngü, sıcaklık, voltaj.'],
    more: 'Ve dahası…',
    recap: ['ScreenPulse\'ı farklı kılan', ['Fişten fişe ekran süresi', 'Kilit ekranında ve widget\'ta', 'Döngü, sıcaklık, voltaj']],
    detail: ['DETAY GÖRÜNÜMÜ', 'Ekran, pil, döngü, uygulamalar.'],
    cards: ['ANALİZ RAPORLARI', 'Akıllı analiz raporları.'],
    pattern: ['EKRAN SÜRESİ ÖRÜNTÜLERİ', 'Saat, gün, hafta, ay.'],
    curve: ['PİL TÜKETİMİ', 'Pil düşüşünü anında gör.'],
    charge: ['ŞARJ GEÇMİŞİ', 'Her şarj kayıt altında.'],
    ratio: ['KULLANIM ORANI', 'Ekran ne zaman açık?'],
    apps: ['UYGULAMALAR', 'Hangi uygulama, ne kadar?'],
    info: ['FARK 03 · PİL SAĞLIĞI', 'Döngü, sıcaklık, voltaj.'],
    widgets: ['WIDGET VE BİLDİRİM', 'Widget ve kilit ekranı bildirimi.'],
    privacy: 'İnternet yok  ·  Veri toplanmaz  ·  18 dil',
    slogan: 'Ekranının nabzı, elinde.',
    stats: ['Küçük ama eksiksiz', ['widget boyutu', 'bildirim görünümü', 'dil desteği']],
    privacy2: ['Verilerin telefonunda kalır', ['İnternet izni yok', 'Hesap gerekmez', 'Tamamen çevrimdışı']],
  },
  en: {
    home: ['DIFFERENCE 01 · HOME', 'Since your last charge, at a glance.'],
    plug: ['DIFFERENCE 01', 'Screen time, plug to plug.', 'SCREEN ON', 'When you unplug', 'When you plug in', 'Your phone doesn\'t show you this.'],
    lw: ['DIFFERENCE 02', 'On your lock screen and widgets.', ['HOME SCREEN', 'Widget'], ['LOCK SCREEN', 'Live notification'], 'Always in sight, without opening the app.', 'Easy on your battery'],
    widget4: ['DIFFERENCE 03 · WIDGET', 'In the widget too: cycles, temperature, voltage.'],
    more: 'And more…',
    recap: ['What makes ScreenPulse different', ['Screen time, plug to plug', 'On lock screen and widgets', 'Cycles, temperature, voltage']],
    detail: ['DETAIL VIEW', 'Screen, battery, cycles, apps.'],
    cards: ['ANALYTICS', 'Smart analytics reports.'],
    pattern: ['SCREEN TIME PATTERNS', 'Hour, day, week, month.'],
    curve: ['BATTERY DRAIN', 'See every drop instantly.'],
    charge: ['CHARGE HISTORY', 'Every charge on record.'],
    ratio: ['USAGE RATIO', 'On, off,\nhour by hour.'],
    apps: ['APPS', 'Which app, and how long?'],
    info: ['DIFFERENCE 03 · BATTERY HEALTH', 'Cycles, temperature, voltage.'],
    widgets: ['WIDGETS & NOTIFICATION', 'Widgets and lock-screen notification.'],
    privacy: 'No internet  ·  No data collected  ·  18 languages',
    slogan: 'Feel the pulse of your screen.',
    stats: ['Small but complete', ['widget sizes', 'notification styles', 'languages']],
    privacy2: ['Your data stays on your phone', ['No internet permission', 'No account needed', 'Fully offline']],
  },
}[LANG];
const SEQ_DIR = LANG === 'tr' ? 'frames' : 'frames_' + LANG;
const STILL = LANG === 'tr' ? { widget: 'tex/widget.jpg', notif: 'tex/notif.jpg' } : { widget: 'tex/en-widget.jpg', notif: 'tex/en-notif.jpg' };
const CARD_DIR = LANG === 'tr' ? 'tex' : 'tex_' + LANG;

// ---------- helpers ----------
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
const seg = (t, a, b) => clamp((t - a) / (b - a));
const lerp = (a, b, u) => a + (b - a) * u;
const E = {
  inC: u => u * u * u, outC: u => 1 - Math.pow(1 - u, 3),
  ioC: u => u < .5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2,
  outE: u => u >= 1 ? 1 : 1 - Math.pow(2, -10 * u), inE: u => u <= 0 ? 0 : Math.pow(2, 10 * u - 10),
  ioS: u => -(Math.cos(Math.PI * u) - 1) / 2, outQ: u => 1 - (1 - u) * (1 - u), inQ: u => u * u,
  outBack: u => { const c1 = 1.2, c3 = c1 + 1; return 1 + c3 * Math.pow(u - 1, 3) + c1 * Math.pow(u - 1, 2); },
};
function rng(seed) { return () => { seed |= 0; seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
const shake = (t, a) => a ? new V3((Math.sin(t * 41) + Math.sin(t * 67 + 1.3)) * a, (Math.sin(t * 53 + .7) + Math.sin(t * 79 + 2.1)) * a, 0) : new V3();

// ---------- renderer ----------
const renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
renderer.setPixelRatio(1); renderer.setSize(W, H); renderer.toneMapping = THREE.NoToneMapping;
document.body.prepend(renderer.domElement);
const MAX_ANISO = renderer.capabilities.getMaxAnisotropy();
const scene = new THREE.Scene(); scene.background = new THREE.Color(0x010208);
const camera = new THREE.PerspectiveCamera(35, W / H, 0.02, 6000);
const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
const keyLight = new THREE.DirectionalLight(0xbfd0ff, .55); keyLight.position.set(-3, 1.5, 5); scene.add(keyLight);
const rimLight = new THREE.DirectionalLight(0x4d7cff, 1.4); rimLight.position.set(4, 2, -2.5); scene.add(rimLight);
scene.add(new THREE.AmbientLight(0x223355, 0.4));

// camera-following space layer (stars, streaks, dust, nebula)
const space = new THREE.Group(); scene.add(space);

// ---------- travel (how far the stars have flown) ----------
function speedAt(t) {
  if (CUT === '40') return SHORT.speedAt(t, { seg, lerp, E });
  if (t < 3.5) return 6;
  if (t < 6) return 6 + 900 * Math.pow((t - 3.5) / 2.5, 3);
  if (t < 7.3) return 2;
  if (t < 8) return 2 + 420 * E.inC(seg(t, 7.3, 8));
  if (t < 9) return lerp(300, 3, E.outC(seg(t, 8, 9)));
  if (t < 31.6) return 3;
  if (t < 32) return 3 + 420 * E.inC(seg(t, 31.6, 32));
  if (t < 33.6) return lerp(320, 3, E.outC(seg(t, 32, 33.6)));
  if (t < 62.9) return 3;
  if (t < 64) return -520 * E.inE(seg(t, 62.9, 64));
  if (t < 65) return lerp(-40, 1.5, E.outC(seg(t, 64, 65)));
  if (t < 75.2) return 1.5;
  if (t < 76) return 1.5 + 420 * E.inC(seg(t, 75.2, 76));
  return lerp(300, 1.5, E.outC(seg(t, 76, 77)));
}
const TRAVEL = (() => { const dt = 1 / 1000, n = 87000, a = new Float32Array(n + 1); for (let i = 1; i <= n; i++) a[i] = a[i - 1] + speedAt((i - .5) * dt) * dt; return a; })();
const travelAt = t => TRAVEL[clamp(Math.round(t * 1000), 0, TRAVEL.length - 1)];

// ---------- stars ----------
const STAR_DEPTH = 3000;
const starUniforms = { uTravel: { value: 0 }, uTime: { value: 0 }, uStreak: { value: 0 }, uWarp: { value: 0 }, uBright: { value: 1 } };
{
  const N = 9000, r = rng(7);
  const pos = new Float32Array(N * 3), col = new Float32Array(N * 3), sz = new Float32Array(N), ph = new Float32Array(N);
  const tints = [[1, 1, 1], [.72, .82, 1], [.82, .74, 1], [1, .9, .78], [.7, .95, 1]];
  for (let i = 0; i < N; i++) {
    const rad = 14 + Math.pow(r(), .8) * 750, a = r() * Math.PI * 2;
    pos.set([Math.cos(a) * rad, Math.sin(a) * rad * .7, -r() * STAR_DEPTH], i * 3);
    const tint = tints[Math.floor(r() * tints.length)], b = .35 + Math.pow(r(), 7) * 5;
    col.set([tint[0] * b, tint[1] * b, tint[2] * b], i * 3);
    sz[i] = 1 + Math.pow(r(), 5) * 3.2; ph[i] = r() * 100;
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3)); g.setAttribute('color', new THREE.BufferAttribute(col, 3));
  g.setAttribute('size', new THREE.BufferAttribute(sz, 1)); g.setAttribute('phase', new THREE.BufferAttribute(ph, 1));
  const m = new THREE.ShaderMaterial({
    uniforms: starUniforms, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `uniform float uTravel,uTime,uBright; attribute vec3 color; attribute float size,phase; varying vec3 vC; varying float vA;
      void main(){ vec3 p=position; p.z=mod(p.z+uTravel+${STAR_DEPTH - 100}.0,${STAR_DEPTH}.0)-${STAR_DEPTH - 100}.0;
        vec4 mv=modelViewMatrix*vec4(p,1.0); gl_Position=projectionMatrix*mv; float d=-mv.z;
        gl_PointSize=clamp(size*(1.0+120.0/max(d,1.0)),1.0,7.0);
        vA=smoothstep(${STAR_DEPTH - 100}.0,${STAR_DEPTH - 800}.0,d)*smoothstep(0.0,8.0,d)*(0.78+0.22*sin(uTime*(1.5+fract(phase)*3.0)+phase))*uBright;
        vC=color; }`,
    fragmentShader: `varying vec3 vC; varying float vA; void main(){ float r=length(gl_PointCoord-0.5); float a=smoothstep(0.5,0.0,r); gl_FragColor=vec4(vC*a*a*vA,1.0); }`,
  });
  space.add(new THREE.Points(g, m));
  // warp streaks: a line per star (every 2nd), tail pulled back along the flight
  const M = N / 2, lp = new Float32Array(M * 6), lc = new Float32Array(M * 6), tail = new Float32Array(M * 2);
  for (let i = 0; i < M; i++) {
    const s = i * 2; for (let k = 0; k < 2; k++) { lp.set(pos.subarray(s * 3, s * 3 + 3), (i * 2 + k) * 3); lc.set(col.subarray(s * 3, s * 3 + 3), (i * 2 + k) * 3); tail[i * 2 + k] = k; }
  }
  const lg = new THREE.BufferGeometry();
  lg.setAttribute('position', new THREE.BufferAttribute(lp, 3)); lg.setAttribute('color', new THREE.BufferAttribute(lc, 3)); lg.setAttribute('tail', new THREE.BufferAttribute(tail, 1));
  const lm = new THREE.ShaderMaterial({
    uniforms: starUniforms, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `uniform float uTravel,uStreak,uWarp; attribute vec3 color; attribute float tail; varying vec3 vC;
      void main(){ vec3 p=position; p.z=mod(p.z+uTravel+${STAR_DEPTH - 100}.0,${STAR_DEPTH}.0)-${STAR_DEPTH - 100}.0; float hz=p.z;
        p.z-=tail*uStreak; vec4 mv=modelViewMatrix*vec4(p,1.0); gl_Position=projectionMatrix*mv;
        float d=-hz; vC=color*uWarp*(1.0-tail*0.85)*smoothstep(${STAR_DEPTH - 100}.0,1500.0,d)*1.6; }`,
    fragmentShader: `varying vec3 vC; void main(){ gl_FragColor=vec4(vC,1.0); }`,
  });
  const lines = new THREE.LineSegments(lg, lm); lines.frustumCulled = false; space.add(lines);
}

// ---------- dust / bokeh near the camera ----------
const dustUniforms = { uOff: { value: new V3() }, uTime: { value: 0 }, uAlpha: { value: 1 } };
{
  const N = 320, r = rng(11), pos = new Float32Array(N * 3), sz = new Float32Array(N), ph = new Float32Array(N);
  for (let i = 0; i < N; i++) { pos.set([(r() - .5) * 16, (r() - .5) * 10, -r() * 30 + 2], i * 3); sz[i] = .35 + Math.pow(r(), 4) * 1.6; ph[i] = r() * 100; }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3)); g.setAttribute('size', new THREE.BufferAttribute(sz, 1)); g.setAttribute('phase', new THREE.BufferAttribute(ph, 1));
  const m = new THREE.ShaderMaterial({
    uniforms: dustUniforms, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `uniform vec3 uOff; uniform float uTime; attribute float size,phase; varying float vA; varying float vB;
      void main(){ vec3 p=position-uOff; p.x+=sin(uTime*0.13+phase)*0.4; p.y+=cos(uTime*0.11+phase*1.3)*0.3;
        p=mod(p-vec3(-8.0,-5.0,-28.0),vec3(16.0,10.0,30.0))+vec3(-8.0,-5.0,-28.0);
        vec4 mv=modelViewMatrix*vec4(p,1.0); gl_Position=projectionMatrix*mv; float d=-mv.z;
        gl_PointSize=clamp(size*260.0/max(d,0.3),1.0,60.0); vB=smoothstep(8.0,1.0,d);
        vA=smoothstep(0.4,2.0,d)*smoothstep(28.0,18.0,d)*(0.5+0.5*sin(uTime*0.7+phase)); }`,
    fragmentShader: `uniform float uAlpha; varying float vA; varying float vB; void main(){ float r=length(gl_PointCoord-0.5);
        float a=mix(smoothstep(0.5,0.0,r), smoothstep(0.5,0.42,r)*0.55+smoothstep(0.4,0.0,r)*0.25, vB);
        gl_FragColor=vec4(vec3(0.55,0.68,1.0)*a*vA*uAlpha*mix(0.4,0.12,vB),1.0); }`,
  });
  const p = new THREE.Points(g, m); p.frustumCulled = false; space.add(p);
}

// ---------- nebula sprites ----------
function cloudTexture(seed, c1, c2) {
  const S = 256, cv = document.createElement('canvas'); cv.width = cv.height = S; const ctx = cv.getContext('2d');
  const r = rng(seed), G = 64, grid = [...Array((G + 1) * (G + 1))].map(r);
  const vn = (x, y) => { const xi = Math.floor(x) % G, yi = Math.floor(y) % G, xf = x - Math.floor(x), yf = y - Math.floor(y);
    const s = u => u * u * (3 - 2 * u), g = (i, j) => grid[(j % G) * (G + 1) + (i % G)];
    return lerp(lerp(g(xi, yi), g(xi + 1, yi), s(xf)), lerp(g(xi, yi + 1), g(xi + 1, yi + 1), s(xf)), s(yf)); };
  const img = ctx.createImageData(S, S);
  for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
    let f = 0, a = .5, fr = 4 / S * 1.0; for (let o = 0; o < 5; o++) { f += a * vn(x * fr * Math.pow(2, o) + o * 7, y * fr * Math.pow(2, o) + o * 3); a *= .5; }
    const dx = x / S - .5, dy = y / S - .5, fall = Math.max(0, 1 - Math.sqrt(dx * dx + dy * dy) * 2);
    const v = Math.pow(clamp(f * 1.3 - .25), 2.2) * fall * fall; const k = clamp(f * 1.6 - .5);
    const i = (y * S + x) * 4; img.data[i] = (c1[0] * (1 - k) + c2[0] * k) * v; img.data[i + 1] = (c1[1] * (1 - k) + c2[1] * k) * v; img.data[i + 2] = (c1[2] * (1 - k) + c2[2] * k) * v; img.data[i + 3] = 255;
  }
  ctx.putImageData(img, 0, 0); const t = new THREE.CanvasTexture(cv); t.colorSpace = THREE.SRGBColorSpace; return t;
}
const nebTex = [cloudTexture(1, [40, 70, 200], [120, 80, 230]), cloudTexture(2, [20, 110, 150], [60, 90, 220]), cloudTexture(3, [90, 50, 180], [200, 90, 200]), cloudTexture(4, [30, 60, 160], [90, 160, 255])];
const nebulae = [];
{
  const r = rng(5);
  for (let i = 0; i < 16; i++) {
    const m = new THREE.SpriteMaterial({ map: nebTex[i % 4], blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, opacity: .5 });
    const s = new THREE.Sprite(m); const a = r() * Math.PI * 2, rad = 120 + r() * 420;
    s.userData = { x: Math.cos(a) * rad, y: Math.sin(a) * rad * .55, z: -r() * STAR_DEPTH, sc: 900 + r() * 1500, op: .25 + r() * .3, rot: r() * 6 };
    m.rotation = s.userData.rot; nebulae.push(s); space.add(s);
  }
}

// ---------- shared shader bits ----------
const RBOX = `float rbox(vec2 p, vec2 b, float r){ vec2 q=abs(p)-b+r; return length(max(q,0.0))+min(max(q.x,q.y),0.0)-r; }
  float hash(vec2 p){ return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453); }`;

function glowTexture() {
  const S = 256, cv = document.createElement('canvas'); cv.width = cv.height = S; const c = cv.getContext('2d');
  const g = c.createRadialGradient(S / 2, S / 2, 0, S / 2, S / 2, S / 2);
  g.addColorStop(0, 'rgba(255,255,255,1)'); g.addColorStop(.2, 'rgba(255,255,255,.55)'); g.addColorStop(.5, 'rgba(255,255,255,.14)'); g.addColorStop(1, 'rgba(255,255,255,0)');
  c.fillStyle = g; c.fillRect(0, 0, S, S); const t = new THREE.CanvasTexture(cv); return t;
}
const GLOW = glowTexture();

// ---------- planet, atmosphere, sun ----------
const NOISE3 = `vec3 mod289(vec3 x){return x-floor(x*(1.0/289.0))*289.0;} vec4 mod289(vec4 x){return x-floor(x*(1.0/289.0))*289.0;}
  vec4 permute(vec4 x){return mod289(((x*34.0)+1.0)*x);} vec4 taylorInvSqrt(vec4 r){return 1.79284291400159-0.85373472095314*r;}
  float snoise(vec3 v){ const vec2 C=vec2(1.0/6.0,1.0/3.0); const vec4 D=vec4(0.0,0.5,1.0,2.0);
    vec3 i=floor(v+dot(v,C.yyy)); vec3 x0=v-i+dot(i,C.xxx); vec3 g=step(x0.yzx,x0.xyz); vec3 l=1.0-g; vec3 i1=min(g.xyz,l.zxy); vec3 i2=max(g.xyz,l.zxy);
    vec3 x1=x0-i1+C.xxx; vec3 x2=x0-i2+C.yyy; vec3 x3=x0-D.yyy; i=mod289(i);
    vec4 p=permute(permute(permute(i.z+vec4(0.0,i1.z,i2.z,1.0))+i.y+vec4(0.0,i1.y,i2.y,1.0))+i.x+vec4(0.0,i1.x,i2.x,1.0));
    float n_=0.142857142857; vec3 ns=n_*D.wyz-D.xzx; vec4 j=p-49.0*floor(p*ns.z*ns.z); vec4 x_=floor(j*ns.z); vec4 y_=floor(j-7.0*x_);
    vec4 x=x_*ns.x+ns.yyyy; vec4 y=y_*ns.x+ns.yyyy; vec4 h=1.0-abs(x)-abs(y); vec4 b0=vec4(x.xy,y.xy); vec4 b1=vec4(x.zw,y.zw);
    vec4 s0=floor(b0)*2.0+1.0; vec4 s1=floor(b1)*2.0+1.0; vec4 sh=-step(h,vec4(0.0)); vec4 a0=b0.xzyw+s0.xzyw*sh.xxyy; vec4 a1=b1.xzyw+s1.xzyw*sh.zzww;
    vec3 p0=vec3(a0.xy,h.x); vec3 p1=vec3(a0.zw,h.y); vec3 p2=vec3(a1.xy,h.z); vec3 p3=vec3(a1.zw,h.w);
    vec4 norm=taylorInvSqrt(vec4(dot(p0,p0),dot(p1,p1),dot(p2,p2),dot(p3,p3))); p0*=norm.x; p1*=norm.y; p2*=norm.z; p3*=norm.w;
    vec4 m=max(0.6-vec4(dot(x0,x0),dot(x1,x1),dot(x2,x2),dot(x3,x3)),0.0); m=m*m;
    return 42.0*dot(m*m,vec4(dot(p0,x0),dot(p1,x1),dot(p2,x2),dot(p3,x3))); }
  float fbm(vec3 p){ float f=0.0,a=0.5; for(int i=0;i<5;i++){ f+=a*snoise(p); p*=2.03; a*=0.5; } return f*0.5+0.5; }`;
const PR = 300;
const planetU = { uSun: { value: new V3(0, 0, -1) }, uCam: { value: new V3() }, uC: { value: new V3() }, uR: { value: PR }, uT: { value: 0 } };
const planet = new THREE.Mesh(new THREE.SphereGeometry(PR, 192, 96), new THREE.ShaderMaterial({
  uniforms: planetU,
  vertexShader: `varying vec3 vN,vP,vW; void main(){ vP=position/${PR}.0; vN=normalize(mat3(modelMatrix)*normal); vec4 w=modelMatrix*vec4(position,1.0); vW=w.xyz; gl_Position=projectionMatrix*viewMatrix*w; }`,
  fragmentShader: `uniform vec3 uSun,uCam; uniform float uT; varying vec3 vN,vP,vW; ${NOISE3}
    void main(){ vec3 n=normalize(vN); vec3 v=normalize(uCam-vW); float lit=dot(n,uSun);
      vec3 q=vP+vec3(0.31,0.17,0.0);
      float land=fbm(q*2.1); float cl=smoothstep(0.5,0.78,fbm(q*4.6+vec3(uT*0.006,0.0,uT*0.004)));
      vec3 albedo=mix(vec3(0.004,0.016,0.05),vec3(0.03,0.04,0.03),smoothstep(0.52,0.57,land));
      albedo=mix(albedo,vec3(0.78,0.82,0.9),cl*0.85);
      float day=smoothstep(-0.06,0.4,lit); vec3 col=albedo*day*1.3;
      col+=vec3(1.0,0.42,0.14)*exp(-pow((lit-0.03)/0.06,2.0))*0.22*(0.25+cl);
      float city=smoothstep(0.66,0.8,fbm(q*30.0))*smoothstep(0.53,0.58,land)*(1.0-smoothstep(-0.12,0.04,lit))*(1.0-cl);
      col+=vec3(1.0,0.66,0.3)*city*0.5;
      float fr=pow(1.0-max(dot(n,v),0.0),3.0); col+=vec3(0.22,0.48,1.0)*fr*(smoothstep(-0.35,0.25,lit)*0.7+0.03);
      gl_FragColor=vec4(col,1.0); }`,
}));
planet.visible = false; scene.add(planet);
const atmo = new THREE.Mesh(new THREE.SphereGeometry(PR * 1.03, 192, 96), new THREE.ShaderMaterial({
  uniforms: planetU, side: THREE.BackSide, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
  vertexShader: `varying vec3 vW; void main(){ vec4 w=modelMatrix*vec4(position,1.0); vW=w.xyz; gl_Position=projectionMatrix*viewMatrix*w; }`,
  fragmentShader: `uniform vec3 uSun,uCam,uC; uniform float uR; varying vec3 vW;
    void main(){ vec3 rd=normalize(vW-uCam); vec3 oc=uC-uCam; float tca=dot(oc,rd); float h=sqrt(max(dot(oc,oc)-tca*tca,0.0));
      float alt=(h-uR)/(uR*0.03); if(alt<0.0) discard;
      vec3 P=uCam+rd*tca; float s=dot(normalize(P-uC),uSun); float sv=max(dot(rd,uSun),0.0);
      float g=exp(-alt*9.0)*1.0+exp(-alt*2.2)*0.1;
      vec3 c=mix(vec3(0.18,0.42,1.0),vec3(0.55,0.75,1.0),exp(-alt*6.0));
      c=mix(c,vec3(1.0,0.62,0.32),pow(sv,40.0)*0.8);
      float k=smoothstep(-0.45,0.3,s)*1.1+0.05+pow(sv,14.0)*1.8;
      gl_FragColor=vec4(c*g*k,1.0); }`,
}));
atmo.visible = false; scene.add(atmo);
const sun = new THREE.Sprite(new THREE.SpriteMaterial({ map: GLOW, color: new THREE.Color(4, 3.6, 3.2), blending: THREE.AdditiveBlending, transparent: true, depthWrite: false }));
sun.visible = false; scene.add(sun);
const sunHalo = new THREE.Sprite(new THREE.SpriteMaterial({ map: GLOW, color: new THREE.Color(.9, .75, .6), blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, depthTest: false }));
sunHalo.visible = false; scene.add(sunHalo);
// place the planet (center c) and the sun (direction from the camera, in degrees: right, up)
function showPlanet(c, sunAz, sunEl, t, sunK = 1) {
  planet.visible = atmo.visible = sun.visible = sunHalo.visible = true;
  planet.position.copy(c); atmo.position.copy(c); planet.updateMatrixWorld(); atmo.updateMatrixWorld();
  const a = THREE.MathUtils.degToRad(sunAz), e = THREE.MathUtils.degToRad(sunEl);
  const dir = new V3(Math.sin(a) * Math.cos(e), Math.sin(e), -Math.cos(a) * Math.cos(e)).applyQuaternion(new THREE.Quaternion().setFromEuler(new THREE.Euler(0, 0, 0)));
  const sp = camera.position.clone().addScaledVector(dir, 2400); sun.position.copy(sp); sun.scale.setScalar(150 * sunK);
  planetU.uSun.value.copy(sp).sub(c).normalize(); planetU.uCam.value.copy(camera.position); planetU.uC.value.copy(c); planetU.uT.value = t;
  // how much of the sun clears the limb (impact parameter of the sun ray)
  const oc = c.clone().sub(camera.position), tca = oc.dot(dir), h = Math.sqrt(Math.max(oc.lengthSq() - tca * tca, 0));
  const vis = tca < 0 ? 1 : clamp((h - PR * 1.0) / (PR * .035));
  sunHalo.position.copy(sp); sunHalo.scale.setScalar(700 * (.3 + vis)); sunHalo.material.opacity = .22 * vis * sunK;
  return { pos: sp, vis };
}

// ---------- image loading (ImageBitmaps, flipped for GL) ----------
const cache = new Map();
function loadBitmap(url) {
  if (!cache.has(url)) {
    cache.set(url, fetch(url).then(r => r.blob()).then(b => createImageBitmap(b, { imageOrientation: 'flipY' })));
    if (cache.size > 48) { const k = cache.keys().next().value; cache.get(k).then(b => b.close && 0); cache.delete(k); }
  }
  return cache.get(url);
}
function makeTex() { const t = new THREE.Texture(); t.flipY = false; t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = MAX_ANISO; t.minFilter = THREE.LinearMipmapLinearFilter; t.generateMipmaps = true; return t; }

// ---------- phone ----------
const SCR_W = 1.0, SCR_H = 2344 / 1080;
function roundedShape(w, h, r) {
  const s = new THREE.Shape(), x = -w / 2, y = -h / 2;
  s.moveTo(x + r, y); s.lineTo(x + w - r, y); s.quadraticCurveTo(x + w, y, x + w, y + r); s.lineTo(x + w, y + h - r); s.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  s.lineTo(x + r, y + h); s.quadraticCurveTo(x, y + h, x, y + h - r); s.lineTo(x, y + r); s.quadraticCurveTo(x, y, x + r, y); return s;
}
const BODY_GEO = (() => { const g = new THREE.ExtrudeGeometry(roundedShape(1.05, 2.225, .12), { depth: .07, bevelEnabled: true, bevelThickness: .013, bevelSize: .012, bevelSegments: 5, curveSegments: 24 }); g.translate(0, 0, -.035); return g; })();
const SCREEN_Z = .035 + .013 + .002;

class Phone {
  constructor() {
    this.g = new THREE.Group(); scene.add(this.g);
    // glass faces + brushed titanium frame (ExtrudeGeometry: group 0 = caps, group 1 = sides and bevels)
    this.glassMat = new THREE.MeshPhysicalMaterial({ color: 0x050608, metalness: 0, roughness: .2, clearcoat: .5, clearcoatRoughness: .2, envMapIntensity: .25, transparent: true });
    this.frameMat = new THREE.MeshPhysicalMaterial({ color: 0x3a3f49, metalness: .9, roughness: .55, envMapIntensity: .3, transparent: true });
    this.backMat = new THREE.MeshPhysicalMaterial({ color: 0x1c2433, metalness: .3, roughness: .5, clearcoat: .6, clearcoatRoughness: .35, envMapIntensity: .7, transparent: true });
    this.lensMat = new THREE.MeshPhysicalMaterial({ color: 0x020203, metalness: .2, roughness: .05, clearcoat: 1, envMapIntensity: 1.2, transparent: true });
    this.mats = [this.glassMat, this.frameMat, this.backMat, this.lensMat];
    this.body = new THREE.Mesh(BODY_GEO, [this.glassMat, this.frameMat]); this.g.add(this.body);
    const back = new THREE.Mesh(new THREE.ShapeGeometry(roundedShape(1.03, 2.205, .11), 24), this.backMat); back.rotation.y = Math.PI; back.position.z = -.0495; this.g.add(back);
    // round camera island (as on the real phone), lenses, flash
    const isl = new THREE.Group(); isl.position.set(0, .66, -.05); this.g.add(isl);
    const ring = new THREE.Mesh(new THREE.CylinderGeometry(.3, .31, .04, 64), this.frameMat); ring.rotation.x = Math.PI / 2; ring.position.z = -.02; isl.add(ring);
    const plate = new THREE.Mesh(new THREE.CircleGeometry(.275, 64), this.lensMat); plate.rotation.y = Math.PI; plate.position.z = -.0405; isl.add(plate);
    for (const [x, y, r] of [[-.11, .1, .085], [.11, .1, .085], [-.11, -.11, .085], [.11, -.11, .07]]) {
      const lr = new THREE.Mesh(new THREE.CylinderGeometry(r + .018, r + .018, .012, 48), this.frameMat); lr.rotation.x = Math.PI / 2; lr.position.set(x, y, -.046); isl.add(lr);
      const l = new THREE.Mesh(new THREE.CircleGeometry(r, 48), this.lensMat); l.rotation.y = Math.PI; l.position.set(x, y, -.0525); isl.add(l);
    }
    // side keys
    for (const [y, h] of [[.5, .26], [.13, .14]]) { const k = new THREE.Mesh(new THREE.BoxGeometry(.016, h, .028), this.frameMat); k.position.set(.532, y, 0); this.g.add(k); }
    this.tex = makeTex(); this.url = null;
    this.u = { map: { value: this.tex }, uP: { value: 0 }, uOpacity: { value: 1 }, uSweep: { value: -1 }, uBright: { value: 1 }, uRefl: { value: 0 }, uSize: { value: new THREE.Vector2(SCR_W, SCR_H) } };
    this.screen = new THREE.Mesh(new THREE.PlaneGeometry(SCR_W, SCR_H), new THREE.ShaderMaterial({
      uniforms: this.u, transparent: true,
      vertexShader: `varying vec2 vUv; void main(){ vUv=uv; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.0); }`,
      fragmentShader: `uniform sampler2D map; uniform float uP,uOpacity,uSweep,uBright,uRefl; uniform vec2 uSize; varying vec2 vUv; ${RBOX}
        void main(){ vec2 p=(vUv-0.5)*uSize; float d=rbox(p,uSize*0.5,0.085); float a=1.0-smoothstep(-0.002,0.002,d);
          float start=(1.0-vUv.y)*0.55+hash(floor(vUv*vec2(150.0,326.0)))*0.25; if(uP>0.0 && uP*1.8-start>0.0) a=0.0;
          vec3 c=texture2D(map,vUv).rgb*uBright*0.985;
          float q=vUv.x*0.55+vUv.y*0.45; float s=exp(-pow((q-uSweep)/0.05,2.0))*0.3+exp(-pow((q-uSweep+0.09)/0.018,2.0))*0.16;
          c+=vec3(0.75,0.85,1.0)*s + vec3(0.6,0.7,1.0)*0.025*smoothstep(0.3,1.0,vUv.y*0.6+(1.0-vUv.x)*0.4);
          c+=vec3(0.6,0.7,1.0)*0.05*exp(-pow((vUv.x*0.75+vUv.y*0.45-0.62+uRefl)/0.16,2.0));
          gl_FragColor=vec4(c,a*uOpacity); }`,
    }));
    this.screen.position.z = SCREEN_Z; this.g.add(this.screen);
    // particles for the dissolve
    const C = 150, R = 326, n = C * R, uvp = new Float32Array(n * 2), rnd = new Float32Array(n), r = rng(3);
    for (let j = 0; j < R; j++) for (let i = 0; i < C; i++) { const k = j * C + i; uvp[k * 2] = (i + .5) / C; uvp[k * 2 + 1] = (j + .5) / R; rnd[k] = r(); }
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(new Float32Array(n * 3), 3));
    g.setAttribute('uvp', new THREE.BufferAttribute(uvp, 2)); g.setAttribute('rnd', new THREE.BufferAttribute(rnd, 1));
    this.parts = new THREE.Points(g, new THREE.ShaderMaterial({
      uniforms: this.u, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
      vertexShader: `uniform sampler2D map; uniform float uP; attribute vec2 uvp; attribute float rnd; varying vec3 vC; varying float vA;
        void main(){ float start=(1.0-uvp.y)*0.55+rnd*0.25; float lp=clamp((uP*1.8-start)/0.7,0.0,1.0);
          vec3 p=vec3((uvp.x-0.5)*${SCR_W.toFixed(4)},(uvp.y-0.5)*${SCR_H.toFixed(4)},${SCREEN_Z.toFixed(4)});
          vec3 dir=normalize(vec3(sin(rnd*91.0)*0.8,cos(rnd*53.0)*0.6+0.35,1.2+fract(rnd*7.0)));
          p+=dir*(lp*lp*3.2)+vec3(sin(rnd*31.0+lp*6.0)*0.08*lp,0.0,0.0);
          vec4 mv=modelViewMatrix*vec4(p,1.0); gl_Position=projectionMatrix*mv;
          gl_PointSize=clamp((2.0+lp*4.0)*3.2/max(-mv.z,0.2),1.5,10.0);
          vC=texture2D(map,uvp).rgb*(1.4+lp*2.0)+vec3(0.22,0.36,1.0)*(0.55+0.6*lp*(1.0-lp)*4.0)*fract(rnd*13.0+0.3); vA=(lp>0.0?1.0:0.0)*(1.0-lp); }`,
      fragmentShader: `varying vec3 vC; varying float vA; void main(){ float r=length(gl_PointCoord-0.5); if(vA<=0.0) discard; gl_FragColor=vec4(vC*smoothstep(0.5,0.1,r)*vA,1.0); }`,
    }));
    this.parts.frustumCulled = false; this.g.add(this.parts);
    // back glow
    this.glow = new THREE.Sprite(new THREE.SpriteMaterial({ map: GLOW, color: 0x3a5cff, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, opacity: .55 }));
    this.glow.scale.set(5.5, 6.5, 1); this.glow.position.z = -.6; this.g.add(this.glow);
    this.g.visible = false;
  }
  place(x, y, z, yaw = 0, pitch = 0, roll = 0, s = 1) { this.g.position.set(x, y, z); this.g.rotation.set(pitch, yaw, roll, 'YXZ'); this.g.scale.setScalar(s); this.g.updateMatrixWorld(true); }
  show(src, opts = {}) {
    this.g.visible = true; this.src = src; this.u.uP.value = opts.dissolve || 0; this.u.uOpacity.value = opts.opacity ?? 1; { const o = (opts.opacity ?? 1) * (1 - clamp((opts.dissolve || 0) * 3.5)); this.mats.forEach(m => { m.opacity = o; m.depthWrite = o > .99; }); }
    rimLight.color.set(opts.accent || 0x3a5cff); this.u.uRefl.value = this.g.rotation.y * 1.3 + this.g.rotation.x * .6;
    this.u.uSweep.value = opts.sweep ?? -1; this.u.uBright.value = opts.bright ?? 1;
    this.glow.material.color.set(opts.accent || 0x3a5cff); this.glow.material.opacity = (opts.glow ?? .3) * (1 - (opts.dissolve || 0));
    this.parts.visible = (opts.dissolve || 0) > 0;
  }
  screenPoint(ux, uy) { return this.screen.localToWorld(new V3((ux - .5) * SCR_W, (uy - .5) * SCR_H, 0)); }
  hide() { this.g.visible = false; this.src = null; }
}
const phones = [new Phone(), new Phone()];

// ---------- floating cards (analytics) ----------
class Card {
  constructor(url, aspect = 506 / 988, w = 2.0, rad = .11) {
    this.url = url; this.tex = makeTex(); this.w = w; this.h = w * aspect;
    this.u = { map: { value: this.tex }, uOpacity: { value: 1 }, uSize: { value: new THREE.Vector2(this.w, this.h) }, uAccent: { value: new THREE.Color(0x4d7cff) },
      uRad: { value: rad }, uHi: { value: 0 }, uHiR: { value: new THREE.Vector4(0, 0, 0, 0) }, uSweep: { value: -1 } };
    this.mesh = new THREE.Mesh(new THREE.PlaneGeometry(this.w, this.h), new THREE.ShaderMaterial({
      uniforms: this.u, transparent: true, depthWrite: false,
      vertexShader: `varying vec2 vUv; void main(){ vUv=uv; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.0); }`,
      fragmentShader: `uniform sampler2D map; uniform float uOpacity,uRad,uHi,uSweep; uniform vec2 uSize; uniform vec3 uAccent; uniform vec4 uHiR; varying vec2 vUv; ${RBOX}
        void main(){ vec2 p=(vUv-0.5)*uSize; float d=rbox(p,uSize*0.5-0.015,uRad);
          float a=1.0-smoothstep(-0.003,0.003,d); vec3 c=texture2D(map,vUv).rgb*0.985;
          float edge=exp(-abs(d)*90.0)*0.9+exp(-max(d,0.0)*14.0)*0.18*step(0.0,d);
          if(uHi>0.0){ vec2 hc=(uHiR.xy+uHiR.zw)*0.5, hb=(uHiR.zw-uHiR.xy)*0.5; float hd=rbox((vUv-hc)*uSize,hb*uSize,0.04);
            float ins=1.0-smoothstep(-0.02,0.03,hd); c*=mix(1.0,mix(0.42,1.3,ins),uHi); }
          float q=vUv.x*0.55+vUv.y*0.45; c+=vec3(0.75,0.85,1.0)*(exp(-pow((q-uSweep)/0.05,2.0))*0.18)*a;
          gl_FragColor=vec4(c*a+uAccent*edge*1.4,(a+edge*0.8)*uOpacity); }`,
    }));
    this.glow = new THREE.Sprite(new THREE.SpriteMaterial({ map: GLOW, color: 0x3050ff, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, opacity: .35 }));
    this.glow.scale.set(4.2, 2.8, 1); this.glow.position.z = -.3;
    this.g = new THREE.Group(); this.g.add(this.mesh); this.g.add(this.glow); this.g.visible = false; scene.add(this.g);
    loadBitmap(url).then(b => { this.tex.image = b; this.tex.needsUpdate = true; });
  }
}
const cards = {
  ratio: new Card(CARD_DIR + '/card_ratio.png'), charge: new Card(CARD_DIR + '/card_charge.png'),
  curve: new Card(CARD_DIR + '/card_curve.png'), pattern: new Card(CARD_DIR + '/card_patterns.png'),
};
cards.w4 = new Card(LANG === 'tr' ? 'tex/widget4.png' : 'tex/widget4_en.png', 1186 / 1032, 1.6, .085);
cards.ratio.u.uAccent.value.set(0x8fa3ff); cards.charge.u.uAccent.value.set(0xffa53a); cards.curve.u.uAccent.value.set(0x2fd68b); cards.pattern.u.uAccent.value.set(0x4d7cff);

// ---------- logo ----------
const PULSE = [[78, 280], [160, 280], [203, 168], [262, 393], [316, 108], [355, 280], [434, 280]];
function drawPulse(reveal = 1) {
  const S = 1024, k = 2, cv = document.createElement('canvas'); cv.width = cv.height = S; const c = cv.getContext('2d');
  const g = c.createLinearGradient(78 * k, 0, 434 * k, 0);
  g.addColorStop(0, '#2f63ff'); g.addColorStop(.28, '#b4c4ff'); g.addColorStop(.5, '#ffffff'); g.addColorStop(.74, '#c4d0ff'); g.addColorStop(1, '#2f63ff');
  c.save(); c.beginPath(); c.rect(0, 0, (78 + (434 - 78) * reveal) * k + 40, S); c.clip();
  c.lineCap = 'round'; c.lineJoin = 'round'; c.lineWidth = 38 * k; c.strokeStyle = g; c.beginPath();
  PULSE.forEach(([x, y], i) => i ? c.lineTo(x * k, y * k) : c.moveTo(x * k, y * k)); c.stroke(); c.restore();
  c.fillStyle = '#2a5cff'; c.beginPath(); c.arc(78 * k, 280 * k, 19 * k, 0, 7); c.fill();
  if (reveal >= .999) { c.fillStyle = '#ffffff'; c.beginPath(); c.arc(434 * k, 280 * k, 17 * k, 0, 7); c.fill(); c.lineWidth = 3 * k; c.strokeStyle = '#2f63ff'; c.stroke(); }
  return cv;
}
function drawRing() {
  const S = 1024, cv = document.createElement('canvas'); cv.width = cv.height = S; const c = cv.getContext('2d');
  c.lineWidth = 20; c.strokeStyle = 'rgba(150,160,190,0.75)'; c.beginPath(); c.arc(512, 512, 410, 0, 7); c.stroke(); return cv;
}
const logo = new THREE.Group(); scene.add(logo);
const pulseTex = new THREE.CanvasTexture(drawPulse()); pulseTex.colorSpace = THREE.SRGBColorSpace;
const ringTex = new THREE.CanvasTexture(drawRing()); ringTex.colorSpace = THREE.SRGBColorSpace;
const LOGO_SIZE = 2.4;
const pulseLayers = [];
for (let i = 7; i >= 0; i--) {
  const m = new THREE.MeshBasicMaterial({ map: pulseTex, transparent: true, depthWrite: false, opacity: i ? .16 * (1 - i / 9) : 1, color: i ? 0x3355ff : 0xffffff });
  const p = new THREE.Mesh(new THREE.PlaneGeometry(LOGO_SIZE, LOGO_SIZE), m); p.position.z = -i * .018; logo.add(p); pulseLayers.push(m);
}
const pulseMat = pulseLayers[pulseLayers.length - 1];
const ringMat = new THREE.MeshBasicMaterial({ map: ringTex, transparent: true, depthWrite: false });
const ringMesh = new THREE.Mesh(new THREE.PlaneGeometry(LOGO_SIZE, LOGO_SIZE), ringMat); ringMesh.position.z = -.01; logo.add(ringMesh);
const logoGlow = new THREE.Sprite(new THREE.SpriteMaterial({ map: GLOW, color: 0x5a7dff, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false }));
logoGlow.scale.set(7, 7, 1); logoGlow.position.z = -.3; logo.add(logoGlow);
const beacon = new THREE.Sprite(new THREE.SpriteMaterial({ map: GLOW, color: 0xbfd0ff, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, sizeAttenuation: false }));
logo.add(beacon);
// travelling spark along the pulse (final reveal)
const spark = new THREE.Sprite(new THREE.SpriteMaterial({ map: GLOW, color: 0xffffff, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false }));
spark.scale.set(.55, .55, 1); logo.add(spark);
function pulsePointAt(u) { // u in 0..1 along the polyline, in logo plane units
  const L = []; let tot = 0; for (let i = 1; i < PULSE.length; i++) { const d = Math.hypot(PULSE[i][0] - PULSE[i - 1][0], PULSE[i][1] - PULSE[i - 1][1]); L.push(d); tot += d; }
  let d = u * tot; for (let i = 0; i < L.length; i++) { if (d <= L[i] || i === L.length - 1) { const f = clamp(d / L[i]); const x = lerp(PULSE[i][0], PULSE[i + 1][0], f), y = lerp(PULSE[i][1], PULSE[i + 1][1], f); return new V3((x / 512 - .5) * LOGO_SIZE, -(y / 512 - .5) * LOGO_SIZE, .02); } d -= L[i]; }
}
let lastReveal = 1;
function setReveal(r) { r = Math.round(r * 60) / 60; if (r !== lastReveal) { lastReveal = r; pulseTex.image = drawPulse(r); pulseTex.needsUpdate = true; } }

// shockwave rings
function makeShock() {
  const u = { uA: { value: 0 }, uC: { value: new THREE.Color(0x8fb0ff) } };
  const m = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({
    uniforms: u, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `varying vec2 vUv; void main(){ vUv=uv; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.0); }`,
    fragmentShader: `uniform float uA; uniform vec3 uC; varying vec2 vUv; void main(){ float r=length(vUv-0.5)*2.0;
      float b=exp(-pow((r-0.92)/0.02,2.0))+exp(-pow((r-0.87)/0.07,2.0))*0.12; gl_FragColor=vec4(uC*b*uA*0.8,1.0); }`,
  }));
  m.visible = false; scene.add(m); return { m, u };
}
const shocks = [makeShock(), makeShock()];
function shockAt(i, pos, t, t0, dur = 0.9, maxS = 9, color = 0x8fb0ff, quat = null) {
  const s = shocks[i], u = seg(t, t0, t0 + dur); if (t < t0 || u >= 1) return;
  s.m.visible = true; s.m.position.copy(pos); if (quat) s.m.quaternion.copy(quat); else s.m.quaternion.copy(camera.quaternion);
  s.m.scale.setScalar(lerp(.2, maxS, E.outC(u))); s.u.uA.value = Math.pow(1 - u, 1.6); s.u.uC.value.set(color);
}

// energy rings (final)
const energy = [];
for (let i = 0; i < 3; i++) {
  const u = { uT: { value: 0 }, uA: { value: 0 }, uC: { value: new THREE.Color([0x5d86ff, 0x9a7dff, 0x58d8ff][i]) }, uSp: { value: [.16, -.11, .21][i] } };
  const m = new THREE.Mesh(new THREE.TorusGeometry([1.6, 1.95, 2.35][i], .006, 6, 400), new THREE.ShaderMaterial({
    uniforms: u, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `varying vec2 vUv; void main(){ vUv=uv; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.0); }`,
    fragmentShader: `uniform float uT,uA,uSp; uniform vec3 uC; varying vec2 vUv; void main(){ float f=fract(vUv.x-uT*uSp); float f2=fract(vUv.x-uT*uSp+0.5);
      float c=0.22+pow(f,7.0)*3.0+pow(f2,9.0)*1.6; gl_FragColor=vec4(uC*c*uA,1.0); }`,
  }));
  m.rotation.set([1.15, 1.35, .95][i], [.35, -.5, .1][i], [0, .6, -.4][i]); logo.add(m); energy.push({ m, u, base: m.rotation.clone() });
}
// orbit particles (final)
const orbitU = { uT: { value: 0 }, uA: { value: 0 } };
{
  const N = 700, r = rng(21), a = new Float32Array(N * 4);
  for (let i = 0; i < N; i++) a.set([1.4 + Math.pow(r(), 1.5) * 2.2, r() * 6.283, (r() - .5) * .5, .15 + r() * .35], i * 4);
  const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(new Float32Array(N * 3), 3)); g.setAttribute('orb', new THREE.BufferAttribute(a, 4));
  const p = new THREE.Points(g, new THREE.ShaderMaterial({
    uniforms: orbitU, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `uniform float uT; attribute vec4 orb; varying float vA; void main(){ float ang=orb.y+uT*orb.w/orb.x*1.6;
      vec3 p=vec3(cos(ang)*orb.x, orb.z+sin(ang*2.0+orb.y)*0.08, sin(ang)*orb.x*0.35);
      vec4 mv=modelViewMatrix*vec4(p,1.0); gl_Position=projectionMatrix*mv; gl_PointSize=clamp(9.0/max(-mv.z,0.5),1.0,4.0); vA=0.6+0.4*sin(uT*3.0+orb.y*9.0); }`,
    fragmentShader: `uniform float uA; varying float vA; void main(){ float r=length(gl_PointCoord-0.5); gl_FragColor=vec4(vec3(0.6,0.75,1.0)*1.6*smoothstep(0.5,0.0,r)*vA*uA,1.0); }`,
  }));
  p.rotation.x = .25; p.frustumCulled = false; logo.add(p);
}
// burst particles (spin-in)
const burstU = { uP: { value: 0 }, uC: { value: new THREE.Color(0xffb04a) } };
const burst = (() => {
  const N = 1400, r = rng(9), v = new Float32Array(N * 4);
  for (let i = 0; i < N; i++) { const a = r() * 6.283, b = Math.acos(2 * r() - 1); v.set([Math.sin(b) * Math.cos(a), Math.sin(b) * Math.sin(a) * .8, Math.cos(b) * .5, .5 + r()], i * 4); }
  const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(new Float32Array(N * 3), 3)); g.setAttribute('vel', new THREE.BufferAttribute(v, 4));
  const p = new THREE.Points(g, new THREE.ShaderMaterial({
    uniforms: burstU, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `uniform float uP; attribute vec4 vel; varying float vA; void main(){ float e=1.0-pow(1.0-uP,3.0); vec3 p=vel.xyz*vel.w*(0.5+e*3.2);
      vec4 mv=modelViewMatrix*vec4(p,1.0); gl_Position=projectionMatrix*mv; gl_PointSize=clamp(10.0/max(-mv.z,0.5),1.0,5.0); vA=pow(1.0-uP,1.5); }`,
    fragmentShader: `uniform vec3 uC; varying float vA; void main(){ float r=length(gl_PointCoord-0.5); gl_FragColor=vec4(uC*2.0*smoothstep(0.5,0.0,r)*vA,1.0); }`,
  }));
  p.frustumCulled = false; p.visible = false; scene.add(p); return p;
})();

// ---------- post ----------
const composer = new EffectComposer(renderer);
composer.setPixelRatio(1); composer.setSize(W, H);
composer.addPass(new RenderPass(scene, camera));
const bloom = new UnrealBloomPass(new THREE.Vector2(W, H), .9, .42, 1.0); composer.addPass(bloom);
const fx = new ShaderPass({
  uniforms: { tDiffuse: { value: null }, uCenter: { value: new THREE.Vector2(.5, .5) }, uRadial: { value: 0 }, uDir: { value: new THREE.Vector2() },
    uGlitch: { value: 0 }, uCA: { value: .0015 }, uFade: { value: 0 }, uFlash: { value: 0 }, uSeed: { value: 0 }, uGrain: { value: .018 }, uVig: { value: .55 } },
  vertexShader: `varying vec2 vUv; void main(){ vUv=uv; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.0); }`,
  fragmentShader: `uniform sampler2D tDiffuse; uniform vec2 uCenter,uDir; uniform float uRadial,uGlitch,uCA,uFade,uFlash,uSeed,uGrain,uVig; varying vec2 vUv;
    float h(float n){ return fract(sin(n)*43758.5453); }
    vec3 samp(vec2 u, float ca){ vec2 d=(u-0.5)*ca; return vec3(texture2D(tDiffuse,u+d).r, texture2D(tDiffuse,u).g, texture2D(tDiffuse,u-d).b); }
    void main(){ vec2 uv=vUv; float ca=uCA;
      if(uGlitch>0.0){ float band=floor(uv.y*18.0+floor(uSeed*5.0)*3.0); float r=h(band*1.7+floor(uSeed*9.0));
        if(r<uGlitch*0.55) uv.x+=(h(band*3.1+uSeed)-0.5)*0.09*uGlitch; ca+=uGlitch*0.018; }
      vec3 col=vec3(0.0); float blur=uRadial+length(uDir);
      if(blur>0.0005){ for(int i=0;i<20;i++){ float f=float(i)/19.0; vec2 u2=uv+uDir*(f-0.5)-(uv-uCenter)*uRadial*f; col+=samp(u2,ca); } col/=20.0; }
      else col=samp(uv,ca);
      vec2 d=vUv-0.5; col*=1.0-dot(d,d)*uVig*1.4;
      col+=vec3(0.85,0.9,1.0)*uFlash*uFlash*2.0; col*=1.0-uFade;
      float n=h(dot(floor(vUv*vec2(1920.0,1080.0)),vec2(12.9898,78.233))+uSeed*17.0)-0.5; col*=1.0+n*uGrain*3.0; col+=n*0.0012;
      gl_FragColor=vec4(col,1.0); }`,
});
composer.addPass(fx); composer.addPass(new OutputPass());

// ---------- DOM overlay ----------
const $ = id => document.getElementById(id);
const capEl = $('cap'), capEb = capEl.querySelector('.eb'), capTt = capEl.querySelector('.tt'), capBar = capEl.querySelector('.bar');
const wordEl = $('word'), sloganEl = $('slogan'), subEl = $('sub'), flareEl = $('flare'), sweepEl = $('sweep');
sloganEl.textContent = TXT.slogan;
function caption(key, side, u, a, b, accent = '#8fb0ff') {
  const [eb, tt] = TXT[key]; if (capTt.textContent !== tt) { capTt.textContent = tt; capEb.textContent = eb; }
  const hero = /^(FARK|DIFFERENCE|NEDEN)/.test(eb); capEb.className = 'eb' + (hero ? ' hero' : ''); if (hero) accent = '#ffc861';
  a = HIT0; const kin = E.outC(seg(u, a, a + .25)), kt = seg(u, a + .5, a + .62), kout = E.inQ(seg(u, b - .4, b)), k = kin * (1 - kout);
  capEl.style.opacity = k; capEb.style.color = accent; capBar.style.background = accent; capBar.style.color = accent;
  capBar.style.width = (80 * E.outC(seg(u, a, a + .5))) + 'px';
  capEl.style.left = side === 'L' ? '120px' : (W - 70 - 770) + 'px'; capEl.style.width = '770px'; capEl.style.textAlign = 'left';
  capEl.style.transform = `translateY(calc(-50% + ${(1 - kin) * 20 - kout * 14}px))`;
  capEl.style.filter = `blur(${kout * 8}px)`;
  capEb.style.letterSpacing = (0.3 + (1 - kin) * .25) + 'em'; capEb.style.opacity = E.outC(seg(u, a, a + .2));
  const pop = u < a + .5 ? 0 : E.outBack(seg(u, a + .5, a + .75));
  capTt.style.opacity = kt; capTt.style.transform = `scale(${lerp(1.18, 1, pop)})`; capTt.style.filter = `blur(${(1 - kt) * 6}px)`;
}
function flare(pos3, k, scale = 1) {
  if (k <= 0.001) { flareEl.style.opacity = 0; return; }
  const v = pos3.clone().project(camera); const x = (v.x * .5 + .5) * W, y = (-v.y * .5 + .5) * H;
  flareEl.style.opacity = Math.min(1, k); flareEl.style.left = x + 'px'; flareEl.style.top = y + 'px';
  flareEl.querySelector('.streak').style.transform = `translate(-50%,-50%) scale(${scale},${1 + k * .4})`;
  flareEl.querySelector('.core').style.transform = `translate(-50%,-50%) scale(${.5 + k * .7 * scale})`;
  const cx = W / 2 - x, cy = H / 2 - y; [[$('g1'), .6, 90], [$('g2'), 1.25, 160], [$('g3'), 1.7, 60]].forEach(([el, f, s]) => {
    el.style.width = el.style.height = s + 'px'; el.style.transform = `translate(calc(-50% + ${cx * f * 2}px), calc(-50% + ${cy * f * 2}px))`; el.style.opacity = .8 * k; });
}
function bottomText(txt, u, a, b, color = '#fff', top = 958) {
  const k = seg(u, a, a + .12) * (1 - seg(u, b - .35, b)), pop = E.outBack(seg(u, a, a + .25));
  subEl.textContent = txt; subEl.style.top = top + 'px'; subEl.style.fontSize = '54px'; subEl.style.color = color;
  subEl.style.opacity = k; subEl.style.filter = `blur(${(1 - k) * 6}px)`; subEl.style.letterSpacing = '-.01em'; subEl.style.transform = `scale(${lerp(1.15, 1, pop)})`;
}
function sweep(p, k = 1) { // full-frame light sweep, p 0..1 across
  if (p <= 0 || p >= 1) { sweepEl.style.opacity = 0; return; }
  sweepEl.style.opacity = k; sweepEl.style.transform = `translateX(${lerp(-1100, W + 200, p)}px) skewX(-14deg)`;
}

// ---------- camera helpers ----------
function orbit(target, dist, az = 0, el = 0, roll = 0, sh = 0, t = 0) {
  const p = new V3(Math.sin(az) * Math.cos(el), Math.sin(el), Math.cos(az) * Math.cos(el)).multiplyScalar(dist).add(target);
  camera.position.copy(p).add(shake(t, sh)); camera.up.set(0, 1, 0); camera.lookAt(target.clone().add(shake(t + 3, sh * .5))); if (roll) camera.rotateZ(roll);
}
function front(ph, ux, uy, dist, az = 0, el = 0, roll = 0) { // camera in front of a phone's screen point
  const target = ph.screenPoint(ux, uy); const n = new V3(0, 0, 1).applyQuaternion(ph.g.quaternion);
  const yawAxis = new V3(0, 1, 0), dir = n.clone().applyAxisAngle(yawAxis, az); dir.y += Math.sin(el); dir.normalize();
  camera.position.copy(target).addScaledVector(dir, dist); camera.up.set(0, 1, 0); camera.lookAt(target); if (roll) camera.rotateZ(roll);
}

// ---------- scenes ----------
const HIT0 = .5; // the music's DAN-DAN-DAN starts 0.5 s after each cut
const ACC = { blue: '#7d9dff', green: '#43e09a', amber: '#ffb54a', violet: '#a48bff', peri: '#9fb2ff', cyan: '#62d8ff' };
const SEQ_FPS = 60;
const seq = (name, u, n = 240) => `${SEQ_DIR}/${name}/${String(clamp(1 + Math.floor(u * SEQ_FPS + 1e-6), 1, n)).padStart(4, '0')}.jpg`;

function opening(t) {
  // camera at the origin looking down -z; the logo comes to it
  const D = t < 6 ? 605.5 - travelAt(t) : t < 7.3 ? lerp(7, 6.55, E.outQ(seg(t, 6, 7.3))) : lerp(6.55, -1.5, E.inC(seg(t, 7.3, 8)));
  logo.visible = true; logo.position.set(0, 0, -D); logo.rotation.set(0, t > 6 ? lerp(-.16, .1, E.ioS(seg(t, 6, 7.4))) : 0, 0); logo.scale.setScalar(1);
  setReveal(1);
  const hb = Math.max(0, ...[1.0, 1.25, 3.0, 3.25].map(h => t >= h ? Math.exp(-(t - h) * 7) * (h % 1 ? .6 : 1) : 0));
  const impact = t >= 6 ? Math.exp(-(t - 6) * 3.2) : 0;
  const near = seg(D, 60, 9); // 0 far .. 1 close
  pulseLayers.forEach((m, i) => { m.opacity = (i === pulseLayers.length - 1 ? 1 : .16 * (1 - (pulseLayers.length - 1 - i) / 9)) * clamp(near * 1.4 + .15); });
  const g = .96 + impact * .04 + (t > 7.3 ? seg(t, 7.3, 7.9) * .25 : 0); pulseMat.color.setScalar(g);
  ringMat.opacity = clamp(near * 1.2) * (1 - seg(t, 7.55, 7.9));
  ringMesh.scale.setScalar(t > 7.3 ? lerp(1, 1.6, E.inC(seg(t, 7.3, 8))) : 1);
  beacon.material.opacity = (1 - near) * (.75 + hb * 1.2); beacon.scale.setScalar(.05 + hb * .05 + seg(t, 3.5, 6) * .08);
  logoGlow.material.opacity = near * (.26 + impact * .18) * (1 - seg(t, 7.4, 7.9) * .6); logoGlow.material.color.set(0x4d74ff);
  camera.position.copy(shake(t, impact * .05)); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, 0, -10).add(shake(t + 2, impact * .02)));
  camera.rotateZ(t < 6 ? Math.sin(t * .4) * .02 + seg(t, 4, 6) * .05 : 0);
  camera.updateMatrixWorld();
  let sunInfo = null;
  if (t < 6.1) { const tr = travelAt(t); sunInfo = showPlanet(new V3(0, -338 - tr * .5, -250 + tr * .3), 9, lerp(-10.6, -7.4, E.ioS(seg(t, 0, 4.6))), t); }
  shockAt(0, logo.position.clone().add(new V3(0, 0, .05)), t, 6, 1.1, 13, 0x9ab8ff);
  shockAt(1, logo.position.clone().add(new V3(0, 0, .05)), t, 6.12, 1.4, 8, 0x5d7dff);
  fx.uniforms.uFlash.value = t >= 6 ? .18 * Math.exp(-(t - 6) * 12) : 0;
  fx.uniforms.uFlash.value += t > 7.8 ? .35 * E.inQ(seg(t, 7.8, 8)) : 0;
  fx.uniforms.uRadial.value = seg(t, 4.6, 6) * .09 * (t < 6 ? 1 : 0) + (t > 7.3 ? E.inC(seg(t, 7.3, 8)) * .28 : 0);
  fx.uniforms.uCA.value = .0015 + impact * .006;
  if (t >= 6) flare(logo.position, .25 + impact * .9 - seg(t, 7.4, 7.8) * .5, 1);
  else if (sunInfo) flare(sunInfo.pos, sunInfo.vis * (1 - seg(t, 4.8, 5.8)), 1.2);
  bloom.strength = .9 + impact * .3;
  // wordmark
  const wk = E.outC(seg(t, 6.45, 7.1)) * (1 - seg(t, 7.35, 7.6));
  wordEl.style.opacity = wk; wordEl.style.top = '835px'; wordEl.style.letterSpacing = (0.01 + (1 - E.outC(seg(t, 6.45, 7.3))) * .35) + 'em';
  wordEl.style.filter = `blur(${(1 - wk) * 8}px)`; wordEl.style.fontSize = '84px'; wordEl.style.transform = 'none';
}

function home(t, S) {
  const u = t - S, ph = phones[0];
  const yaw = lerp(.6, .17, E.outC(seg(u, 0, 2.4))) * (1 - E.inC(seg(u, 3.2, 4)));
  ph.place(.8, .03 * Math.sin(u * 1.6), 0, -yaw, .05 * (1 - seg(u, 3.2, 4)), 0);
  ph.show(seq('home', u), { accent: 0x3a5cff, sweep: lerp(-.3, 1.4, seg(u, .9, 2.2)) });
  if (u < 3.2) {
    const dist = lerp(12, 4.3, E.outE(seg(u, 0, 1.7))) - .35 * seg(u, 1.7, 3.2);
    orbit(new V3(.3, 0, 0), dist, lerp(.18, .05, seg(u, 0, 3.2)), .03);
  } else {
    const k = E.inC(seg(u, 3.2, 4));
    const base = new V3(.3, 0, 0).lerp(ph.screenPoint(.66, .74), k);
    orbit(base, lerp(3.95, .5, k), lerp(.05, 0, k), lerp(.03, 0, k));
    fx.uniforms.uRadial.value = k * .22;
  }
  fx.uniforms.uFlash.value = .45 * Math.exp(-u * 7);
  camera.updateMatrixWorld(); showPlanet(new V3(-60, -430, -420), -24, -15.5, t, .7);
  caption('home', 'L', u, .55, 3.3, ACC.blue);
}

function detail(t, S) {
  const u = t - S, ph = phones[0];
  const yaw = lerp(0, .24, E.ioS(seg(u, .3, 5.5)));
  ph.place(-.98, .025 * Math.sin(u * 1.4), 0, yaw, .04, 0);
  ph.show(seq('detail', u, 360), { accent: 0x2d63ff, sweep: lerp(-.3, 1.4, seg(u, 2.6, 3.5)) });
  const k = E.outC(seg(u, 0, 1.4));
  if (u < 1.4) { front(ph, .5, lerp(.62, .55, k), lerp(.7, 3.75, k), 0, 0); camera.position.add(new V3(.53 * k, 0, 0).applyQuaternion(camera.quaternion)); }
  else orbit(new V3(-.45, .1, 0), lerp(3.75, 3.3, E.ioS(seg(u, 1.4, 5.5))), lerp(-.06, -.16, seg(u, 1.4, 5.5)), .04);
  fx.uniforms.uRadial.value = .2 * (1 - seg(u, 0, .45));
  const w = E.inC(seg(u, 5.55, 6)); if (w > 0) { camera.rotateY(-w * 1.1); fx.uniforms.uDir.value.set(w * .09, 0); }
  caption('detail', 'R', u, .8, 5.3, ACC.blue);
}

function cardsScene(t, S) {
  const u = t - S;
  const L = [['ratio', 1.75, -.45, -2.4, -.45], ['charge', -1.8, .5, -5.4, .4], ['curve', 1.7, .45, -8.3, -.4], ['pattern', 0, 0, -11.5, 0]];
  for (const [k, x, y, z, yaw] of L) { const c = cards[k]; c.g.visible = true; c.g.position.set(x, y + .04 * Math.sin(u * 1.5 + x), z); c.g.rotation.set(.04 * Math.sin(u + z), yaw * (k === 'pattern' ? 0 : 1), 0); c.u.uOpacity.value = 1; }
  let z = lerp(3.2, -8.9, E.ioS(seg(u, 0, 3.35)));
  if (u > 3.35) z = lerp(-8.9, -10.85, E.inC(seg(u, 3.35, 4)));
  const x = .32 * Math.sin(u * 1.7) * (1 - seg(u, 2.6, 3.35));
  camera.position.set(x, .05 + .05 * Math.sin(u), z); camera.up.set(0, 1, 0); camera.lookAt(new V3(x * .3, 0, z - 6));
  const w = 1 - E.outC(seg(u, 0, .45)); if (w > 0) { camera.rotateY(w * 1.1); fx.uniforms.uDir.value.set(w * .09, 0); }
  fx.uniforms.uRadial.value = E.inC(seg(u, 3.35, 4)) * .2;
  bottomText(TXT.cards[1], u, HIT0 + .5, 3.3, '#fff', 950);
}

function pattern(t, S) {
  const u = t - S, ph = phones[0];
  ph.place(.75, .03 * Math.sin(u * 1.3), 0, -.12, 0, 0);
  ph.show(seq('pattern', u), { accent: 0x2f5bff });
  const k = E.outC(seg(u, 0, 1.2));
  const tgt = ph.screenPoint(.5, .55).lerp(new V3(.3, -.05, 0), k);
  orbit(tgt, lerp(.75, 3.7, k) - seg(u, 1.2, 4) * .3, lerp(-.05, -.55, k) + seg(u, 1.2, 4) * .5, lerp(0, -.17, k) + seg(u, 1.2, 4) * .08);
  fx.uniforms.uRadial.value = .2 * (1 - seg(u, 0, .4));
  fx.uniforms.uFlash.value = .26 * Math.exp(-u * 9); fx.uniforms.uCA.value = .0015 + .006 * Math.exp(-u * 5);
  shockAt(0, ph.screenPoint(.5, .5).add(new V3(0, 0, .3)), t, S, 1.0, 9, 0x8fb0ff);
  camera.position.add(shake(t, .03 * Math.exp(-u * 4)));
  sweep(seg(u, 3.55, 4.45), 1);
  caption('pattern', 'L', u, .6, 3.4, ACC.blue);
}

function curve(t, S) {
  const u = t - S, ph = phones[0];
  ph.place(.55, .02 * Math.sin(u * 1.2), 0, lerp(-.34, -.14, seg(u, 0, 4)), 0, 0);
  const glitchT = S + 2.85;
  ph.show(seq('curve', u), { accent: 0x0f7a55, glow: .2, sweep: -1 });
  const ux = lerp(.42, .6, E.ioS(seg(u, .5, 3.3))), uy = lerp(.6, .55, seg(u, 0, 3));
  const punch = t > glitchT ? Math.exp(-(t - glitchT) * 6) * .25 : 0;
  front(ph, ux, uy, lerp(3.4, 2.35, E.ioS(seg(u, 0, 3.4))) - punch, lerp(.34, .2, seg(u, 0, 4)) - .34, .02);
  camera.rotateY(-0); // keep
  // shift framing so the phone sits right of center
  camera.position.add(new V3(-.55, 0, 0).applyQuaternion(camera.quaternion).multiplyScalar(1)); camera.updateMatrixWorld();
  const g = seg(t, glitchT, glitchT + .32); fx.uniforms.uGlitch.value = g > 0 && g < 1 ? (Math.floor(t * 30) % 2 ? 1 : .55) * (1 - g * .6) : 0;
  const wv = seg(u, 3.55, 4); if (wv > 0) { shockAt(0, ph.screenPoint(.5, .5).add(new V3(0, 0, .2)), t, S + 3.55, .7, 7, 0x6bffc0); fx.uniforms.uFlash.value = E.inQ(wv) * .22; fx.uniforms.uRadial.value = E.inC(wv) * .12; }
  caption('curve', 'L', u, .55, 3.35, ACC.green);
}

function charge(t, S) {
  const u = t - S, ph = phones[0];
  const spin = lerp(1.75, -.14, E.outBack(seg(u, 0, 1.0))), out = E.inC(seg(u, 3.55, 4));
  ph.place(-.9, .03 * Math.sin(u * 1.3), 0, spin - out * 1.75, .03, 0);
  ph.show(seq('charge', u), { accent: 0xb85a10, glow: .3 });
  orbit(new V3(-.4, .05, 0), lerp(4.0, 3.35, E.outC(seg(u, 0, 3.5))), -.12, .1);
  burst.visible = u < 1.3; burst.position.copy(ph.g.position); burstU.uP.value = seg(u, 0, 1.3); burstU.uC.value.set(0xffb04a);
  fx.uniforms.uFlash.value = .4 * Math.exp(-u * 8);
  fx.uniforms.uDir.value.set(out * .05 + (1 - seg(u, 0, .35)) * .05, 0);
  caption('charge', 'R', u, .7, 3.4, ACC.amber);
}

function ratio(t, S) {
  const u = t - S, ph = phones[0];
  const spin = lerp(1.75, .16, E.outBack(seg(u, 0, 1.0)));
  ph.place(.7, .03 * Math.sin(u * 1.3), 0, spin, .02, 0);
  const dis = seg(u, 3.35, 4);
  ph.show(seq('ratio', u), { accent: 0x6f7dff, dissolve: dis });
  const k = seg(u, .3, 3.4);
  const tgt = new V3(.35, 0, 0).lerp(ph.screenPoint(.5, .48), E.ioS(k) * .7);
  orbit(tgt, lerp(3.9, 2.8, E.ioS(k)), .08, .05);
  fx.uniforms.uDir.value.set((1 - seg(u, 0, .35)) * .05, 0);
  caption('ratio', 'L', u, .7, 3.3, ACC.peri);
}

function apps(t, S) {
  const u = t - S, ph = phones[0];
  ph.place(.72, .03 * Math.sin(u * 1.3), 0, -lerp(.4, .2, seg(u, 0, 4)), .02, 0);
  ph.show(seq('apps', u), { accent: 0x6a4dff, dissolve: 1 - seg(u, 0, .75) });
  const x = lerp(-.6, .45, E.ioS(seg(u, 0, 4)));
  camera.position.set(x, .12, lerp(3.85, 3.35, seg(u, 0, 4))); camera.up.set(0, 1, 0); camera.lookAt(new V3(x * .35 + .1, 0, 0));
  const p = E.inC(seg(u, 3.4, 4)); if (p > 0) { shockAt(0, camera.position.clone().add(new V3(0, 0, -1.2).applyQuaternion(camera.quaternion)), t, S + 3.4, .6, 2.2, 0xa48bff); fx.uniforms.uRadial.value = p * .25; fx.uniforms.uFlash.value = p * .18; camera.position.add(new V3(0, 0, -p * 2.5).applyQuaternion(camera.quaternion)); }
  caption('apps', 'L', u, .7, 3.35, ACC.violet);
}

function info(t, S) {
  const u = t - S, ph = phones[0];
  const k = E.outC(seg(u, 0, 1.6));
  ph.place(-.9, .03 * Math.sin(u * 1.2), 0, lerp(.35, .2, seg(u, 0, 4)), lerp(-.95, -.1, k), 0);
  ph.show(seq('info', u), { accent: 0x15804a, glow: .22 });
  orbit(new V3(-.4, lerp(-.3, .05, k), 0), lerp(3.0, 3.6, k), -.08, lerp(.45, .08, k));
  fx.uniforms.uRadial.value = .2 * (1 - seg(u, 0, .45)); fx.uniforms.uFlash.value = .35 * Math.exp(-u * 8);
  const w = E.inC(seg(u, 3.55, 4)); if (w > 0) { camera.rotateX(w * .9); fx.uniforms.uDir.value.set(0, -w * .08); }
  caption('info', 'R', u, .7, 3.35, ACC.green);
}

const lwEl = $('lw'), lwE = lwEl.querySelector('#lwE .pill'), lwT = $('lwT'), lwL = $('lwL'), lwR = $('lwR'), lwB = $('lwB'), lwC = $('lwC');
lwE.textContent = TXT.lw[0]; lwT.textContent = TXT.lw[1];
lwL.innerHTML = `<small>${TXT.lw[2][0]}</small>${TXT.lw[2][1]}`; lwR.innerHTML = `<small>${TXT.lw[3][0]}</small>${TXT.lw[3][1]}`;
lwB.textContent = TXT.lw[4]; $('ecoT').textContent = TXT.lw[5];
function lockWidget(t, S) { // FARK 02: lock-screen notification and widget, easy on the battery (6 s)
  const u = t - S, a = phones[0], b = phones[1];
  const pull = E.inE(seg(u, 4.9, 6)), dis = seg(u, 5.0, 5.8);
  const y = .02;
  a.place(-.8, y + .03 * Math.sin(u * 1.2), 0, lerp(.42, .26, seg(u, 0, 5)), 0, 0); b.place(.8, y + .03 * Math.sin(u * 1.2 + 1), 0, -lerp(.42, .26, seg(u, 0, 5)), 0, 0);
  a.show(STILL.widget, { accent: 0x3a5cff, dissolve: dis, sweep: lerp(-.3, 1.4, seg(u, .45, 1.3)) });
  b.show(STILL.notif, { accent: 0x5a4dff, dissolve: dis, sweep: lerp(-.3, 1.4, seg(u, .7, 1.55)) });
  camera.position.set(0, .02, lerp(6.0, 5.45, E.outC(seg(u, 0, 4.9))) + pull * 40); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, .02, 0));
  const w = 1 - E.outC(seg(u, 0, .45)); if (w > 0) { camera.rotateX(-w * .9); fx.uniforms.uDir.value.set(0, -w * .08); }
  fx.uniforms.uRadial.value = pull * .3;
  camera.updateMatrixWorld(); showPlanet(new V3(40, -440, -430), 26, -15, t, .8);
  const out = 1 - seg(u, 5.2, 5.7);
  lwEl.style.opacity = out; lwEl.style.filter = `blur(${(1 - out) * 8}px)`;
  pop(lwE.parentNode, u, .1, 1.25); pop(lwT, u, .2, 1.12);
  pop(lwL, u, HIT0, 1.3); pop(lwR, u, HIT0 + .25, 1.3);
  const bk = seg(u, HIT0 + .5, HIT0 + .62) * (1 - seg(u, 3.25, 3.45)); pop(lwB, u, HIT0 + .5, 1.15); lwB.style.opacity = bk;
  pop(lwC, u, 3.5, 1.35);
  const g = u >= 3.5 ? Math.exp(-(u - 3.5) * 5) : 0; $('eco').style.boxShadow = `0 0 ${40 + g * 50}px rgba(60,220,130,${.45 + g * .4})`;
  fx.uniforms.uFlash.value = .3 * Math.exp(-u * 8) + .12 * g * g;
}

const plEl = $('plug'), plE = plEl.querySelector('#plE .pill'), plT = $('plT'), plCount = $('plCount'), plCountN = $('plCountN'), plBar = $('plBar'), plFill = $('plFill'), plHead = $('plHead');
const plugL = $('plugL'), plugR = $('plugR'), plLL = $('plLL'), plLR = $('plLR'), plS = $('plS');
plE.textContent = TXT.plug[0]; plT.textContent = TXT.plug[1]; $('plCountL').textContent = TXT.plug[2]; plLL.textContent = TXT.plug[3]; plLR.textContent = TXT.plug[4]; $('plSub').textContent = TXT.plug[5];
plugL.style.left = '300px'; plLL.style.left = '300px'; plugR.style.left = '1620px'; plLR.style.left = '1620px';
// screen-on stretches along an unplugged span of 15 h (fractions of the bar)
const PL_SEGS = [[.03, .09], [.15, .19], [.24, .36], [.43, .47], [.52, .6], [.66, .7], [.74, .86], [.91, .95]];
const PL_SPAN_MIN = 15 * 60;
PL_SEGS.forEach(([x0, x1]) => { const d = document.createElement('div'); d.className = 'plSeg'; d.style.left = (x0 * 100) + '%'; d.style.width = ((x1 - x0) * 100) + '%'; plBar.appendChild(d); });
const plSegEls = [...plBar.querySelectorAll('.plSeg')];
function plugScene(t, S) { // FARK 01: screen-on time from unplug to plug (6 s)
  const u = t - S;
  camera.position.set(0, 0, 0); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, .05, -10)); camera.updateMatrixWorld();
  showPlanet(new V3(-20, -440, -420), 14, -15.5, t, .75);
  const out = E.inC(seg(u, 5.45, 6));
  plEl.style.opacity = 1 - out; plEl.style.transform = `scale(${1 + out * .5})`; plEl.style.filter = `blur(${out * 10}px)`;
  pop(plE.parentNode, u, .1, 1.3); pop(plT, u, .2, 1.12);
  pop(plugL, u, HIT0, 1.5); pop(plLL, u, HIT0, 1.2);
  // DAN 2: the bar shoots across, screen-on stretches light up as it passes
  const f = E.ioS(seg(u, HIT0 + .25, 3.2));
  plBar.style.opacity = seg(u, HIT0 + .2, HIT0 + .3); plFill.style.width = (f * 100) + '%';
  plHead.style.left = (420 + 1080 * f) + 'px'; plHead.style.opacity = seg(u, HIT0 + .25, HIT0 + .3) * (1 - seg(u, 3.2, 3.4));
  let on = 0; PL_SEGS.forEach(([x0, x1], i) => { const c = clamp((f - x0) / (x1 - x0)); on += (x1 - x0) * c; plSegEls[i].style.clipPath = `inset(0 ${(1 - c) * 100}% 0 0)`; });
  // DAN 3: the counter
  pop(plCount, u, HIT0 + .5, 1.2);
  const mins = Math.round(on * PL_SPAN_MIN), h = Math.floor(mins / 60), m = mins % 60;
  plCountN.textContent = (h ? h + (LANG === 'tr' ? 'sa ' : 'h ') : '') + m + (LANG === 'tr' ? 'dk' : 'm');
  const end = u >= 3.2 ? Math.exp(-(u - 3.2) * 6) : 0;
  pop(plugR, u, 3.2, 1.5); pop(plLR, u, 3.2, 1.2);
  plugR.style.filter = `drop-shadow(0 0 ${10 + end * 30}px rgba(67,224,154,.8))`;
  plCountN.style.textShadow = `0 0 ${40 + end * 40}px rgba(90,150,255,${.8 + end * .2}),0 4px 18px rgba(0,0,0,.6)`;
  // the point: your phone doesn't show this
  pop(plS, u, 3.7, 1.3);
  fx.uniforms.uFlash.value = .45 * Math.exp(-u * 7) + .1 * end * end;
  fx.uniforms.uRadial.value = out * .25;
}

function widget4(t, S) { // FARK 03 (2): the large widget shows cycles, temperature, voltage
  const u = t - S, c = cards.w4;
  c.g.visible = true; c.u.uOpacity.value = 1;
  const k = E.outC(seg(u, 0, 1.3)), out = E.inC(seg(u, 3.5, 4));
  c.g.position.set(.95, lerp(-.25, 0, k) + .03 * Math.sin(u * 1.3), 0); c.g.rotation.set(lerp(.5, .04, k) + .02 * Math.sin(u), lerp(-.6, -.2, k) - .05 * seg(u, 1.3, 4), 0);
  c.u.uAccent.value.set(0x2a3f8f); c.u.uSweep.value = lerp(-.3, 1.4, seg(u, .6, 1.5));
  if (LANG === 'tr') c.u.uHiR.value.set(.025, .022, .62, .178); else c.u.uHiR.value.set(.035, .03, .66, .2); c.u.uHi.value = E.outC(seg(u, HIT0 + .5, HIT0 + .9)) * (1 - out);
  c.glow.material.color.set(0x3050ff); c.glow.material.opacity = .3;
  orbit(new V3(.35, 0, 0), lerp(4.9, 4.45, E.outC(seg(u, 0, 3.5))) - out * 3, -.06, .03);
  const w = 1 - E.outC(seg(u, 0, .45)); if (w > 0) { camera.rotateX(w * .9); fx.uniforms.uDir.value.set(0, w * .08); }
  fx.uniforms.uFlash.value = .3 * Math.exp(-u * 8); fx.uniforms.uRadial.value = out * .25;
  camera.updateMatrixWorld();
  caption('widget4', 'L', u, .7, 3.4, ACC.amber);
}

const moreW = $('moreW'), moreEl = $('more'); moreEl.textContent = TXT.more;
function more(t, S) { // "and more..." over a warp burst (2 s)
  const u = t - S;
  camera.position.set(0, 0, 0); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, 0, -10)); camera.updateMatrixWorld();
  const k = seg(u, .05, .2), out = E.inC(seg(u, 1.55, 2));
  moreW.style.opacity = k * (1 - out); moreEl.style.display = 'inline-block';
  moreEl.style.transform = `scale(${lerp(1.4, 1, E.outBack(seg(u, .05, .4))) * (1 + out * .6)})`; moreW.style.filter = `blur(${(1 - k) * 8 + out * 12}px)`;
  moreEl.style.letterSpacing = (-.02 + seg(u, .2, 1.8) * .06) + 'em';
  fx.uniforms.uFlash.value = .35 * Math.exp(-u * 9); fx.uniforms.uRadial.value = .14 * (1 - seg(u, 0, 1.2)) + out * .2; fx.uniforms.uCA.value = .0015 + .006 * Math.exp(-u * 4);
}

const rcEl = $('recap'), rcT = $('rcT'), rcCards = [...rcEl.querySelectorAll('.rc-card')];
rcT.textContent = TXT.recap[0]; rcEl.querySelectorAll('.rc-t').forEach((e, i) => e.textContent = TXT.recap[1][i]);
function recap(t, S) { // the three differences again, before the logo
  const u = t - S;
  camera.position.set(0, 0, 0); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, .05, -10)); camera.updateMatrixWorld();
  showPlanet(new V3(0, -440, -420), -10, -15.5, t, .75);
  const out = E.inC(seg(u, 3.2, 4));
  rcEl.style.opacity = 1 - out; rcEl.style.transform = `scale(${1 + out * .8})`; rcEl.style.filter = `blur(${out * 12}px)`;
  pop(rcT, u, .1);
  rcCards.forEach((c, i) => {
    const h = HIT0 + i * .25, k = seg(u, h, h + .1), p = E.outBack(seg(u, h, h + .32));
    c.style.opacity = k; c.style.transform = `translateZ(${lerp(-700, 0, E.outC(seg(u, h, h + .32)))}px) rotateY(${(1 - i) * 7 + Math.sin(u * 1.1 + i) * 4}deg) rotateX(${Math.sin(u * .9 + i * 2) * 4}deg) translateY(${Math.sin(u * 1.4 + i * 1.7) * 8}px) scale(${lerp(.7, 1, p)})`;
  });
  fx.uniforms.uFlash.value = .28 * Math.exp(-u * 8) + (u > 3.75 ? .4 * E.inQ(seg(u, 3.75, 4)) : 0);
  fx.uniforms.uRadial.value = out * .3;
}

function finale(t, S) {
  const F = S, u = t - F;
  const D = lerp(7.4, 6.5, E.outC(seg(u, 0, 7)));
  const rise = E.ioS(seg(u, .7, 1.6)) * .5;
  logo.visible = true; logo.position.set(0, rise, -D); logo.scale.setScalar(lerp(1.05, .82, E.outE(seg(u, 0, .6))));
  logo.rotation.set(0, Math.sin(u * .5) * .08, 0);
  setReveal(E.ioS(seg(u, .05, .85)));
  const pp = pulsePointAt(E.ioS(seg(u, .05, .85))); spark.visible = u < 1.1; spark.position.copy(pp); spark.material.opacity = (1 - seg(u, .85, 1.1)) * 1.4; spark.material.color.setScalar(1.3);
  const impact = Math.exp(-u * 3), fin = t >= F + 6 ? Math.exp(-(t - F - 6) * 3.5) : 0;
  pulseLayers.forEach((m, i) => { m.opacity = i === pulseLayers.length - 1 ? 1 : .16 * (1 - (pulseLayers.length - 1 - i) / 9); });
  pulseMat.color.setScalar(.97);
  ringMat.opacity = .25 + .5 * E.outC(seg(u, 0, 1)); ringMesh.scale.setScalar(1);
  beacon.material.opacity = 0;
  logoGlow.material.opacity = .3 + impact * .15 + fin * .15; logoGlow.material.color.set(0x4d74ff);
  for (const [i, e] of energy.entries()) { e.u.uT.value = u; e.u.uA.value = E.outC(seg(u, .2 + i * .15, 1.4 + i * .15)) * (1 + fin * 1.1) * (1 - seg(t, F + 8.6, F + 9.8)); e.m.rotation.set(e.base.x + Math.sin(u * .3 + i) * .1, e.base.y + u * .07 * (i % 2 ? -1 : 1), e.base.z); }
  orbitU.uT.value = u; orbitU.uA.value = E.outC(seg(u, .4, 2)) * (1 - seg(t, F + 8.6, F + 9.8));
  camera.position.copy(shake(t, impact * .06 + fin * .05)); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, .12, -10));
  camera.updateMatrixWorld();
  const sunF = showPlanet(new V3(0, -379 - (1 - E.outC(seg(u, 0, 2))) * 40, -300), 22, lerp(-17.2, -13.6, E.ioS(seg(u, .3, 7.5))), t);
  shockAt(0, logo.position.clone().add(new V3(0, 0, .05)), t, F, 1.2, 14, 0x9ab8ff);
  shockAt(1, logo.position.clone().add(new V3(0, 0, .05)), t, F + 6, 1.3, 12, 0xa48bff);
  fx.uniforms.uFlash.value = .18 * Math.exp(-u * 10) + .14 * fin * Math.exp(-(t - F - 6) * 6) * (t >= F + 6 ? 1 : 0);
  fx.uniforms.uCA.value = .0015 + impact * .005;
  flare(sunF.pos, sunF.vis * (1 - seg(t, F + 7.6, F + 9.4)), 1.3);
  bloom.strength = .9 + impact * .25 + fin * .2;
  // texts
  const wk = seg(u, 1.0, 1.12); wordEl.style.opacity = wk; wordEl.style.transform = `scale(${lerp(1.15, 1, E.outBack(seg(u, 1.0, 1.25)))})`; wordEl.style.top = '735px'; wordEl.style.fontSize = '96px';
  wordEl.style.letterSpacing = '-.01em'; wordEl.style.filter = `blur(${(1 - wk) * 6}px)`;
  const sk = E.outC(seg(u, 2.3, 3.2)); sloganEl.style.opacity = sk; sloganEl.style.top = '866px'; sloganEl.style.filter = `blur(${(1 - sk) * 8}px)`;
  sloganEl.style.transform = `translateY(${(1 - sk) * 16}px)`;
  fx.uniforms.uFade.value = E.ioS(seg(t, F + 7.6, F + 9.7));
}


const statsEl = $('stats'), stT = $('stT'), stCards = [...statsEl.querySelectorAll('.st-card')], stNums = [...statsEl.querySelectorAll('.st-num')];
const privEl = $('priv'), pvT = $('pvT'), shieldEl = $('shield'), checkEl = $('check'), chips = [...privEl.querySelectorAll('.chip')];
stT.textContent = TXT.stats[0]; statsEl.querySelectorAll('.st-lab').forEach((e, i) => e.textContent = TXT.stats[1][i]);
pvT.textContent = TXT.privacy2[0]; chips.forEach((e, i) => e.textContent = TXT.privacy2[1][i]);
function pop(el, u, a, from = 1.18, extra = '') { const k = seg(u, a, a + .12), p = E.outBack(seg(u, a, a + .3)); el.style.opacity = k; el.style.transform = `${extra} scale(${lerp(from, 1, p)})`; el.style.filter = `blur(${(1 - k) * 6}px)`; }
function stats(t, S) { // 7 widget sizes, 5 notification looks, 18 languages
  const u = t - S;
  camera.position.set(0, 0, 0); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, .05, -10)); camera.updateMatrixWorld();
  showPlanet(new V3(30, -440, -420), -18, -15.5, t, .7);
  fx.uniforms.uFlash.value = .28 * Math.exp(-u * 8);
  const out = E.inC(seg(u, 3.55, 4));
  statsEl.style.opacity = 1 - out; statsEl.style.transform = `scale(${1 + out * .35})`; statsEl.style.filter = `blur(${out * 10}px)`;
  pop(stT, u, .1);
  const NUM = [7, 5, 18];
  stCards.forEach((c, i) => {
    const h = HIT0 + i * .25, k = seg(u, h, h + .1), p = E.outBack(seg(u, h, h + .32));
    c.style.opacity = k; c.style.transform = `translateZ(${lerp(-700, 0, E.outC(seg(u, h, h + .32)))}px) rotateY(${(1 - i) * 7 + Math.sin(u * 1.1 + i) * 4}deg) rotateX(${Math.sin(u * .9 + i * 2) * 4}deg) translateY(${Math.sin(u * 1.4 + i * 1.7) * 8}px) scale(${lerp(.7, 1, p)})`;
    stNums[i].textContent = Math.max(1, Math.round(NUM[i] * E.outC(seg(u, h, h + .55))));
  });
  fx.uniforms.uRadial.value = out * .2;
}
function privacy(t, S) { // data stays on the phone
  const u = t - S;
  camera.position.set(0, 0, 0); camera.up.set(0, 1, 0); camera.lookAt(new V3(0, .05, -10)); camera.updateMatrixWorld();
  showPlanet(new V3(-30, -440, -420), 18, -15.5, t, .7);
  const out = E.inC(seg(u, 3.2, 4));
  privEl.style.opacity = 1 - out; privEl.style.transform = `scale(${1 + out * .8})`; privEl.style.filter = `blur(${out * 12}px)`;
  pop(shieldEl, u, 0, .5); checkEl.style.strokeDashoffset = 80 * (1 - E.outC(seg(u, .2, .55)));
  const glow = [0, .25, .5].reduce((a, h) => a + (u >= HIT0 + h ? Math.exp(-(u - HIT0 - h) * 8) : 0), 0);
  shieldEl.style.filter = `drop-shadow(0 0 ${28 + glow * 30}px rgba(74,222,128,${.55 + glow * .3}))` + (out ? ` blur(${out * 6}px)` : '');
  shockAt(0, new V3(0, .95, -9), t, S, .9, 3.6, 0x4ade80);
  pop(pvT, u, .2);
  chips.forEach((c, i) => pop(c, u, HIT0 + i * .25, 1.3));
  fx.uniforms.uFlash.value = .2 * Math.exp(-u * 8) + (u > 3.75 ? .4 * E.inQ(seg(u, 3.75, 4)) : 0);
  fx.uniforms.uRadial.value = out * .3;
}

// ---------- frame ----------
function reset() {
  phones.forEach(p => p.hide()); planet.visible = atmo.visible = sun.visible = sunHalo.visible = false; Object.values(cards).forEach(c => c.g.visible = false); logo.visible = false; burst.visible = false;
  shocks.forEach(s => s.m.visible = false); spark.visible = false;
  for (const e of energy) e.u.uA.value = 0; orbitU.uA.value = 0;
  const u = fx.uniforms; u.uRadial.value = 0; u.uDir.value.set(0, 0); u.uGlitch.value = 0; u.uCA.value = .0015; u.uFade.value = 0; u.uFlash.value = 0;
  bloom.strength = .85;
  capEl.style.opacity = 0; wordEl.style.opacity = 0; sloganEl.style.opacity = 0; subEl.style.opacity = 0; flareEl.style.opacity = 0; sweepEl.style.opacity = 0; statsEl.style.opacity = 0; privEl.style.opacity = 0; plEl.style.opacity = 0; lwEl.style.opacity = 0; moreW.style.opacity = 0; rcEl.style.opacity = 0; cards.w4.u.uHi.value = 0; cards.w4.u.uSweep.value = -1;
}
let SCENES = [[0, 8, opening], [8, 14, plugScene], [14, 18, home], [18, 24, lockWidget], [24, 28, info], [28, 32, widget4], [32, 34, more],
  [34, 40, detail], [40, 44, cardsScene], [44, 48, pattern], [48, 52, curve], [52, 56, charge], [56, 60, ratio], [60, 64, apps], [64, 68, stats], [68, 72, privacy], [72, 76, recap], [76, 86.1, finale]];

let ACCENTS = [11.7, 21.5]; // single extra hits: "your phone doesn't show this", "easy on the battery"

let FIRST = 8; // the first scene with DAN-DAN-DAN hits
if (CUT === '40') {
  ({ SCENES, ACCENTS, FIRST } = SHORT.build({ THREE, V3, W, H, HIT0, ACC, E, TXT, clamp, seg, lerp, shake, scene, camera, phones, Phone, Card, cards, logo, setReveal, pulsePointAt, spark, pulseLayers, pulseMat,
    ringMat, ringMesh, beacon, logoGlow, energy, orbitU, shockAt, burst, burstU, bloom, fx, wordEl, sloganEl, caption, bottomText, sweep, flare, orbit, front, pop, showPlanet, travelAt,
    plugScene, privacy, finale, loadBitmap }));
}

async function update(t) {
  reset();
  const s = SCENES.find(([a, b]) => t >= a && t < b) || SCENES[SCENES.length - 1]; s[2](t, s[0]);
  // punch-in on each DAN of a feature (and the logo), and on the single accents
  if (s[0] >= FIRST) { const u = t - s[0]; let p = s[2] === more || s[2].quiet ? 0 : [0, .25, .5].reduce((acc, h) => acc + (u >= HIT0 + h ? Math.exp(-(u - HIT0 - h) * 16) * (h === .5 ? 1.3 : .8) : 0), 0);
    for (const a of ACCENTS) if (t >= a) p += Math.exp(-(t - a) * 14) * 1.2;
    camera.fov = 35 - p * .9; camera.updateProjectionMatrix(); fx.uniforms.uCA.value += p * .0035; } else if (camera.fov !== 35) { camera.fov = 35; camera.updateProjectionMatrix(); }
  camera.updateMatrixWorld();
  // space layer follows the camera
  space.position.copy(camera.position);
  const tr = travelAt(t), sp = speedAt(t);
  starUniforms.uTravel.value = tr; starUniforms.uTime.value = t; starUniforms.uStreak.value = sp * .07; starUniforms.uWarp.value = clamp((Math.abs(sp) - 30) / 220);
  dustUniforms.uOff.value.set(camera.position.x, camera.position.y, camera.position.z - tr * .35); dustUniforms.uTime.value = t;
  for (const n of nebulae) { const d = n.userData; const z = ((d.z + tr + STAR_DEPTH - 100) % STAR_DEPTH + STAR_DEPTH) % STAR_DEPTH - (STAR_DEPTH - 100);
    n.position.set(d.x, d.y, z); n.scale.setScalar(d.sc); n.material.opacity = d.op * clamp((-z - 60) / 300) * clamp((STAR_DEPTH - 100 + z) / 600); }
  fx.uniforms.uSeed.value = (Math.round(t * 60) % 97) / 97;
  // screen images
  const loads = [];
  for (const p of phones) if (p.g.visible && p.src && p.src !== p.url) loads.push(loadBitmap(p.src).then(b => { const o = p.tex.image; if (o && (o.width !== b.width || o.height !== b.height)) p.tex.dispose(); p.tex.image = b; p.tex.needsUpdate = true; p.url = p.src; }));
  for (const c of Object.values(cards)) if (c.g.visible && c.src && c.src !== c.url) loads.push(loadBitmap(c.src).then(b => { c.tex.image = b; c.tex.needsUpdate = true; c.url = c.src; }));
  await Promise.all(loads);
  // prefetch the next frames
  for (const p of phones) if (p.src && p.src.match(/\/(\d{4})\.jpg$/)) { const n = +RegExp.$1; for (let k = 1; k <= 3; k++) loadBitmap(p.src.replace(/\d{4}\.jpg$/, String(Math.min(n + k, 360)).padStart(4, '0') + '.jpg')).catch(() => {}); }
}
window.renderAt = async t => { await update(t); composer.render(); await new Promise(r => requestAnimationFrame(r)); return true; };
window.ready = Promise.all([document.fonts.ready, ...Object.values(cards).map(c => loadBitmap(c.url))]).then(() => true);
