const crypto = require('node:crypto');

// Ten sam format co PasswordUtil.java: pbkdf2_sha256$<iteracje>$<sól base64>$<hash base64>.
// Dzięki temu konta założone w Javie logują się tutaj i odwrotnie.
const ITERATIONS = 600_000;
const SALT_BYTES = 16;
const HASH_BYTES = 32;

function hashPassword(password) {
  if (!password || !password.trim()) {
    throw new Error('Hasło nie może być puste');
  }
  const salt = crypto.randomBytes(SALT_BYTES);
  const hash = crypto.pbkdf2Sync(password, salt, ITERATIONS, HASH_BYTES, 'sha256');
  return `pbkdf2_sha256$${ITERATIONS}$${salt.toString('base64')}$${hash.toString('base64')}`;
}

function verifyPassword(password, stored) {
  if (typeof password !== 'string' || typeof stored !== 'string') return false;
  const parts = stored.split('$');
  if (parts.length !== 4 || parts[0] !== 'pbkdf2_sha256') return false;
  const iterations = Number(parts[1]);
  if (!Number.isInteger(iterations) || iterations < 1 || iterations > 2_000_000) return false;
  const salt = Buffer.from(parts[2], 'base64');
  const expected = Buffer.from(parts[3], 'base64');
  if (salt.length !== SALT_BYTES || expected.length !== HASH_BYTES) return false;
  const actual = crypto.pbkdf2Sync(password, salt, iterations, HASH_BYTES, 'sha256');
  return crypto.timingSafeEqual(expected, actual);
}

module.exports = { hashPassword, verifyPassword };
