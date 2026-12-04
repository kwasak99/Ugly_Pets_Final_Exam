'use strict';
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const jwt = require('jsonwebtoken');
const { HttpError } = require('./errors');

const TOKEN_LIFETIME = '7d'; // B5: must expire within 7 days

// The signing key comes from JWT_SECRET, or is generated once and kept in the data
// directory so tokens stay valid across restarts.
function loadSecret(dataDir) {
  if (process.env.JWT_SECRET) return process.env.JWT_SECRET;
  const file = path.join(dataDir, 'jwt-secret.txt');
  try {
    return fs.readFileSync(file, 'utf8').trim();
  } catch {
    const secret = crypto.randomBytes(48).toString('hex');
    fs.writeFileSync(file, secret, { mode: 0o600 });
    return secret;
  }
}

function signToken(secret, user) {
  return jwt.sign({ username: user.username }, secret, {
    algorithm: 'HS256',
    subject: String(user.id),
    expiresIn: TOKEN_LIFETIME,
  });
}

const PUBLIC_PATHS = new Set(['/api/auth/register', '/api/auth/login']);

// B5: one middleware protects every route except registration, sign-in and photo files.
function requireAuth(secret, repo) {
  return async (ctx, next) => {
    if (PUBLIC_PATHS.has(ctx.path) || ctx.path.startsWith('/uploads/')) return next();

    const header = ctx.get('Authorization');
    const match = /^Bearer (.+)$/.exec(header);
    if (!match) throw new HttpError(401, 'Please sign in.');

    let payload;
    try {
      payload = jwt.verify(match[1], secret, { algorithms: ['HS256'] });
    } catch {
      throw new HttpError(401, 'Your session has expired. Please sign in again.');
    }

    const user = repo.findUserById(Number(payload.sub));
    if (!user) throw new HttpError(401, 'Please sign in.');
    ctx.state.user = user;
    return next();
  };
}

module.exports = { loadSecret, signToken, requireAuth };
