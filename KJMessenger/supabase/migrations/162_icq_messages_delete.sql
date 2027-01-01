-- ICQ Messenger BUILD 162
-- Povolit uživateli smazat celou konverzaci, ve které je účastníkem.
-- Spustit jednou v Supabase SQL Editoru.

drop policy if exists "Users can delete their own conversations" on public.messages;

create policy "Users can delete their own conversations"
on public.messages
for delete
to authenticated
using (auth.uid() = sender_id or auth.uid() = receiver_id);
