const { test, before, after, describe } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const jwt = require('jsonwebtoken');

// Baza tymczasowa – ustawiona PRZED wczytaniem modułów src, bo połączenie otwiera się leniwie z tej zmiennej.
const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'scootify-node-test-'));
const dbFile = path.join(tmpDir, 'test.db');
fs.writeFileSync(dbFile, '');
process.env.SCOOTIFY_DB_PATH = dbFile;
process.env.JWT_SECRET_B64 = Buffer.alloc(32, 7).toString('base64');
const TEST_SECRET = Buffer.alloc(32, 7);

const { initializeDatabase, getDatabase } = require('../src/database');
const { hashPassword, verifyPassword } = require('../src/passwords');
const { createApp } = require('../src/server');

const VALID = { kodQr: 'NODE-TEST-1', modelId: 1, strefaId: 1, bateria: 90, szerokosc: 50.06, dlugosc: 19.94 };
let base;
let server;
let serwisantId;

function send(method, url, { body, token, type = 'application/json' } = {}) {
  const headers = {};
  if (token) headers.authorization = `Bearer ${token}`;
  if (body !== undefined) headers['content-type'] = type;
  return fetch(base + url, {
    method,
    headers,
    body: body === undefined ? undefined : typeof body === 'string' ? body : JSON.stringify(body),
  });
}

async function login(loginName, haslo) {
  const res = await send('POST', '/api/auth/login', { body: { login: loginName, haslo } });
  const token = res.ok ? (await res.clone().json()).accessToken : undefined;
  return { res, token };
}

// Token podpisany ręcznie – do testów odrzucania spreparowanych tokenów.
function signed(claims, options = {}, secret = TEST_SECRET) {
  return jwt.sign(
    { uprawnienia: 1 },
    secret,
    { algorithm: 'HS256', issuer: 'scootify-node', audience: 'scootify-api', subject: String(serwisantId), expiresIn: 900, ...options },
  );
}

before(async () => {
  initializeDatabase();
  const db = getDatabase();
  db.prepare("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Test', 'Model', 25, 40)").run();
  db.prepare("INSERT INTO strefy (id, nazwa) VALUES (1, 'Testowa')").run();
  db.prepare(
    'INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc) VALUES (1, ?, 1, 1, 80, 50.06, 19.94)',
  ).run('TEST-001');
  const addUser = db.prepare('INSERT INTO uzytkownicy (login, haslo, uprawnienia, zablokowany) VALUES (?, ?, ?, ?)');
  addUser.run('klient', await hashPassword('haslo-klienta'), 0, 0);
  addUser.run('serwisant', await hashPassword('haslo-serwisanta'), 1, 0);
  addUser.run('zablokowany', await hashPassword('haslo-zablokowanego'), 1, 1);
  addUser.run('zmienny', await hashPassword('haslo-zmiennego'), 1, 0);
  addUser.run('zdegradowany', await hashPassword('haslo-zdegradowanego'), 1, 0);
  addUser.run('usuniety', await hashPassword('haslo-usunietego'), 1, 0);
  serwisantId = db.prepare("SELECT id FROM uzytkownicy WHERE login = 'serwisant'").get().id;

  server = createApp().listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));
  base = `http://127.0.0.1:${server.address().port}`;
});

after(() => {
  server.close();
  getDatabase().close();
  fs.rmSync(tmpDir, { recursive: true, force: true });
});

describe('hasła', () => {
  test('hashPassword i verifyPassword działają w obie strony', async () => {
    const hash = await hashPassword('tajne-haslo');
    assert.match(hash, /^pbkdf2_sha256\$600000\$[A-Za-z0-9+/=]+\$[A-Za-z0-9+/=]+$/);
    assert.equal(await verifyPassword('tajne-haslo', hash), true);
    assert.equal(await verifyPassword('inne-haslo', hash), false);
  });

  test('zniekształcony hash daje false, nie wyjątek', async () => {
    assert.equal(await verifyPassword('x', 'to-nie-jest-hash'), false);
    assert.equal(await verifyPassword('x', 'pbkdf2_sha256$abc$AAAA$BBBB'), false);
    assert.equal(await verifyPassword('x', null), false);
  });
});

describe('logowanie i tokeny JWT', () => {
  test('logowanie poprawnym hasłem – 200, token Bearer, no-store, bez hasła w odpowiedzi', async () => {
    const res = await send('POST', '/api/auth/login', { body: { login: 'serwisant', haslo: 'haslo-serwisanta' } });
    assert.equal(res.status, 200);
    assert.equal(res.headers.get('cache-control'), 'no-store');
    const json = await res.json();
    assert.equal(json.tokenType, 'Bearer');
    assert.equal(json.expiresIn, 900);
    assert.equal(json.accessToken.split('.').length, 3);
    assert.deepEqual(json.user, { id: serwisantId, login: 'serwisant', uprawnienia: 1 });
    assert.equal(JSON.stringify(json).includes('haslo-serwisanta'), false);
    assert.equal('haslo' in json.user, false);
  });

  test('logowanie z Content-Type text/plain – 415', async () => {
    const res = await send('POST', '/api/auth/login', { body: 'login=serwisant&haslo=x', type: 'text/plain' });
    assert.equal(res.status, 415);
  });

  test('logowanie bez pól – 400', async () => {
    const res = await send('POST', '/api/auth/login', { body: { login: 'serwisant' } });
    assert.equal(res.status, 400);
    assert.equal((await res.json()).blad.komunikat, 'Podaj login i hasło.');
  });

  test('logowanie złym hasłem – 401', async () => {
    const { res } = await login('serwisant', 'zle-haslo');
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'NIEPRAWIDLOWE_DANE');
  });

  test('poprawny login, hasło z dopiskiem – 401 (nie przepuszcza każdego hasła)', async () => {
    const { res, token } = await login('serwisant', 'haslo-serwisanta-zle');
    assert.equal(res.status, 401);
    assert.equal(token, undefined);
  });

  test('logowanie zablokowanego konta – 403', async () => {
    const { res, token } = await login('zablokowany', 'haslo-zablokowanego');
    assert.equal(res.status, 403);
    assert.equal((await res.json()).blad.kod, 'KONTO_ZABLOKOWANE');
    assert.equal(token, undefined);
  });

  test('GET /api/auth/me bez tokenu – 401 BRAK_TOKENU', async () => {
    const res = await send('GET', '/api/auth/me');
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'BRAK_TOKENU');
  });

  test('GET /api/auth/me z poprawnym tokenem – 200', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('GET', '/api/auth/me', { token });
    assert.equal(res.status, 200);
    assert.deepEqual(await res.json(), { id: serwisantId, login: 'serwisant', uprawnienia: 1 });
  });

  test('GET /api/auth/me z losowym tokenem – 401 NIEPRAWIDLOWY_TOKEN', async () => {
    const res = await send('GET', '/api/auth/me', { token: 'eyJhbGciOiJIUzI1NiJ9.nieprawidlowy.podpis' });
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'NIEPRAWIDLOWY_TOKEN');
  });

  test('nagłówek Authorization: Basic – 401 BRAK_TOKENU', async () => {
    const res = await fetch(base + '/api/auth/me', { headers: { authorization: 'Basic xyz' } });
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'BRAK_TOKENU');
  });

  test('token podpisany innym sekretem – 401', async () => {
    const token = signed({}, {}, Buffer.alloc(32, 9));
    const res = await send('GET', '/api/auth/me', { token });
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'NIEPRAWIDLOWY_TOKEN');
  });

  test('token z alg none – 401', async () => {
    const b64 = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');
    const now = Math.floor(Date.now() / 1000);
    const claims = { iss: 'scootify-node', aud: 'scootify-api', sub: String(serwisantId), uprawnienia: 2, iat: now, exp: now + 900 };
    const token = `${b64({ alg: 'none', typ: 'JWT' })}.${b64(claims)}.`;
    const res = await send('GET', '/api/auth/me', { token });
    assert.equal(res.status, 401);
  });

  test('wygasły token – 401', async () => {
    const token = signed({}, { expiresIn: -60 });
    const res = await send('GET', '/api/auth/me', { token });
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'NIEPRAWIDLOWY_TOKEN');
  });

  test('token z innym odbiorcą (aud) – 401', async () => {
    const token = signed({}, { audience: 'inny-odbiorca' });
    const res = await send('GET', '/api/auth/me', { token });
    assert.equal(res.status, 401);
  });

  test('usunięte konto – 401', async () => {
    const { token } = await login('usuniety', 'haslo-usunietego');
    getDatabase().prepare("DELETE FROM uzytkownicy WHERE login = 'usuniety'").run();
    const res = await send('GET', '/api/auth/me', { token });
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'NIEZALOGOWANY');
  });
});

describe('API hulajnóg', () => {
  test('GET lista – 200 i tablica', async () => {
    const res = await send('GET', '/api/hulajnogi');
    assert.equal(res.status, 200);
    const list = await res.json();
    assert.ok(Array.isArray(list));
    assert.equal(list[0].kodQr, 'TEST-001');
    assert.equal(list[0].model, 'Test Model');
    assert.equal(list[0].strefa, 'Testowa');
  });

  test('GET jedna hulajnoga – 200', async () => {
    const res = await send('GET', '/api/hulajnogi/1');
    assert.equal(res.status, 200);
    assert.equal((await res.json()).id, 1);
  });

  test('GET nieistniejąca – 404', async () => {
    const res = await send('GET', '/api/hulajnogi/999999');
    assert.equal(res.status, 404);
    assert.equal((await res.json()).blad.komunikat, 'Nie znaleziono hulajnogi.');
  });

  test('GET złe id – 400', async () => {
    assert.equal((await send('GET', '/api/hulajnogi/0')).status, 400);
    const res = await send('GET', '/api/hulajnogi/abc');
    assert.equal(res.status, 400);
    const { blad } = await res.json();
    assert.equal(blad.komunikat, 'Nieprawidłowe ID hulajnogi.');
    assert.deepEqual(blad.pola, { id: 'ID musi być dodatnią liczbą całkowitą.' });
  });

  test('POST bez tokenu – 401 BRAK_TOKENU', async () => {
    const res = await send('POST', '/api/hulajnogi', { body: VALID });
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'BRAK_TOKENU');
  });

  test('POST jako klient (uprawnienia 0) – 403', async () => {
    const { token } = await login('klient', 'haslo-klienta');
    const res = await send('POST', '/api/hulajnogi', { body: VALID, token });
    assert.equal(res.status, 403);
  });

  test('zablokowanie konta po zalogowaniu – POST 403 KONTO_ZABLOKOWANE', async () => {
    const { token } = await login('zmienny', 'haslo-zmiennego');
    getDatabase().prepare("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = 'zmienny'").run();
    const res = await send('POST', '/api/hulajnogi', { body: VALID, token });
    assert.equal(res.status, 403);
    assert.equal((await res.json()).blad.kod, 'KONTO_ZABLOKOWANE');
    getDatabase().prepare("UPDATE uzytkownicy SET zablokowany = 0 WHERE login = 'zmienny'").run();
  });

  test('zmiana uprawnień po zalogowaniu – POST 403 BRAK_UPRAWNIEN', async () => {
    const { token } = await login('zdegradowany', 'haslo-zdegradowanego');
    getDatabase().prepare("UPDATE uzytkownicy SET uprawnienia = 0 WHERE login = 'zdegradowany'").run();
    const res = await send('POST', '/api/hulajnogi', { body: VALID, token });
    assert.equal(res.status, 403);
    assert.equal((await res.json()).blad.kod, 'BRAK_UPRAWNIEN');
  });

  test('POST po zalogowaniu – 201, Location i body', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: VALID, token });
    assert.equal(res.status, 201);
    const created = await res.json();
    assert.equal(res.headers.get('location'), `/api/hulajnogi/${created.id}`);
    assert.equal(created.kodQr, 'NODE-TEST-1');
    assert.equal(created.status, 'dostepna');
  });

  test('PUT istniejącej – 200 z zaktualizowanym obiektem', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('PUT', '/api/hulajnogi/1', { body: { ...VALID, kodQr: 'TEST-001', bateria: 55 }, token });
    assert.equal(res.status, 200);
    assert.equal((await res.json()).bateria, 55);
  });

  test('PUT nieistniejącej – 404', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('PUT', '/api/hulajnogi/999999', { body: VALID, token });
    assert.equal(res.status, 404);
  });

  test('niepoprawne wartości – 400 z polami', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: { ...VALID, bateria: 150 }, token });
    assert.equal(res.status, 400);
    const { blad } = await res.json();
    assert.equal(blad.kod, 'WALIDACJA');
    assert.ok('bateria' in blad.pola);
  });

  test('zła lista kluczy (nieznane pole, brak wymaganego) – 400', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const { dlugosc, ...bezDlugosci } = VALID;
    const res = await send('POST', '/api/hulajnogi', { body: { ...bezDlugosci, status: 'w_uzyciu' }, token });
    assert.equal(res.status, 400);
    const { pola } = (await res.json()).blad;
    assert.ok('dlugosc' in pola);
    assert.ok('status' in pola);
  });

  test('Content-Type text/plain – 415', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: JSON.stringify(VALID), type: 'text/plain', token });
    assert.equal(res.status, 415);
  });

  test('niepoprawny JSON – 400', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: '{to nie json', token });
    assert.equal(res.status, 400);
    assert.equal((await res.json()).blad.komunikat, 'Nieprawidłowy format JSON.');
  });

  test('nieistniejący modelId – 400 z komunikatem o bazie', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: { ...VALID, modelId: 999 }, token });
    assert.equal(res.status, 400);
    assert.equal((await res.json()).blad.komunikat, 'Sprawdź modelId, strefaId i unikalność kodQr.');
  });

  test('body większe niż 1 MB – 413', async () => {
    const { token } = await login('serwisant', 'haslo-serwisanta');
    const huge = JSON.stringify({ ...VALID, kodQr: 'A'.repeat(1_100_000) });
    const res = await send('POST', '/api/hulajnogi', { body: huge, token });
    assert.equal(res.status, 413);
    assert.equal((await res.json()).blad.kod, 'ZA_DUZE_ZADANIE');
  });

  test('POST na adres z ID – 400', async () => {
    const res = await send('POST', '/api/hulajnogi/5', { body: VALID });
    assert.equal(res.status, 400);
    assert.equal((await res.json()).blad.komunikat, 'POST wykonujemy na /api/hulajnogi (bez ID).');
  });
});

describe('frontend', () => {
  test('GET / – strona logowania (HTML)', async () => {
    const res = await fetch(base + '/');
    assert.equal(res.status, 200);
    assert.match(res.headers.get('content-type'), /text\/html/);
    assert.match(await res.text(), /id="loginForm"/);
  });

  test('GET /app.js – skrypt JavaScript', async () => {
    const res = await fetch(base + '/app.js');
    assert.equal(res.status, 200);
    assert.match(res.headers.get('content-type'), /javascript/);
  });
});
