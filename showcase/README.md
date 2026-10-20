# Home-screen 3D showcase

The phone on ScreenPulse's home screen is a three.js scene (`src/scene.js`), bundled with
its dependencies into a single offline page at `app/src/main/assets/showcase/index.html`
(the app has no internet permission). After editing the scene:

```
cd showcase
npm install
npm run build
```

The app drives it through `window.Showcase` (`setData`, `setScroll`, `setTilt`, `pause`)
from `ui/components/DeviceShowcase.kt`.
