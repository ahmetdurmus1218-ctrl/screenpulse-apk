// ScreenPulse home-screen showcase: a procedurally built 3D phone on a dark stage with a
// subtle blue acoustic wave field and drifting particles. Driven from Android through
// window.Showcase (data, scroll progress 0..1, device tilt, pause). Bundled into one
// offline HTML file — no network access.
import * as THREE from 'three';
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';

const state = {
  data: {
    brand: 'vivo', model: 'Y36', family: 'VIVO',
    screenOnMs: 40 * 60000, screenOffMs: 50 * 60000,
  },
  scroll: 0,          // 0 = showcase fully on screen, 1 = scrolled away
  tiltX: 0, tiltY: 0, // degrees, from the real phone's gravity sensor
  paused: false,
  introStart: null,   // performance.now() when the intro turn began
  playing: false,     // intro waits for play(): the page is loaded early, before it's on screen
  skipIntro: false,
  // In the card the view covers only the phone's part of the card (the app draws the
  // stage and the texts around it): {cw, ch, ox} = card size and the part's x offset.
  cardPart: null,
};

// Product-detail view (like the Ciao Energy / Blazing Energy product page): the WebView is
// moved full screen by the app, the phone leaves the card's frame where it was, grows and
// turns into a big detail pose while the stage expands to the whole screen. See
// ShowcaseDetail.kt for the app side.
const DETAIL_OPEN_MS = 720, DETAIL_CLOSE_MS = 800, ITEM_TURN_MS = 620;
// CSS-style cubic-bezier easing (x1, y1, x2, y2), solved for y at time x.
function cubicBezier(x1, y1, x2, y2) {
  const bx = (t) => 3 * x1 * t * (1 - t) * (1 - t) + 3 * x2 * t * t * (1 - t) + t * t * t;
  const by = (t) => 3 * y1 * t * (1 - t) * (1 - t) + 3 * y2 * t * t * (1 - t) + t * t * t;
  return (x) => {
    if (x <= 0) return 0;
    if (x >= 1) return 1;
    let lo = 0, hi = 1, t = x;
    for (let i = 0; i < 22; i++) { t = (lo + hi) / 2; if (bx(t) < x) lo = t; else hi = t; }
    return by(t);
  };
}
// Material's "emphasized": a quick start that settles long and softly (no slow wind-up,
// no slam at the end), for flying in and back; "standard" for the turns.
const easeFly = cubicBezier(0.2, 0, 0, 1);
const easeSwing = cubicBezier(0.4, 0, 0.2, 1);
const detail = {
  on: false, waiting: false, closing: false, start: 0, k: 0,
  rect: { x: 0, y: 0, w: 1, h: 1 }, vw: 1, vh: 1,
  items: [], item: 0, turnStart: 0, swapped: true, pose: null, poseFrom: null, poseTo: null,
  cardPose: null, frameSent: false,
};
// Where the phone turns for each detail item: rx/ry its rotation, dy/dz a shift.
const ITEM_POSE = [
  { rx: 0.04, ry: -0.2, dy: 0, dz: 0 },              // screen: the front, its ring
  { rx: 0.06, ry: Math.PI - 0.32, dy: 0, dz: 0 },     // battery: the back, a battery on the glass
  { rx: -1.22, ry: 0.34, dy: 0.5, dz: 0.3 },          // cycles: the bottom edge, its charging port
  { rx: 0.04, ry: 0.16, dy: 0, dz: 0 },               // apps: the front again, the app list
];
const poseCopy = (q) => ({ rx: q.rx, ry: q.ry, dy: q.dy, dz: q.dz });
function startTurn(k) {
  detail.poseFrom = poseCopy(detail.pose || ITEM_POSE[0]);
  detail.poseTo = poseCopy(ITEM_POSE[k] || ITEM_POSE[0]);
  detail.turnStart = performance.now();
}
const canvas = document.getElementById('c');
let renderer;
try {
  renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: 'low-power' });
} catch (e) {
  window.AndroidShowcase?.onWebGlFailed?.();
  throw e;
}
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 3));
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.05;

const scene = new THREE.Scene();
const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
scene.environmentIntensity = 0.55;

const camera = new THREE.PerspectiveCamera(30, 1, 0.1, 50);
camera.position.set(0, 0, 5.3);

// Lights: neutral key from the front-right, cool blue rim from behind (the "environment
// blue" the product catches), very low fill.
const key = new THREE.DirectionalLight(0xffffff, 1.6);
key.position.set(2.5, 2.5, 4);
scene.add(key);
const rim = new THREE.DirectionalLight(0x5b8cff, 2.4);
rim.position.set(-3, 1.5, -3);
scene.add(rim);
scene.add(new THREE.AmbientLight(0x1a2650, 0.6));

// ---------------------------------------------------------------- phone
// On a tablet the app loads the page as index.html#tablet: the same scene with a tablet
// (wider, thinner, smaller corners, the front camera in the bezel, a small camera on the back).
const TABLET = /(^|[#&])tablet($|&)/.test(location.hash);
const W = TABLET ? 1.0 : 0.76, H = TABLET ? 1.5 : 1.6, R = TABLET ? 0.075 : 0.11;
const D = TABLET ? 0.05 : 0.07, BEVEL = TABLET ? 0.014 : 0.018;

function roundedRectShape(w, h, r) {
  const s = new THREE.Shape();
  const x = -w / 2, y = -h / 2;
  s.moveTo(x + r, y);
  s.lineTo(x + w - r, y);
  s.quadraticCurveTo(x + w, y, x + w, y + r);
  s.lineTo(x + w, y + h - r);
  s.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  s.lineTo(x + r, y + h);
  s.quadraticCurveTo(x, y + h, x, y + h - r);
  s.lineTo(x, y + r);
  s.quadraticCurveTo(x, y, x + r, y);
  return s;
}

const phone = new THREE.Group();
scene.add(phone);

const bodyGeo = new THREE.ExtrudeGeometry(roundedRectShape(W - BEVEL * 2, H - BEVEL * 2, R - BEVEL), {
  depth: D, bevelEnabled: true, bevelThickness: BEVEL, bevelSize: BEVEL, bevelSegments: 5, curveSegments: 24,
});
bodyGeo.translate(0, 0, -D / 2);
const frameMat = new THREE.MeshPhysicalMaterial({
  color: 0x2a3348, metalness: 0.85, roughness: 0.28, clearcoat: 0.6, clearcoatRoughness: 0.2,
});
phone.add(new THREE.Mesh(bodyGeo, frameMat));

// Body finishes. The dark graphite one suits the dark stage; on the light stage a dark
// slab looked out of place, so lighter metals (optionally with a light screen) exist too.
const FINISHES = {
  graphite: { frame: 0x2a3348, metalness: 0.85, roughness: 0.28, lightScreen: false, back: 0x323c55, lightBack: false },
  silver:   { frame: 0xc9cfd9, metalness: 1.0,  roughness: 0.22, lightScreen: false, back: 0xd6dbe3, lightBack: true },
  white:    { frame: 0xe7eaf0, metalness: 0.55, roughness: 0.3,  lightScreen: true,  back: 0xffffff, lightBack: true },
  titanium: { frame: 0xa39e94, metalness: 1.0,  roughness: 0.3,  lightScreen: true,  back: 0xbab4aa, lightBack: true },
};
let lightScreen = false;
let lightBack = false; // a light back glass: dark texts drawn on it
function applyFinish(name) {
  const f = FINISHES[name] || FINISHES.graphite;
  frameMat.color.set(f.frame);
  frameMat.metalness = f.metalness;
  frameMat.roughness = f.roughness;
  lightScreen = f.lightScreen;
  // The dark glass layer reads as a grey veil over a light screen; keep only reflections.
  glass.material.opacity = lightScreen ? 0.05 : 0.22;
  // The back glass is the body's colour too (a white phone was dark from behind).
  backPanel.material.color.set(f.back);
  if (lightBack !== f.lightBack) {
    lightBack = f.lightBack;
    buildBack(state.data.family);
    drawBackBattery(lastBackItem);
  }
}

const FRONT_Z = D / 2 + BEVEL + 0.0015;
const BACK_Z = -(D / 2 + BEVEL + 0.0015);

// Screen: a canvas texture with the app's own "since last charge" ring.
const BEZEL = TABLET ? 0.1 : 0.06; // both sides together
const SCR_W = W - BEZEL, SCR_H = H - BEZEL;
// Drawn in 640-wide units; the main screen's canvas has twice the pixels so its texts stay
// sharp on the small, tilted phone in the card.
const SCR_UNITS = 640, SCR_SCALE = 2;
const MAX_ANISO = renderer.capabilities.getMaxAnisotropy();
const screenCanvas = document.createElement('canvas');
screenCanvas.width = SCR_UNITS * SCR_SCALE;
screenCanvas.height = Math.round(SCR_UNITS * SCR_H / SCR_W) * SCR_SCALE;
const screenTex = new THREE.CanvasTexture(screenCanvas);
screenTex.colorSpace = THREE.SRGBColorSpace;
screenTex.anisotropy = MAX_ANISO;
const screenGeo = new THREE.ShapeGeometry(roundedRectShape(SCR_W, SCR_H, R - 0.03), 24);
remapUV(screenGeo, SCR_W, SCR_H);
const screen = new THREE.Mesh(screenGeo, new THREE.MeshBasicMaterial({ map: screenTex, toneMapped: false }));
screen.position.z = FRONT_Z;
phone.add(screen);
// Glass over the screen: catches environment reflections and the moving highlight.
const glass = new THREE.Mesh(
  new THREE.ShapeGeometry(roundedRectShape(W - 0.02, H - 0.02, R - 0.01), 24),
  new THREE.MeshPhysicalMaterial({
    color: 0x000000, metalness: 0, roughness: 0.04, transparent: true, opacity: 0.12,
    clearcoat: 1, clearcoatRoughness: 0.02, envMapIntensity: 1.4,
  })
);
glass.position.z = FRONT_Z + 0.002;
phone.add(glass);
// A tablet's front camera sits in the bezel (a phone's is a punch hole in the screen: frontCamera()).
if (TABLET) {
  const cam = new THREE.Mesh(new THREE.CircleGeometry(0.009, 24), new THREE.MeshBasicMaterial({ color: 0x05070c }));
  cam.position.set(0, H / 2 - BEZEL / 4, FRONT_Z + 0.001);
  phone.add(cam);
}

function remapUV(geo, w, h) {
  const pos = geo.attributes.position, uv = geo.attributes.uv;
  for (let i = 0; i < pos.count; i++) {
    uv.setXY(i, pos.getX(i) / w + 0.5, pos.getY(i) / h + 0.5);
  }
  uv.needsUpdate = true;
}

// Bottom edge: USB-C port and speaker holes (shown in the detail view's "cycles" item),
// with an amber glow that lights up there.
const portMat = new THREE.MeshStandardMaterial({ color: 0x07090e, metalness: 0.3, roughness: 0.6 });
{
  const port = new THREE.Mesh(new THREE.CapsuleGeometry(0.011, 0.07, 4, 16), portMat);
  port.rotation.z = Math.PI / 2;
  port.position.set(0, -H / 2 + 0.0105, 0);
  phone.add(port);
  for (let i = 0; i < 5; i++) {
    for (const side of [-1, 1]) {
      const hole = new THREE.Mesh(new THREE.SphereGeometry(0.0065, 12, 8), portMat);
      hole.position.set(side * (0.17 + i * 0.03), -H / 2 + 0.006, 0);
      phone.add(hole);
    }
  }
}
function glowTexture(rgb) {
  const c = document.createElement('canvas'); c.width = c.height = 128;
  const g = c.getContext('2d');
  const gr = g.createRadialGradient(64, 64, 0, 64, 64, 64);
  gr.addColorStop(0, `rgba(${rgb},1)`); gr.addColorStop(0.35, `rgba(${rgb},0.45)`); gr.addColorStop(1, `rgba(${rgb},0)`);
  g.fillStyle = gr; g.fillRect(0, 0, 128, 128);
  const tex = new THREE.CanvasTexture(c); tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}
const portGlow = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTexture('255,181,71'), transparent: true, opacity: 0, depthWrite: false, blending: THREE.AdditiveBlending }));
portGlow.position.set(0, -H / 2 - 0.03, 0);
portGlow.scale.set(0.42, 0.42, 1);
phone.add(portGlow);
const portLight = new THREE.PointLight(0xffb547, 0, 1.2, 2);
portLight.position.set(0, -H / 2 - 0.12, 0.08);
phone.add(portLight);

// A battery drawn on the back glass (the detail view's "battery" item).
const backCanvas = document.createElement('canvas');
backCanvas.width = 420; backCanvas.height = 700;
const backTex = new THREE.CanvasTexture(backCanvas);
backTex.colorSpace = THREE.SRGBColorSpace;
const backBattery = new THREE.Mesh(
  new THREE.PlaneGeometry(0.396, 0.66),
  new THREE.MeshBasicMaterial({ map: backTex, transparent: true, opacity: 0, depthWrite: false, toneMapped: false })
);
backBattery.rotation.y = Math.PI;
backBattery.position.set(0, -0.2, -(D / 2 + BEVEL + 0.006)); // between the camera and the wordmark
phone.add(backBattery);
let lastBackItem = null;
function drawBackBattery(it) {
  lastBackItem = it || null;
  const g = backCanvas.getContext('2d'), w = backCanvas.width, h = backCanvas.height;
  g.clearRect(0, 0, w, h);
  if (!it) { backTex.needsUpdate = true; return; }
  const col = it.color || '#37d98b', f = Math.max(0.03, Math.min(1, it.frac || 0));
  const line = lightBack ? 'rgba(40,50,72,0.5)' : 'rgba(220,228,245,0.7)';
  // Battery on top, the value and two lines below it, all inside the canvas.
  const bx = w * 0.29, by = 46, bw = w * 0.42, bh = h * 0.5, r = 30;
  const rr = (x, y, ww, hh, rad) => { g.beginPath(); g.roundRect ? g.roundRect(x, y, ww, hh, rad) : g.rect(x, y, ww, hh); };
  // cap and body outline
  g.fillStyle = line; rr(w / 2 - bw * 0.18, by - 26, bw * 0.36, 30, 10); g.fill();
  g.lineWidth = 10; g.strokeStyle = line; rr(bx, by, bw, bh, r); g.stroke();
  // fill, glowing
  const inner = 20, fh = (bh - inner * 2) * f;
  g.save(); g.shadowColor = col; g.shadowBlur = 40;
  const gr = g.createLinearGradient(0, by + bh, 0, by + bh - fh);
  gr.addColorStop(0, col); gr.addColorStop(1, col + 'cc');
  g.fillStyle = gr; rr(bx + inner, by + bh - inner - fh, bw - inner * 2, fh, 16); g.fill(); g.restore();
  // value and lines
  g.textAlign = 'center'; g.textBaseline = 'alphabetic';
  g.fillStyle = lightBack ? '#0e1220' : '#f1f4fa';
  fitFont(g, it.value || '', 800, 92, w * 0.86); g.fillText(it.value || '', w / 2, by + bh + 104);
  (it.lines || []).slice(0, 2).forEach((text, i) => {
    g.fillStyle = lightBack ? (i === 0 ? 'rgba(14,18,32,0.85)' : 'rgba(78,86,104,0.9)')
      : (i === 0 ? 'rgba(241,244,250,0.85)' : 'rgba(170,179,200,0.85)');
    fitFont(g, text, 600, 34, w * 0.9); g.fillText(text, w / 2, by + bh + 164 + i * 48);
  });
  backTex.needsUpdate = true;
}

// Back: frosted glass panel + brand-family camera layout.
const backPanel = new THREE.Mesh(
  new THREE.ShapeGeometry(roundedRectShape(W - 0.02, H - 0.02, R - 0.01), 24),
  new THREE.MeshPhysicalMaterial({ color: 0x323c55, metalness: 0.2, roughness: 0.38, clearcoat: 1, clearcoatRoughness: 0.12 })
);
backPanel.position.z = BACK_Z;
backPanel.rotation.y = Math.PI;
phone.add(backPanel);

const backGroup = new THREE.Group();
backGroup.position.z = BACK_Z;
backGroup.rotation.y = Math.PI; // local +x now points to the viewer's right when seen from behind
phone.add(backGroup);

const islandMat = new THREE.MeshPhysicalMaterial({ color: 0x151b2a, metalness: 0.5, roughness: 0.25, clearcoat: 1 });
const rimMat = new THREE.MeshStandardMaterial({ color: 0xd9dee8, metalness: 1, roughness: 0.16 });
const ringMat = new THREE.MeshStandardMaterial({ color: 0x8a96b5, metalness: 1, roughness: 0.22 });
const lensMat = new THREE.MeshPhysicalMaterial({ color: 0x05070c, metalness: 0.2, roughness: 0.05, clearcoat: 1 }); // no iridescence: slow shader compile on phones
const flashMat = new THREE.MeshStandardMaterial({ color: 0xe9e4d0, emissive: 0x443f30, roughness: 0.6 });

function cylinder(r, h, mat, x, y, z = 0) {
  const m = new THREE.Mesh(new THREE.CylinderGeometry(r, r, h, 48), mat);
  m.rotation.x = Math.PI / 2;
  m.position.set(x, y, z + h / 2);
  return m;
}
function lens(x, y, r, z = 0) {
  const g = new THREE.Group();
  g.add(cylinder(r, 0.022, ringMat, x, y, z));
  g.add(cylinder(r * 0.8, 0.026, lensMat, x, y, z));
  return g;
}
// A small "ZEISS" mark on the island (camera brand on vivo's flagships).
function zeissMark(x, y, z) {
  const c = document.createElement('canvas');
  c.width = 256; c.height = 96;
  const g = c.getContext('2d');
  g.fillStyle = 'rgba(214,220,232,0.8)';
  g.font = '700 54px sans-serif';
  g.textAlign = 'center'; g.textBaseline = 'middle';
  g.fillText('ZEISS', 128, 50);
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  const m = new THREE.Mesh(new THREE.PlaneGeometry(0.075, 0.028), new THREE.MeshBasicMaterial({ map: tex, transparent: true }));
  m.position.set(x, y, z + 0.001);
  return m;
}
function roundedIsland(cx, cy, w, h, r) {
  const geo = new THREE.ExtrudeGeometry(roundedRectShape(w, h, r), {
    depth: 0.012, bevelEnabled: true, bevelThickness: 0.006, bevelSize: 0.006, bevelSegments: 3, curveSegments: 16,
  });
  const m = new THREE.Mesh(geo, islandMat);
  m.position.set(cx, cy, 0);
  return m;
}

// Coordinates: seen from the back, camera usually sits top-left → x < 0 here.
const TOP = H / 2;

// A tablet's camera, like the brand's current tablets (held upright, seen from the back).
// The model name picks a line where one brand has two looks (Galaxy Tab S / Tab A, Xiaomi
// Pad / Redmi Pad, OnePlus Pad / OPPO Pad).
function tabletBack(family, L) {
  const id = `${state.data.brand || ''} ${state.data.model || ''}`.toLowerCase();
  const x = L + 0.14, y = TOP - 0.14;
  switch (family) {
    case 'SAMSUNG':
      if (/\btab a|\ba\d|\bfe\b/.test(id)) {
        // Galaxy Tab A and Tab S FE: one lens in the corner, no flash.
        backGroup.add(lens(x - 0.02, y + 0.02, 0.038));
      } else {
        // Galaxy Tab S: two lenses one above the other, the flash beside them.
        backGroup.add(lens(L + 0.12, TOP - 0.12, 0.042));
        backGroup.add(lens(L + 0.12, TOP - 0.23, 0.036));
        backGroup.add(cylinder(0.014, 0.012, flashMat, L + 0.21, TOP - 0.12));
      }
      break;
    case 'HONOR':
      // Honor Pad / Huawei MatePad: a round island in the corner, one lens and the flash.
      backGroup.add(cylinder(0.095, 0.012, islandMat, x, y));
      backGroup.add(lens(x - 0.022, y + 0.022, 0.042, 0.012));
      backGroup.add(cylinder(0.013, 0.012, flashMat, x + 0.045, y - 0.045, 0.012));
      break;
    case 'XIAOMI':
      if (id.includes('redmi')) {
        // Redmi Pad: one lens in the corner.
        backGroup.add(lens(x - 0.02, y + 0.02, 0.04));
      } else {
        // Xiaomi Pad: a rounded square island, a big lens and the flash.
        backGroup.add(roundedIsland(x, y, 0.2, 0.2, 0.06));
        backGroup.add(lens(x - 0.02, y + 0.02, 0.05, 0.018));
        backGroup.add(cylinder(0.013, 0.012, flashMat, x + 0.055, y - 0.055, 0.018));
      }
      break;
    case 'OPPO':
      if (id.includes('oneplus')) {
        // OnePlus Pad: a large round island in the middle of the top.
        backGroup.add(cylinder(0.1, 0.014, islandMat, 0, TOP - 0.16));
        backGroup.add(lens(0, TOP - 0.16, 0.05, 0.014));
      } else {
        // OPPO / realme Pad: one lens in the corner.
        backGroup.add(lens(x - 0.02, y + 0.02, 0.04));
      }
      break;
    case 'VIVO':
      // vivo / iQOO Pad: a rounded island across the top middle, two lenses and the flash.
      backGroup.add(roundedIsland(0, TOP - 0.15, 0.34, 0.15, 0.06));
      backGroup.add(lens(-0.08, TOP - 0.15, 0.045, 0.018));
      backGroup.add(lens(0.04, TOP - 0.15, 0.038, 0.018));
      backGroup.add(cylinder(0.012, 0.012, flashMat, 0.11, TOP - 0.15, 0.018));
      break;
    case 'PIXEL':
      // Pixel Tablet: one lens in the middle of the top, nothing else.
      backGroup.add(lens(0, TOP - 0.1, 0.034));
      break;
    default:
      // Lenovo and the rest: one lens in the corner.
      backGroup.add(lens(x - 0.02, y + 0.02, 0.04));
  }
}
function buildBack(family) {
  backGroup.clear();
  const L = -W / 2;
  if (TABLET) tabletBack(family, L);
  else switch (family) {
    case 'VIVO': {
      // X200 / X300 style: a large round black island in the middle near the top with a
      // polished metal rim, the lenses around the ZEISS mark, the flash outside it.
      const c = [0, TOP - 0.36], ir = 0.235;
      backGroup.add(cylinder(ir + 0.012, 0.012, rimMat, c[0], c[1]));
      backGroup.add(cylinder(ir, 0.02, islandMat, c[0], c[1]));
      const d = 0.098;
      backGroup.add(lens(c[0] - d, c[1] + d, 0.062, 0.02));
      backGroup.add(lens(c[0] + d, c[1] + d, 0.062, 0.02));
      backGroup.add(lens(c[0] - d, c[1] - d, 0.062, 0.02));
      backGroup.add(lens(c[0] + d, c[1] - d, 0.042, 0.02)); // smaller fourth (periscope / sensor)
      backGroup.add(zeissMark(c[0], c[1], 0.024));
      backGroup.add(cylinder(0.018, 0.012, flashMat, W / 2 - 0.1, TOP - 0.12));
      backGroup.add(cylinder(0.018, 0.012, flashMat, W / 2 - 0.1, TOP - 0.17));
      break;
    }
    case 'SAMSUNG':
      for (let i = 0; i < 3; i++) backGroup.add(lens(L + 0.13, TOP - 0.15 - i * 0.13, 0.05));
      backGroup.add(cylinder(0.016, 0.02, flashMat, L + 0.24, TOP - 0.17));
      break;
    case 'XIAOMI':
      backGroup.add(roundedIsland(L + 0.2, TOP - 0.2, 0.3, 0.3, 0.08));
      backGroup.add(lens(L + 0.13, TOP - 0.13, 0.045));
      backGroup.add(lens(L + 0.27, TOP - 0.13, 0.045));
      backGroup.add(lens(L + 0.13, TOP - 0.27, 0.035));
      backGroup.add(cylinder(0.016, 0.02, flashMat, L + 0.27, TOP - 0.27));
      break;
    case 'OPPO':
      backGroup.add(roundedIsland(L + 0.17, TOP - 0.29, 0.22, 0.44, 0.08));
      backGroup.add(lens(L + 0.17, TOP - 0.16, 0.055));
      backGroup.add(lens(L + 0.17, TOP - 0.31, 0.045));
      backGroup.add(cylinder(0.016, 0.02, flashMat, L + 0.17, TOP - 0.43));
      break;
    case 'PIXEL':
      backGroup.add(roundedIsland(0, TOP - 0.31, W - 0.02, 0.17, 0.08));
      backGroup.add(lens(L + 0.16, TOP - 0.31, 0.05));
      backGroup.add(lens(L + 0.29, TOP - 0.31, 0.05));
      backGroup.add(cylinder(0.016, 0.02, flashMat, W / 2 - 0.16, TOP - 0.31, 0.015));
      break;
    case 'HONOR': {
      const c = [0, TOP - 0.3];
      backGroup.add(cylinder(0.19, 0.016, islandMat, c[0], c[1]));
      backGroup.add(lens(c[0] - 0.075, c[1] + 0.05, 0.05));
      backGroup.add(lens(c[0] + 0.075, c[1] + 0.05, 0.05));
      backGroup.add(lens(c[0], c[1] - 0.08, 0.045));
      break;
    }
    default:
      backGroup.add(roundedIsland(L + 0.17, TOP - 0.25, 0.24, 0.38, 0.08));
      backGroup.add(lens(L + 0.17, TOP - 0.15, 0.055));
      backGroup.add(lens(L + 0.17, TOP - 0.31, 0.045));
  }
  // Brand wordmark in plain type near the bottom of the back.
  const c = document.createElement('canvas');
  c.width = 512; c.height = 128;
  const g = c.getContext('2d');
  g.fillStyle = lightBack ? 'rgba(60,70,92,0.55)' : 'rgba(170,179,200,0.55)';
  g.font = '600 64px sans-serif';
  g.textAlign = 'center'; g.textBaseline = 'middle';
  g.fillText((state.data.brand || '').toLowerCase(), 256, 64);
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  const label = new THREE.Mesh(new THREE.PlaneGeometry(0.4, 0.1), new THREE.MeshBasicMaterial({ map: tex, transparent: true }));
  label.position.set(0, -H / 2 + 0.22, 0.002);
  backGroup.add(label);
}

// Screen content: the ring (screen on vs off, with the sun at the end of "on").
// Texts on the phone's screen, in the app's language (sent by the app in setData).
const labels = { tap: '', screenOn: 'Ekran açık', on: 'Açık {t}', off: 'Kapalı {t}', hm: '{h}sa {m}dk', m: '{m}dk' };
function fmt(ms) {
  const m = Math.floor(ms / 60000);
  return m >= 60
    ? labels.hm.replace('{h}', Math.floor(m / 60)).replace('{m}', m % 60)
    : labels.m.replace('{m}', m);
}
// "3sa 25dk" as its hours and its minutes ("3時間25分" has no space, "3 godz. 25 min" several).
function timeRows(text) {
  const m = /^(.*\P{Nd})(\p{Nd}+\P{Nd}*)$/u.exec(text);
  return m && /\p{Nd}/u.test(m[1]) ? [m[1].trim(), m[2].trim()] : [text];
}
// Largest font (from sizePx down) at which text fits in maxW.
function fitFont(g, text, weight, sizePx, maxW) {
  let px = Math.round(sizePx);
  g.font = `${weight} ${px}px sans-serif`;
  while (px > 8 && g.measureText(text).width > maxW) {
    px = Math.floor(px * 0.92);
    g.font = `${weight} ${px}px sans-serif`;
  }
}

// A screen canvas's context, scaled so drawing uses SCR_UNITS whatever its pixel size.
// A phone's front camera, a punch hole near the top of the screen (a tablet's is in the bezel).
function frontCamera(g, w) {
  if (TABLET) return;
  g.fillStyle = '#000'; g.beginPath(); g.arc(w / 2, 46, 15, 0, Math.PI * 2); g.fill();
}
function screenContext(c) {
  const g = c.getContext('2d'), k = c.width / SCR_UNITS;
  g.setTransform(k, 0, 0, k, 0, 0);
  return [g, SCR_UNITS, c.height / k];
}

function drawScreen() {
  const [g, w, h] = screenContext(screenCanvas);
  const L = lightScreen;
  const bg = g.createLinearGradient(0, 0, w, h);
  if (L) { bg.addColorStop(0, '#f4f7ff'); bg.addColorStop(1, '#e1e8f7'); }
  else { bg.addColorStop(0, '#16224a'); bg.addColorStop(1, '#0a1024'); }
  g.fillStyle = bg; g.fillRect(0, 0, w, h);
  // front camera
  frontCamera(g, w);

  const on = state.data.screenOnMs, off = state.data.screenOffMs;
  const frac = on + off > 0 ? on / (on + off) : 0;
  const cx = w / 2, cy = h * 0.42, r = w * 0.375, sw = w * 0.06;
  const start = -Math.PI / 2, end = start + frac * Math.PI * 2;
  g.lineWidth = sw; g.lineCap = 'butt';
  g.strokeStyle = L ? '#dde4f3' : '#1c2742'; g.beginPath(); g.arc(cx, cy, r, 0, Math.PI * 2); g.stroke();
  g.strokeStyle = L ? 'rgba(91,140,255,0.28)' : 'rgba(169,188,255,0.55)'; g.beginPath(); g.arc(cx, cy, r, end, start + Math.PI * 2); g.stroke();
  if (frac > 0) {
    let stroke = '#5b8cff';
    if (g.createConicGradient) {
      const cg = g.createConicGradient(start, cx, cy);
      cg.addColorStop(0, '#5b8cff'); cg.addColorStop(Math.max(frac, 0.001), '#3ce3d3');
      stroke = cg;
    }
    g.strokeStyle = stroke; g.beginPath(); g.arc(cx, cy, r, start, end); g.stroke();
  }
  // sun
  const sx = cx + r * Math.cos(end), sy = cy + r * Math.sin(end);
  g.fillStyle = 'rgba(255,213,79,0.22)'; g.beginPath(); g.arc(sx, sy, sw * 0.95, 0, Math.PI * 2); g.fill();
  g.fillStyle = '#ffd54f'; g.beginPath(); g.arc(sx, sy, sw * 0.36, 0, Math.PI * 2); g.fill();
  g.strokeStyle = '#ffd54f'; g.lineWidth = 4; g.lineCap = 'round';
  for (let i = 0; i < 8; i++) {
    const a = i * Math.PI / 4;
    g.beginPath();
    g.moveTo(sx + Math.cos(a) * sw * 0.5, sy + Math.sin(a) * sw * 0.5);
    g.lineTo(sx + Math.cos(a) * sw * 0.72, sy + Math.sin(a) * sw * 0.72);
    g.stroke();
  }
  // centre text, hours over minutes: as big as the ring's round hole lets every language be
  g.textAlign = 'center'; g.textBaseline = 'alphabetic';
  const rtl = /[\u0590-\u06ff]/.test(labels.hm); // the number first, read from the right
  g.direction = rtl ? 'rtl' : 'ltr';
  const rows = timeRows(fmt(on)), hole = (r - sw / 2) * 0.88;
  let px = w * (rows.length > 1 ? 0.24 : 0.22), lab, base, labY;
  const inside = (half, y) => half * half + y * y <= hole * hole;
  for (; ; px *= 0.97) {
    lab = Math.max(w * 0.052, Math.min(w * 0.068, px * 0.34));
    // Placed by what the letters really take: some scripts reach higher and lower than others.
    g.font = `800 ${px}px sans-serif`;
    const box = rows.map((row) => g.measureText(row));
    g.font = `500 ${lab}px sans-serif`;
    const under = g.measureText(labels.screenOn);
    const up = (m) => m.actualBoundingBoxAscent, down = (m) => m.actualBoundingBoxDescent;
    const gap = px * 0.17, labGap = lab * 0.5;
    let y = -(box.reduce((sum, m) => sum + up(m) + down(m), 0) + gap * (rows.length - 1) + labGap + up(under) + down(under)) / 2;
    let fits = true;
    base = box.map((m, n) => {
      if (n) y += gap;
      fits &&= inside(m.width / 2, y) && inside(m.width / 2, y + up(m) + down(m));
      y += up(m) + down(m);
      return y - down(m);
    });
    labY = y + labGap + up(under);
    if ((fits && inside(under.width / 2, labY + down(under))) || px < w * 0.09) break;
  }
  g.fillStyle = L ? '#0e1220' : '#f1f4fa'; g.font = `800 ${px}px sans-serif`;
  rows.forEach((row, n) => g.fillText(row, cx, cy + base[n]));
  g.fillStyle = L ? '#5d6577' : '#aab3c8';
  fitFont(g, labels.screenOn, 500, lab, 2 * Math.sqrt(Math.max(1, hole * hole - labY * labY)));
  g.fillText(labels.screenOn, cx, cy + labY);
  // legend: one line each (side by side they ran off the screen)
  const a = labels.on.replace('{t}', fmt(on)), b = labels.off.replace('{t}', fmt(off));
  const dot = w * 0.022, maxW = w * 0.8 - dot * 2 - 10;
  [[a, '#5b8cff', cy + r + w * 0.17], [b, '#a9bcff', cy + r + w * 0.255]].forEach(([text, colour, ly]) => {
    fitFont(g, text, 500, w * 0.062, maxW);
    const total = dot * 2 + 10 + g.measureText(text).width;
    const x = cx - total / 2;
    g.textAlign = 'left';
    g.fillStyle = colour; g.beginPath(); g.arc(rtl ? x + total - dot : x + dot, ly - dot, dot, 0, Math.PI * 2); g.fill();
    g.fillStyle = L ? '#4e5668' : '#c9cfdc'; g.fillText(text, rtl ? x : x + dot * 2 + 10, ly);
  });
  screenTex.needsUpdate = true;
}

function drawWallpaper() {
  const [g, w, h] = screenContext(screenCanvas);
  const bg = g.createLinearGradient(0, 0, w * 0.4, h);
  if (lightScreen) { bg.addColorStop(0, '#e9efff'); bg.addColorStop(0.55, '#f4f7ff'); bg.addColorStop(1, '#dfe6f6'); }
  else { bg.addColorStop(0, '#1d2f6b'); bg.addColorStop(0.55, '#0e1838'); bg.addColorStop(1, '#070b18'); }
  g.fillStyle = bg; g.fillRect(0, 0, w, h);
  const glow = g.createRadialGradient(w * 0.7, h * 0.3, 0, w * 0.7, h * 0.3, w * 0.9);
  glow.addColorStop(0, 'rgba(91,140,255,0.35)'); glow.addColorStop(1, 'rgba(91,140,255,0)');
  g.fillStyle = glow; g.fillRect(0, 0, w, h);
  frontCamera(g, w);
  screenTex.needsUpdate = true;
}

// Detail-view screens (the ring one is drawScreen). it.kind: 'big' (one value with a
// gauge) or 'list' (top apps). Texts come localised from the app.
function screenBase(g, w, h, colour = '#5b8cff') {
  const L = lightScreen;
  const bg = g.createLinearGradient(0, 0, w, h);
  if (L) { bg.addColorStop(0, '#f4f7ff'); bg.addColorStop(1, '#e1e8f7'); }
  else { bg.addColorStop(0, '#16224a'); bg.addColorStop(1, '#0a1024'); }
  g.fillStyle = bg; g.fillRect(0, 0, w, h);
  const glow = g.createRadialGradient(w / 2, h * 0.42, 0, w / 2, h * 0.42, w * 0.85);
  glow.addColorStop(0, colour + (L ? '33' : '44')); glow.addColorStop(1, colour + '00');
  g.fillStyle = glow; g.fillRect(0, 0, w, h);
  frontCamera(g, w);
}
function drawItem(it, c) {
  const [g, w, h] = screenContext(c);
  const L = lightScreen;
  const main = L ? '#0e1220' : '#f1f4fa', dim = L ? '#5d6577' : '#aab3c8';
  screenBase(g, w, h, it.color);
  g.textAlign = 'center'; g.textBaseline = 'alphabetic';
  if (it.kind === 'big') {
    const cx = w / 2, cy = h * 0.42, r = w * 0.3, sw = w * 0.05;
    g.lineWidth = sw; g.lineCap = 'round';
    g.strokeStyle = L ? 'rgba(14,18,32,0.08)' : 'rgba(255,255,255,0.09)';
    g.beginPath(); g.arc(cx, cy, r, 0, Math.PI * 2); g.stroke();
    const f = Math.max(0.01, Math.min(1, it.frac || 0));
    g.strokeStyle = it.color; g.beginPath(); g.arc(cx, cy, r, -Math.PI / 2, -Math.PI / 2 + f * Math.PI * 2); g.stroke();
    const ex = cx + r * Math.cos(-Math.PI / 2 + f * Math.PI * 2), ey = cy + r * Math.sin(-Math.PI / 2 + f * Math.PI * 2);
    g.save(); g.shadowColor = it.color; g.shadowBlur = 28; g.fillStyle = it.color;
    g.beginPath(); g.arc(ex, ey, sw * 0.42, 0, Math.PI * 2); g.fill(); g.restore();
    const hole = (r - sw / 2) * 2 * 0.84;
    g.fillStyle = main; fitFont(g, it.value, 800, w * 0.15, hole); g.fillText(it.value, cx, cy + w * 0.04);
    g.fillStyle = dim; fitFont(g, it.caption || '', 500, w * 0.05, hole); g.fillText(it.caption || '', cx, cy + w * 0.11);
    (it.lines || []).forEach((line, i) => {
      g.fillStyle = i === 0 ? main : dim;
      fitFont(g, line, i === 0 ? 600 : 500, w * 0.048, w * 0.82);
      g.fillText(line, cx, cy + r + w * (0.16 + i * 0.075));
    });
  } else if (it.kind === 'list') {
    g.fillStyle = dim; fitFont(g, it.title || '', 700, w * 0.045, w * 0.8);
    g.fillText((it.title || '').toLocaleUpperCase(), w / 2, h * 0.16);
    const rows = it.rows || [], x0 = w * 0.12, bw = w * 0.76;
    rows.slice(0, 4).forEach((row, i) => {
      const y = h * 0.27 + i * h * 0.15;
      g.textAlign = 'left'; g.fillStyle = main; fitFont(g, row.name, 700, w * 0.058, bw * 0.6); g.fillText(row.name, x0, y);
      g.textAlign = 'right'; g.fillStyle = it.color; fitFont(g, row.time, 700, w * 0.052, bw * 0.38); g.fillText(row.time, x0 + bw, y);
      g.fillStyle = L ? 'rgba(14,18,32,0.08)' : 'rgba(255,255,255,0.08)';
      g.beginPath(); g.roundRect ? g.roundRect(x0, y + w * 0.03, bw, w * 0.022, w * 0.011) : g.rect(x0, y + w * 0.03, bw, w * 0.022); g.fill();
      g.fillStyle = it.color;
      const fw = Math.max(w * 0.022, bw * Math.max(0, Math.min(1, row.frac || 0)));
      g.beginPath(); g.roundRect ? g.roundRect(x0, y + w * 0.03, fw, w * 0.022, w * 0.011) : g.rect(x0, y + w * 0.03, fw, w * 0.022); g.fill();
    });
    g.textAlign = 'center';
  }
}
// The detail items' screens, drawn and uploaded when the view opens: drawing one and
// uploading it in the middle of a turn cost a dropped frame right there. The ring item
// uses the live screen texture.
const itemTex = [];
function prepareItems() {
  detail.items.forEach((it, k) => {
    const sc = it && it.screen;
    if (!sc || sc.kind === 'ring') { itemTex[k] = screenTex; return; }
    let t = itemTex[k];
    if (!t || t === screenTex) {
      const c = document.createElement('canvas');
      c.width = SCR_UNITS; c.height = screenCanvas.height / SCR_SCALE;
      t = new THREE.CanvasTexture(c);
      t.colorSpace = THREE.SRGBColorSpace;
      t.anisotropy = MAX_ANISO;
      itemTex[k] = t;
    }
    try { drawItem(sc, t.image); } catch (e) {} // a bad item mustn't stop the view opening
    t.needsUpdate = true;
    try { renderer.initTexture(t); } catch (e) {}
  });
}
function showItem(k) { screen.material.map = itemTex[k] || screenTex; }

// ---------------------------------------------------------------- stage
// Acoustic field: thin flowing lines low in the frame, brightest in the middle.
const WAVE_LINES = 7, WAVE_PTS = 120;
const waveGroup = new THREE.Group();
waveGroup.position.set(0, -1.05, -1.8);
waveGroup.rotation.x = -0.35;
scene.add(waveGroup);
const waves = [];
// RGBA vertex colours: the fade towards both ends is in alpha, so the same lines work
// additively on the dark stage and with normal blending on the light one.
for (let i = 0; i < WAVE_LINES; i++) {
  const geo = new THREE.BufferGeometry();
  const pos = new Float32Array(WAVE_PTS * 3);
  const col = new Float32Array(WAVE_PTS * 4);
  for (let j = 0; j < WAVE_PTS; j++) {
    const u = j / (WAVE_PTS - 1);
    col[j * 4 + 3] = Math.pow(Math.sin(Math.PI * u), 1.6) * (1 - i / WAVE_LINES) * 0.9;
  }
  geo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  geo.setAttribute('color', new THREE.BufferAttribute(col, 4));
  const line = new THREE.Line(geo, new THREE.LineBasicMaterial({
    vertexColors: true, transparent: true, opacity: 0.7, blending: THREE.AdditiveBlending, depthWrite: false,
  }));
  waveGroup.add(line);
  waves.push(line);
}
let waveOpacity = 0.7;
function setWaveColour(r, g, b, blending, opacity) {
  waveOpacity = opacity;
  waves.forEach((line) => {
    const col = line.geometry.attributes.color;
    for (let j = 0; j < WAVE_PTS; j++) col.setXYZ(j, r, g, b);
    col.needsUpdate = true;
    line.material.blending = blending;
    line.material.opacity = opacity;
    line.material.needsUpdate = true;
  });
}
setWaveColour(0.16, 0.3, 0.75, THREE.AdditiveBlending, 0.7);
function updateWaves(t, energy) {
  waves.forEach((line, i) => {
    const pos = line.geometry.attributes.position;
    for (let j = 0; j < WAVE_PTS; j++) {
      const u = j / (WAVE_PTS - 1);
      const x = (u - 0.5) * 7;
      const y = Math.sin(u * 7.5 + t * 0.35 + i * 0.35) * 0.18 * energy +
        Math.sin(u * 3.1 - t * 0.6) * 0.1 + i * 0.07;
      const z = Math.cos(u * 4 + t * 0.25 + i * 0.2) * 0.25 - i * 0.12;
      pos.setXYZ(j, x, y, z);
    }
    pos.needsUpdate = true;
  });
}

// Floating particles, very subtle.
const P = 90;
const pGeo = new THREE.BufferGeometry();
const pPos = new Float32Array(P * 3), pSeed = new Float32Array(P);
for (let i = 0; i < P; i++) {
  pPos[i * 3] = (Math.random() - 0.5) * 6;
  pPos[i * 3 + 1] = (Math.random() - 0.5) * 4;
  pPos[i * 3 + 2] = -Math.random() * 3 + 0.5;
  pSeed[i] = Math.random();
}
pGeo.setAttribute('position', new THREE.BufferAttribute(pPos, 3));
const pMat = new THREE.PointsMaterial({
  color: 0x9db8ff, size: 0.018, transparent: true, opacity: 0.55, depthWrite: false, blending: THREE.AdditiveBlending,
});
const particles = new THREE.Points(pGeo, pMat);
scene.add(particles);

// Light app theme: pale stage (CSS), deeper blue lines drawn normally, darker particles.
let lightTheme = false;
function applyTheme(light) {
  if (light === lightTheme) return;
  lightTheme = light;
  document.body.classList.toggle('light', light);
  if (light) {
    setWaveColour(0.18, 0.36, 0.95, THREE.NormalBlending, 0.55);
    pMat.color.set(0x5b8cff); pMat.blending = THREE.NormalBlending;
  } else {
    setWaveColour(0.16, 0.3, 0.75, THREE.AdditiveBlending, 0.7);
    pMat.color.set(0x9db8ff); pMat.blending = THREE.AdditiveBlending;
  }
  pMat.needsUpdate = true;
}

// ---------------------------------------------------------------- motion
// Short and small: the phone is (almost) in place from the first frame and just settles
// in; a long rise from far below read as the phone "arriving late". Keep in sync with
// INTRO_MS in DeviceShowcase.kt.
const INTRO_MS = 1400;
const ease = (x) => 1 - Math.pow(1 - x, 4);           // easeOutQuart (position)
const easeTurn = (x) => (x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2); // back stays in view, then turns
const lerp = (a, b, t) => a + (b - a) * t;
const DEG = Math.PI / 180;
// How much of the flight between card and detail view the stage takes to cover the card; out
// quicker than back, so the card's texts are gone before the detail view's come.
const coverK = () => (detail.closing || detail.parked ? 0.42 : 0.24);
const smooth = (x) => { const c = Math.max(0, Math.min(1, x)); return c * c * (3 - 2 * c); };
let smoothScroll = 0;
const clock = new THREE.Clock();

// Where the phone rests in the card and how big: as big as the room between the card's texts
// and its edge, and the "Tap for details" pill under it, allow. A tablet keeps its place.
function restingPlace() {
  const cp = state.cardPart;
  if (!cp || TABLET) return { x: 0.52, y: 0, s: 1 };
  const page = cp.cw - cp.ox;
  const from = cp.rtl ? 0 : Math.max(cp.tx, 14), to = cp.rtl && cp.tx > 0 ? Math.min(cp.tx, page - 14) : page;
  const fov = (cp.cw / cp.ch < 0.85 ? 34 : 30) * DEG, unit = cp.ch / (2 * Math.tan(fov / 2) * 5.3); // px
  const s = Math.max(1, Math.min((to - from - 20) / (W * 1.1 * unit), PHONE_HIGH * cp.ch / (H * 1.055 * unit)));
  // The camera looks at x = 0.15; turned, the phone shows a little right of its middle.
  const mid = cp.ox + (from + to) / 2 - cp.cw / 2;
  return { x: 0.15 + mid / unit - 0.06, y: 18 / unit, s };
}
const PHONE_HIGH = 0.775; // of the card

function frame() {
  requestAnimationFrame(frame);
  if (state.paused || holdFrames) return;
  const t = clock.getElapsedTime();
  smoothScroll = lerp(smoothScroll, state.scroll, 0.12);
  const p = smoothScroll;
  if (p > 0.995) return; // scrolled off screen: nothing to draw

  // Intro: front always facing the viewer — rises from lower and deeper while turning
  // from a steeper angle into the resting pose.
  let k = 1;
  if (!state.skipIntro) {
    if (state.playing && state.introStart === null) state.introStart = performance.now(); // seekIntro() preview
    k = state.introStart === null ? 0 : Math.min(1, (performance.now() - state.introStart) / INTRO_MS);
  }
  const ki = ease(k);
  const kr = easeTurn(k);

  const { x: baseX, y: baseY, s: size } = restingPlace();
  const pose = (o, ki, kr) => {
    o.position.x = lerp(0.6, baseX, ki) - p * 0.25;
    o.position.y = lerp(-0.1, baseY, ki) + Math.sin(t * 1.1) * 0.025 + p * 0.55;
    o.position.z = lerp(-0.3, 0, ki) - p * 1.1;
    o.rotation.y = lerp(-0.6, -0.32, kr) - p * 1.25 + state.tiltY * DEG + Math.sin(t * 0.5) * 0.03;
    o.rotation.x = lerp(0.12, 0.06, ki) + p * 0.25 + state.tiltX * DEG;
    o.rotation.z = lerp(0, 0.05, kr) + p * 0.12;
  };
  pose(phone, ki, kr);
  pose(settled, 1, 1);
  settled.scale.setScalar(size);

  // Camera breathes slightly and drifts with scroll, so it never feels like a turntable.
  camera.position.set(Math.sin(t * 0.2) * 0.05 + p * 0.3, Math.cos(t * 0.17) * 0.04 - p * 0.15, 5.3);
  const look = new THREE.Vector3(0.15 + p * 0.1, 0, 0);

  const dk = detailFrame(t);
  phone.scale.setScalar(lerp(size, 1, dk));
  if (dk > 0) {
    camera.position.lerp(new THREE.Vector3(0, 0, 5.3), dk);
    look.lerp(new THREE.Vector3(0, 0, 0), dk);
  }
  camera.lookAt(look);

  // In the card the app draws the stage (waves included) around the phone's part.
  // In the detail view this page's own stage covers the card, but not at once: near the card
  // it lets the app's card (texts, waves) through, so those come and go with the phone's flight
  // instead of all in one frame after it.
  const cover = detail.on && state.cardPart ? smooth(detail.k / coverK()) : 1;
  const showStage = !state.cardPart || (detail.on && cover > 0);
  waveGroup.visible = showStage; particles.visible = showStage;
  waves.forEach((line) => { line.material.opacity = waveOpacity * cover; });
  if (detail.on) stageEl.style.opacity = cover;
  updateWaves(t, 1 + p * 0.8 + dk * 0.6);
  waveGroup.position.y = -1.05 + p * 0.25;
  const pp = pGeo.attributes.position;
  for (let i = 0; i < P; i++) {
    let y = pp.getY(i) + 0.0012 * (0.4 + pSeed[i]);
    if (y > 2) y = -2;
    pp.setY(i, y);
  }
  pp.needsUpdate = true;
  pMat.opacity = ((lightTheme ? 0.3 : 0.4) + Math.sin(t * 0.8) * 0.1) * cover;
  rim.intensity = 2.2 + Math.sin(t * 0.6) * 0.3;

  renderer.render(scene, camera);
  placeTapHint(p);
  // Only once drawn at the card's size: the first frames are drawn at the size the view
  // had before the app placed it, which then showed shrunk inside the card for a moment.
  // And with the app's own data, so the phone and the hint under it come in together.
  if (state.playing && !firstFrameSent && dataSet && atCardSize()) {
    firstFrameSent = true;
    whenDrawn(() => {
      // The turn starts now: it ran behind the hidden view while the phone's graphics were still
      // busy with this frame, and the phone popped in halfway through it.
      const now = performance.now();
      if (!state.skipIntro && state.introStart !== null && now - state.introStart < INTRO_MS) state.introStart = now;
      window.AndroidShowcase?.onFirstFrame?.();
    });
  }
  if (detail.on && !detail.frameSent) {
    detail.frameSent = true;
    // The flight waits until this frame is really there and the app has taken its picture of the
    // phone off it: started before, it was partly over (or doubled) by then.
    whenDrawn(() => {
      if (!detail.on || detail.closing || detail.parked) return;
      detail.start = performance.now() + 45;
      window.AndroidShowcase?.onDetailFrame?.();
    }, true);
  }
  // Back in the card: told once that is drawn, as the app takes its picture of the phone then.
  if (detail.closedPending) {
    detail.closedPending = false;
    whenDrawn(() => { if (detail.parked) window.AndroidShowcase?.onDetailClosed?.(); }, true);
  }
  if (cardFramePending) {
    cardFramePending = false;
    window.AndroidShowcase?.onCardFrame?.();
  }
}
let cardFramePending = false;
// Calls back once the graphics side has really drawn what was sent to it so far: the first frame
// takes it a good while (it builds the shaders), long after render() has returned here.
// With [hold] nothing more is drawn until then: on a slow phone every further frame queued up
// behind it made the wait longer (the detail view took over 6 s to open on an emulator).
let holdFrames = false;
function whenDrawn(then, hold = false) {
  const cap = hold ? 1000 : 2000;
  const gl = renderer.getContext(), from = performance.now();
  let sync = null;
  try { sync = gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0); gl.flush(); } catch (e) {}
  if (!sync) { then(); return; }
  if (hold) holdFrames = true;
  const look = () => {
    const done = gl.isContextLost() || gl.getSyncParameter(sync, gl.SYNC_STATUS) === gl.SIGNALED;
    if (!done && performance.now() - from < cap) { setTimeout(look, 16); return; }
    gl.deleteSync(sync);
    if (hold) holdFrames = false;
    then();
  };
  setTimeout(look, 0);
}

// "Tap for details" under the phone in the card, so it's clear the phone opens something.
// A page element (sharp text), placed under the phone's bottom edge every frame: there from
// the first frame, where the phone will rest (waiting for the intro turn to end, it came
// ~1.5 s after the phone and read as something loading late).
const settled = new THREE.Object3D();
const cardCam = new THREE.PerspectiveCamera(34, 1, 0.1, 50);
const tapEl = document.getElementById('tap');
const tapText = tapEl.querySelector('span');
const phoneBottom = new THREE.Vector3();
function placeTapHint(p) {
  const show = !!state.cardPart && !!labels.tap;
  const alpha = show ? Math.max(0, 1 - p * 3) * (detail.on ? 1 - smooth(detail.k / (coverK() * 0.6)) : 1) : 0;
  tapEl.style.opacity = alpha.toFixed(3);
  if (alpha === 0) return;
  if (tapText.textContent !== labels.tap) tapText.textContent = labels.tap;
  phoneBottom.set(0, -H / 2, FRONT_Z);
  settled.updateMatrixWorld();
  settled.localToWorld(phoneBottom);
  // Beside the detail view it stays where it is in the card: the card's page and camera, at the
  // card's place on the full screen.
  const r = detail.on ? detail.rect : null, c0 = state.cardPart;
  const vw = r ? c0.cw - c0.ox : window.innerWidth, vh = r ? c0.ch : window.innerHeight;
  if (r) {
    cardCam.position.copy(camera.position); cardCam.quaternion.copy(camera.quaternion);
    cardCam.aspect = c0.cw / c0.ch; cardCam.fov = cardCam.aspect < 0.85 ? 34 : 30;
    cardCam.setViewOffset(c0.cw, c0.ch, c0.ox, 0, vw, vh);
    cardCam.updateProjectionMatrix(); cardCam.updateMatrixWorld();
  }
  phoneBottom.project(r ? cardCam : camera);
  // The card's texts (left of the phone; right of it in Arabic) end at (tx, ty) in the page:
  // where the pill would reach down beside them, it keeps to its side of them (and wraps if it
  // has to), so a long label, a big font or a long model name never runs into it.
  const cp = state.cardPart;
  const yAt = (th) => Math.min((1 - phoneBottom.y) / 2 * vh + 10, vh - th - 10);
  const clear = cp.tx > 0 && yAt(tapEl.offsetHeight) < cp.ty + 8;
  const minLeft = clear && !cp.rtl ? Math.min(cp.tx + 8, vw - 90) : 6;
  const maxRight = clear && cp.rtl ? Math.max(cp.tx - 8, 90) : vw - 6;
  const maxW = `${Math.round(maxRight - minLeft)}px`;
  if (tapEl.style.maxWidth !== maxW) tapEl.style.maxWidth = maxW;
  const hw = tapEl.offsetWidth / 2, th = tapEl.offsetHeight;
  const x = Math.min(Math.max((phoneBottom.x + 1) / 2 * vw, minLeft + hw), maxRight - hw);
  const y = yAt(th);
  tapEl.style.transform = `translate(${(x - hw + (r ? r.x + c0.ox : 0)).toFixed(1)}px, ${(y + (r ? r.y : 0)).toFixed(1)}px)`;
}
// The page has the size of the card's part the app gave (setCardPart).
function atCardSize() {
  const cp = state.cardPart;
  return !!cp && Math.abs(window.innerWidth - (cp.cw - cp.ox)) < 3 && Math.abs(window.innerHeight - cp.ch) < 3;
}

const NEAR = 0.1, FAR = 50;
const stageEl = document.getElementById('stage');
const easeOut = (x) => 1 - Math.pow(1 - x, 3);
// The card's framing, extended to the whole (now full-screen) view: at k = 0 the phone is
// drawn exactly where it was inside the card.
function frustumOfCard() {
  const r = detail.rect, aspect = r.w / r.h, fov = (aspect < 0.85 ? 34 : 30) * DEG;
  const top = NEAR * Math.tan(fov / 2), right = top * aspect;
  const fx = (px) => -right + ((px - r.x) / r.w) * 2 * right;
  const fy = (py) => top - ((py - r.y) / r.h) * 2 * top;
  return [fx(0), fx(detail.vw), fy(0), fy(detail.vh)];
}
function frustumOfDetail() {
  const a = detail.vw / detail.vh, top = NEAR * Math.tan((34 * DEG) / 2);
  return [-top * a, top * a, top, -top];
}
// Moves the phone, camera framing and stage between the card and the detail view; returns
// the eased amount (0 = card, 1 = detail).
function detailFrame(t) {
  if (detail.waiting && performance.now() - detail.askedAt > 450) beginDetail(); // never wait for ever
  if (!detail.on) return 0;
  const now = performance.now();
  let k;
  if (detail.closing) {
    k = 1 - Math.min(1, (now - detail.start) / DETAIL_CLOSE_MS);
    if (k <= 0) {
      // Back at the card's framing; stay parked there until the app shrinks the view.
      k = 0;
      if (!detail.parked) {
        detail.parked = true; detail.closing = false; detail.closedPending = true;
      }
    }
  } else if (detail.parked) {
    k = 0;
  } else {
    k = Math.max(0, Math.min(1, (now - detail.start) / DETAIL_OPEN_MS));
  }
  detail.k = k;
  // Closing eases in and out: the phone lingers a moment on the left, then glides back
  // into the card (liked better than a quick start).
  const e = detail.closing || detail.parked ? easeTurn(k) : easeFly(k);
  // Item turn: the same phone swings to another angle; its screen changes while it is
  // turned furthest, so the swap is hidden in the motion.
  const tk = Math.min(1, (now - detail.turnStart) / ITEM_TURN_MS);
  const pf = detail.poseFrom || ITEM_POSE[0], pt = detail.poseTo || ITEM_POSE[0], te = easeSwing(tk);
  const frontToFront = Math.abs(pf.ry) < 1.5 && Math.abs(pt.ry) < 1.5 && pf.rx > -0.5 && pt.rx > -0.5;
  detail.pose = {
    rx: lerp(pf.rx, pt.rx, te), dy: lerp(pf.dy, pt.dy, te), dz: lerp(pf.dz, pt.dz, te),
    // front to front: an extra swing hides the screen change
    ry: lerp(pf.ry, pt.ry, te) + (frontToFront ? Math.sin(Math.PI * tk) * 0.45 * Math.sign(pt.ry - pf.ry || 1) : 0),
  };
  if (!detail.swapped && tk > 0.45) { detail.swapped = true; showItem(detail.item); }
  // The back's battery and the charging port's glow show with their items.
  backBattery.material.opacity = lerp(backBattery.material.opacity, detail.item === 1 && !detail.closing ? 1 : 0, 0.08);
  const glowTo = detail.item === 2 && !detail.closing ? 1 : 0;
  portGlow.material.opacity = lerp(portGlow.material.opacity, glowTo * (0.75 + Math.sin(t * 3) * 0.2), 0.08);
  portLight.intensity = lerp(portLight.intensity, glowTo * 1.6, 0.08);
  const narrow = detail.vw / detail.vh < 0.8;
  const target = narrow ? { x: -0.16, y: -0.36, z: 0.25 } : { x: 0.3, y: -0.02, z: 0.6 };
  phone.position.x = lerp(phone.position.x, target.x, e);
  const pose = detail.pose || ITEM_POSE[0];
  phone.position.y = lerp(phone.position.y, target.y + pose.dy + Math.sin(t * 1.1) * 0.02, e);
  phone.position.z = lerp(phone.position.z, target.z + pose.dz, e);
  phone.rotation.x = lerp(phone.rotation.x, pose.rx, e);
  phone.rotation.y = lerp(phone.rotation.y, pose.ry + Math.sin(t * 0.5) * 0.025, e);
  phone.rotation.z = lerp(phone.rotation.z, 0, e);
  // A little lift on the way, so it travels through space instead of sliding.
  phone.position.z += Math.sin(Math.PI * e) * 0.35;
  const a = frustumOfCard(), b = frustumOfDetail();
  camera.projectionMatrix.makePerspective(lerp(a[0], b[0], e), lerp(a[1], b[1], e), lerp(a[2], b[2], e), lerp(a[3], b[3], e), NEAR, FAR);
  camera.projectionMatrixInverse.copy(camera.projectionMatrix).invert();
  // The stage grows from the card to the whole screen. On a wide (tablet) card the phone's
  // frame (rect) is only the card's right part; the stage starts from the whole card (sx, sw).
  const r = detail.rect, se = easeOut(Math.min(1, e * 1.15));
  const sx = r.sx ?? r.x, sw = r.sw ?? r.w;
  stageEl.style.left = lerp(sx, 0, se) + 'px';
  stageEl.style.top = lerp(r.y, 0, se) + 'px';
  stageEl.style.width = lerp(sw, detail.vw, se) + 'px';
  stageEl.style.height = lerp(r.h, detail.vh, se) + 'px';
  stageEl.style.borderRadius = lerp(28, 0, se) + 'px';
  const col = detail.items[detail.item]?.color;
  if (col) rim.color.lerp(new THREE.Color(col), 0.06);
  // Texts and controls arrive once the phone is nearly in place, and leave first.
  const ui = Math.max(0, Math.min(1, (e - 0.55) / 0.45));
  uiEl.style.opacity = ui;
  uiEl.style.transform = `translateY(${(1 - ui) * 14}px)`;
  uiEl.style.pointerEvents = ui > 0.9 && !detail.closing ? 'auto' : 'none';
  return e;
}

function beginDetail() {
  if (!detail.waiting) return;
  detail.vw = window.innerWidth; detail.vh = window.innerHeight;
  detail.waiting = false; detail.on = true; detail.frameSent = false; detail.closedPending = false; detail.start = Infinity; detail.k = 0;
  document.body.classList.add('detail');
  fitUi();
}
function endDetail() {
  detail.on = false; detail.parked = false; detail.closing = false; detail.k = 0;
  stageEl.removeAttribute('style');
  uiEl.style.opacity = 0; uiEl.style.pointerEvents = 'none';
  backBattery.material.opacity = 0; portGlow.material.opacity = 0; portLight.intensity = 0;
  showItem(-1);
  document.body.classList.remove('detail');
  rim.color.set(0x5b8cff);
  applyCardCamera();
  cardFramePending = true;
}

// ---------------------------------------------------------------- detail texts & controls
// Drawn in the page, over the scene, so they share the phone's layer and timing.
const uiEl = document.getElementById('ui');
function renderUi() {
  const it = detail.items[detail.item];
  if (!it) return;
  const copy = document.getElementById('copy');
  copy.classList.remove('in'); void copy.offsetWidth; copy.classList.add('in');
  renderTexts(it);
  fitUi();
}
function renderTexts(it) {
  document.getElementById('eyebrow').textContent = it.title;
  document.getElementById('eyebrow').style.color = it.color;
  document.getElementById('value').textContent = it.value;
  document.getElementById('text').textContent = it.text;
  document.querySelectorAll('#ctrls button').forEach((b, k) => {
    b.setAttribute('aria-pressed', k === detail.item ? 'true' : 'false');
    b.style.setProperty('--c', detail.items[k].color);
  });
  document.getElementById('more').style.setProperty('--c', it.color);
}
// Shrinks a text until it fits its box (some languages run much longer than others).
function fitEl(el, max, min, over) {
  let s = max;
  el.style.fontSize = s + 'px';
  while (s > min && over(el)) { s -= 0.5; el.style.fontSize = s + 'px'; }
}
const wide = el => el.scrollWidth > el.clientWidth + 1;
const tall = el => el.scrollHeight > el.clientHeight + 1;
// Fits the texts to the screen they're on: called again once the view is full size.
function fitUi() {
  const vw = window.innerWidth;
  fitEl(document.getElementById('value'), 44, 24, wide);
  fitEl(document.getElementById('text'), 14, 11.5, tall);
  // The item labels share the right edge with the phone: keep them off it.
  const labelW = Math.max(56, vw * 0.23);
  document.querySelectorAll('#ctrls span').forEach(sp => {
    sp.style.maxWidth = labelW + 'px';
    sp.style.whiteSpace = 'nowrap';
    fitEl(sp, 10, 8, wide);
    if (wide(sp)) sp.style.whiteSpace = 'normal'; // still too long: two lines
  });
  document.querySelectorAll('#bar button').forEach(b => fitEl(b, 12, 9, wide));
}
function buildUi(ui) {
  const ctrls = document.getElementById('ctrls');
  ctrls.innerHTML = '';
  detail.items.forEach((it, k) => {
    const b = document.createElement('button');
    b.innerHTML = '<span></span><i></i>';
    b.firstChild.textContent = it.title;
    b.onclick = () => { window.Showcase.selectItem(k); };
    ctrls.appendChild(b);
  });
  document.getElementById('close').textContent = '← ' + (ui.close || 'Close');
  document.getElementById('more').textContent = (ui.more || 'Analytics') + ' →';
  document.documentElement.style.setProperty('--top', (ui.top || 0) + 'px');
  document.documentElement.style.setProperty('--bottom', (ui.bottom || 0) + 'px');
  renderUi();
}
document.getElementById('close').onclick = () => { window.Showcase.closeDetail(); window.AndroidShowcase?.onDetailAction?.('close'); };
document.getElementById('more').onclick = () => { window.AndroidShowcase?.onDetailAction?.('more'); };
let firstFrameSent = false, dataSet = false;

function resize() {
  const w = window.innerWidth, h = window.innerHeight;
  renderer.setSize(w, h, false);
  // Open: the app has made the view full screen; start from the card's framing.
  if (detail.waiting && Math.abs(w - detail.vw) < 3 && Math.abs(h - detail.vh) < 3) beginDetail();
  // Closed: the view is back at the card's size; leave the parked detail framing.
  if (detail.parked && !(Math.abs(w - detail.vw) < 3 && Math.abs(h - detail.vh) < 3)) endDetail();
  if (detail.on) { detail.vw = w; detail.vh = h; fitUi(); return; }
  applyCardCamera();
  // Resized to the card's part: the app shows the view again on its first frame.
  if (atCardSize()) cardFramePending = true;
}
// The card's camera; with a card part, only that part of the card's frame is drawn.
function applyCardCamera() {
  const w = window.innerWidth, h = window.innerHeight, cp = state.cardPart;
  if (cp) {
    camera.aspect = cp.cw / cp.ch;
    camera.fov = camera.aspect < 0.85 ? 34 : 30;
    camera.setViewOffset(cp.cw, cp.ch, cp.ox, 0, w, h);
  } else {
    camera.clearViewOffset();
    camera.aspect = w / h;
    // Keep the whole phone readable on narrow/tall stages too.
    camera.fov = w / h < 0.85 ? 34 : 30;
  }
  camera.updateProjectionMatrix();
}
window.addEventListener('resize', resize);
resize();
buildBack(state.data.family);
drawScreen();
// Compile every shader and draw once right away, while the page is still loading in the
// background: the first visible frame was otherwise delayed by ~1-2s of shader compiling.
try { renderer.compile(scene, camera); renderer.render(scene, camera); } catch (e) {}
frame();

window.Showcase = {
  setData(d) {
    dataSet = true;
    const familyChanged = d.family && d.family !== state.data.family;
    const brandChanged = d.brand && d.brand !== state.data.brand;
    Object.assign(state.data, d);
    if (d.skipIntro) state.skipIntro = true;
    if (typeof d.light === 'boolean') applyTheme(d.light);
    if (d.finish) applyFinish(d.finish);
    if (d.labels) Object.assign(labels, d.labels);
    if (familyChanged || brandChanged) buildBack(state.data.family);
    drawScreen();
  },
  // Called when the showcase is actually on screen; starts the intro turn (once).
  // elapsedMs: how far into the intro the app's stand-in phone already is.
  play(elapsedMs = 0) {
    if (!state.playing && state.introStart === null) state.introStart = performance.now() - elapsedMs;
    state.playing = true;
  },
  setScroll(p) { state.scroll = Math.max(0, Math.min(1, p)); },
  setTilt(x, y) { state.tiltX = x; state.tiltY = y; },
  pause(v) { state.paused = !!v; if (!v) clock.getDelta(); },
  // A still of the phone alone on a transparent background (for home-screen widgets,
  // which can't run WebGL). The screen shows a neutral wallpaper instead of the ring,
  // since the widget's own live text carries the numbers. Returns a PNG data URL.
  snapshot(w = 360, h = 560) {
    const prev = { w: canvas.width, h: canvas.height, aspect: camera.aspect, fov: camera.fov };
    const pose = {
      p: phone.position.clone(), r: phone.rotation.clone(), c: camera.position.clone(), s: phone.scale.x,
    };
    phone.scale.setScalar(1);
    waveGroup.visible = false; particles.visible = false;
    drawWallpaper();
    renderer.setPixelRatio(1);
    renderer.setSize(w, h, false);
    renderer.setClearColor(0x000000, 0);
    camera.clearViewOffset();
    camera.aspect = w / h; camera.fov = 26; camera.updateProjectionMatrix();
    camera.position.set(0, 0, 5.3); camera.lookAt(0, 0, 0);
    phone.position.set(0, 0, 0);
    phone.rotation.set(0.06, -0.38, 0.05);
    renderer.render(scene, camera);
    const url = renderer.domElement.toDataURL('image/png');
    // restore
    waveGroup.visible = true; particles.visible = true;
    phone.position.copy(pose.p); phone.rotation.copy(pose.r); camera.position.copy(pose.c); phone.scale.setScalar(pose.s);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 3));
    camera.fov = prev.fov;
    resize();
    drawScreen();
    return url;
  },
  // Dev tool (tools/device_frames.js): one frame of the notification / widget float, the
  // device turned to (rx, ry, rz) and scaled by s, its screen's centre kept at the image's
  // centre. part: 'device' (wallpaper on the screen) or 'ring' (only the screen-on ring,
  // [frac] full, centred on the screen, everything else transparent). PNG data URL.
  poseShot({ w, h, rx, ry, rz, s = 1, part = 'device', frac = 0 }) {
    const pose = { p: phone.position.clone(), r: phone.rotation.clone(), c: camera.position.clone(), sc: phone.scale.clone(), fov: camera.fov };
    waveGroup.visible = false; particles.visible = false;
    const hidden = [];
    if (part === 'ring') {
      phone.traverse((o) => { if (o.isMesh && o !== screen && o.visible) { o.visible = false; hidden.push(o); } });
      const c = document.createElement('canvas');
      c.width = screenCanvas.width; c.height = screenCanvas.height;
      const [g, cw, ch] = screenContext(c);
      const cx = cw / 2, cy = ch / 2, r = cw * 0.34, sw = cw * 0.06;
      const start = -Math.PI / 2, end = start + frac * Math.PI * 2;
      g.lineWidth = sw; g.lineCap = 'butt';
      g.strokeStyle = '#1c2742'; g.beginPath(); g.arc(cx, cy, r, 0, Math.PI * 2); g.stroke();
      g.strokeStyle = 'rgba(169,188,255,0.55)'; g.beginPath(); g.arc(cx, cy, r, end, start + Math.PI * 2); g.stroke();
      if (frac > 0) {
        const cg = g.createConicGradient(start, cx, cy);
        cg.addColorStop(0, '#5b8cff'); cg.addColorStop(Math.max(frac, 0.001), '#3ce3d3');
        g.strokeStyle = cg; g.beginPath(); g.arc(cx, cy, r, start, end); g.stroke();
      }
      const sx = cx + r * Math.cos(end), sy = cy + r * Math.sin(end);
      g.fillStyle = 'rgba(255,213,79,0.22)'; g.beginPath(); g.arc(sx, sy, sw * 0.95, 0, Math.PI * 2); g.fill();
      g.fillStyle = '#ffd54f'; g.beginPath(); g.arc(sx, sy, sw * 0.36, 0, Math.PI * 2); g.fill();
      g.strokeStyle = '#ffd54f'; g.lineWidth = 4; g.lineCap = 'round';
      for (let i = 0; i < 8; i++) {
        const a = i * Math.PI / 4;
        g.beginPath();
        g.moveTo(sx + Math.cos(a) * sw * 0.5, sy + Math.sin(a) * sw * 0.5);
        g.lineTo(sx + Math.cos(a) * sw * 0.72, sy + Math.sin(a) * sw * 0.72);
        g.stroke();
      }
      const tex = new THREE.CanvasTexture(c);
      tex.colorSpace = THREE.SRGBColorSpace;
      screen.material.map = tex; screen.material.transparent = true; screen.material.needsUpdate = true;
    } else {
      drawWallpaper();
    }
    renderer.setPixelRatio(1);
    renderer.setSize(w, h, false);
    renderer.setClearColor(0x000000, 0);
    camera.clearViewOffset();
    camera.aspect = w / h; camera.fov = 26; camera.updateProjectionMatrix();
    camera.position.set(0, 0, 5.3); camera.lookAt(0, 0, 0); camera.updateMatrixWorld(true);
    phone.rotation.set(rx, ry, rz);
    phone.scale.setScalar(s);
    // Keep the screen's centre at the middle of the image (the app draws the ring's texts
    // flat there).
    phone.position.set(0, 0, 0);
    const p = new THREE.Vector3();
    for (let i = 0; i < 4; i++) {
      phone.updateMatrixWorld(true);
      screen.localToWorld(p.set(0, 0, 0)).project(camera);
      const dist = camera.position.z - phone.position.z;
      const halfH = Math.tan((camera.fov * DEG) / 2) * dist, halfW = halfH * camera.aspect;
      phone.position.x -= p.x * halfW; phone.position.y -= p.y * halfH;
    }
    renderer.render(scene, camera);
    const url = renderer.domElement.toDataURL('image/png');
    hidden.forEach((o) => { o.visible = true; });
    if (part === 'ring') { screen.material.map = screenTex; screen.material.transparent = false; screen.material.needsUpdate = true; }
    waveGroup.visible = true; particles.visible = true;
    phone.position.copy(pose.p); phone.rotation.copy(pose.r); camera.position.copy(pose.c); phone.scale.copy(pose.sc);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 3));
    camera.fov = pose.fov;
    resize();
    drawScreen();
    return url;
  },
  // Detail view. The app first makes the WebView full screen (vw x vh CSS px), then calls
  // this with where the card was; the animation starts once the page has that size.
  // items: the four screens ([{kind, color, ...}], see drawItem).
  // rect: the whole card in the full-screen view; items: [{title, value, text, color,
  // screen}] (see drawItem for screen); ui: {close, more, top, bottom} (labels, insets).
  openDetail(rect, vw, vh, items, ui) {
    detail.rect = rect; detail.vw = vw; detail.vh = vh;
    detail.items = items || [];
    detail.item = 0; detail.pose = poseCopy(ITEM_POSE[0]); detail.poseFrom = detail.poseTo = poseCopy(ITEM_POSE[0]); detail.turnStart = 0; detail.swapped = true;
    drawBackBattery(detail.items[1]?.screen);
    prepareItems(); showItem(0);
    detail.closing = false; detail.parked = false; detail.waiting = true; detail.askedAt = performance.now();
    buildUi(ui || {});
    if (Math.abs(window.innerWidth - vw) < 3 && Math.abs(window.innerHeight - vh) < 3) beginDetail();
  },
  // New values while it's open: its texts and screens go on with the ring's (setData).
  updateItems(items) {
    if (!detail.on || detail.closing || detail.parked || !items || items.length !== detail.items.length) return;
    if (JSON.stringify(items) === JSON.stringify(detail.items)) return;
    detail.items = items;
    prepareItems();
    renderTexts(items[detail.item]); fitUi();
  },
  selectItem(k) {
    if (!detail.on || detail.closing || k === detail.item) return;
    startTurn(k); detail.item = k; detail.swapped = false;
    renderUi();
  },
  // (tx, ty): where the card's texts end, in this page (CSS px; tx <= 0: nothing to avoid).
  setCardPart(cw, ch, ox, tx = -1, ty = 0, rtl = false) {
    const cp = state.cardPart;
    if (cp && cp.cw === cw && cp.ch === ch && cp.ox === ox) { cp.tx = tx; cp.ty = ty; cp.rtl = rtl; return; }
    state.cardPart = { cw, ch, ox, tx, ty, rtl };
    document.body.classList.add('card');
    if (!detail.on) applyCardCamera();
    if (!detail.on && atCardSize()) cardFramePending = true;
  },
  // Leave at once (the app is going to another page).
  cancelDetail() {
    detail.waiting = false; detail.item = 0;
    endDetail();
    cardFramePending = false;
    drawScreen();
  },
  // Back to the card: when done, onDetailClosed() lets the app shrink the WebView again;
  // onCardFrame() then reports the first frame at card size.
  closeDetail() {
    if (!detail.on || detail.closing || detail.parked) return;
    detail.closing = true; detail.start = performance.now() - (1 - detail.k) * DETAIL_CLOSE_MS;
    if (detail.item !== 0) { startTurn(0); detail.item = 0; detail.swapped = false; }
    rim.color.set(0x5b8cff);
  },
  // Preview/testing hook: jump the intro to a given fraction (0..1).
  seekIntro(f) { state.introStart = performance.now() - f * INTRO_MS; },
};
window.AndroidShowcase?.onReady?.();
