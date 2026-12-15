# Despliega el widget de amigos. Ejecutar en la raiz del repo (PowerShell).
# Antes: supabase secrets set FCM_SERVICE_ACCOUNT=... (ver instrucciones).
$ErrorActionPreference = "Stop"
supabase secrets set FIREBASE_PROJECT_ID=musicflame-x-789
supabase db push
supabase functions deploy friends --no-verify-jwt
