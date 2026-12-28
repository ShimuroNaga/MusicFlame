// Widget de amigos: registro, códigos, solicitudes y envío por FCM de "qué estoy escuchando".
//
// Secrets:  FIREBASE_PROJECT_ID=musicflame-x-789
//           FCM_SERVICE_ACCOUNT = JSON completo de una cuenta de servicio de Firebase
// Despliegue: supabase functions deploy friends --no-verify-jwt

import { admin, json, PROJECT_ID, readBody, str, verifyFirebaseToken } from "../_shared/salas.ts";

const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const MAX_FRIENDS = 5;

type Row = Record<string, any>;
const clean = (v: unknown, max: number) => str(v, 500).trim().slice(0, max);
// Anillo y nota: solo se guarda lo que tiene la forma esperada.
const cleanLook = (v: unknown): string => {
  try {
    const o = JSON.parse(str(v, 600));
    const c = Array.isArray(o.c) ? o.c.filter(Number.isInteger).slice(0, 3) : [];
    return JSON.stringify({ c, n: String(o.n ?? "").slice(0, 60) });
  } catch {
    return "";
  }
};
// Mensaje personal: note_a es lo que "a" le escribe a "b", y note_b al revés.
const noteBy = (l: Row, author: string): string => (l.a === author ? l.note_a : l.note_b) ?? "";
const pair = (x: string, y: string) => (x < y ? { a: x, b: y } : { a: y, b: x });

// ---------- FCM HTTP v1 ----------
const b64url = (b: ArrayBuffer | string) => {
  const bytes = typeof b === "string" ? new TextEncoder().encode(b) : new Uint8Array(b);
  let s = "";
  for (const x of bytes) s += String.fromCharCode(x);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
};

let cached: { token: string; expires: number } | null = null;
async function accessToken(): Promise<string> {
  if (cached && cached.expires > Date.now()) return cached.token;
  const sa = JSON.parse(Deno.env.get("FCM_SERVICE_ACCOUNT") ?? "");
  const now = Math.floor(Date.now() / 1000);
  const unsigned = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" })) + "." + b64url(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  }));
  const pem = sa.private_key.replace(/-----[^-]+-----|\s/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${unsigned}.${b64url(sig)}` }),
  });
  if (!r.ok) throw new Error("oauth");
  const body = await r.json();
  cached = { token: body.access_token, expires: Date.now() + 50 * 60_000 };
  return cached.token;
}

// Prioridad ALTA: con NORMAL, Android en reposo (Doze) puede tardar minutos en entregar el aviso.
// Si Android ve que la app manda mensajes de prioridad alta sin mostrar nada, los baja a normal solos.
async function push(to: string | null, data: Record<string, string>) {
  if (!to) return;
  try {
    const r = await fetch(`https://fcm.googleapis.com/v1/projects/${PROJECT_ID}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${await accessToken()}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: { token: to, data, android: { priority: "HIGH", ttl: "600s", collapse_key: data.type === "now" ? `now_${data.uid}`.slice(0, 60) : data.type } } }),
    });
    if (!r.ok) console.error("fcm", r.status);
  } catch (e) {
    console.error("fcm", (e as Error).message);
  }
}

// ---------- datos ----------
async function getUser(uid: string): Promise<Row | null> {
  const { data, error } = await admin.from("friend_users").select("*").eq("uid", uid).maybeSingle();
  if (error) throw error;
  return data;
}

async function links(uid: string): Promise<Row[]> {
  const { data, error } = await admin.from("friendships").select("*").or(`a.eq.${uid},b.eq.${uid}`);
  if (error) throw error;
  return data ?? [];
}

const other = (l: Row, uid: string): string => (l.a === uid ? l.b : l.a);

/** Lo que un amigo aceptado puede ver de [u]. */
const visible = (u: Row) => ({
  uid: u.uid,
  name: u.name,
  phrase: u.phrase,
  look: u.look ?? "",
  title: u.sharing ? u.title : "",
  artist: u.sharing ? u.artist : "",
  playing: u.sharing && u.playing,
  ts: Date.parse(u.updated_at),
  pos: u.sharing ? Number(u.pos_ms ?? 0) : 0,
  avatar_kind: u.avatar_kind ?? "blobatar",
  avatar_url: u.avatar_url ?? "",
  avatar_seed: u.avatar_seed ?? "",
  avatar_rev: Number(u.avatar_rev ?? 0),
});

async function state(uid: string) {
  const me = await getUser(uid);
  const friends = [];
  for (const l of await links(uid)) {
    const u = await getUser(other(l, uid));
    if (!u) continue;
    const base = l.accepted
      ? { ...visible(u), avatar_icon: u.avatar_kind === "icon" ? (u.avatar_icon ?? "") : "", note: noteBy(l, u.uid), my_note: noteBy(l, uid) } : { uid: u.uid, name: u.name };
    friends.push({ ...base, accepted: l.accepted, incoming: !l.accepted && l.requester !== uid, since: l.since });
  }
  return { code: me?.code ?? "", friends };
}

async function notifyFriends(me: Row, mine: Row[]) {
  await Promise.all(mine.filter((l) => l.accepted).map(async (l) => {
    const u = await getUser(other(l, me.uid));
    const v = visible(me);
    await push(u?.fcm_token ?? null, {
      type: "now",
      uid: v.uid,
      name: v.name,
      phrase: v.phrase,
      look: v.look,
      note: noteBy(l, me.uid),
      title: v.title,
      artist: v.artist,
      playing: String(v.playing),
      ts: String(v.ts),
      since: l.since,
      pos: String(v.pos),
      avatar_kind: v.avatar_kind,
      avatar_url: v.avatar_url,
      avatar_seed: v.avatar_seed,
      avatar_rev: String(v.avatar_rev),
    });
  }));
}

const refresh = async (uid: string) => push((await getUser(uid))?.fcm_token ?? null, { type: "refresh" });

Deno.serve(async (req) => {
  const body = await readBody(req);
  if (body instanceof Response) return body;
  const uid = await verifyFirebaseToken(str(body.id_token, 4096));
  if (!uid) return json({ error: "invalid_token" }, 401);
  const action = str(body.action, 20);

  try {
    let me = await getUser(uid);

    if (action === "sync") {
      const fields: Row = {
        name: clean(body.name, 40),
        phrase: clean(body.phrase, 80),
        sharing: body.sharing === "true",
        fcm_token: clean(body.fcm_token, 500) || null,
      };
      if (!fields.sharing) Object.assign(fields, { title: "", artist: "", playing: false, pos_ms: 0 });
      // Icono para el widget del amigo. Los clientes viejos no lo mandan: en ese caso no se toca nada.
      const kind = str(body.avatar_kind, 12);
      let avatarChanged = false;
      if (kind === "google" || kind === "icon" || kind === "blobatar") {
        const url = str(body.avatar_url, 400);
        const icon = str(body.avatar_icon, 16000);
        const avatar = {
          avatar_kind: kind,
          // Solo fotos de cuentas de Google: así nadie puede hacer que el teléfono de un amigo abra otra dirección.
          avatar_url: kind === "google" && /^https:\/\/[a-z0-9-]+\.googleusercontent\.com\//.test(url) ? url : "",
          avatar_icon: kind === "icon" && /^[A-Za-z0-9+\/=]*$/.test(icon) ? icon : "",
          avatar_seed: clean(body.avatar_seed, 40),
        };
        avatarChanged = !me || Object.entries(avatar).some(([k, v]) => me![k] !== v);
        Object.assign(fields, avatar);
        if (avatarChanged) fields.avatar_rev = Date.now();
      }
      // Los clientes viejos no mandan "look": no se toca.
      if (body.look !== undefined) fields.look = cleanLook(body.look);
      // Un mismo teléfono no puede recibir avisos de dos cuentas.
      if (fields.fcm_token) await admin.from("friend_users").update({ fcm_token: null }).eq("fcm_token", fields.fcm_token).neq("uid", uid);
      const changed = !!me && (me.name !== fields.name || me.phrase !== fields.phrase || me.sharing !== fields.sharing || avatarChanged || (fields.look !== undefined && me.look !== fields.look));
      if (me) {
        const { error } = await admin.from("friend_users").update(fields).eq("uid", uid);
        if (error) throw error;
      } else {
        const code = Array.from(crypto.getRandomValues(new Uint8Array(8)), (x) => ALPHABET[x % 32]).join("");
        const { error } = await admin.from("friend_users").insert({ uid, code, ...fields });
        if (error) throw error;
      }
      if (changed) await notifyFriends((await getUser(uid))!, await links(uid));
      return json(await state(uid));
    }

    if (!me) return json({ error: "not_registered" }, 409);

    if (action === "now") {
      if (!me.sharing) return json({ ok: true });
      const pos = Math.floor(Number(clean(body.pos, 12)));
      const next = {
        title: clean(body.title, 120),
        artist: clean(body.artist, 120),
        playing: body.playing === "true",
        pos_ms: Number.isFinite(pos) ? Math.max(0, Math.min(pos, 36_000_000)) : 0,
      };
      // Freno del lado del servidor: como máximo un aviso por segundo (la app reintenta una vez).
      if (Date.now() - Date.parse(me.updated_at) < 1000) return json({ error: "too_fast" }, 429);
      const { error } = await admin.from("friend_users").update({ ...next, updated_at: new Date().toISOString() }).eq("uid", uid);
      if (error) throw error;
      await notifyFriends((await getUser(uid))!, await links(uid));
      return json({ ok: true });
    }

    if (action === "add") {
      const code = clean(body.code, 8).toUpperCase();
      const { data: target } = await admin.from("friend_users").select("*").eq("code", code).maybeSingle();
      if (!target || target.uid === uid) return json({ error: "not_found" }, 404);
      const mine = await links(uid);
      if (!mine.some((l) => other(l, uid) === target.uid)) {
        if (mine.length >= MAX_FRIENDS || (await links(target.uid)).length >= MAX_FRIENDS) return json({ error: "limit" }, 409);
        const { error } = await admin.from("friendships").insert({ ...pair(uid, target.uid), requester: uid });
        if (error) throw error;
        await push(target.fcm_token ?? null, { type: "request", name: me.name });
      }
      return json(await state(uid));
    }

    if (action === "respond" || action === "remove" || action === "since") {
      const friend = clean(body.friend, 128);
      const link = (await links(uid)).find((l) => other(l, uid) === friend);
      if (!link) return json({ error: "not_found" }, 404);
      const where = { a: link.a, b: link.b };
      if (action === "remove" || (action === "respond" && body.accept !== "true")) {
        await admin.from("friendships").delete().match(where);
      } else if (action === "respond") {
        if (link.requester === uid) return json({ error: "forbidden" }, 403);
        await admin.from("friendships").update({ accepted: true, since: new Date().toISOString().slice(0, 10) }).match(where);
      } else {
        const since = clean(body.since, 10);
        if (!link.accepted || !/^\d{4}-\d{2}-\d{2}$/.test(since) || !(Date.parse(since) <= Date.now() + 86_400_000)) {
          return json({ error: "bad_request" }, 400);
        }
        await admin.from("friendships").update({ since }).match(where);
      }
      await refresh(friend);
      return json(await state(uid));
    }

    if (action === "note") {
      const friend = clean(body.friend, 128);
      const link = (await links(uid)).find((l) => other(l, uid) === friend);
      if (!link || !link.accepted) return json({ error: "not_found" }, 404);
      const note = clean(body.note, 60);
      const { error } = await admin.from("friendships")
        .update(link.a === uid ? { note_a: note } : { note_b: note })
        .match({ a: link.a, b: link.b });
      if (error) throw error;
      await refresh(friend);
      return json(await state(uid));
    }

    if (action === "delete") {
      const mine = await links(uid);
      await admin.from("friend_users").delete().eq("uid", uid); // las amistades se borran en cascada
      await Promise.all(mine.map((l) => refresh(other(l, uid))));
      return json({ ok: true });
    }

    return json({ error: "bad_request" }, 400);
  } catch (e) {
    console.error("friends:", (e as Error).message);
    return json({ error: "server" }, 500);
  }
});
