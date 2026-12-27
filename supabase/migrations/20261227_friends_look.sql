-- Anillo y nota de perfil. Aplicar ANTES de desplegar la función "friends".
alter table public.friend_users add column if not exists look text not null default '';
