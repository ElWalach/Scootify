const { getDatabase } = require('./database');

// Kolumny jak w kontrakcie API (camelCase dla kodQr/modelId/strefaId, model i strefa jako nazwy).
const SELECT_SCOOTERS = `
  SELECT h.id, h.kod_qr AS kodQr, h.model_id AS modelId, h.strefa_id AS strefaId,
         h.bateria, h.status, h.szerokosc, h.dlugosc,
         m.producent || ' ' || m.nazwa AS model, s.nazwa AS strefa
  FROM hulajnogi h
  JOIN modele m ON m.id = h.model_id
  JOIN strefy s ON s.id = h.strefa_id
`;

function findAll() {
  return getDatabase().prepare(`${SELECT_SCOOTERS} ORDER BY h.id`).all();
}

function findById(id) {
  return getDatabase().prepare(`${SELECT_SCOOTERS} WHERE h.id = ?`).get(id) ?? null;
}

// status nie jest podawany – bierze wartość domyślną z bazy ('dostepna').
function createScooter(input) {
  const result = getDatabase()
    .prepare('INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc) VALUES (?, ?, ?, ?, ?, ?)')
    .run(input.kodQr, input.modelId, input.strefaId, input.bateria, input.szerokosc, input.dlugosc);
  return Number(result.lastInsertRowid);
}

// Status celowo nieaktualizowany – zmienia go przebieg eksploatacji, nie formularz.
function updateScooter(id, input) {
  const result = getDatabase()
    .prepare('UPDATE hulajnogi SET kod_qr = ?, model_id = ?, strefa_id = ?, bateria = ?, szerokosc = ?, dlugosc = ? WHERE id = ?')
    .run(input.kodQr, input.modelId, input.strefaId, input.bateria, input.szerokosc, input.dlugosc, id);
  return result.changes > 0;
}

module.exports = { findAll, findById, createScooter, updateScooter };
