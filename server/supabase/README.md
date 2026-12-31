# The worldwide ranking on Supabase

Project: `https://muoahdyuianulfnvbzvy.supabase.co` (free plan, Ireland), publishable key `sb_publishable_7_zHX9UPbMR0DZibCv3UnQ_PB-KtTQ6`. The address and the publishable key may be in the app. **The secret key, the service_role key and the database password never go into Git, the app or a chat.**

| File | What it is |
|---|---|
| `001_ranking.sql` | Tables, who may read and write what, the monthly board. Run once in the SQL editor |
| `002_reports.sql` | Reporting an athlete, taking somebody off the board (`banned`), held results looked at again. Run after 001 |
| `test.sh`, `test.sql` | Both files on a throwaway Postgres, with checks of their rules |
| `functions/ranking/` | The server function: checks the signatures of the phone and the judge, then writes. `node test.ts` reads codes made by the app's own code. For the dashboard, seals.ts and index.ts go into one file |
| `functions/code/` | Selling plans: turns a paid order of Paddle into an unlock code. `node test.ts` uses a pretend Paddle. Setup: `docs/RELEASE.md`, part 6 |

- An account is a choice. The app works without one.
- Only a result judged by somebody else counts (`Seals`, kind R). The phone can't write a result: a server function has to check the signatures first, then calls `add_result`.
- The score of a month: the best points in five different exercises at most, so more matches don't win by themselves.
- At most 3 results a month from the same judge, and a judge's account must be 7 days old. Others are held, with the reason in words.
- No age, weight, height, position or e-mail in these tables. `delete_my_account` deletes everything.

Two friends with two phones can still make up results together. The limits make that slow, not impossible.

## Looking after it
- Reports: Table editor, `reports`. To take somebody off the board: `profiles`, `banned` = true.
- The free plan pauses a project that nobody uses for a week.

## Not done yet
1. A real join, a real match and a real deletion with phones.
2. Before `worldBoard=true` for Google Play: the prepared answers in `docs/DATA_SAFETY.md`, the deletion address `docs/DELETE_ACCOUNT.md`, and the store text, which says "We have no servers".
