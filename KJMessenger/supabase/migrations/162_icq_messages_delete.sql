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


-- BUILD 164: reliable full conversation deletion through a SECURITY DEFINER RPC.
-- Run this migration once in the Supabase SQL Editor.

create or replace function public.delete_conversation(p_other_user_id uuid)
returns integer
language plpgsql
security definer
set search_path = public
as $$
declare
    deleted_count integer;
begin
    if auth.uid() is null then
        raise exception 'Not authenticated';
    end if;

    delete from public.messages
    where
        (sender_id = auth.uid() and receiver_id = p_other_user_id)
        or
        (sender_id = p_other_user_id and receiver_id = auth.uid());

    get diagnostics deleted_count = row_count;
    return deleted_count;
end;
$$;

revoke all on function public.delete_conversation(uuid) from public;
grant execute on function public.delete_conversation(uuid) to authenticated;
