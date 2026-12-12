const { randomBytes } = require('node:crypto');
// Wynik wklej do JWT_SECRET_B64 w konfiguracji uruchomieniowej. Nie dodawaj go do Gita.
console.log(randomBytes(32).toString('base64'));
