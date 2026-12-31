-- ICQ Messenger backend schema
-- Run this once in Supabase SQL Editor.

create extension if not exists pgcrypto;

create sequence if not exists public.icq_uin_seq
  start with 10000001
  increment by 1;

create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  uin bigint unique not null default nextval('public.icq_uin_seq'),
  nickname text not null,
  created_at timestamptz not null default now(),
  last_seen timestamptz
);

create table if not exists public.contacts (
  user_id uuid not null references auth.users(id) on delete cascade,
  contact_user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, contact_user_id),
  constraint contacts_no_self check (user_id <> contact_user_id)
);

create table if not exists public.messages (
  id uuid primary key default gen_random_uuid(),
  sender_id uuid not null references auth.users(id) on delete cascade,
  receiver_id uuid not null references auth.users(id) on delete cascade,
  body text not null check (char_length(body) between 1 and 4000),
  created_at timestamptz not null default now()
);

create index if not exists profiles_uin_idx on public.profiles(uin);
create index if not exists contacts_user_idx on public.contacts(user_id);
create index if not exists contacts_contact_idx on public.contacts(contact_user_id);
create index if not exists messages_pair_time_idx
  on public.messages(sender_id, receiver_id, created_at);
create index if not exists messages_receiver_time_idx
  on public.messages(receiver_id, created_at);

alter table public.profiles enable row level security;
alter table public.contacts enable row level security;
alter table public.messages enable row level security;

grant select on public.profiles to anon;
grant select, insert, update on public.profiles to authenticated;
grant select, insert, delete on public.contacts to authenticated;
grant select, insert on public.messages to authenticated;

drop policy if exists "Public can find ICQ profiles" on public.profiles;
create policy "Public can find ICQ profiles"
on public.profiles for select to anon, authenticated using (true);

drop policy if exists "Users create own ICQ profile" on public.profiles;
create policy "Users create own ICQ profile"
on public.profiles for insert to authenticated
with check ((select auth.uid()) = user_id);

drop policy if exists "Users update own ICQ profile" on public.profiles;
create policy "Users update own ICQ profile"
on public.profiles for update to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

drop policy if exists "Users see own contacts" on public.contacts;
create policy "Users see own contacts"
on public.contacts for select to authenticated
using ((select auth.uid()) = user_id);

drop policy if exists "Users add own contacts" on public.contacts;
create policy "Users add own contacts"
on public.contacts for insert to authenticated
with check ((select auth.uid()) = user_id);

drop policy if exists "Users delete own contacts" on public.contacts;
create policy "Users delete own contacts"
on public.contacts for delete to authenticated
using ((select auth.uid()) = user_id);

drop policy if exists "Users see their messages" on public.messages;
create policy "Users see their messages"
on public.messages for select to authenticated
using ((select auth.uid()) = sender_id or (select auth.uid()) = receiver_id);

drop policy if exists "Users send as themselves" on public.messages;
create policy "Users send as themselves"
on public.messages for insert to authenticated
with check ((select auth.uid()) = sender_id);

create or replace function public.handle_new_icq_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (user_id, nickname)
  values (
    new.id,
    coalesce(nullif(new.raw_user_meta_data ->> 'nickname', ''), 'ICQ User')
  );
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_icq on auth.users;
create trigger on_auth_user_created_icq
after insert on auth.users
for each row execute procedure public.handle_new_icq_user();

do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime'
      and schemaname = 'public'
      and tablename = 'messages'
  ) then
    alter publication supabase_realtime add table public.messages;
  end if;
end $$;

alter table public.messages replica identity full;
