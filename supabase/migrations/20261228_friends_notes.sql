-- Mensaje personal para cada amigo. Aplicar ANTES de desplegar la función "friends".
alter table public.friendships
  add column if not exists note_a text not null default '',
  add column if not exists note_b text not null default '';
