const {chromium}=require('playwright'),fs=require('fs'),http=require('http'),path=require('path');
// node shot.js outprefix W H fov ex,ey,ez ax,ay,az file.glb...
(async()=>{const [out,W,H,fov,eye,at,...f]=process.argv.slice(2);
const srv=http.createServer((q,r)=>{const p=q.url.startsWith('/abs/')?q.url.slice(4):__dirname+q.url;fs.readFile(p,(e,d)=>{if(e){r.writeHead(404);return r.end()}r.writeHead(200,{'content-type':p.endsWith('wasm')?'application/wasm':p.endsWith('html')?'text/html':p.endsWith('js')?'text/javascript':'application/octet-stream'});r.end(d)})}).listen(0);
const b=await chromium.launch({args:['--use-gl=angle','--use-angle=swiftshader','--enable-unsafe-swiftshader','--ignore-gpu-blocklist']});const p=await b.newPage();p.on('console',m=>{const t=m.text();if(!/GL Driver|swiftshader/i.test(t))console.log(t.slice(0,300))});p.on('pageerror',e=>console.log('ERR',e.message));
await p.goto(`http://localhost:${srv.address().port}/page.html`);await p.evaluate(([w,h])=>{c.width=w;c.height=h},[+W,+H]);await p.evaluate(()=>window.ready);await p.evaluate(([w,h])=>V.setViewport([0,0,w,h]),[+W,+H]);
for(const g of f){const t=Date.now();const u=await p.evaluate(a=>shot(...a),['/abs'+path.resolve(g),eye.split(',').map(Number),at.split(',').map(Number),+fov]);fs.writeFileSync(out+path.basename(g,'.glb')+'.png',Buffer.from(u.split(',')[1],'base64'));console.log(g,Date.now()-t)}
await b.close();srv.close()})()
