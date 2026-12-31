-- ESF worldwide ranking, for Supabase. Run once in the SQL editor of a new project. Tested by test.sh on a plain Postgres.
-- Rules: an account is a choice; only results judged by somebody else count; a phone can never write a result itself;
-- no age, weight, height, position or e-mail in these tables; deleting the account deletes everything about it.

begin;

create table public.profiles (
  id uuid primary key references auth.users on delete cascade,
  name text not null check (name = btrim(name) and char_length(name) between 2 and 24 and name !~ '[[:cntrl:]]'),
  tier text not null default 'BEGINNER' check (tier in ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'LEGEND')),
  country text check (country ~ '^[A-Z]{2}$'),
  hidden boolean not null default false,          -- the athlete's own choice
  created_at timestamptz not null default now()
);

-- Which phone an account signs with, and which passport it has. Never readable by the app. A key belongs to one account.
create table public.phones (
  key text primary key check (char_length(key) between 20 and 400),
  owner uuid not null unique references public.profiles on delete cascade,
  passport text not null unique check (passport ~ '^ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}$'),
  since timestamptz not null default now()
);

create table public.results (
  id bigint generated always as identity primary key,
  owner uuid not null references public.profiles on delete cascade,
  judge uuid references public.profiles on delete set null,
  match_id text not null,
  judged_at timestamptz not null,
  season date not null,                           -- first day of the month, UTC
  state text not null default 'COUNTED' check (state in ('COUNTED', 'HELD', 'REFUSED')),
  why text,                                       -- in words, for the athlete
  unique (owner, match_id)
);
create index on public.results (season, state);

create table public.result_sets (
  result bigint not null references public.results on delete cascade,
  exercise text not null check (exercise ~ '^[a-z0-9_]{2,40}$'),
  amount int not null check (amount between 1 and 10000),
  points int not null check (points between 0 and 100000)
);
create index on public.result_sets (result);

create table public.reports (
  reporter uuid not null default auth.uid() references public.profiles on delete cascade,
  result bigint not null references public.results on delete cascade,
  reason text not null check (char_length(btrim(reason)) between 4 and 300),
  at timestamptz not null default now(),
  primary key (reporter, result)
);

alter table public.profiles enable row level security;
alter table public.phones enable row level security;      -- no rule: closed for everybody but the server
alter table public.results enable row level security;
alter table public.result_sets enable row level security;
alter table public.reports enable row level security;

revoke all on public.profiles, public.phones, public.results, public.result_sets, public.reports from anon, authenticated;
grant select, insert (id, name, tier, country, hidden), update (name, tier, country, hidden) on public.profiles to authenticated;
grant select on public.results, public.result_sets to authenticated;
grant insert (result, reason) on public.reports to authenticated;
grant all on public.profiles, public.phones, public.results, public.result_sets, public.reports to service_role;

create policy "own profile, read" on public.profiles for select to authenticated using (id = (select auth.uid()));
create policy "own profile, make" on public.profiles for insert to authenticated with check (id = (select auth.uid()));
create policy "own profile, change" on public.profiles for update to authenticated using (id = (select auth.uid())) with check (id = (select auth.uid()));
create policy "own results, read" on public.results for select to authenticated using (owner = (select auth.uid()));
create policy "own sets, read" on public.result_sets for select to authenticated
  using (exists (select 1 from public.results r where r.id = result and r.owner = (select auth.uid())));
create policy "report as yourself" on public.reports for insert to authenticated with check (reporter = (select auth.uid()));

-- The board of a month: the best points of each athlete in their five best different exercises, so that more matches or longer
-- matches don't win by themselves. [level] null = everybody. The only way to read about others: a name, never who the judge was.
create function public.board(month date, level text default null)
returns table (rank bigint, athlete uuid, name text, tier text, country text, score bigint, results bigint, me boolean)
language sql stable security definer set search_path = '' as $$
  with best as (
    select r.owner, s.exercise, max(s.points) as points
    from public.results r join public.result_sets s on s.result = r.id
    where r.state = 'COUNTED' and r.season = date_trunc('month', month)::date group by 1, 2
  ), top as (
    select b.owner, b.points, row_number() over (partition by b.owner order by b.points desc, b.exercise) as n from best b
  ), sums as (select t.owner, sum(t.points)::bigint as score from top t where t.n <= 5 group by 1)
  select rank() over (order by s.score desc), p.id, p.name, p.tier, p.country, s.score,
    (select count(*) from public.results r where r.owner = p.id and r.state = 'COUNTED' and r.season = date_trunc('month', month)::date),
    p.id = auth.uid()
  from sums s join public.profiles p on p.id = s.owner
  where not p.hidden and (level is null or p.tier = level)
  order by s.score desc, p.created_at limit 200
$$;

-- Called only by the server function that has checked the signatures of the phone and of the judge (see README).
-- [sets] = [{"exercise":"pullup","amount":8,"points":32}]
create function public.add_result(athlete_passport text, judge_key text, match text, judged timestamptz, sets jsonb)
returns text language plpgsql security definer set search_path = '' as $$
declare
  me uuid; other uuid; other_since timestamptz; month date := date_trunc('month', judged at time zone 'utc')::date;
  st text := 'COUNTED'; reason text; rid bigint;
begin
  select owner into me from public.phones where passport = athlete_passport;
  if me is null then raise exception 'no account has this passport'; end if;
  perform 1 from public.profiles where id = me for update;     -- two results at once are counted one after the other
  select owner, since into other, other_since from public.phones where key = judge_key;
  if judged > now() + interval '1 hour' or judged < now() - interval '14 days' then
    st := 'REFUSED'; reason := 'Send a result within 14 days.';
  elsif other = me then
    st := 'REFUSED'; reason := 'Nobody can judge themselves.';
  elsif other is null then
    st := 'HELD'; reason := 'The judge has no account yet.';
  elsif other_since > now() - interval '7 days' then
    st := 'HELD'; reason := 'The judge''s account is less than 7 days old.';
  elsif (select count(*) from public.results where owner = me and judge = other and season = month and state = 'COUNTED') >= 3 then
    st := 'HELD'; reason := 'At most 3 results a month from the same judge.';
  end if;
  insert into public.results (owner, judge, match_id, judged_at, season, state, why)
    values (me, other, match, judged, month, st, reason) on conflict (owner, match_id) do nothing returning id into rid;
  if rid is null then return 'KNOWN'; end if;
  insert into public.result_sets
    select rid, s.exercise, s.amount, s.points from jsonb_to_recordset(sets) as s(exercise text, amount int, points int);
  return st;
end $$;

-- Google Play asks for it: the account and everything about it, at once.
create function public.delete_my_account() returns void language sql security definer set search_path = '' as $$
  delete from auth.users where id = auth.uid()
$$;

revoke all on function public.board(date, text), public.add_result(text, text, text, timestamptz, jsonb), public.delete_my_account() from public, anon, authenticated;
grant execute on function public.board(date, text) to anon, authenticated;
grant execute on function public.delete_my_account() to authenticated;
grant execute on function public.add_result(text, text, text, timestamptz, jsonb) to service_role;

commit;
