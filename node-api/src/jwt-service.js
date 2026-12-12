const jwt = require('jsonwebtoken');
const { randomUUID } = require('node:crypto');

const ISSUER = 'scootify-node';
const AUDIENCE = 'scootify-api';
const LIFETIME_SECONDS = 15 * 60;

// Klucz czytany leniwie (przy pierwszym podpisie/weryfikacji), żeby testy mogły ustawić env przed użyciem.
let cachedKey = null;
function KEY() {
  if (!cachedKey) cachedKey = loadKey();
  return cachedKey;
}

function loadKey() {
  const encoded = process.env.JWT_SECRET_B64;
  if (!encoded || !/^[A-Za-z0-9+/]{43}=$/.test(encoded)) throw new Error('Ustaw JWT_SECRET_B64 jako Base64 32 losowych bajtów');
  const secret = Buffer.from(encoded, 'base64');
  if (secret.length !== 32 || secret.toString('base64') !== encoded) throw new Error('JWT_SECRET_B64 ma niepoprawny format');
  return secret;
}

function issueAccessToken(user) {
  return jwt.sign({ uprawnienia: user.uprawnienia }, KEY(), { algorithm: 'HS256', issuer: ISSUER, audience: AUDIENCE, subject: String(user.id), jwtid: randomUUID(), expiresIn: LIFETIME_SECONDS });
}

function verifyAccessToken(token) {
  const payload = jwt.verify(token, KEY(), { algorithms: ['HS256'], issuer: ISSUER, audience: AUDIENCE, clockTolerance: 5 });
  if (!payload || typeof payload !== 'object' || !Number.isInteger(payload.exp) || typeof payload.sub !== 'string' || !/^[1-9][0-9]*$/.test(payload.sub)) throw new Error('Brak wymaganych pól w JWT');
  const id = Number(payload.sub);
  if (!Number.isSafeInteger(id)) throw new Error('Niepoprawne sub');
  return { id, payload };
}

module.exports = { issueAccessToken, verifyAccessToken, LIFETIME_SECONDS, loadKey };
