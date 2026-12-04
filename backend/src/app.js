'use strict';
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const Koa = require('koa');
const Router = require('@koa/router');
const bodyParser = require('koa-bodyparser');
const multer = require('@koa/multer');
const bcrypt = require('bcryptjs');

const { openDb, createRepo, toPet } = require('./db');
const { HttpError, errorHandler } = require('./errors');
const { loadSecret, signToken, requireAuth } = require('./auth');

const MAX_PHOTO_BYTES = 5 * 1024 * 1024; // P2
const BCRYPT_ROUNDS = 10;
// Used so that logging in as an unknown user takes as long as a wrong password.
const DUMMY_HASH = bcrypt.hashSync('not-a-real-password', BCRYPT_ROUNDS);

// P2/B6: decide the file type from its first bytes, not from what the client claims.
function detectImageType(buf) {
  if (buf.length >= 3 && buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return 'jpg';
  const png = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];
  if (buf.length >= 8 && png.every((b, i) => buf[i] === b)) return 'png';
  return null;
}

const MIME = { jpg: 'image/jpeg', png: 'image/png' };
const charLength = (s) => [...s].length;

function createApp({ dataDir }) {
  const db = openDb(dataDir);
  const repo = createRepo(db);
  const secret = loadSecret(dataDir);
  const uploadDir = path.join(dataDir, 'uploads');

  const upload = multer({
    storage: multer.memoryStorage(),
    limits: { fileSize: MAX_PHOTO_BYTES, files: 1, fields: 5 },
  });

  const router = new Router();

  // ---- Accounts -----------------------------------------------------------
  router.post('/api/auth/register', async (ctx) => {
    const { username, password } = ctx.request.body || {};
    if (typeof username !== 'string' || charLength(username) < 3 || charLength(username) > 20) {
      throw new HttpError(400, 'Username must be 3 to 20 characters.');
    }
    if (typeof password !== 'string' || charLength(password) < 8) {
      throw new HttpError(400, 'Password must be at least 8 characters.');
    }
    if (Buffer.byteLength(password) > 72) {
      throw new HttpError(400, 'Password is too long (72 bytes at most).');
    }

    const hash = await bcrypt.hash(password, BCRYPT_ROUNDS);
    let user;
    try {
      user = repo.createUser(username, hash);
    } catch (err) {
      if (err.code === 'SQLITE_CONSTRAINT_UNIQUE') {
        throw new HttpError(409, 'That username is already taken.');
      }
      throw err;
    }
    ctx.status = 201;
    ctx.body = { token: signToken(secret, user), user };
  });

  router.post('/api/auth/login', async (ctx) => {
    const { username, password } = ctx.request.body || {};
    const row = typeof username === 'string' ? repo.findUserByName(username) : undefined;
    const ok =
      typeof password === 'string' &&
      (await bcrypt.compare(password, row ? row.password_hash : DUMMY_HASH)) &&
      row;
    if (!ok) throw new HttpError(401, 'Wrong username or password.');

    const user = { id: row.id, username: row.username };
    ctx.status = 200;
    ctx.body = { token: signToken(secret, user), user };
  });

  // ---- Pets ---------------------------------------------------------------
  router.get('/api/pets', (ctx) => {
    ctx.body = { items: repo.listPets().map(toPet) };
  });

  router.post('/api/pets', upload.single('photo'), async (ctx) => {
    const body = ctx.request.body || {};
    const name = typeof body.name === 'string' ? body.name.trim() : '';
    if (charLength(name) < 1 || charLength(name) > 40) {
      throw new HttpError(400, 'Pet name must be 1 to 40 characters.');
    }
    const file = ctx.file;
    if (!file) throw new HttpError(400, 'Please choose a photo.');
    const ext = detectImageType(file.buffer);
    if (!ext) throw new HttpError(400, 'Photo must be a JPEG or PNG image.');

    const filename = `${crypto.randomBytes(12).toString('hex')}.${ext}`;
    await fs.promises.writeFile(path.join(uploadDir, filename), file.buffer);

    ctx.status = 201;
    ctx.body = toPet(repo.createPet(name, `uploads/${filename}`, ctx.state.user.id));
  });

  router.put('/api/pets/:id/vote', (ctx) => {
    const id = /^\d+$/.test(ctx.params.id) ? Number(ctx.params.id) : NaN;
    if (!Number.isSafeInteger(id) || !repo.getPet(id)) throw new HttpError(404, 'That pet does not exist.');
    repo.castVote(ctx.state.user.id, id);
    ctx.body = toPet(repo.getPet(id));
  });

  // ---- Leaderboard --------------------------------------------------------
  router.get('/api/leaderboard', (ctx) => {
    ctx.body = { items: repo.topPets().map(toPet) };
  });

  // ---- Photo files (no token required) ------------------------------------
  router.get('/uploads/:filename', async (ctx) => {
    const m = /^[A-Za-z0-9]+\.(jpg|png)$/.exec(ctx.params.filename);
    const file = m && path.join(uploadDir, ctx.params.filename);
    if (!file || !fs.existsSync(file)) throw new HttpError(404, 'Photo not found.');
    ctx.type = MIME[m[1]];
    ctx.set('Cache-Control', 'public, max-age=31536000, immutable');
    ctx.body = fs.createReadStream(file);
  });

  const app = new Koa();
  app.use(errorHandler());
  app.use(bodyParser({ enableTypes: ['json'] }));
  app.use(requireAuth(secret, repo));
  app.use(router.routes());
  app.use(() => {
    throw new HttpError(404, 'Not found.');
  });
  app.on('close', () => db.close());
  app.db = db;
  return app;
}

module.exports = { createApp };
