-- JEE Mains Planner: one row per user holding their whole plan.
create table if not exists public.planner_state (
  user_id    uuid primary key references auth.users (id) on delete cascade,
  plan       jsonb not null,
  updated_at timestamptz not null default now()
);

alter table public.planner_state enable row level security;

drop policy if exists "planner select own" on public.planner_state;
drop policy if exists "planner insert own" on public.planner_state;
drop policy if exists "planner update own" on public.planner_state;
drop policy if exists "planner delete own" on public.planner_state;

create policy "planner select own" on public.planner_state for select to authenticated
  using ((select auth.uid()) = user_id);
create policy "planner insert own" on public.planner_state for insert to authenticated
  with check ((select auth.uid()) = user_id);
create policy "planner update own" on public.planner_state for update to authenticated
  using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "planner delete own" on public.planner_state for delete to authenticated
  using ((select auth.uid()) = user_id);

-- live updates between devices
do $$
begin
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'planner_state') then
    alter publication supabase_realtime add table public.planner_state;
  end if;
end $$;

-- Phone app usage (written by the Planner Phone Time Android app, read by the website)
create table if not exists public.phone_usage (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  day date not null,
  pkg text not null,
  label text not null default '',
  seconds integer not null default 0 check (seconds >= 0 and seconds <= 86400),
  updated_at timestamptz not null default now(),
  primary key (user_id, day, pkg)
);
alter table public.phone_usage enable row level security;
create policy "phone select own" on public.phone_usage for select to authenticated using ((select auth.uid()) = user_id);
create policy "phone insert own" on public.phone_usage for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "phone update own" on public.phone_usage for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "phone delete own" on public.phone_usage for delete to authenticated using ((select auth.uid()) = user_id);
