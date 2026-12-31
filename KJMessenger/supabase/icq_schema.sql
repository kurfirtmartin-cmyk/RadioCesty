-- ICQ Messenger – kompletní oprava backendu
-- Spusť celý tento skript najednou v Supabase -> SQL Editor -> Run.
-- Skript je navržen tak, aby opravil i již existující účty.

create extension if not exists pgcrypto;

-- 1) UIN sekvence
create sequence if not exists public.icq_uin_seq
  start with 10000001
  increment by 1;

-- 2) Profily
create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  uin bigint,
  nickname text not null default 'ICQ User',
  created_at timestamptz not null default now(),
  last_seen timestamptz
);

alter table public.profiles add column if not exists uin bigint;
alter table public.profiles add column if not exists nickname text;
alter table public.profiles add column if not exists created_at timestamptz;
alter table public.profiles add column if not exists last_seen timestamptz;

alter table public.profiles alter column nickname set default 'ICQ User';
update public.profiles
set nickname = 'ICQ User'
where nickname is null or btrim(nickname) = '';

-- 3) Ostatní tabulky
create table if not exists public.contacts (
  user_id uuid not null references auth.users(id) on delete cascade,
  contact_user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, contact_user_id)
);

create table if not exists public.messages (
  id uuid primary key default gen_random_uuid(),
  sender_id uuid not null references auth.users(id) on delete cascade,
  receiver_id uuid not null references auth.users(id) on delete cascade,
  body text not null check (char_length(body) between 1 and 4000),
  created_at timestamptz not null default now()
);

-- 4) Indexy
create unique index if not exists profiles_uin_idx on public.profiles(uin);
create index if not exists contacts_user_idx on public.contacts(user_id);
create index if not exists contacts_contact_idx on public.contacts(contact_user_id);
create index if not exists messages_pair_time_idx
  on public.messages(sender_id, receiver_id, created_at);
create index if not exists messages_receiver_time_idx
  on public.messages(receiver_id, created_at);

-- 5) Doplň profily pro všechny již existující Supabase účty.
insert into public.profiles (user_id, nickname)
select
  u.id,
  coalesce(nullif(u.raw_user_meta_data ->> 'nickname', ''), 'ICQ User')
from auth.users u
left join public.profiles p on p.user_id = u.id
where p.user_id is null
on conflict (user_id) do nothing;

-- 6) Oprav UIN pro staré profily, které ho nemají.
do $$
declare
  r record;
  next_uin bigint;
begin
  if (select coalesce(max(uin), 10000000) from public.profiles) >=
     (select last_value from public.icq_uin_seq) then
    perform setval(
      'public.icq_uin_seq',
      greatest(
        coalesce((select max(uin) from public.profiles), 10000000),
        10000000
      )
    );
  end if;

  for r in
    select user_id
    from public.profiles
    where uin is null or uin <= 0
    order by created_at, user_id
  loop
    next_uin := nextval('public.icq_uin_seq');
    update public.profiles
    set uin = next_uin
    where user_id = r.user_id;
  end loop;
end $$;

-- Sekvence musí pokračovat za nejvyšším existujícím UIN.
select setval(
  'public.icq_uin_seq',
  greatest(
    coalesce((select max(uin) from public.profiles), 10000000),
    10000000
  )
);

alter table public.profiles alter column uin set default nextval('public.icq_uin_seq');
alter table public.profiles alter column uin set not null;
alter table public.profiles alter column nickname set not null;

-- 7) RLS
alter table public.profiles enable row level security;
alter table public.contacts enable row level security;
alter table public.messages enable row level security;

-- 8) Oprávnění
grant select on public.profiles to anon;
grant select, insert, update on public.profiles to authenticated;

grant select, insert, delete on public.contacts to authenticated;
grant select, insert on public.messages to authenticated;

-- 9) Profily lze vyhledávat podle UIN.
drop policy if exists "Public can find ICQ profiles" on public.profiles;
create policy "Public can find ICQ profiles"
on public.profiles
for select
to anon, authenticated
using (true);

drop policy if exists "Users create own ICQ profile" on public.profiles;
create policy "Users create own ICQ profile"
on public.profiles
for insert
to authenticated
with check ((select auth.uid()) = user_id);

drop policy if exists "Users update own ICQ profile" on public.profiles;
create policy "Users update own ICQ profile"
on public.profiles
for update
to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

-- 10) Kontakty
drop policy if exists "Users see own contacts" on public.contacts;
create policy "Users see own contacts"
on public.contacts
for select
to authenticated
using ((select auth.uid()) = user_id);

drop policy if exists "Users add own contacts" on public.contacts;
create policy "Users add own contacts"
on public.contacts
for insert
to authenticated
with check (
  (select auth.uid()) = user_id
  and user_id <> contact_user_id
);

drop policy if exists "Users delete own contacts" on public.contacts;
create policy "Users delete own contacts"
on public.contacts
for delete
to authenticated
using ((select auth.uid()) = user_id);

-- 11) Zprávy
drop policy if exists "Users see their messages" on public.messages;
create policy "Users see their messages"
on public.messages
for select
to authenticated
using (
  (select auth.uid()) = sender_id
  or (select auth.uid()) = receiver_id
);

drop policy if exists "Users send as themselves" on public.messages;
create policy "Users send as themselves"
on public.messages
for insert
to authenticated
with check ((select auth.uid()) = sender_id);

-- 12) Automatický profil při registraci nového účtu
create or replace function public.handle_new_icq_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles (user_id, nickname)
  values (
    new.id,
    coalesce(nullif(new.raw_user_meta_data ->> 'nickname', ''), 'ICQ User')
  )
  on conflict (user_id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_icq on auth.users;

create trigger on_auth_user_created_icq
after insert on auth.users
for each row
execute procedure public.handle_new_icq_user();

-- 13) Realtime pro zprávy
do $$
begin
  if not exists (
    select 1
    from pg_publication_tables
    where pubname = 'supabase_realtime'
      and schemaname = 'public'
      and tablename = 'messages'
  ) then
    alter publication supabase_realtime add table public.messages;
  end if;
end $$;

alter table public.messages replica identity full;

-- 14) Kontrolní výpis – po spuštění by měl ukázat účet kkajus a jeho UIN.
select
  p.user_id,
  p.uin,
  p.nickname,
  u.email
from public.profiles p
join auth.users u on u.id = p.user_id
order by p.created_at;
