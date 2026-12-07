const fs = require('node:fs');
const path = require('node:path');
const { DatabaseSync } = require('node:sqlite');

const DEFAULT_DB_PATH = path.join(__dirname, '..', 'data', 'scootify.db');

// Schemat skopiowany z V1StageOneSchema.java (tabela przejazdy pominięta – w tym API jeszcze nie jest potrzebna).
// Wszystko IF NOT EXISTS, więc na wspólnej bazie z Tomcatem to nic nie zmienia.
const SCHEMA = `
  CREATE TABLE IF NOT EXISTS uzytkownicy (
      id INTEGER PRIMARY KEY,
      login TEXT NOT NULL UNIQUE COLLATE NOCASE,
      haslo TEXT NOT NULL,
      uprawnienia INTEGER NOT NULL DEFAULT 0
          CHECK (uprawnienia IN (0, 1, 2)),
      saldo REAL NOT NULL DEFAULT 0,
      zablokowany INTEGER NOT NULL DEFAULT 0
          CHECK (zablokowany IN (0, 1))
  );

  CREATE TABLE IF NOT EXISTS modele (
      id INTEGER PRIMARY KEY,
      producent TEXT NOT NULL,
      nazwa TEXT NOT NULL,
      max_predkosc INTEGER NOT NULL CHECK (max_predkosc > 0),
      zasieg_km INTEGER NOT NULL CHECK (zasieg_km > 0),
      UNIQUE (producent, nazwa)
  );

  CREATE TABLE IF NOT EXISTS strefy (
      id INTEGER PRIMARY KEY,
      nazwa TEXT NOT NULL UNIQUE
  );

  CREATE TABLE IF NOT EXISTS hulajnogi (
      id INTEGER PRIMARY KEY,
      kod_qr TEXT NOT NULL UNIQUE,
      model_id INTEGER NOT NULL,
      strefa_id INTEGER NOT NULL,
      bateria INTEGER NOT NULL CHECK (bateria BETWEEN 0 AND 100),
      status TEXT NOT NULL DEFAULT 'dostepna'
          CHECK (status IN ('dostepna', 'w_uzyciu', 'w_serwisie', 'do_naladowania')),
      szerokosc REAL NOT NULL,
      dlugosc REAL NOT NULL,
      FOREIGN KEY (model_id) REFERENCES modele(id)
          ON UPDATE CASCADE ON DELETE RESTRICT,
      FOREIGN KEY (strefa_id) REFERENCES strefy(id)
          ON UPDATE CASCADE ON DELETE RESTRICT
  );

  CREATE INDEX IF NOT EXISTS idx_hulajnogi_model ON hulajnogi(model_id);
  CREATE INDEX IF NOT EXISTS idx_hulajnogi_strefa ON hulajnogi(strefa_id);
`;

let db = null;
let dbPath = null;

function resolveDatabasePath() {
  // Ta sama zmienna środowiskowa co w aplikacji Java – wskazuje wspólny plik bazy.
  const configured = process.env.SCOOTIFY_DB_PATH;
  if (configured) {
    const file = path.resolve(configured);
    if (!fs.existsSync(file)) {
      throw new Error(`Nie istnieje wskazana wspólna baza: ${file}`);
    }
    return file;
  }
  fs.mkdirSync(path.dirname(DEFAULT_DB_PATH), { recursive: true });
  return DEFAULT_DB_PATH;
}

function getDatabase() {
  if (!db) {
    dbPath = resolveDatabasePath();
    db = new DatabaseSync(dbPath, { timeout: 5000 });
    db.exec('PRAGMA foreign_keys = ON; PRAGMA busy_timeout = 5000;');
  }
  return db;
}

function getDatabasePath() {
  getDatabase();
  return dbPath;
}

function initializeDatabase() {
  getDatabase().exec(SCHEMA);
}

module.exports = { getDatabase, getDatabasePath, initializeDatabase };
