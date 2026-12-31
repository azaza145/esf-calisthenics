-- After 001. Others can report an athlete (a bad name, a made-up result), and the owner of the app can take somebody off the board:
-- Table editor, profiles, set "banned" to true. The app can't read or change that column.
begin;

drop table public.reports;
create table public.reports (
  reporter uuid not null default auth.uid() references public.profiles on delete cascade,
  athlete uuid not null references public.profiles on delete cascade,
  reason text not null check (char_length(btrim(reason)) between 4 and 300),
  at timestamptz not null default now(),
  primary key (reporter, athlete),
  check (reporter <> athlete)
);
alter table public.reports enable row level security;
revoke all on public.reports from anon, authenticated;
grant insert (athlete, reason) on public.reports to authenticated;
grant all on public.reports to service_role;
create policy "report as yourself" on public.reports for insert to authenticated with check (reporter = (select auth.uid()));

alter table public.profiles add column banned boolean not null default false;
revoke select on public.profiles from authenticated;
grant select (id, name, tier, country, hidden, created_at) on public.profiles to authenticated;

create or replace function public.board(month date, level text default null)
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
    coalesce(p.id = auth.uid(), false)
  from sums s join public.profiles p on p.id = s.owner
  where not p.hidden and not p.banned and (level is null or p.tier = level)
  order by s.score desc, p.created_at limit 200
$$;

-- A result that was held is looked at again when the phone sends it again: the judge may have an account by now.
create or replace function public.add_result(athlete_passport text, judge_key text, match text, judged timestamptz, sets jsonb)
returns text language plpgsql security definer set search_path = '' as $$
declare
  me uuid; other uuid; other_since timestamptz; month date := date_trunc('month', judged at time zone 'utc')::date;
  st text := 'COUNTED'; reason text; rid bigint;
begin
  select owner into me from public.phones where passport = athlete_passport;
  if me is null then raise exception 'no account has this passport'; end if;
  perform 1 from public.profiles where id = me for update;     -- two results at once are counted one after the other
  delete from public.results where owner = me and match_id = match and state = 'HELD';   -- sent again: looked at again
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

commit;
