# Despliega las funciones del bucket "salas". Ejecutar en la raiz del repo (PowerShell).
# Requisitos: Supabase CLI instalado, `supabase login` y `supabase link --project-ref <tu-ref>` ya hechos.
$ErrorActionPreference = "Stop"
supabase secrets set FIREBASE_PROJECT_ID=musicflame-x-789
supabase functions deploy salas-upload-url --no-verify-jwt
supabase functions deploy salas-download-url --no-verify-jwt
supabase functions deploy salas-delete --no-verify-jwt
supabase functions deploy salas-usage --no-verify-jwt
supabase db push
Write-Host "Listo: funciones de salas desplegadas y bucket cerrado."
