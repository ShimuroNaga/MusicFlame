-- Misma comparación que JavaScript (por código de carácter) para el orden a < b.
alter table public.friendships drop constraint friendships_check;
alter table public.friendships
  add constraint friendships_check check (a collate "C" < b collate "C");