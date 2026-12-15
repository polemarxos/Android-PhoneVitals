// Tests the benchmark endpoints of the Agora hub service (BoardGames-Android repo, server/hub/server.js):
//   node tools/test_hub_bench.js <path to server.js>
const { spawn } = require('child_process'), http = require('http'), fs = require('fs'), os = require('os'), path = require('path');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'hubbench-'));
const PORT = 9300 + Math.floor(Math.random() * 500);
const TOKEN = 'test-admin-token-1234567890';
fs.writeFileSync(path.join(dir, 'admin.token'), TOKEN);
const srv = spawn('node', [process.argv[2]], { env: Object.assign({}, process.env, { DATA: dir, PORT: String(PORT), FCM: '/nonexistent', ADMIN: path.join(dir, 'admin.token') }) });
function req(method, p, body, ip) {
  return new Promise((res, rej) => {
    const s = body ? JSON.stringify(body) : '';
    const r = http.request({ host: '127.0.0.1', port: PORT, method, path: p, headers: Object.assign({ 'Content-Type': 'application/json' }, ip ? { 'X-Forwarded-For': ip } : {}) }, (x) => {
      let d = ''; x.on('data', c => d += c); x.on('end', () => res([x.statusCode, d ? JSON.parse(d) : null]));
    });
    r.on('error', rej); r.end(s);
  });
}
let fails = 0, c2;
function check(name, cond) { console.log((cond ? 'ok   ' : 'FAIL ') + name); if (!cond) fails++; }
const run = (id, device, model, cpu1, extra) => {
  const r = Object.assign({ id, maker: 'Xiaomi', model, device, android: '16', v: '1.8.1', sv: 2, cpu1, cpuN: cpu1 * 3, gpu: 2000, ram: 2000, storage: 1500 }, extra || {});
  if (r.total === undefined) r.total = r.cpu1 + r.cpuN + (r.gpu || 0) + r.ram + r.storage;
  return r;
};
(async () => {
  await new Promise(r => setTimeout(r, 800));
  let [c, b] = await req('POST', '/hub/bench', run('aaaaaaaa-1111', 'nezha', 'Xiaomi 17 Ultra', 2000), '1.1.1.1');
  check('valid result accepted', c === 200 && b.ok && b.rank === 1 && b.phones === 1);
  [c] = await req('POST', '/hub/bench', run('aaaaaaaa-1111', 'nezha', 'Xiaomi 17 Ultra', 2000, { total: 999999 }), '1.1.1.1');
  check('wrong total refused', c === 400);
  [c] = await req('POST', '/hub/bench', run('bad id!', 'nezha', 'Xiaomi 17 Ultra', 2000), '1.1.1.1');
  check('bad id refused', c === 400);
  [c] = await req('POST', '/hub/bench', run('aaaaaaaa-1111', '', 'X', 2000), '1.1.1.1');
  check('missing code name refused', c === 400);
  [c] = await req('POST', '/hub/bench', run('aaaaaaaa-1111', 'nezha', 'X', 2000, { cpu1: 'x' }), '1.1.1.1');
  check('non-number refused', c === 400);
  [c] = await req('POST', '/hub/bench', run('aaaaaaaa-1111', "x');alert(1);//", 'Evil', 2000), '1.1.1.1');
  check('code name with code refused', c === 400);
  // second unit of the same model, and another model
  await req('POST', '/hub/bench', run('bbbbbbbb-2222', 'nezha', 'Xiaomi 17 Ultra', 1800), '2.2.2.2');
  await req('POST', '/hub/bench', run('cccccccc-3333', 'husky', 'Pixel 8 Pro', 1200, { gpu: null }), '3.3.3.3');
  [c, b] = await req('GET', '/hub/bench');
  check('ranking has 2 phone models', c === 200 && b.phones.length === 2 && b.runs === 3);
  check('fastest model first', b.phones[0].device === 'nezha' && b.phones[1].device === 'husky');
  check('units counted', b.phones[0].units === 2 && b.phones[0].runs === 2);
  check('no install ids in the ranking', !JSON.stringify(b).includes('aaaaaaaa'));
  check('gpu null allowed', b.phones[1].gpu === null);
  // the same unit running many times counts once (its best)
  for (let i = 0; i < 3; i++) await req('POST', '/hub/bench', run('dddddddd-4444', 'nezha', 'Xiaomi 17 Ultra', 100 + i), '4.4.4.' + i);
  [c, b] = await req('GET', '/hub/bench');
  check('one unit counts once', b.phones[0].units === 3 && b.phones[0].runs === 5);
  [c, b] = await req('POST', '/hub/bench/phone', { device: 'nezha', id: 'bbbbbbbb-2222' });
  check('phone runs listed', c === 200 && b.runs.length === 5 && b.phone.model === 'Xiaomi 17 Ultra');
  check('mine marked, ids hidden', b.runs.filter(x => x.mine).length === 1 && !JSON.stringify(b).includes('bbbbbbbb'));
  // rate limit: 5 per 10 minutes per install
  let last = 0;
  for (let i = 0; i < 6; i++) [last] = await req('POST', '/hub/bench', run('eeeeeeee-5555', 'x1', 'Test', 500), '5.5.5.' + i);
  check('rate limited after 5', last === 429);
  // results on the old score scale are kept, but not ranked
  [c] = await req('POST', '/hub/bench', run('ffffffff-6666', 'oldy', 'Old Scale Phone', 40000, { sv: 1 }), '6.6.6.6');
  [c2, b] = await req('GET', '/hub/bench');
  check('old scale not ranked', c === 200 && !b.phones.some(p => p.device === 'oldy') && b.runs === 11);
  // admin: through the internet (Caddy adds X-Forwarded-For) admin is refused; locally it needs the token
  [c] = await req('GET', '/hub/admin/bench', null, '9.9.9.9');
  check('admin refused from the internet', c === 403);
  fs.mkdirSync(path.join(dir, 'etc'), { recursive: true });
  const adm = (m, p, body) => new Promise((res) => {
    const s = body ? JSON.stringify(body) : '';
    const r = http.request({ host: '127.0.0.1', port: PORT, method: m, path: p, headers: { 'Content-Type': 'application/json', 'X-Admin': TOKEN } }, (x) => { let d = ''; x.on('data', q => d += q); x.on('end', () => res([x.statusCode, JSON.parse(d)])); });
    r.end(s);
  });
  [c, b] = await adm('GET', '/hub/admin/bench');
  check('admin lists every result with ids', c === 200 && b.runs.length === 12 && b.runs[0].id && b.phones.length === 3);
  const one = b.runs.find(x => x.id === 'cccccccc-3333');
  [c, b] = await adm('POST', '/hub/admin/bench/delete', { t: one.t, id: one.id });
  check('admin deletes one result', c === 200 && b.deleted === 1);
  [c, b] = await adm('POST', '/hub/admin/bench/delete', { id: 'dddddddd-4444' });
  check('admin deletes a unit', b.deleted === 3);
  [c, b] = await adm('POST', '/hub/admin/bench/delete', { device: 'x1' });
  check('admin deletes a phone model', b.deleted === 5);
  [c, b] = await adm('POST', '/hub/admin/bench/delete', {});
  check('admin delete needs a target', c === 400);
  [c, b] = await req('GET', '/hub/bench');
  check('ranking follows deletes', b.runs === 2 && b.phones.length === 1 && b.phones[0].units === 2);
  // results survive a restart (saved to db.json)
  await new Promise(r => setTimeout(r, 6500));
  srv.kill(); await new Promise(r => setTimeout(r, 500));
  const db = JSON.parse(fs.readFileSync(path.join(dir, 'db.json'), 'utf8'));
  check('saved to db.json', Array.isArray(db.bench) && db.bench.length === 3);
  check('no IP stored', !JSON.stringify(db.bench).includes('1.1.1.1'));
  console.log(fails ? fails + ' FAILED' : 'all passed');
  process.exit(fails ? 1 : 0);
})().catch(e => { console.error(e); srv.kill(); process.exit(1); });
