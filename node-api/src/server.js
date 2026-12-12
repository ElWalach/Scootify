const express = require('express');
const path = require('node:path');
const { initializeDatabase, getDatabasePath } = require('./database');
const scooters = require('./scooters');
const { findUser, findAccountById, createInitialAdmin } = require('./users');
const { verifyPassword } = require('./passwords');
const { issueAccessToken, verifyAccessToken, LIFETIME_SECONDS, loadKey } = require('./jwt-service');

const PORT = Number(process.env.PORT || 3000);
const HOST = '127.0.0.1';
const FIELDS = ['kodQr', 'modelId', 'strefaId', 'bateria', 'szerokosc', 'dlugosc'];

// Ten sam kształt błędu co w aplikacji Java: { blad: { kod, komunikat, pola } }.
function sendError(res, status, kod, komunikat, pola = {}) {
  res.status(status).json({ blad: { kod, komunikat, pola } });
}

// Ten sam komunikat i pola co w aplikacji Java – jedna definicja, żeby nie rozjechały się ścieżki GET i PUT.
function sendBadId(res) {
  sendError(res, 400, 'WALIDACJA', 'Nieprawidłowe ID hulajnogi.', { id: 'ID musi być dodatnią liczbą całkowitą.' });
}

// Id z adresu URL: tylko dodatnie liczby bez zer wiodących.
function positiveId(raw) {
  if (!/^[1-9][0-9]*$/.test(raw)) return null;
  const id = Number(raw);
  return Number.isSafeInteger(id) ? id : null;
}

function isPositiveInt(value) {
  return Number.isSafeInteger(value) && value > 0;
}

function requireJwt(req, res, next) {
  const header = req.get('Authorization');
  if (!header || !/^Bearer [^\s]+$/.test(header)) {
    return sendError(res, 401, 'BRAK_TOKENU', 'Brak tokenu Bearer.');
  }
  let verified;
  try {
    verified = verifyAccessToken(header.slice('Bearer '.length));
  } catch {
    return sendError(res, 401, 'NIEPRAWIDLOWY_TOKEN', 'Token jest niepoprawny lub wygasł.');
  }
  // Konto sprawdzamy w bazie przy każdym żądaniu – blokada i zmiana uprawnień działają od razu.
  const account = findAccountById(verified.id);
  if (!account) {
    return sendError(res, 401, 'NIEZALOGOWANY', 'Konto nie istnieje.');
  }
  if (account.zablokowany === 1) {
    return sendError(res, 403, 'KONTO_ZABLOKOWANE', 'Konto jest zablokowane.');
  }
  req.authUser = { id: account.id, login: account.login, uprawnienia: account.uprawnienia };
  next();
}

function requireEditor(req, res, next) {
  if (req.authUser.uprawnienia < 1) {
    return sendError(res, 403, 'BRAK_UPRAWNIEN', 'Operacja wymaga uprawnień serwisanta lub administratora.');
  }
  next();
}

function requireJson(req, res, next) {
  if (!req.is('application/json')) {
    return sendError(res, 415, 'NIEOBSLUGIWANY_TYP', 'Oczekiwano nagłówka Content-Type: application/json.');
  }
  next();
}

const RULES = {
  kodQr: (v) => typeof v === 'string' && /^[A-Za-z0-9_-]+$/.test(v.trim()) && v.trim().length >= 1 && v.trim().length <= 32,
  modelId: isPositiveInt,
  strefaId: isPositiveInt,
  bateria: (v) => Number.isInteger(v) && v >= 0 && v <= 100,
  szerokosc: (v) => typeof v === 'number' && v >= -90 && v <= 90,
  dlugosc: (v) => typeof v === 'number' && v >= -180 && v <= 180,
};

const MESSAGES = {
  kodQr: 'Kod QR: 1–32 znaki, tylko litery, cyfry, _ i -.',
  modelId: 'Wymagana dodatnia liczba całkowita.',
  strefaId: 'Wymagana dodatnia liczba całkowita.',
  bateria: 'Bateria: liczba całkowita od 0 do 100.',
  szerokosc: 'Szerokość geograficzna: liczba od -90 do 90.',
  dlugosc: 'Długość geograficzna: liczba od -180 do 180.',
};

function validInput(req, res, next) {
  const body = req.body;
  if (!body || typeof body !== 'object' || Array.isArray(body)) {
    return sendError(res, 400, 'WALIDACJA', 'Oczekiwano obiektu JSON z danymi hulajnogi.');
  }
  const pola = {};
  for (const key of Object.keys(body)) {
    if (!FIELDS.includes(key)) pola[key] = 'Nieznane pole.';
  }
  for (const key of FIELDS) {
    if (!Object.hasOwn(body, key)) pola[key] = 'Pole jest wymagane.';
    else if (!RULES[key](body[key])) pola[key] = MESSAGES[key];
  }
  if (Object.keys(pola).length > 0) {
    return sendError(res, 400, 'WALIDACJA', 'Popraw zaznaczone pola.', pola);
  }
  body.kodQr = body.kodQr.trim();
  next();
}

function createApp() {
  const app = express();
  app.disable('x-powered-by');
  app.use(express.json({ limit: '1mb', strict: true }));

  // Frontend z katalogu public/ na tym samym origin co API – bez CORS.
  app.use(express.static(path.join(__dirname, '..', 'public')));

  app.post('/api/auth/login', requireJson, async (req, res, next) => {
    try {
      const login = req.body?.login;
      const password = req.body?.haslo;
      if (typeof login !== 'string' || login.trim().length < 1 || login.trim().length > 64
        || typeof password !== 'string' || password.length < 1 || password.length > 1024) {
        return sendError(res, 400, 'WALIDACJA', 'Podaj login i hasło.');
      }
      const user = findUser(login.trim());
      // Bez await Promise byłby prawdziwy i każde hasło przechodziło.
      if (!user || !(await verifyPassword(password, user.haslo))) {
        return sendError(res, 401, 'NIEPRAWIDLOWE_DANE', 'Nieprawidłowy login lub hasło.');
      }
      // Sprawdzane dopiero po haśle, żeby nie zdradzać stanu konta osobie bez hasła.
      if (user.zablokowany === 1) {
        return sendError(res, 403, 'KONTO_ZABLOKOWANE', 'Konto jest zablokowane.');
      }
      res.set('Cache-Control', 'no-store');
      res.json({
        accessToken: issueAccessToken(user),
        tokenType: 'Bearer',
        expiresIn: LIFETIME_SECONDS,
        user: { id: user.id, login: user.login, uprawnienia: user.uprawnienia },
      });
    } catch (err) {
      next(err);
    }
  });

  app.get('/api/auth/me', requireJwt, (req, res) => {
    res.json(req.authUser);
  });

  app.get('/api/hulajnogi', (req, res) => {
    res.json(scooters.findAll());
  });

  app.get('/api/hulajnogi/:id', (req, res) => {
    const id = positiveId(req.params.id);
    if (id === null) return sendBadId(res);
    const scooter = scooters.findById(id);
    if (!scooter) return sendError(res, 404, 'NIE_ZNALEZIONO', 'Nie znaleziono hulajnogi.');
    res.json(scooter);
  });

  app.post('/api/hulajnogi', requireJwt, requireEditor, requireJson, validInput, (req, res) => {
    const id = scooters.createScooter(req.body);
    res.status(201).location(`/api/hulajnogi/${id}`).json(scooters.findById(id));
  });

  app.put('/api/hulajnogi/:id', requireJwt, requireEditor, requireJson, validInput, (req, res) => {
    const id = positiveId(req.params.id);
    if (id === null) return sendBadId(res);
    if (!scooters.updateScooter(id, req.body)) {
      return sendError(res, 404, 'NIE_ZNALEZIONO', 'Nie znaleziono hulajnogi.');
    }
    res.json(scooters.findById(id));
  });

  app.post('/api/hulajnogi/:id', (req, res) => {
    sendError(res, 400, 'WALIDACJA', 'POST wykonujemy na /api/hulajnogi (bez ID).');
  });

  app.put('/api/hulajnogi', (req, res) => {
    sendError(res, 400, 'WALIDACJA', 'PUT wymaga ID w adresie /api/hulajnogi/ID.');
  });

  // Nieznane ścieżki też zwracają JSON w tym samym formacie.
  app.use((req, res) => {
    sendError(res, 404, 'NIE_ZNALEZIONO', 'Nie znaleziono zasobu.');
  });

  app.use((err, req, res, next) => {
    if (res.headersSent) return next(err);
    if (err.type === 'entity.too.large') {
      return sendError(res, 413, 'ZA_DUZE_ZADANIE', 'Treść żądania jest zbyt duża.');
    }
    if (err.type === 'entity.parse.failed') {
      return sendError(res, 400, 'WALIDACJA', 'Nieprawidłowy format JSON.');
    }
    // SQLite zgłasza naruszenie FK/UNIQUE/CHECK jako błąd z kodem 19 (lub 787/2067 – stąd dopasowanie tekstu).
    if (err.errcode === 19 || /constraint failed/i.test(err.message)) {
      return sendError(res, 400, 'WALIDACJA', 'Sprawdź modelId, strefaId i unikalność kodQr.');
    }
    console.error(err);
    sendError(res, 500, 'BLAD_SERWERA', 'Wystąpił nieoczekiwany błąd serwera.');
  });

  return app;
}

async function main() {
  loadKey(); // Brak lub zły JWT_SECRET_B64 zatrzymuje start od razu.
  initializeDatabase();
  await createInitialAdmin();
  createApp().listen(PORT, HOST, () => {
    console.log(`Node.js + Express API: http://${HOST}:${PORT}/api/hulajnogi`);
    console.log(`Baza danych: ${getDatabasePath()}`);
  });
}

if (require.main === module) {
  main().catch((err) => {
    console.error(err);
    process.exitCode = 1;
  });
}

module.exports = { createApp };
