-- ICQ Messenger BUILD 161
-- Spustit jednou v Supabase SQL Editoru pro plnou serverovou přítomnost.
-- App zůstává kompatibilní i před provedením této migrace.

alter table public.profiles
    add column if not exists presence_status text not null default 'Online',
    add column if not exists status_message text not null default '',
    add column if not exists online_since timestamptz;

update public.profiles
set online_since = coalesce(online_since, last_seen)
where online_since is null;

create index if not exists profiles_presence_status_idx
    on public.profiles(presence_status);

-- Povolené ICQ stavy:
-- Online, Pryč, Nerušit, Neviditelný, Offline
