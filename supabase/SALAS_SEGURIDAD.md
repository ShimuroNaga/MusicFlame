# Seguridad del bucket "salas"

La clave publishable (en el APK) no tiene acceso a Storage. Todo pasa por Edge Functions que verifican
el ID token de Firebase del usuario y su rol en la sala (leyendo Firebase RTDB con su propio token).

| Función | Quién | Qué hace |
|---|---|---|
| `salas-upload-url` | anfitrión | URL firmada de subida; ruta `{CODIGO}/{uuid}.{ext}` elegida por el servidor; máx. 30 archivos por sala |
| `salas-download-url` | miembro | URL firmada de descarga (120 s) |
| `salas-delete` | anfitrión | borra la carpeta de la sala o un archivo (`path`); un archivo de una sala ya inexistente se puede limpiar con token válido |
| `salas-usage` | autenticado | solo totales (bytes, archivos) |

## Despliegue
```
supabase secrets set FIREBASE_PROJECT_ID=musicflame-x-789
supabase functions deploy salas-upload-url --no-verify-jwt
supabase functions deploy salas-download-url --no-verify-jwt
supabase functions deploy salas-delete --no-verify-jwt
supabase functions deploy salas-usage --no-verify-jwt
supabase db push
```
(`FIREBASE_DATABASE_URL` es opcional; por defecto `https://<project-id>-default-rtdb.firebaseio.com`.)

## Verificar el cierre
Con la clave publishable, las tres deben responder 4xx:
```
curl -i -X POST "$SUPABASE_URL/storage/v1/object/list/salas" -H "apikey: $KEY" -H "Content-Type: application/json" -d '{"prefix":"","limit":10}'
curl -i -X POST "$SUPABASE_URL/storage/v1/object/salas/ABC234/x.mp3" -H "apikey: $KEY" -H "Content-Type: audio/mpeg" --data-binary @x.mp3
curl -i -X DELETE "$SUPABASE_URL/storage/v1/object/salas/ABC234/x.mp3" -H "apikey: $KEY"
```
Y las funciones sin token válido deben responder 401:
```
curl -i -X POST "$SUPABASE_URL/functions/v1/salas-upload-url" -H "Content-Type: application/json" -d '{"id_token":"x","room_code":"ABC234","ext":"mp3"}'
```
