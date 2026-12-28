// Entrega una URL de subida firmada para el bucket "salas". El anfitrión o un propietario de la sala.
//
// Entrada:  POST { id_token, room_code, ext }
// Salida:   { path, signed_url, token }  (el cliente hace PUT del archivo a signed_url)
//
// Despliegue:
//   supabase secrets set FIREBASE_PROJECT_ID=musicflame-x-789
//   supabase functions deploy salas-upload-url --no-verify-jwt
//   supabase db push
// (--no-verify-jwt porque la seguridad la da el ID token de Firebase, no el JWT de Supabase)

import {
  admin, BUCKET, EXT_ALLOWED, ROOM_RE, hostStatus, isOwner, json, listRoomObjects, readBody, str, verifyFirebaseToken,
} from "../_shared/salas.ts";

const MAX_FILES_PER_ROOM = 30;

Deno.serve(async (req) => {
  const body = await readBody(req);
  if (body instanceof Response) return body;

  const idToken = str(body.id_token, 4096);
  const room = str(body.room_code, 6);
  const ext = str(body.ext, 8).toLowerCase();
  if (!idToken || !ROOM_RE.test(room) || !EXT_ALLOWED.has(ext)) return json({ error: "bad_request" }, 400);

  const uid = await verifyFirebaseToken(idToken);
  if (!uid) return json({ error: "invalid_token" }, 401);

  const host = await hostStatus(room, uid, idToken);
  if (host === "gone" || (!host && !(await isOwner(room, uid, idToken)))) return json({ error: "forbidden" }, 403);

  try {
    const existing = await listRoomObjects(room);
    if (existing.length >= MAX_FILES_PER_ROOM) return json({ error: "room_full" }, 429);

    // La ruta la decide el servidor: el cliente no puede elegirla.
    const path = `${room}/${crypto.randomUUID()}.${ext}`;
    const { data, error } = await admin.storage.from(BUCKET).createSignedUploadUrl(path);
    if (error || !data) {
      console.error("salas-upload-url: createSignedUploadUrl", error?.message);
      return json({ error: "storage" }, 502);
    }
    return json({ path, signed_url: data.signedUrl, token: data.token });
  } catch (e) {
    console.error("salas-upload-url:", (e as Error).message);
    return json({ error: "server" }, 500);
  }
});
