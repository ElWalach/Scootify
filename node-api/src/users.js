const { getDatabase } = require('./database');
const { hashPassword } = require('./passwords');

function findUser(login) {
  return getDatabase().prepare('SELECT * FROM uzytkownicy WHERE login = ?').get(login) ?? null;
}

// Konto startowe administratora – tylko gdy w bazie nie ma jeszcze żadnego użytkownika.
function createInitialAdmin() {
  const db = getDatabase();
  const { n } = db.prepare('SELECT COUNT(*) AS n FROM uzytkownicy').get();
  if (n > 0) return;

  const login = process.env.LAB_ADMIN_LOGIN;
  const password = process.env.LAB_ADMIN_PASSWORD;
  if (!login || !password) {
    console.warn('Brak użytkowników w bazie – ustaw LAB_ADMIN_LOGIN i LAB_ADMIN_PASSWORD, aby utworzyć administratora.');
    return;
  }
  db.prepare('INSERT INTO uzytkownicy (login, haslo, uprawnienia) VALUES (?, ?, 2)')
    .run(login, hashPassword(password));
  console.log(`Utworzono konto administratora: ${login}`);
}

module.exports = { findUser, createInitialAdmin };
