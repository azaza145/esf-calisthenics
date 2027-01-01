# Google Play launch checklist

Status as of 29 Dec 2026. **The first version is free**: no ESF Pro, no paid packs, no ads, and everything Pro would add is included. Google does not support merchant accounts in Morocco (checked 23 Dec 2026: https://support.google.com/googleplay/android-developer/answer/9306917), so selling needs an account in a supported country. To turn sales on later, set `selling=true` in `keystore.properties` and do section 6. Items marked **(you)** can only be done by the account owner.

## 1. Accounts and money
- [ ] **(you)** Google Play developer account: created on 29 Dec 2026 as "ESF Calisthenics", personal, status professional (trader). Google is checking the ID, then the phone number has to be confirmed. From 1 March 2027 the address and phone of a trader are public.
- Later, only to sell or show ads: a payments profile, and an AdMob account with a rewarded ad unit whose real IDs go in the release config. Not needed for the free version.

## 2. Mandatory testing for new personal accounts
- [ ] **(you)** New personal developer accounts must run a **closed test with at least 12 testers opted in for 14 days in a row** before applying for production access. Recruit friends, gym partners, calisthenics groups. Ask them to open the app on several days, not just once.
- [ ] Ship an update or two during the 14 days (Google looks for active testing), and collect feedback in the closed-test feedback channel.

## 3. Build requirements (done in code / CI)
- [x] Target API 36 (Android 16): required for new apps and updates since 31 Aug 2026.
- [x] Android App Bundle (`./gradlew :app:bundleRelease`), built on every push by GitHub Actions.
- [x] R8 minify for release.
- [ ] **(you)** Create the upload key once: Android Studio → Build → Generate Signed Bundle → *Create new…*. Keep the `.jks` file and passwords somewhere safe (password manager + offline copy). Put them in `keystore.properties` (never committed). Enroll in **Play App Signing** when uploading the first bundle.
- [ ] Version code bump for every upload.

## 4. Store listing (draft in `STORE_LISTING.md`)
- [x] App name (max 30 chars), short description (80), full description (4000): checked against the app and Google's rules.
- [ ] Icon 512×512, feature graphic 1024×500, 8 phone pictures, and tablet pictures (both sizes are marked as required). All in the project files, `play-store/`; how they are made is in `STORE_LISTING.md`.
- [ ] Category: Health & Fitness. Tags: calisthenics, bodyweight, workout tracker.
- [ ] Contact email: the one in the policy. **Privacy policy URL**: https://github.com/azaza145/esf-calisthenics/blob/main/docs/PRIVACY_POLICY.md. It stops working if the repository becomes private: then host the text elsewhere first and change `PRIVACY_URL`.

## 5. App content forms in Play Console
Go through these again with the exact version you send.
- [ ] Privacy policy URL.
- [ ] Data safety form (answers in `DATA_SAFETY.md`). The answer is **not** "no data collected": Google's camera library sends usage numbers to Google.
- [ ] App access: everything can be used without a login.
- [ ] Location (world map): only the approximate location while the app is open, so there is no declaration to fill in. From Android 17 (API 37) as target, Google wants its own location button for one-time uses ([rule](https://support.google.com/googleplay/android-developer/answer/17033915)).
- [ ] Photos: Android's photo picker needs no permission and no declaration.
- [ ] Ads: **No** for the free version. Yes once the AdMob ids are set.
- [ ] Content rating questionnaire (IARC): fitness, no gambling, no chat in the app. The Gates have drawn opponents and no violence. Friends, clubs and events share names and results through other apps, by message: if a question asks whether users can share information with each other, answer yes. The rating is whatever the form then gives.
- [ ] Target audience: 13+ recommended (strength training; avoids the Families policy requirements).
- [ ] Health apps declaration: choose "Activity and Fitness", not a medical device. Needed before the closed test; the notice is in the app (first screen and Settings).
- [ ] Account deletion: the app has no online account today; Settings offers **Delete my data** (wipes local files). When a backend arrives, a web deletion link becomes mandatory.
- [ ] Camera permission justification: rep counting and proof clips, processed on device.
- [ ] Advertising ID declaration: **No** for the free version, which removes the permission. Yes once ads are on.

## 6. Monetisation setup in Play Console
- [ ] Subscription `esf_pro` with base plans `monthly` ($4.99) and `yearly` ($29.99), 7-day free trial offer for new subscribers.
- [ ] In-app products for cosmetic packs (e.g. `pack_anime_outfits_1`), and gem bundles if used.
- [ ] Add license-test accounts (Play Console → Settings → License testing) to test purchases without being charged.
- [ ] Real-time developer notifications can wait until there is a backend.

## 7. Launch
- [ ] Production rollout at 10–20% first, watch Android vitals (crash rate < 1.09%, ANR rate < 0.47% are Google's bad-behaviour thresholds), then 100%.
- [ ] Reply to early reviews; fix crashes reported in Play Console → Quality.
