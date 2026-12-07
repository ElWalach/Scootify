const { test, before, after, describe } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

// Baza tymczasowa – ustawiona PRZED wczytaniem modułów src, bo połączenie otwiera się leniwie z tej zmiennej.
const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'scootify-node-test-'));
const dbFile = path.join(tmpDir, 'test.db');
fs.writeFileSync(dbFile, '');
process.env.SCOOTIFY_DB_PATH = dbFile;
process.env.SESSION_SECRET = 'test-secret-only-for-node-api-tests-0123456789';

const { initializeDatabase, getDatabase } = require('../src/database');
const { hashPassword, verifyPassword } = require('../src/passwords');
const { createApp } = require('../src/server');

const VALID = { kodQr: 'NODE-TEST-1', modelId: 1, strefaId: 1, bateria: 90, szerokosc: 50.06, dlugosc: 19.94 };
let base;
let server;

function send(method, url, { body, cookie, type = 'application/json' } = {}) {
  const headers = {};
  if (cookie) headers.cookie = cookie;
  if (body !== undefined) headers['content-type'] = type;
  return fetch(base + url, {
    method,
    headers,
    body: body === undefined ? undefined : typeof body === 'string' ? body : JSON.stringify(body),
  });
}

async function login(loginName, haslo) {
  const res = await send('POST', '/logowanie', { body: { login: loginName, haslo } });
  const cookie = res.ok ? res.headers.getSetCookie()[0].split(';')[0] : undefined;
  return { res, cookie };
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

  test('POST bez sesji – 401', async () => {
    const res = await send('POST', '/api/hulajnogi', { body: VALID });
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'NIEZALOGOWANY');
  });

  test('POST jako klient (uprawnienia 0) – 403', async () => {
    const { cookie } = await login('klient', 'haslo-klienta');
    const res = await send('POST', '/api/hulajnogi', { body: VALID, cookie });
    assert.equal(res.status, 403);
  });

  test('logowanie złym hasłem – 401', async () => {
    const { res } = await login('serwisant', 'zle-haslo');
    assert.equal(res.status, 401);
    assert.equal((await res.json()).blad.kod, 'NIEPRAWIDLOWE_DANE');
  });

  test('poprawny login, hasło z dopiskiem – 401 (nie przepuszcza każdego hasła)', async () => {
    const { res, cookie } = await login('serwisant', 'haslo-serwisanta-zle');
    assert.equal(res.status, 401);
    assert.equal(cookie, undefined);
  });

  test('zablokowanie konta po zalogowaniu – POST 403 KONTO_ZABLOKOWANE', async () => {
    const { cookie } = await login('zmienny', 'haslo-zmiennego');
    getDatabase().prepare("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = 'zmienny'").run();
    const res = await send('POST', '/api/hulajnogi', { body: VALID, cookie });
    assert.equal(res.status, 403);
    assert.equal((await res.json()).blad.kod, 'KONTO_ZABLOKOWANE');
    getDatabase().prepare("UPDATE uzytkownicy SET zablokowany = 0 WHERE login = 'zmienny'").run();
  });

  test('zmiana uprawnień po zalogowaniu – POST 403 BRAK_UPRAWNIEN', async () => {
    const { cookie } = await login('zdegradowany', 'haslo-zdegradowanego');
    getDatabase().prepare("UPDATE uzytkownicy SET uprawnienia = 0 WHERE login = 'zdegradowany'").run();
    const res = await send('POST', '/api/hulajnogi', { body: VALID, cookie });
    assert.equal(res.status, 403);
    assert.equal((await res.json()).blad.kod, 'BRAK_UPRAWNIEN');
  });

  test('logowanie bez pól – 400', async () => {
    const res = await send('POST', '/logowanie', { body: { login: 'serwisant' } });
    assert.equal(res.status, 400);
  });

  test('logowanie zablokowanego konta – 403', async () => {
    const { res } = await login('zablokowany', 'haslo-zablokowanego');
    assert.equal(res.status, 403);
    assert.equal((await res.json()).blad.kod, 'KONTO_ZABLOKOWANE');
  });

  test('logowanie poprawnym hasłem – 200 i cookie sesji', async () => {
    const { res, cookie } = await login('serwisant', 'haslo-serwisanta');
    assert.equal(res.status, 200);
    assert.match(cookie, /^scootify-node\.sid=/);
    assert.deepEqual(await res.json(), { komunikat: 'Zalogowano', login: 'serwisant', uprawnienia: 1 });
  });

  test('POST po zalogowaniu – 201, Location i body', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: VALID, cookie });
    assert.equal(res.status, 201);
    const created = await res.json();
    assert.equal(res.headers.get('location'), `/api/hulajnogi/${created.id}`);
    assert.equal(created.kodQr, 'NODE-TEST-1');
    assert.equal(created.status, 'dostepna');
  });

  test('PUT istniejącej – 200 z zaktualizowanym obiektem', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('PUT', '/api/hulajnogi/1', { body: { ...VALID, kodQr: 'TEST-001', bateria: 55 }, cookie });
    assert.equal(res.status, 200);
    assert.equal((await res.json()).bateria, 55);
  });

  test('PUT nieistniejącej – 404', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('PUT', '/api/hulajnogi/999999', { body: VALID, cookie });
    assert.equal(res.status, 404);
  });

  test('niepoprawne wartości – 400 z polami', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: { ...VALID, bateria: 150 }, cookie });
    assert.equal(res.status, 400);
    const { blad } = await res.json();
    assert.equal(blad.kod, 'WALIDACJA');
    assert.ok('bateria' in blad.pola);
  });

  test('zła lista kluczy (nieznane pole, brak wymaganego) – 400', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const { dlugosc, ...bezDlugosci } = VALID;
    const res = await send('POST', '/api/hulajnogi', { body: { ...bezDlugosci, status: 'w_uzyciu' }, cookie });
    assert.equal(res.status, 400);
    const { pola } = (await res.json()).blad;
    assert.ok('dlugosc' in pola);
    assert.ok('status' in pola);
  });

  test('Content-Type text/plain – 415', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: JSON.stringify(VALID), type: 'text/plain', cookie });
    assert.equal(res.status, 415);
  });

  test('niepoprawny JSON – 400', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: '{to nie json', cookie });
    assert.equal(res.status, 400);
    assert.equal((await res.json()).blad.komunikat, 'Nieprawidłowy format JSON.');
  });

  test('nieistniejący modelId – 400 z komunikatem o bazie', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const res = await send('POST', '/api/hulajnogi', { body: { ...VALID, modelId: 999 }, cookie });
    assert.equal(res.status, 400);
    assert.equal((await res.json()).blad.komunikat, 'Sprawdź modelId, strefaId i unikalność kodQr.');
  });

  test('body większe niż 1 MB – 413', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const huge = JSON.stringify({ ...VALID, kodQr: 'A'.repeat(1_100_000) });
    const res = await send('POST', '/api/hulajnogi', { body: huge, cookie });
    assert.equal(res.status, 413);
    assert.equal((await res.json()).blad.kod, 'ZA_DUZE_ZADANIE');
  });

  test('POST na adres z ID – 400', async () => {
    const res = await send('POST', '/api/hulajnogi/5', { body: VALID });
    assert.equal(res.status, 400);
    assert.equal((await res.json()).blad.komunikat, 'POST wykonujemy na /api/hulajnogi (bez ID).');
  });

  test('wylogowanie kończy sesję – kolejny POST 401', async () => {
    const { cookie } = await login('serwisant', 'haslo-serwisanta');
    const out = await send('POST', '/wyloguj', { cookie });
    assert.equal(out.status, 200);
    assert.deepEqual(await out.json(), { komunikat: 'Wylogowano' });
    const res = await send('POST', '/api/hulajnogi', { body: VALID, cookie });
    assert.equal(res.status, 401);
  });
});
