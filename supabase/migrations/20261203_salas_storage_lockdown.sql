-- Cierre del bucket "salas" (modo "En compañía"). Reemplaza el modelo de 20261107_salas_storage_rls.sql.
--
-- POR QUÉ: las políticas anteriores solo exigían bucket_id = 'salas', y la clave publishable va dentro
-- del APK. Cualquiera que la extrajera podía subir archivos arbitrarios, borrar y LISTAR todo el bucket,
-- lo que anulaba la "protección por UUID".
--
-- AHORA: storage.objects NO tiene ninguna política para anon/authenticated sobre este bucket. Sin
-- políticas, RLS niega todo, y solo la service role (que usan las Edge Functions y que nunca sale del
-- servidor) puede entrar. La app pide URLs firmadas a salas-upload-url / salas-download-url, que
-- verifican el ID token de Firebase y el rol del usuario en la sala; y borra con salas-delete.
--
-- CÓMO APLICAR:  supabase db push
--
-- Verificación (con la clave publishable, todo debe dar 4xx): ver el comentario de SupabaseSalas.kt
-- o supabase/SALAS_SEGURIDAD.md.

-- 1. Quitar las políticas permisivas (las nombradas y cualquier otra que mencione el bucket).
drop policy if exists "salas_insert" on storage.objects;
drop policy if exists "salas_select" on storage.objects;
drop policy if exists "salas_delete" on storage.objects;
drop policy if exists "salas_update" on storage.objects;

do $$
declare
  p record;
begin
  for p in
    select policyname
    from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and (coalesce(qual, '') like '%salas%' or coalesce(with_check, '') like '%salas%')
  loop
    execute format('drop policy %I on storage.objects', p.policyname);
  end loop;
end $$;

-- 2. Bucket privado, 25 MB por archivo y solo los tipos de audio que la app comparte.
--    (Las URLs públicas /object/public/salas/... devuelven error: el bucket no es público.)
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'salas', 'salas', false, 26214400,
  array['audio/mpeg','audio/mp4','audio/flac','audio/ogg','audio/wav',
        'audio/x-ms-wma','audio/aiff','audio/x-dsf']
)
on conflict (id) do update
  set public = false,
      file_size_limit = 26214400,
      allowed_mime_types = excluded.allowed_mime_types;
