// Entrega una URL de descarga firmada (TTL corto). Solo MIEMBROS de la sala.
//
// Entrada:  POST { id_token, room_code, path }
// Salida:   { signed_url }
//
// Despliegue:
//   supabase secrets set FIREBASE_PROJECT_ID=musicflame-x-789
//   supabase functions deploy salas-download-url --no-verify-jwt

import { admin, BUCKET, ROOM_RE, UUID_FILE_RE, isMember, json, readBody, str, verifyFirebaseToken } from "../_shared/salas.ts";

const TTL_SECONDS = 120;

Deno.serve(async (req) => {
  const body = await readBody(req);
  if (body instanceof Response) return body;

  const idToken = str(body.id_token, 4096);
  const room = str(body.room_code, 6);
  const path = str(body.path, 120);
  if (!idToken || !ROOM_RE.test(room) || !path) return json({ error: "bad_request" }, 400);

  // La ruta debe ser exactamente "{CODIGO}/{uuid}.{ext}" de esa sala: sin "..", sin subcarpetas.
  const file = path.startsWith(room + "/") ? path.slice(room.length + 1) : "";
  if (path.includes("..") || !UUID_FILE_RE.test(file)) return json({ error: "bad_request" }, 400);

  const uid = await verifyFirebaseToken(idToken);
  if (!uid) return json({ error: "invalid_token" }, 401);
  if (!(await isMember(room, uid, idToken))) return json({ error: "forbidden" }, 403);

  const { data, error } = await admin.storage.from(BUCKET).createSignedUrl(path, TTL_SECONDS);
  if (error || !data) return json({ error: "not_found" }, 404);
  return json({ signed_url: data.signedUrl });
});
