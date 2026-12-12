const { getDatabase } = require('./database');
const { hashPassword } = require('./passwords');

function findUser(login) {
  return getDatabase()
    .prepare('SELECT id, login, haslo, uprawnienia, zablokowany FROM uzytkownicy WHERE login = ?')
    .get(login) ?? null;
}

// Stan konta czytany z bazy przy każdym żądaniu z JWT (blokada, zmiana uprawnień, usunięcie konta).
function findAccountById(id) {
  return getDatabase()
    .prepare('SELECT id, login, uprawnienia, zablokowany FROM uzytkownicy WHERE id = ?')
    .get(id) ?? null;
}

async function createInitialAdmin() {
  const login = process.env.LAB_ADMIN_LOGIN?.trim();
  const password = process.env.LAB_ADMIN_PASSWORD;
  if (!login && !password) return;
  if (!login || !password) {
    throw new Error('Podaj jednocześnie LAB_ADMIN_LOGIN i LAB_ADMIN_PASSWORD');
  }

  const db = getDatabase();
  const { n } = db.prepare('SELECT COUNT(*) AS n FROM uzytkownicy').get();
  if (n > 0) return; // Wspólna baza ma już konta; nic nie nadpisujemy.

  db.prepare('INSERT INTO uzytkownicy (login, haslo, uprawnienia) VALUES (?, ?, 2)')
    .run(login, await hashPassword(password));
  console.log(`Utworzono pierwszego administratora: ${login}`);
}

module.exports = { findUser, findAccountById, createInitialAdmin };
