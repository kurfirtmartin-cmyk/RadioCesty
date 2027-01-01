-- ICQ Messenger: full conversation deletion
-- Run once in Supabase SQL Editor.

-- PostgREST/Supabase also needs the table-level DELETE privilege.
grant delete on table public.messages to authenticated;

drop policy if exists "Users can delete their own conversations" on public.messages;

create policy "Users can delete their own conversations"
on public.messages
for delete
to authenticated
using (
  auth.uid() = sender_id
  or auth.uid() = receiver_id
);
