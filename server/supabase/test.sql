\set ON_ERROR_STOP 1
\set QUIET 1
-- What Supabase already has.
create schema auth; create table auth.users (id uuid primary key);
create role anon; create role authenticated; create role service_role bypassrls;
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('test.uid', true), '')::uuid $$;
grant usage on schema auth, public to anon, authenticated, service_role;
\i 001_ranking.sql
\i 002_reports.sql

create function pg_temp.must(ok boolean, what text) returns void language plpgsql as $$ begin if ok is not true then raise exception 'WRONG: %', what; end if; raise notice 'ok: %', what; end $$;
create function pg_temp.refused(q text, what text) returns void language plpgsql as $$ begin
  begin execute q; exception when insufficient_privilege or check_violation or unique_violation then raise notice 'ok: %', what; return; end;
  raise exception 'WRONG, allowed: %', what; end $$;
create function pg_temp.id(n int) returns uuid language sql as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
insert into auth.users select pg_temp.id(n) from generate_series(1, 4) n;

set role authenticated; set test.uid = '00000000-0000-0000-0000-000000000001';
insert into profiles (id, name, tier) values (pg_temp.id(1), 'Omar', 'ADVANCED');
select pg_temp.refused($$insert into profiles (id, name) values (pg_temp.id(2), 'Fake')$$, 'no profile for somebody else');
select pg_temp.refused($$insert into profiles (id, name) values (pg_temp.id(1), ' x')$$, 'no strange name');
select pg_temp.refused($$insert into results (owner, match_id, judged_at, season) values (pg_temp.id(1), 'm', now(), now())$$, 'an athlete can not write a result');
select pg_temp.refused($$select * from phones$$, 'phones are closed');
select pg_temp.refused($$select add_result('a','b','c',now(),'[]')$$, 'the app can not call add_result');
reset role;
insert into profiles (id, name) values (pg_temp.id(2), 'Lina'), (pg_temp.id(3), 'Sara'), (pg_temp.id(4), 'New');
insert into phones values ('key-of-omar-long-enough', pg_temp.id(1), 'ESF-AAAA-AAAA', now() - interval '60 days'), ('key-of-lina-long-enough', pg_temp.id(2), 'ESF-BBBB-BBBB', now() - interval '60 days'),
  ('key-of-sara-long-enough', pg_temp.id(3), 'ESF-CCCC-CCCC', now() - interval '60 days'), ('key-of-new-long-enough!', pg_temp.id(4), 'ESF-DDDD-DDDD', now());
set role service_role;
create temp table t as select now() as at, '[{"exercise":"pullup","amount":10,"points":40},{"exercise":"pullup","amount":8,"points":32},{"exercise":"bar_dip","amount":9,"points":20}]'::jsonb as s;
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-lina-long-enough', 'm1', at, s) = 'COUNTED', 'judged by somebody else counts') from t;
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-lina-long-enough', 'm1', at, s) = 'KNOWN', 'the same match counts once') from t;
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-omar-long-enough', 'm2', at, s) = 'REFUSED', 'nobody judges themselves') from t;
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-nobody', 'm3', at, s) = 'HELD', 'a judge without an account waits') from t;
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-new-long-enough!', 'm4', at, s) = 'HELD', 'a brand new judge waits') from t;
reset role; update phones set since = now() - interval '8 days' where owner = pg_temp.id(4); set role service_role;
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-new-long-enough!', 'm4', at, '[{"exercise":"dip","amount":1,"points":1}]') = 'COUNTED', 'a held result sent again a week later counts') from t;
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-lina-long-enough', 'm5', at - interval '20 days', s) = 'REFUSED', 'an old result is refused') from t;
select add_result('ESF-AAAA-AAAA', 'key-of-lina-long-enough', 'm6', at, s), add_result('ESF-AAAA-AAAA', 'key-of-lina-long-enough', 'm7', at, s) from t \g /dev/null
select pg_temp.must(add_result('ESF-AAAA-AAAA', 'key-of-lina-long-enough', 'm8', at, s) = 'HELD', 'at most 3 a month from one judge') from t;
select pg_temp.must(add_result('ESF-CCCC-CCCC', 'key-of-lina-long-enough', 'm1', at, '[{"exercise":"pullup","amount":20,"points":90}]') = 'COUNTED', 'another athlete of the same match') from t;
set role anon; set test.uid = '';
select pg_temp.must((select array_agg(name || score order by rank) from board(current_date)) = array['Sara90', 'Omar61'], 'best points per exercise, not the number of matches');
select pg_temp.must((select count(*) from board(current_date, 'ADVANCED')) = 1, 'a board for each level');
select pg_temp.must((select count(*) from board((current_date - interval '2 months')::date)) = 0, 'each month begins at zero');
select pg_temp.refused($$select * from profiles$$, 'without an account only the board');
set role authenticated; set test.uid = '00000000-0000-0000-0000-000000000003';
select pg_temp.must((select count(*) from results) = 1 and (select count(*) from profiles) = 1, 'only the own results and profile');
select pg_temp.must((select me from board(current_date) where name = 'Sara'), 'the board knows who is reading');
insert into reports (athlete, reason) values (pg_temp.id(1), 'not his reps');
select pg_temp.refused($$insert into reports (athlete, reason) values (pg_temp.id(1), 'again')$$, 'one report for each athlete');
select pg_temp.refused($$insert into reports (athlete, reason) values (pg_temp.id(3), 'myself')$$, 'nobody reports themselves');
select pg_temp.refused($$select * from reports$$, 'nobody reads reports');
select pg_temp.refused($$select banned from profiles$$, 'banned is not readable');
select pg_temp.refused($$update profiles set banned = false$$, 'nobody takes back a ban');
reset role; update profiles set banned = true where name = 'Omar'; set role authenticated;
select pg_temp.must((select array_agg(name) from board(current_date)) = array['Sara'], 'a banned athlete is off the board');
reset role; update profiles set banned = false; set role authenticated;
update profiles set hidden = true;
select pg_temp.must((select count(*) from board(current_date)) = 1, 'hidden is hidden');
select delete_my_account() \g /dev/null
reset role;
select pg_temp.must((select count(*) from auth.users) = 3 and (select count(*) from profiles) = 3 and (select count(*) from phones) = 3 and not exists (select 1 from results where owner = pg_temp.id(3)) and not exists (select 1 from reports), 'a deleted account leaves nothing');
\echo ALL GOOD
