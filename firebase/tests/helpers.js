// Capa mínima sobre el motor de reglas para que las pruebas no dependan de él.
//  - Por defecto: emulador oficial de Realtime Database con @firebase/rules-unit-testing
//    (npm run test:emulator, que lo levanta con `firebase emulators:exec`).
//  - RULES_ENGINE=targaryen: evaluador local de reglas (npm run test:local), sin emulador ni Java.
// Cada operación devuelve una promesa que se rechaza si las reglas la deniegan.
const fs = require('node:fs');
const path = require('node:path');

const RULES_PATH = path.join(__dirname, '..', 'database.rules.json');
const RULES_TEXT = fs.readFileSync(RULES_PATH, 'utf8');
const ENGINE = process.env.RULES_ENGINE === 'targaryen' ? 'targaryen' : 'emulator';

async function createEnv() {
  return ENGINE === 'targaryen' ? targaryenEnv() : emulatorEnv();
}

// ---------------- Emulador oficial ----------------
async function emulatorEnv() {
  const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
  const [host, port] = (process.env.FIREBASE_DATABASE_EMULATOR_HOST || '127.0.0.1:9000').split(':');
  const testEnv = await initializeTestEnvironment({
    projectId: 'demo-musicflame',
    database: { rules: RULES_TEXT, host, port: Number(port) },
  });
  const wrap = (db) => ({
    set: (p, v) => db.ref(p).set(v),
    update: (p, v) => db.ref(p).update(v),
    remove: (p) => db.ref(p).remove(),
    get: (p) => db.ref(p).get(),
  });
  return {
    engine: 'emulator',
    async seed(data) {
      await testEnv.clearDatabase();
      await testEnv.withSecurityRulesDisabled((ctx) => ctx.database().ref().set(data));
    },
    as: (uid) => wrap(uid ? testEnv.authenticatedContext(uid).database() : testEnv.unauthenticatedContext().database()),
    succeeds: (p) => assertSucceeds(p),
    fails: (p) => assertFails(p),
    async close() { await testEnv.cleanup(); },
  };
}

// ---------------- Evaluador local (targaryen) ----------------
function targaryenEnv() {
  const targaryen = require('targaryen');
  const rules = JSON.parse(RULES_TEXT.replace(/^\s*\/\/.*$/gm, '')); // targaryen no admite comentarios
  let db = targaryen.database(rules, {});
  const wrap = (uid) => {
    const auth = uid ? { uid } : null;
    const run = (op) => async () => {
      const res = op(db.as(auth));
      if (!res.allowed) throw new Error('permiso denegado: ' + (res.info || '').split('\n').slice(-6).join(' | '));
      db = res.newDatabase;
    };
    return {
      set: (p, v) => run((u) => u.write(p, v))(),
      update: (p, v) => run((u) => u.update(p, v))(),
      remove: (p) => run((u) => u.write(p, null))(),
      get: async (p) => {
        const res = db.as(auth).read(p);
        if (!res.allowed) throw new Error('lectura denegada');
        return res;
      },
    };
  };
  return {
    engine: 'targaryen',
    async seed(data) { db = targaryen.database(rules, data); },
    as: wrap,
    succeeds: async (p) => { await p; },
    fails: async (p) => {
      try { await p; } catch { return; }
      throw new Error('se esperaba que las reglas lo rechazaran');
    },
    async close() {},
  };
}

module.exports = { createEnv, ENGINE };
