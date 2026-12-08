// Pruebas de firebase/database.rules.json. Ver helpers.js para elegir motor (emulador o targaryen).
const { test, before, after, beforeEach } = require('node:test');
const assert = require('node:assert/strict');
const { createEnv } = require('./helpers');

const CODE = 'ABC234';
const T = 1_700_000_000_000;
const MAX_MEMBERS = 8; // = TogetherManager.MAX_MEMBERS = número de slots de las reglas

let env;
before(async () => { env = await createEnv(); });
after(async () => { await env.close(); });

// ---------- Datos de prueba ----------
const member = (slot, online = true) => ({ name: 'U' + slot, online, joinedAt: T + slot, slot: String(slot) });

/** Sala con los uids dados (el primero es el anfitrión y ocupa el slot 0). */
function room(uids, { offline = [], owners = [uids[0]], controller, extra = {} } = {}) {
  const r = {
    meta: { hostUid: uids[0], hostName: 'Host', createdAt: T, ...(controller ? { controllerUid: controller } : {}) },
    members: {}, slots: {}, owners: {},
    ...extra,
  };
  uids.forEach((u, i) => {
    r.members[u] = member(i, !offline.includes(u));
    r.slots[String(i)] = u;
  });
  owners.forEach((u) => { r.owners[u] = { name: 'U ' + u, since: T }; });
  return { rooms: { [CODE]: r } };
}
const guests = (n) => ['host', ...Array.from({ length: n - 1 }, (_, i) => 'g' + (i + 1))];
const R = (p = '') => `rooms/${CODE}${p ? '/' + p : ''}`;

/** Igual que registerPresence() de la app: prueba slot 0..7 con una actualización atómica. */
async function join(uid, code = CODE, avatar) {
  const api = env.as(uid);
  for (let n = 0; n < MAX_MEMBERS; n++) {
    const upd = {
      [`slots/${n}`]: uid,
      [`members/${uid}/name`]: 'Nuevo',
      [`members/${uid}/online`]: true,
      [`members/${uid}/joinedAt`]: T + 100,
      [`members/${uid}/slot`]: String(n),
    };
    if (avatar) upd[`members/${uid}/avatar`] = avatar;
    try { await api.update(`rooms/${code}`, upd); return n; } catch { /* slot ocupado o rechazo */ }
  }
  return -1;
}

const state = (over = {}) => ({
  title: 'Canción', artist: 'Artista', duration: 180000, isPlaying: true, positionMs: 1000,
  updatedAt: T, trackId: 'cancion|artista', addedBy: 'g1', addedByName: 'G1', ...over,
});
const queueItem = (by = 'g1', over = {}) => ({ title: 'T', artist: 'A', duration: 1, addedBy: by, addedByName: 'N', pos: 1, addedAt: T, ...over });

// =====================================================================
// Tope de miembros
// =====================================================================
test('entran 8 miembros seguidos y el 9.º es rechazado', async () => {
  await env.seed({});
  // El anfitrión crea la sala (igual que createRoom en la app) y entra.
  await env.succeeds(env.as('host').set(R('meta'), { hostUid: 'host', hostName: 'Host', createdAt: T }));
  await env.succeeds(env.as('host').set(R('owners/host'), { name: 'Host', since: T }));
  assert.equal(await join('host'), 0);
  for (let i = 1; i < MAX_MEMBERS; i++) assert.ok((await join('g' + i)) >= 0, `el miembro ${i + 1} debía entrar`);
  assert.equal(await join('g8'), -1, 'el miembro 9 debía ser rechazado');
});

test('sala con 7 en línea: el 8.º entra', async () => {
  await env.seed(room(guests(7)));
  assert.equal(await join('g7'), 7);
});

test('sala con 8 en línea: el 9.º es rechazado', async () => {
  await env.seed(room(guests(8)));
  assert.equal(await join('g8'), -1);
});

test('si alguien sale (borra su miembro) queda un lugar libre', async () => {
  await env.seed(room(guests(8)));
  await env.succeeds(env.as('g3').remove(R('members/g3')));
  assert.equal(await join('g8'), 3);
});

test('una conexión caída (offline) no bloquea: su slot se puede reclamar', async () => {
  await env.seed(room(guests(8), { offline: ['g5'] }));
  assert.equal(await join('g8'), 5);
});

test('un miembro que reconecta conserva su slot', async () => {
  await env.seed(room(guests(8), { offline: ['g2'] }));
  assert.equal(await join('g2'), 2);
});

test('no se puede escribir un miembro nuevo sin slot', async () => {
  await env.seed(room(guests(3)));
  await env.fails(env.as('x1').set(R('members/x1'), { name: 'X', online: true, joinedAt: T }));
});

test('no se puede entrar a members/ declarando un slot sin reclamarlo en slots/', async () => {
  await env.seed(room(guests(8)));
  // Sala llena: el atacante escribe solo su miembro con un slot cualquiera, sin tocar slots/.
  await env.fails(env.as('x1').set(R('members/x1'), { name: 'X', online: true, joinedAt: T, slot: '0' }));
  await env.fails(env.as('x1').update(R(), { 'members/x1/name': 'X', 'members/x1/online': true, 'members/x1/joinedAt': T, 'members/x1/slot': '3' }));
  // Y con un slot libre pero sin reclamarlo.
  await env.seed(room(guests(3)));
  await env.fails(env.as('x1').set(R('members/x1'), { name: 'X', online: true, joinedAt: T, slot: '5' }));
});

test('el slot declarado debe cumplir ^[0-7]$ exacto (no "0abc")', async () => {
  await env.seed(room(guests(2)));
  await env.fails(env.as('x1').update(R(), { 'slots/0': 'x1', 'members/x1/name': 'X', 'members/x1/online': true, 'members/x1/joinedAt': T, 'members/x1/slot': '0abc' }));
});

test('no se puede reclamar el slot de alguien en línea ni a nombre de otro', async () => {
  await env.seed(room(guests(3)));
  await env.fails(env.as('x1').set(R('slots/1'), 'x1'));            // slot 1 ocupado y en línea
  await env.fails(env.as('x1').set(R('slots/5'), 'otro'));          // a nombre de otro uid
  await env.fails(env.as('x1').set(R('slots/8'), 'x1'));            // fuera del rango 0-7
});

test('un miembro no puede declarar un slot que no es suyo', async () => {
  await env.seed(room(guests(3)));
  await env.fails(env.as('g1').set(R('members/g1/slot'), '2'));
});

test('un expulsado no puede volver a entrar a esa sala', async () => {
  await env.seed(room(guests(3), { extra: { banned: { x1: true } } }));
  assert.equal(await join('x1'), -1);
});

// =====================================================================
// Avatar y campos extra
// =====================================================================
test('avatar de 25 000 caracteres (peor caso medido) entra; uno sobredimensionado no', async () => {
  await env.seed(room(guests(3)));
  await env.succeeds(env.as('g1').set(R('members/g1/avatar'), 'a'.repeat(25000)));
  await env.fails(env.as('g1').set(R('members/g1/avatar'), 'a'.repeat(30001)));
  await env.fails(env.as('g2').set(R('members/g2/avatar'), 123));
});

test('unirse con avatar sobredimensionado es rechazado', async () => {
  await env.seed(room(guests(3)));
  assert.equal(await join('x1', CODE, 'a'.repeat(30001)), -1);
});

test('campos extra son rechazados en members, meta, state, queue y en la sala', async () => {
  await env.seed(room(guests(3), { owners: ['host', 'g1'], controller: 'g1', extra: { state: state(), queue: { q1: queueItem('g1') } } }));
  await env.fails(env.as('g2').set(R('members/g2/foo'), 1));
  await env.fails(env.as('host').set(R('meta/foo'), 1));
  await env.fails(env.as('g1').set(R('state/foo'), 1));
  await env.fails(env.as('g1').set(R('queue/q2'), queueItem('g1', { foo: 1 })));
  await env.fails(env.as('host').set(R('zzz'), 1));
  await env.fails(env.as('host').set(R('owners/g2'), { name: 'a', since: T, foo: 1 }));
  await env.fails(env.as('g1').set(R('skipVotes/g1'), 12345));
});

test('tipos y longitudes inválidos son rechazados', async () => {
  await env.seed(room(guests(3), { owners: ['host', 'g1'], controller: 'g1' }));
  await env.fails(env.as('g1').set(R('members/g1/name'), 'x'.repeat(41)));
  await env.fails(env.as('g1').set(R('members/g1/online'), 'si'));
  await env.fails(env.as('g1').set(R('state'), state({ positionMs: 'mucho' })));
  await env.fails(env.as('g1').set(R('state'), state({ isPlaying: 1 })));
  await env.fails(env.as('g1').set(R('queue/q9'), queueItem('g1', { duration: 'larga' })));
  await env.fails(env.as('g1').set(R('queue/q9'), queueItem('g1', { title: 'x'.repeat(201) })));
});

test('state.filePath solo acepta rutas de ESTA sala con el formato del servidor', async () => {
  await env.seed(room(guests(3), { owners: ['host', 'g1'], controller: 'g1' }));
  const uuid = 'f47ac10b-58cc-4372-a567-0e02b2c3d479';
  await env.succeeds(env.as('g1').set(R('state'), state({ filePath: `${CODE}/${uuid}.mp3` })));
  await env.fails(env.as('g1').set(R('state'), state({ filePath: `ZZZ234/${uuid}.mp3` })));
  await env.fails(env.as('g1').set(R('state'), state({ filePath: `${CODE}/../${uuid}.mp3` })));
  await env.fails(env.as('g1').set(R('state'), state({ filePath: `${CODE}/archivo.mp3` })));
});

test('el código de sala debe tener el formato válido y toda sala necesita meta', async () => {
  await env.seed({});
  await env.fails(env.as('u1').set('rooms/abc/meta', { hostUid: 'u1', hostName: 'U', createdAt: T }));
  await env.fails(env.as('u1').set('rooms/XYZ789/members/u1', member(0)));
});

// =====================================================================
// Permisos de anfitrión / propietarios / lectura
// =====================================================================
test('un no-anfitrión no puede escribir meta, owners ni banned', async () => {
  await env.seed(room(guests(4), { owners: ['host', 'g1'] }));
  await env.fails(env.as('g2').set(R('meta/hostName'), 'Mio'));
  await env.fails(env.as('g2').set(R('meta/hostUid'), 'g2'));       // el host está en línea
  await env.fails(env.as('g2').set(R('owners/g2'), { name: 'g2', since: T }));
  await env.fails(env.as('g1').set(R('owners/g3'), { name: 'g3', since: T })); // propietario ≠ anfitrión
  await env.fails(env.as('g2').set(R('banned/g3'), true));
  await env.fails(env.as('g1').set(R('banned/g3'), true));
  await env.fails(env.as('g2').remove(R('meta')));
});

test('un no-miembro no lee chat, state, queue ni members; un miembro sí', async () => {
  await env.seed(room(guests(3), { extra: { chat: { m1: { uid: 'g1', at: T, text: 'hola' } }, state: state(), queue: { q1: queueItem('g1') } } }));
  for (const p of ['chat', 'state', 'queue', 'members', 'owners', 'skipVotes', 'chatMuted']) {
    await env.fails(env.as('intruso').get(R(p)));
    await env.succeeds(env.as('g1').get(R(p)));
  }
  await env.fails(env.as(null).get(R('meta')));
  await env.succeeds(env.as('intruso').get(R('meta')));   // meta es legible por cualquier autenticado
});

// =====================================================================
// Flujos legítimos que ya existían
// =====================================================================
test('crear sala, unirse y chatear', async () => {
  await env.seed({});
  await env.succeeds(env.as('u1').set('rooms/XYZ789/meta', { hostUid: 'u1', hostName: 'U1', createdAt: T }));
  await env.succeeds(env.as('u1').set('rooms/XYZ789/owners/u1', { name: 'U1', since: T }));
  assert.equal(await join('u1', 'XYZ789'), 0);
  assert.equal(await join('u2', 'XYZ789'), 1);
  await env.succeeds(env.as('u2').set('rooms/XYZ789/chat/m1', { uid: 'u2', name: 'U2', text: 'hola', at: T }));
  await env.succeeds(env.as('u2').set('rooms/XYZ789/members/u2/name', 'Otro nombre'));
  await env.succeeds(env.as('u2').set('rooms/XYZ789/members/u2/missing', 'cancion|artista'));
  await env.succeeds(env.as('u2').remove('rooms/XYZ789/members/u2/missing'));
});

test('ascenso de anfitrión cuando el anfitrión está desconectado', async () => {
  await env.seed(room(guests(3), { owners: ['host', 'g1'], offline: ['host'] }));
  await env.succeeds(env.as('g1').set(R('meta/hostUid'), 'g1'));
  await env.fails(env.as('g2').set(R('meta/hostUid'), 'g2'));  // g2 no es propietario
});

test('traspaso de anfitrión por el anfitrión', async () => {
  await env.seed(room(guests(3), { owners: ['host'] }));
  await env.succeeds(env.as('host').set(R('owners/g1'), { name: 'G1', since: T }));
  await env.succeeds(env.as('host').set(R('meta/hostName'), 'G1'));
  await env.succeeds(env.as('host').set(R('meta/hostUid'), 'g1'));
});

test('tomar el control, publicar estado, cola, orden y votos', async () => {
  await env.seed(room(guests(4), { owners: ['host', 'g1', 'g2'] }));
  await env.succeeds(env.as('g1').set(R('meta/controllerUid'), 'g1'));
  await env.fails(env.as('g2').set(R('meta/controllerUid'), 'g2'));        // ocupado y el otro está en línea
  await env.succeeds(env.as('g1').set(R('state'), state()));
  await env.fails(env.as('g2').set(R('state'), state()));                  // solo el controlador publica
  await env.succeeds(env.as('g1').update(R('state'), { positionMs: 5000, updatedAt: T + 1 }));
  await env.succeeds(env.as('g2').set(R('queue/q1'), queueItem('g2')));
  await env.fails(env.as('g3').set(R('queue/q2'), queueItem('g3')));      // g3 no es propietario
  await env.succeeds(env.as('g1').set(R('queue/q1/pos'), 5));             // otro propietario reordena
  await env.succeeds(env.as('g2').remove(R('queue/q1')));                 // y el dueño la quita
  await env.succeeds(env.as('g2').set(R('skipVotes/g2'), 'cancion|artista'));
  await env.fails(env.as('g2').set(R('skipVotes/g1'), 'otro'));            // cada quien el suyo (g1 es el controlador)
  await env.fails(env.as('g3').set(R('skipVotes/g3'), 'x'));               // y solo si es propietario
  await env.succeeds(env.as('g1').remove(R('skipVotes')));                 // el controlador limpia
  await env.succeeds(env.as('g1').remove(R('meta/controllerUid')));       // y suelta el control
});

test('chat: borrar lo propio, moderar y silenciar', async () => {
  await env.seed(room(guests(4), { owners: ['host', 'g1'], extra: { chat: {
    m1: { uid: 'g2', name: 'G2', text: 'hola', at: T },
    m2: { uid: 'g3', name: 'G3', text: 'ey', at: T, replyId: 'm1', replyUid: 'g2', replyName: 'G2', replyText: 'hola' },
  } } }));
  await env.fails(env.as('g3').remove(R('chat/m1')));      // ajeno
  await env.succeeds(env.as('g2').remove(R('chat/m1')));   // propio
  await env.succeeds(env.as('g1').remove(R('chat/m2')));   // un propietario borra cualquiera
  // Un propietario silencia a g3 (con aviso del sistema) y g3 ya no puede escribir.
  await env.succeeds(env.as('g1').update(R(), {
    'chatMuted/g3': true,
    'chat/s1': { uid: 'g1', name: 'G1', type: 'sys', event: 'mute', text: 'G3', at: T },
  }));
  await env.fails(env.as('g3').set(R('chat/m3'), { uid: 'g3', name: 'G3', text: 'x', at: T }));
  await env.fails(env.as('g2').set(R('chat/s2'), { uid: 'g2', name: 'G2', type: 'sys', event: 'mute', text: 'x', at: T })); // no propietario
  await env.fails(env.as('g1').set(R('chatMuted/host'), true));  // nunca a un propietario
  await env.succeeds(env.as('g1').update(R(), { 'chatMuted/g3': null }));
});

test('expulsar a un miembro y cerrar la sala (anfitrión)', async () => {
  await env.seed(room(guests(4), { owners: ['host', 'g1'], controller: 'g1', extra: { state: state(), queue: { q1: queueItem('g1') } } }));
  await env.succeeds(env.as('host').update(R(), {
    'banned/g1': true, 'members/g1': null, 'owners/g1': null, 'queue/q1': null,
    state: null, skipVotes: null, 'meta/controllerUid': null,
  }));
  assert.equal(await join('g1'), -1);                         // ya no puede volver
  await env.succeeds(env.as('g1').get(R('banned/g1')));       // pero lee que está expulsado
  await env.fails(env.as('g2').get(R('banned/g1')));
  await env.fails(env.as('g2').remove(R()));                  // otro miembro no puede cerrarla
  await env.succeeds(env.as('host').remove(R()));            // el anfitrión sí
});

test('un miembro sale: quita su propiedad y su nodo, y no puede borrar la sala', async () => {
  await env.seed(room(guests(3), { owners: ['host', 'g1'] }));
  await env.succeeds(env.as('g1').remove(R('owners/g1')));
  await env.succeeds(env.as('g1').remove(R('members/g1')));
  await env.fails(env.as('g2').remove(R()));
});
