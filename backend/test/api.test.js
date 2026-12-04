'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const jwt = require('jsonwebtoken');
const { createApp } = require('../src/app');

// Smallest valid-looking files: the server checks the magic bytes.
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(64, 1)]);
const PNG = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.alloc(64, 2)]);

let server, base, dataDir;

before(async () => {
  dataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'ugly-'));
  const app = createApp({ dataDir });
  server = app.listen(0);
  base = `http://127.0.0.1:${server.address().port}`;
});
after(() => server.close());

async function call(method, url, { token, json, form } = {}) {
  const headers = {};
  let body;
  if (token) headers.Authorization = `Bearer ${token}`;
  if (json) { headers['Content-Type'] = 'application/json'; body = JSON.stringify(json); }
  if (form) body = form;
  const res = await fetch(base + url, { method, headers, body });
  const text = await res.text();
  let data; try { data = JSON.parse(text); } catch { data = text; }
  return { status: res.status, data, res };
}
const register = (u, p = 'password123') => call('POST', '/api/auth/register', { json: { username: u, password: p } });
function petForm(name, buf, type = 'image/jpeg', fname = 'x.jpg') {
  const f = new FormData();
  if (name !== undefined) f.append('name', name);
  if (buf) f.append('photo', new Blob([buf], { type }), fname);
  return f;
}

test('A1/B7: register validates input and rejects duplicates', async () => {
  let r = await register('sam');
  assert.equal(r.status, 201);
  assert.equal(r.data.user.username, 'sam');
  assert.ok(r.data.token);
  assert.equal(r.data.user.password_hash, undefined);
  assert.equal(JSON.stringify(r.data).includes('password'), false); // B4

  r = await register('sam'); assert.equal(r.status, 409); assert.match(r.data.error, /taken/);
  r = await register('SAM'); assert.equal(r.status, 409); // case-insensitive
  r = await register('ab'); assert.equal(r.status, 400);
  r = await register('a'.repeat(21)); assert.equal(r.status, 400);
  r = await register('shortpw', '1234567'); assert.equal(r.status, 400);
  r = await call('POST', '/api/auth/register', { json: {} }); assert.equal(r.status, 400);
  assert.deepEqual(Object.keys(r.data), ['error']);
});

test('B4: passwords are stored as bcrypt hashes', async () => {
  const row = server.listeners('request') && require('better-sqlite3')(path.join(dataDir, 'uglypets.db'), { readonly: true })
    .prepare('SELECT password_hash FROM users WHERE username = ?').get('sam');
  assert.match(row.password_hash, /^\$2[aby]\$/);
});

test('A2/B5: login, JWT lifetime <= 7 days', async () => {
  let r = await call('POST', '/api/auth/login', { json: { username: 'sam', password: 'password123' } });
  assert.equal(r.status, 200);
  const p = jwt.decode(r.data.token);
  assert.ok(p.exp - p.iat <= 7 * 24 * 3600);
  r = await call('POST', '/api/auth/login', { json: { username: 'sam', password: 'wrongwrong' } });
  assert.equal(r.status, 401);
  r = await call('POST', '/api/auth/login', { json: { username: 'nobody', password: 'password123' } });
  assert.equal(r.status, 401);
  assert.ok(r.data.error);
});

test('A4: everything except auth and /uploads needs a valid token', async () => {
  for (const [m, u] of [['GET', '/api/pets'], ['POST', '/api/pets'], ['PUT', '/api/pets/1/vote'], ['GET', '/api/leaderboard']]) {
    const r = await call(m, u);
    assert.equal(r.status, 401, `${m} ${u}`);
    assert.ok(r.data.error);
  }
  let r = await call('GET', '/api/pets', { token: 'garbage' }); assert.equal(r.status, 401);
  const expired = jwt.sign({}, fs.readFileSync(path.join(dataDir, 'jwt-secret.txt'), 'utf8').trim(), { subject: '1', expiresIn: -10 });
  r = await call('GET', '/api/pets', { token: expired }); assert.equal(r.status, 401);
  r = await call('GET', '/uploads/nothing.jpg'); assert.equal(r.status, 404);
  assert.ok(r.data.error);
});

test('P1-P3/B6: add pets, validate photos, serve files, feed newest first', async () => {
  const { data: { token } } = await call('POST', '/api/auth/login', { json: { username: 'sam', password: 'password123' } });

  let r = await call('POST', '/api/pets', { token, form: petForm('Gremlin', JPEG) });
  assert.equal(r.status, 201);
  assert.equal(r.data.name, 'Gremlin');
  assert.equal(r.data.voteCount, 0);
  assert.equal(r.data.owner.username, 'sam');
  assert.match(r.data.imageUrl, /^\/uploads\/[0-9a-f]+\.jpg$/);
  assert.match(r.data.createdAt, /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$/);

  const img = await fetch(base + r.data.imageUrl); // no token
  assert.equal(img.status, 200);
  assert.equal(img.headers.get('content-type'), 'image/jpeg');
  assert.deepEqual(Buffer.from(await img.arrayBuffer()), JPEG);

  r = await call('POST', '/api/pets', { token, form: petForm('Blob', PNG, 'image/png', 'x.png') });
  assert.equal(r.status, 201); assert.match(r.data.imageUrl, /\.png$/);

  // P2 rejections
  r = await call('POST', '/api/pets', { token, form: petForm('Bad', Buffer.from('GIF89a....'), 'image/gif', 'x.gif') }); assert.equal(r.status, 400);
  r = await call('POST', '/api/pets', { token, form: petForm('Fake', Buffer.from('<?php evil ?>'), 'image/jpeg', 'x.jpg') }); assert.equal(r.status, 400);
  const big = Buffer.concat([JPEG, Buffer.alloc(5 * 1024 * 1024)]);
  r = await call('POST', '/api/pets', { token, form: petForm('Big', big) }); assert.equal(r.status, 400); assert.ok(r.data.error);
  // name rules
  r = await call('POST', '/api/pets', { token, form: petForm('', JPEG) }); assert.equal(r.status, 400);
  r = await call('POST', '/api/pets', { token, form: petForm('x'.repeat(41), JPEG) }); assert.equal(r.status, 400);
  r = await call('POST', '/api/pets', { token, form: petForm('NoPhoto') }); assert.equal(r.status, 400);
  r = await call('POST', '/api/pets', { token, json: { name: 'json' } }); assert.equal(r.status, 400);

  r = await call('GET', '/api/pets', { token });
  assert.equal(r.status, 200);
  assert.deepEqual(r.data.items.map((p) => p.name), ['Blob', 'Gremlin']);
  assert.equal(fs.readdirSync(path.join(dataDir, 'uploads')).length, 2); // rejected uploads left nothing behind
});

test('V1-V2/B3: one vote per user per pet, idempotent PUT; 404 for unknown pet', async () => {
  const sam = (await call('POST', '/api/auth/login', { json: { username: 'sam', password: 'password123' } })).data.token;
  const kim = (await register('kim')).data.token;
  const pets = (await call('GET', '/api/pets', { token: sam })).data.items;
  const gremlin = pets.find((p) => p.name === 'Gremlin');

  let r = await call('PUT', `/api/pets/${gremlin.id}/vote`, { token: sam });
  assert.equal(r.status, 200); assert.equal(r.data.voteCount, 1);
  r = await call('PUT', `/api/pets/${gremlin.id}/vote`, { token: sam });
  assert.equal(r.status, 200); assert.equal(r.data.voteCount, 1); // repeat changes nothing
  r = await call('PUT', `/api/pets/${gremlin.id}/vote`, { token: kim });
  assert.equal(r.data.voteCount, 2);

  r = await call('PUT', '/api/pets/9999/vote', { token: sam }); assert.equal(r.status, 404); assert.ok(r.data.error);
  r = await call('PUT', '/api/pets/abc/vote', { token: sam }); assert.equal(r.status, 404);

  // The database itself refuses a duplicate row (B3)
  const db = require('better-sqlite3')(path.join(dataDir, 'uglypets.db'));
  assert.throws(() => db.prepare('INSERT INTO votes (user_id, pet_id, created_at) VALUES (1, ?, ?)').run(gremlin.id, 'x'), /UNIQUE/);
  db.close();

  r = await call('GET', '/api/pets', { token: kim });
  assert.equal(r.data.items.find((p) => p.id === gremlin.id).voteCount, 2); // V3 source of truth
});

test('L1-L2: top 10, most votes first, ties go to the earlier upload', async () => {
  const tok = (await call('POST', '/api/auth/login', { json: { username: 'sam', password: 'password123' } })).data.token;
  for (let i = 1; i <= 12; i++) {
    await call('POST', '/api/pets', { token: tok, form: petForm(`pet${i}`, JPEG) });
  }
  const feed = (await call('GET', '/api/pets', { token: tok })).data.items;
  const pet3 = feed.find((p) => p.name === 'pet3');
  const pet5 = feed.find((p) => p.name === 'pet5');
  const kim = (await call('POST', '/api/auth/login', { json: { username: 'kim', password: 'password123' } })).data.token;
  for (const t of [tok, kim]) { await call('PUT', `/api/pets/${pet5.id}/vote`, { token: t }); }
  for (const t of [tok, kim]) { await call('PUT', `/api/pets/${pet3.id}/vote`, { token: t }); }

  const r = await call('GET', '/api/leaderboard', { token: tok });
  assert.equal(r.status, 200);
  assert.equal(r.data.items.length, 10);
  // Gremlin has 2 votes and is the oldest; pet3 and pet5 also have 2. Earlier upload ranks higher.
  assert.deepEqual(r.data.items.slice(0, 3).map((p) => p.name), ['Gremlin', 'pet3', 'pet5']);
  const counts = r.data.items.map((p) => p.voteCount);
  assert.deepEqual(counts, [...counts].sort((a, b) => b - a));
});

test('B7: unknown routes and bad JSON also use the error shape', async () => {
  const tok = (await call('POST', '/api/auth/login', { json: { username: 'sam', password: 'password123' } })).data.token;
  let r = await call('GET', '/api/nope', { token: tok }); assert.equal(r.status, 404); assert.ok(r.data.error);
  const res = await fetch(base + '/api/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{bad' });
  assert.equal(res.status, 400); assert.ok((await res.json()).error);
});
