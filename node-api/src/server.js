const express = require('express');
const session = require('express-session');
const { initializeDatabase, getDatabasePath } = require('./database');
const scooters = require('./scooters');
const { findUser, findAccountById, createInitialAdmin } = require('./users');
const { verifyPassword } = require('./passwords');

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

function requireWrite(req, res, next) {
  const sessionUser = req.session?.user;
  if (!sessionUser) {
    return sendError(res, 401, 'NIEZALOGOWANY', 'Zaloguj się, aby kontynuować.');
  }
  // Konto sprawdzamy w bazie, nie w sesji – blokada i zmiana uprawnień działają od razu.
  const account = findAccountById(sessionUser.id);
  if (!account) {
    return req.session.destroy(() => {
      sendError(res, 401, 'NIEZALOGOWANY', 'Zaloguj się, aby kontynuować.');
    });
  }
  if (account.zablokowany === 1) {
    return sendError(res, 403, 'KONTO_ZABLOKOWANE', 'Konto jest zablokowane.');
  }
  if (account.uprawnienia < 1) {
    return sendError(res, 403, 'BRAK_UPRAWNIEN', 'Operacja wymaga uprawnień serwisanta lub administratora.');
  }
  sessionUser.uprawnienia = account.uprawnienia;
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
  app.use(express.urlencoded({ extended: false, limit: '8kb' }));
  app.use(session({
    name: 'scootify-node.sid',
    secret: process.env.SESSION_SECRET,
    resave: false,
    saveUninitialized: false,
    cookie: { httpOnly: true, sameSite: 'lax', secure: false, maxAge: 20 * 60 * 1000 },
  }));

  app.get('/', (req, res) => {
    res.json({ aplikacja: 'Node.js + Express.js', sciezka: '/api/hulajnogi' });
  });

  app.post('/logowanie', async (req, res, next) => {
    try {
      const login = req.body?.login;
      const password = req.body?.haslo;
      if (typeof login !== 'string' || typeof password !== 'string') {
        return sendError(res, 400, 'WALIDACJA', 'Podaj login i hasło');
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
      // Nowe id sesji po zalogowaniu – ochrona przed session fixation.
      req.session.regenerate((err) => {
        if (err) return next(err);
        req.session.user = { id: user.id, login: user.login, uprawnienia: user.uprawnienia };
        req.session.save((saveErr) => {
          if (saveErr) return next(saveErr);
          res.json({ komunikat: 'Zalogowano', login: user.login, uprawnienia: user.uprawnienia });
        });
      });
    } catch (err) {
      next(err);
    }
  });

  app.post('/wyloguj', (req, res, next) => {
    req.session.destroy((err) => {
      if (err) return next(err);
      res.clearCookie('scootify-node.sid', { httpOnly: true, sameSite: 'lax' });
      res.json({ komunikat: 'Wylogowano' });
    });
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

  app.post('/api/hulajnogi', requireWrite, requireJson, validInput, (req, res) => {
    const id = scooters.createScooter(req.body);
    res.status(201).location(`/api/hulajnogi/${id}`).json(scooters.findById(id));
  });

  app.put('/api/hulajnogi/:id', requireWrite, requireJson, validInput, (req, res) => {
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
  const secret = process.env.SESSION_SECRET;
  if (!secret || secret.length < 32) {
    throw new Error('W IntelliJ ustaw SESSION_SECRET (minimum 32 znaki)');
  }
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
