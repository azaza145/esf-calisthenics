# Google Play launch checklist

Status as of 22 Dec 2026. Items marked **(you)** can only be done by the account owner.

## 1. Accounts and money
- [ ] **(you)** Google Play developer account: one-time $25 fee, identity verification (ID + address). Takes a few days.
- [ ] **(you)** Payments profile in Play Console (needed for ESF Pro and cosmetic sales; Google keeps 15% of the first $1M/year, then 30%).
- [ ] **(you)** AdMob account for the optional rewarded video; create the app and a rewarded ad unit, then put the real IDs in the release config (debug uses Google's test IDs).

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
- [ ] App name (max 30 chars), short description (80), full description (4000).
- [ ] Icon 512×512, feature graphic 1024×500, at least 2 phone screenshots (recommend 6–8), 7" and 10" tablet screenshots because the app supports tablets.
- [ ] Category: Health & Fitness. Tags: calisthenics, bodyweight, workout tracker.
- [ ] Contact email and a public **privacy policy URL** (host `PRIVACY_POLICY.md` on GitHub Pages or a simple site).

## 5. App content forms in Play Console
- [ ] Privacy policy URL.
- [ ] Data safety form (answers drafted in `PRIVACY_POLICY.md`, section "Data safety answers").
- [ ] Ads: **Yes, the app contains ads** (rewarded video only, user-initiated).
- [ ] Content rating questionnaire (IARC): fitness, no violence/gambling/user chat → expected *Everyone / PEGI 3*.
- [ ] Target audience: 13+ recommended (strength training and ads; avoids the Families policy requirements).
- [ ] Health apps declaration: fitness tracking, not a medical device; add the in-app disclaimer "Not medical advice; stop if you feel pain".
- [ ] Account deletion: the app has no online account today; Settings must offer **Delete all my data** (wipes local files). When a backend arrives, a web deletion link becomes mandatory.
- [ ] Camera permission justification: rep counting and proof clips, processed on device.
- [ ] Advertising ID declaration (Google Mobile Ads uses it); `com.google.android.gms.permission.AD_ID` is added by the ads SDK.

## 6. Monetisation setup in Play Console
- [ ] Subscription `esf_pro` with base plans `monthly` ($4.99) and `yearly` ($29.99), 7-day free trial offer for new subscribers.
- [ ] In-app products for cosmetic packs (e.g. `pack_anime_outfits_1`), and gem bundles if used.
- [ ] Add license-test accounts (Play Console → Settings → License testing) to test purchases without being charged.
- [ ] Real-time developer notifications can wait until there is a backend.

## 7. Launch
- [ ] Production rollout at 10–20% first, watch Android vitals (crash rate < 1.09%, ANR rate < 0.47% are Google's bad-behaviour thresholds), then 100%.
- [ ] Reply to early reviews; fix crashes reported in Play Console → Quality.
