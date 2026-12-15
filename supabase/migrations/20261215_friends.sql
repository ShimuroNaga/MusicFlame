-- Widget de amigos. Solo la Edge Function "friends" (service role) toca estas tablas.
create table if not exists public.friend_users (
  uid text primary key,
  code text not null unique,
  name text not null default '',
  fcm_token text,
  phrase text not null default '',
  sharing boolean not null default false,
  title text not null default '',
  artist text not null default '',
  playing boolean not null default false,
  updated_at timestamptz not null default now()
);
create table if not exists public.friendships (
  a text not null references public.friend_users(uid) on delete cascade,
  b text not null references public.friend_users(uid) on delete cascade,
  requester text not null,
  accepted boolean not null default false,
  since date not null default current_date,
  primary key (a, b),
  check (a < b)
);
alter table public.friend_users enable row level security;
alter table public.friendships enable row level security;
revoke all on public.friend_users, public.friendships from anon, authenticated;
grant all on public.friend_users, public.friendships to service_role;
