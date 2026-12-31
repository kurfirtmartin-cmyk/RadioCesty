-- ICQ Messenger: oprava RLS pro kontakty
-- Spust jednou v Supabase SQL Editoru.

alter table public.contacts enable row level security;

drop policy if exists "contacts_select_own" on public.contacts;
drop policy if exists "contacts_insert_own" on public.contacts;
drop policy if exists "contacts_delete_own" on public.contacts;
drop policy if exists "Users can view own contacts" on public.contacts;
drop policy if exists "Users can insert own contacts" on public.contacts;
drop policy if exists "Users can delete own contacts" on public.contacts;

create policy "contacts_select_own"
on public.contacts
for select
to authenticated
using (user_id = auth.uid());

create policy "contacts_insert_own"
on public.contacts
for insert
to authenticated
with check (user_id = auth.uid());

create policy "contacts_delete_own"
on public.contacts
for delete
to authenticated
using (user_id = auth.uid());

grant select, insert, delete on public.contacts to authenticated;

-- kontrola
select policyname, cmd
from pg_policies
where schemaname = 'public'
  and tablename = 'contacts'
order by policyname;
