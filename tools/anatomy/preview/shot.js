// One muscle as the app shows it: node shot.js <out.png> <W> <H> chosen <id>
// node shot.js <out.png> <W> <H> <yaw degrees> <pitch degrees> <distance> <x,y,z> [json: {tints, ghost, hide, opt}]
const { chromium } = require('playwright'), fs = require('fs'), http = require('http'), path = require('path');
const assets = path.resolve(__dirname, '../../../core/avatar3d/src/main/assets/anatomy');
(async () => {
    const jobs = process.argv[2] === '-' ? JSON.parse(fs.readFileSync(0)) : [process.argv.slice(2)];
    const srv = http.createServer((q, r) => fs.readFile(q.url.startsWith('/a/') ? assets + q.url.slice(2) : __dirname + '/page.html', (e, d) => { r.writeHead(e ? 404 : 200, { 'content-type': q.url.includes('.') ? 'application/octet-stream' : 'text/html' }); r.end(d); })).listen(0);
    const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
    const p = await b.newPage();
    p.on('console', m => { if (!/GL Driver|swiftshader/i.test(m.text())) console.log(m.text().slice(0, 500)); });
    p.on('pageerror', e => console.log('ERR', e.message));
    await p.goto(`http://localhost:${srv.address().port}/${process.argv[3] || ''}`);
    await p.evaluate(() => window.ready);
    for (const [out, W, H, yaw, pitch, dist, at, extra] of jobs) {
        if (yaw === 'chosen') {
            const u = await p.evaluate(a => chosen(...a), [pitch, +W, +H, [0.043, 0.039, 0.1, 1]]);
            fs.writeFileSync(out, Buffer.from(u.split(',')[1], 'base64'));
            continue;
        }
        const x = typeof extra === 'string' ? JSON.parse(extra) : extra || {};
        const u = await p.evaluate(a => shot(...a), [+W, +H, yaw * Math.PI / 180, pitch * Math.PI / 180, +dist, String(at).split(',').map(Number), x.tints || {}, x.ghost || [], x.hide || [], x.opt || {}]);
        fs.writeFileSync(out, Buffer.from(u.split(',')[1], 'base64'));
    }
    await b.close(); srv.close();
})();
