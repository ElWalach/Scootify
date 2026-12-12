// Token trzymany tylko w pamięci strony: po przeładowaniu trzeba zalogować się ponownie.
// Nie zapisujemy go w localStorage/sessionStorage, bo każdy skrypt na stronie mógłby go odczytać.
let accessToken = null;
let editingId = null;

const $ = (id) => document.getElementById(id);

async function callApi(url, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  const res = await fetch(url, { ...options, headers, cache: 'no-store' });
  const body = await res.json().catch(() => ({}));
  if (!res.ok) {
    const pola = Object.entries(body.blad?.pola ?? {}).map(([k, v]) => `${k}: ${v}`).join('; ');
    throw new Error(`HTTP ${res.status}: ${body.blad?.komunikat || 'Błąd'}${pola ? ` (${pola})` : ''}`);
  }
  return body;
}

// Dane z API wstawiamy wyłącznie przez textContent – nigdy innerHTML.
function renderRow(scooter) {
  const tr = document.createElement('tr');
  const values = [scooter.id, scooter.kodQr, scooter.model, scooter.strefa, `${scooter.bateria}%`, scooter.szerokosc, scooter.dlugosc];
  for (const value of values) {
    const td = document.createElement('td');
    td.textContent = String(value);
    tr.append(td);
  }
  const actions = document.createElement('td');
  const edit = document.createElement('button');
  edit.type = 'button';
  edit.textContent = 'Edytuj';
  edit.addEventListener('click', () => startEdit(scooter));
  actions.append(edit);
  tr.append(actions);
  return tr;
}

async function loadScooters() {
  try {
    const list = await callApi('/api/hulajnogi');
    document.querySelector('#scooters tbody').replaceChildren(...list.map(renderRow));
  } catch (err) {
    $('status').textContent = err.message;
  }
}

function startEdit(scooter) {
  editingId = scooter.id;
  $('kodQr').value = scooter.kodQr;
  $('modelId').value = scooter.modelId;
  $('strefaId').value = scooter.strefaId;
  $('bateria').value = scooter.bateria;
  $('szerokosc').value = scooter.szerokosc;
  $('dlugosc').value = scooter.dlugosc;
  $('formTitle').textContent = `Edytuj hulajnogę #${scooter.id}`;
  $('result').textContent = '';
}

function resetForm() {
  $('scooterForm').reset();
  editingId = null;
  $('formTitle').textContent = 'Dodaj hulajnogę';
}

$('loginForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  try {
    const body = await callApi('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ login: $('login').value, haslo: $('haslo').value }),
    });
    accessToken = body.accessToken;
    $('haslo').value = '';
    $('status').textContent = `Zalogowano: ${body.user.login}, uprawnienia: ${body.user.uprawnienia}, token: ${body.expiresIn / 60} min`;
  } catch (err) {
    $('status').textContent = err.message;
  }
});

$('logoutBtn').addEventListener('click', () => {
  accessToken = null;
  $('status').textContent = 'Wylogowano lokalnie (token nadal ważny do exp)';
});

$('scooterForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  const data = {
    kodQr: String($('kodQr').value),
    modelId: Number($('modelId').value),
    strefaId: Number($('strefaId').value),
    bateria: Number($('bateria').value),
    szerokosc: Number($('szerokosc').value),
    dlugosc: Number($('dlugosc').value),
  };
  const method = editingId ? 'PUT' : 'POST';
  const url = editingId ? `/api/hulajnogi/${editingId}` : '/api/hulajnogi';
  try {
    const saved = await callApi(url, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(data),
    });
    $('result').textContent = `${method}: zapisano hulajnogę nr ${saved.id}`;
    resetForm();
    await loadScooters();
  } catch (err) {
    $('result').textContent = err.message;
  }
});

$('cancelEdit').addEventListener('click', () => {
  resetForm();
  $('result').textContent = '';
});

$('refreshBtn').addEventListener('click', loadScooters);

loadScooters();
