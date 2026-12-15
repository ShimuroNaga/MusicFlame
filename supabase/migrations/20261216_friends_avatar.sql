-- Widget de amigos v2: icono del usuario (Google / En compañía / Blobatar) y posición de la canción
-- (para mostrar la línea de la letra que va sonando). Aplicar ANTES de desplegar la función "friends".
alter table public.friend_users
  add column if not exists avatar_kind text not null default 'blobatar',
  add column if not exists avatar_url text not null default '',
  add column if not exists avatar_icon text not null default '',
  add column if not exists avatar_seed text not null default '',
  add column if not exists avatar_rev bigint not null default 0,
  add column if not exists pos_ms bigint not null default 0;
