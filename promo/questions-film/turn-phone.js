// The showcase phone's turn in 90 poses (device_*.png, ring_*.png): node turn-phone.js <outdir> <worker> <workers>
const {chromium}=require('playwright'),fs=require('fs');const out=process.argv[2],[w0,n]=process.argv.slice(3).map(Number);
(async()=>{fs.mkdirSync(out,{recursive:true});const b=await chromium.launch({args:['--use-angle=swiftshader','--enable-unsafe-swiftshader']});const p=await b.newPage({viewport:{width:400,height:600}});p.on('pageerror',e=>console.log(e.message));
await p.goto('file://'+__dirname+'/../../app/src/main/assets/showcase/index.html');await p.waitForFunction(()=>!!window.Showcase);
await p.evaluate(()=>Showcase.setData({light:false,finish:'graphite',brand:'',family:'GENERIC',skipIntro:true}));
const N=90;for(let k=w0;k<N;k+=n){const u=k/(N-1),e=1-Math.pow(1-u,3);const o={w:900,h:1300,rx:.06+.1*(1-e),ry:-.3+Math.PI*1.15*(1-e),rz:.05+.12*(1-e),s:1};
for(const part of['device','ring']){const url=await p.evaluate(o=>Showcase.poseShot(o),{...o,part,frac:.26});fs.writeFileSync(`${out}/${part}_${String(k).padStart(3,'0')}.png`,Buffer.from(url.split(',')[1],'base64'));}}
await b.close()})()
