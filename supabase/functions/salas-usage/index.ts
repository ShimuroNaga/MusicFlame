// Espacio ocupado en el bucket "salas" (lo muestra Ajustes). Cualquier usuario autenticado en Firebase.
// Devuelve solo totales, nunca nombres de archivo ni rutas.
//
// Entrada: POST { id_token }      Salida: { bytes, files }
//
// Despliegue:
//   supabase secrets set FIREBASE_PROJECT_ID=musicflame-x-789
//   supabase functions deploy salas-usage --no-verify-jwt

import { admin, BUCKET, json, readBody, str, verifyFirebaseToken } from "../_shared/salas.ts";

Deno.serve(async (req) => {
  const body = await readBody(req);
  if (body instanceof Response) return body;
  const idToken = str(body.id_token, 4096);
  if (!idToken) return json({ error: "bad_request" }, 400);
  if (!(await verifyFirebaseToken(idToken))) return json({ error: "invalid_token" }, 401);

  try {
    let bytes = 0, files = 0;
    const folders = [""];
    let visited = 0;
    while (folders.length && visited < 200) {
      const prefix = folders.shift()!;
      visited++;
      for (let offset = 0; offset < 5000; offset += 100) {
        const { data, error } = await admin.storage.from(BUCKET).list(prefix, { limit: 100, offset });
        if (error) throw new Error("list_failed");
        for (const o of data ?? []) {
          if (!o.id) folders.push(prefix ? `${prefix}/${o.name}` : o.name);
          else { files++; bytes += Number(o.metadata?.size ?? 0); }
        }
        if (!data || data.length < 100) break;
      }
    }
    return json({ bytes, files });
  } catch (e) {
    console.error("salas-usage:", (e as Error).message);
    return json({ error: "server" }, 500);
  }
});
