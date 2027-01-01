# Data safety answers for Play Console
For the free version (`selling` and the AdMob ids not set in `keystore.properties`):

| Question | Answer |
|---|---|
| Does the app collect or share user data? | **Yes**, because Google also counts what a library sends. Only the rows below. Shares the user starts (the feedback message in "Help us improve" too), Android backup to the user's own account and what stays on the phone (profile, photo, body numbers, health pause, sore joints, training, form numbers, friends, videos) are not collection. |
| Approximate location | Collected and shared: the map area sent to the map service can be around the user. Optional. Purpose: App functionality. Not for ads or tracking. |
| App activity: app interactions | Collected and shared (Google MediaPipe, camera mode). Optional. Purpose: Analytics. |
| App info and performance: diagnostics | Same as above. |
| Device or other IDs | Google's MediaPipe notice names the app's identifier but no device identifier. Its sister library ML Kit does send one per installation. Declare it, as the cautious answer: collected and shared, optional, Analytics. |
| Encrypted in transit? | Yes for what the app sends itself. Google's MediaPipe notice doesn't say; ML Kit's says HTTPS. |
| Contains ads | No |
| Uses an advertising ID | No (the permission is removed in `app/src/free/AndroidManifest.xml`) |
| In-app purchases | None |
| Can users ask for deletion of collected data? | No: the data above goes straight to Google and we can't reach it. What is on the phone is deleted with Hub → Settings → Delete my data, or by uninstalling. No account exists. |
| Financial features | None. The app writes down what sponsors gave and what things cost, but no money passes through it. |
| Health apps declaration | "Activity and Fitness". Not a medical device. Google asks it of every app, also in a closed test. |

Checked against the code of 29 December 2026 (PR 61). Sources, read on 25 December 2026: [Data safety form](https://support.google.com/googleplay/android-developer/answer/10787469), [Health apps declaration](https://support.google.com/googleplay/android-developer/answer/14738291), [MediaPipe terms](https://developers.google.com/edge/mediapipe/legal/tos), [ML Kit's data list](https://developers.google.com/ml-kit/android-data-disclosure).

## When the worldwide board is turned on (`worldBoard=true`)
Change these answers before that version is sent, and put `docs/DELETE_ACCOUNT.md` in the field for the account deletion address:

| Question | Answer |
|---|---|
| Name | Collected, not shared, optional: the name on the board, any name the athlete chooses. App functionality |
| User IDs | Collected, not shared, optional: account number, passport number, public key. App functionality, fraud prevention |
| Fitness info | Collected, not shared, optional: judged results. App functionality |
| Other user-generated content | Collected, not shared, optional: the words of a report. Fraud prevention |
| Can users ask for deletion? | Yes, in the app and at the web address. Accounts exist, without e-mail or password |
| Encrypted in transit? | Yes for the board (HTTPS) |
| User-generated content | Yes, the names on the board: they can be reported, and we can take an athlete off |

## When plans are sold as codes (`selling=true`, `store=code`)
Nothing is bought inside the app, so "In-app purchases" stays "None". One row is added:

| Question | Answer |
|---|---|
| Purchase history | Collected, not shared, optional: the order number, sent to get the next code of a plan. App functionality. Not "ephemeral": the server's log shows the number for a short time |

Before turning on ads or sales, go through this table and the policy again: AdMob collects device IDs, app interactions and approximate location, and that must be declared first.
