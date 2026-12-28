// Borra archivos del bucket "salas".
//   - { id_token, room_code }              -> borra TODA la carpeta de la sala (solo anfitrión).
//   - { id_token, room_code, path }        -> borra UN archivo (anfitrión o propietario; o cualquiera con token
//                                             válido si la sala ya no existe en Firebase, para limpiar
//                                             huérfanos de sesiones anteriores: exige conocer el UUID).
//
// Despliegue:
//   supabase secrets set FIREBASE_PROJECT_ID=musicflame-x-789
//   supabase functions deploy salas-delete --no-verify-jwt

import { admin, BUCKET, ROOM_RE, UUID_FILE_RE, hostStatus, isOwner, json, listRoomObjects, readBody, str, verifyFirebaseToken } from "../_shared/salas.ts";

Deno.serve(async (req) => {
  const body = await readBody(req);
  if (body instanceof Response) return body;

  const idToken = str(body.id_token, 4096);
  const room = str(body.room_code, 6);
  const path = body.path === undefined ? "" : str(body.path, 120);
  if (!idToken || !ROOM_RE.test(room) || (body.path !== undefined && !path)) return json({ error: "bad_request" }, 400);

  const uid = await verifyFirebaseToken(idToken);
  if (!uid) return json({ error: "invalid_token" }, 401);

  const status = await hostStatus(room, uid, idToken);

  try {
    if (path) {
      const file = path.startsWith(room + "/") ? path.slice(room.length + 1) : "";
      if (path.includes("..") || !UUID_FILE_RE.test(file)) return json({ error: "bad_request" }, 400);
      if (status !== true && status !== "gone" && !(await isOwner(room, uid, idToken))) return json({ error: "forbidden" }, 403);
      const { error } = await admin.storage.from(BUCKET).remove([path]);
      if (error) return json({ error: "storage" }, 502);
      return json({ deleted: 1 });
    }

    if (status !== true) return json({ error: "forbidden" }, 403);
    const objs = await listRoomObjects(room);
    if (objs.length === 0) return json({ deleted: 0 });
    const { error } = await admin.storage.from(BUCKET).remove(objs.map((o) => o.name));
    if (error) return json({ error: "storage" }, 502);
    return json({ deleted: objs.length });
  } catch (e) {
    console.error("salas-delete:", (e as Error).message);
    return json({ error: "server" }, 500);
  }
});
