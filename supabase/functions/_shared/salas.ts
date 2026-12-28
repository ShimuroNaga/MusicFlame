// Utilidades compartidas por las Edge Functions del bucket "salas" (modo "En compañía").
//
// Seguridad: la clave publishable del APK NO tiene acceso a Storage. Cada función verifica el
// ID token de Firebase del usuario (firma RS256 con las claves públicas de securetoken, iss, aud,
// exp, sub) y comprueba contra Firebase RTDB si es anfitrión / miembro de la sala. Solo entonces
// usa la service role (que nunca sale del servidor) para firmar URLs o borrar.
//
// Secrets necesarios (supabase secrets set ...):
//   FIREBASE_PROJECT_ID    = musicflame-x-789
//   FIREBASE_DATABASE_URL  = (opcional) https://musicflame-x-789-default-rtdb.firebaseio.com

import { createClient } from "jsr:@supabase/supabase-js@2";

export const BUCKET = "salas";
export const ROOM_RE = /^[A-HJ-NP-Z2-9]{6}$/; // mismo ALPHABET que TogetherManager
export const EXT_ALLOWED = new Set(["mp3", "flac", "ogg", "wav", "m4a", "wma", "aiff", "dsf", "opus"]);
export const UUID_FILE_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\.[a-z0-9]{2,5}$/;

export const PROJECT_ID = Deno.env.get("FIREBASE_PROJECT_ID") ?? "";
export const DB_URL = (Deno.env.get("FIREBASE_DATABASE_URL") ??
  (PROJECT_ID ? `https://${PROJECT_ID}-default-rtdb.firebaseio.com` : "")).replace(/\/+$/, "");

export const admin = createClient(
  Deno.env.get("SUPABASE_URL")!,
  Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
  { auth: { persistSession: false, autoRefreshToken: false } },
);

export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });

/** Lee el cuerpo JSON de un POST. Devuelve Response de error o el objeto. */
export async function readBody(req: Request): Promise<Record<string, unknown> | Response> {
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);
  if (!PROJECT_ID || !DB_URL) return json({ error: "not_configured" }, 500);
  try {
    const b = await req.json();
    if (b === null || typeof b !== "object" || Array.isArray(b)) return json({ error: "bad_request" }, 400);
    return b as Record<string, unknown>;
  } catch {
    return json({ error: "bad_request" }, 400);
  }
}

// ---------------- Verificación del ID token de Firebase ----------------

const JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
let jwksCache: { keys: Record<string, JsonWebKey>; expires: number } | null = null;

async function getKeys(forceRefresh = false): Promise<Record<string, JsonWebKey>> {
  const now = Date.now();
  if (!forceRefresh && jwksCache && jwksCache.expires > now) return jwksCache.keys;
  const r = await fetch(JWKS_URL);
  if (!r.ok) throw new Error("jwks_fetch");
  const body = await r.json();
  const keys: Record<string, JsonWebKey> = {};
  for (const k of body.keys ?? []) if (k.kid) keys[k.kid] = k;
  const m = /max-age=(\d+)/.exec(r.headers.get("cache-control") ?? "");
  const ttl = Math.min(Math.max(m ? Number(m[1]) : 3600, 60), 86400) * 1000;
  jwksCache = { keys, expires: now + ttl };
  return keys;
}

function b64urlToBytes(s: string): Uint8Array<ArrayBuffer> {
  const pad = "=".repeat((4 - (s.length % 4)) % 4);
  const bin = atob(s.replace(/-/g, "+").replace(/_/g, "/") + pad);
  const out = new Uint8Array(new ArrayBuffer(bin.length));
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

const decodeJson = (s: string) => JSON.parse(new TextDecoder().decode(b64urlToBytes(s)));

/** Devuelve el uid (sub) si el token es válido; null en cualquier otro caso. */
export async function verifyFirebaseToken(idToken: string): Promise<string | null> {
  try {
    if (idToken.length < 100 || idToken.length > 4096) return null;
    const parts = idToken.split(".");
    if (parts.length !== 3) return null;
    const header = decodeJson(parts[0]);
    const payload = decodeJson(parts[1]);
    if (header.alg !== "RS256" || typeof header.kid !== "string") return null;

    let keys = await getKeys();
    let jwk = keys[header.kid];
    if (!jwk) { keys = await getKeys(true); jwk = keys[header.kid]; } // rotación de claves
    if (!jwk) return null;

    const key = await crypto.subtle.importKey(
      "jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"],
    );
    const ok = await crypto.subtle.verify(
      "RSASSA-PKCS1-v1_5", key, b64urlToBytes(parts[2]),
      new TextEncoder().encode(parts[0] + "." + parts[1]),
    );
    if (!ok) return null;

    const now = Math.floor(Date.now() / 1000);
    const skew = 60;
    if (payload.iss !== `https://securetoken.google.com/${PROJECT_ID}`) return null;
    if (payload.aud !== PROJECT_ID) return null;
    if (typeof payload.exp !== "number" || payload.exp <= now) return null;
    if (typeof payload.iat === "number" && payload.iat > now + skew) return null;
    if (typeof payload.auth_time === "number" && payload.auth_time > now + skew) return null;
    if (typeof payload.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) return null;
    return payload.sub;
  } catch {
    return null;
  }
}

// ---------------- Firebase RTDB por REST (con el propio token del usuario) ----------------

/** Lee un nodo con el token del usuario, así se aplican las reglas de la base. undefined = error/denegado. */
async function rtdbGet(path: string, idToken: string): Promise<unknown | undefined> {
  try {
    const r = await fetch(`${DB_URL}/${path}.json?auth=${encodeURIComponent(idToken)}`);
    if (!r.ok) return undefined;
    return await r.json(); // null si el nodo no existe
  } catch {
    return undefined;
  }
}

/** true = es el anfitrión; false = no lo es; "gone" = la sala no existe (sin meta). */
export async function hostStatus(room: string, uid: string, idToken: string): Promise<boolean | "gone"> {
  const host = await rtdbGet(`rooms/${room}/meta/hostUid`, idToken);
  if (host === undefined) return false;
  if (host === null) return "gone";
  return host === uid;
}

export async function isMember(room: string, uid: string, idToken: string): Promise<boolean> {
  const m = await rtdbGet(`rooms/${room}/members/${uid}`, idToken);
  return m !== undefined && m !== null && m !== false;
}

/** true si el anfitrión lo nombró propietario de la sala (puede tomar el control y compartir canciones). */
export async function isOwner(room: string, uid: string, idToken: string): Promise<boolean> {
  const o = await rtdbGet(`rooms/${room}/owners/${uid}`, idToken);
  return o !== undefined && o !== null;
}

/** Valida y extrae el id_token y room_code comunes a todas las funciones. */
export function str(v: unknown, max: number): string {
  return typeof v === "string" && v.length <= max ? v : "";
}

/** Lista todos los objetos bajo un prefijo de sala (paginado). */
export async function listRoomObjects(room: string): Promise<{ name: string; size: number }[]> {
  const out: { name: string; size: number }[] = [];
  let offset = 0;
  for (let guard = 0; guard < 50; guard++) {
    const { data, error } = await admin.storage.from(BUCKET).list(room, { limit: 100, offset });
    if (error) throw new Error("list_failed");
    for (const o of data ?? []) {
      if (o.id) out.push({ name: `${room}/${o.name}`, size: Number(o.metadata?.size ?? 0) });
    }
    if (!data || data.length < 100) break;
    offset += 100;
  }
  return out;
}
