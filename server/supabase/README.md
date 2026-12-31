# The worldwide ranking on Supabase

Project: `https://muoahdyuianulfnvbzvy.supabase.co` (free plan, Ireland), publishable key `sb_publishable_7_zHX9UPbMR0DZibCv3UnQ_PB-KtTQ6`. The address and the publishable key may be in the app. **The secret key, the service_role key and the database password never go into Git, the app or a chat.**

| File | What it is |
|---|---|
| `001_ranking.sql` | Tables, who may read and write what, the monthly board. Run once in the SQL editor |
| `test.sh`, `test.sql` | The same file on a throwaway Postgres, with 22 checks of its rules |
| `functions/ranking/` | The server function: checks the signatures of the phone and the judge, then writes. `node test.ts` reads codes made by the app's own code. Never run on Supabase yet |

- An account is a choice. The app works without one.
- Only a result judged by somebody else counts (`Seals`, kind R). The phone can't write a result: a server function has to check the signatures first, then calls `add_result`.
- The score of a month: the best points in five different exercises at most, so more matches don't win by themselves.
- At most 3 results a month from the same judge, and a judge's account must be 7 days old. Others are held, with the reason in words.
- No age, weight, height, position or e-mail in these tables. `delete_my_account` deletes everything.

Two friends with two phones can still make up results together. The limits make that slow, not impossible.

## Not built yet
1. The server function put on Supabase and tried there.
2. In the app: the code that links a phone to an account (`ESF1/A/account!passport!time/key/signature`), sign-in, the worldwide board, reporting and deleting the account in the app.
3. Before this reaches Google Play: a new privacy policy, new "Data safety" answers, and a web page to delete the account.
