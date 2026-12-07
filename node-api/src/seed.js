const { getDatabase, getDatabasePath, initializeDatabase } = require('./database');

// Idempotentne: można uruchamiać wielokrotnie – każdy wiersz dodawany tylko, gdy go jeszcze nie ma.
initializeDatabase();
const db = getDatabase();

db.prepare(`
  INSERT OR IGNORE INTO modele (producent, nazwa, max_predkosc, zasieg_km)
  SELECT ?, ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM modele WHERE producent = ? AND nazwa = ?)
`).run('Xiaomi', 'Mi Electric Scooter 4', 25, 45, 'Xiaomi', 'Mi Electric Scooter 4');
db.prepare(`
  INSERT OR IGNORE INTO modele (producent, nazwa, max_predkosc, zasieg_km)
  SELECT ?, ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM modele WHERE producent = ? AND nazwa = ?)
`).run('Segway', 'Ninebot Max G30', 30, 65, 'Segway', 'Ninebot Max G30');

db.prepare(`
  INSERT OR IGNORE INTO strefy (nazwa)
  SELECT ? WHERE NOT EXISTS (SELECT 1 FROM strefy WHERE nazwa = ?)
`).run('Stare Miasto', 'Stare Miasto');
db.prepare(`
  INSERT OR IGNORE INTO strefy (nazwa)
  SELECT ? WHERE NOT EXISTS (SELECT 1 FROM strefy WHERE nazwa = ?)
`).run('Kazimierz', 'Kazimierz');

const addScooter = db.prepare(`
  INSERT OR IGNORE INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc)
  SELECT ?,
         (SELECT id FROM modele WHERE producent = ? AND nazwa = ?),
         (SELECT id FROM strefy WHERE nazwa = ?),
         ?, ?, ?
  WHERE NOT EXISTS (SELECT 1 FROM hulajnogi WHERE kod_qr = ?)
`);
addScooter.run('NODE-001', 'Xiaomi', 'Mi Electric Scooter 4', 'Stare Miasto', 85, 50.0617, 19.9373, 'NODE-001');
addScooter.run('NODE-002', 'Segway', 'Ninebot Max G30', 'Kazimierz', 60, 50.0514, 19.9455, 'NODE-002');

console.log(`Dane przykładowe gotowe: ${getDatabasePath()}`);
