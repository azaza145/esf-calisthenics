# Monetization

ESF earns money in three honest ways. None of them changes a score, a rep count, an Elo rating or a ranking: **no pay-to-win**. There is no real-money wagering, and no paid entry to events.

## 1. Three plans: Free, Pro, Ultra

| | |
|---|---|
| Product ids | `esf_pro` and `esf_ultra` (subscriptions), `esf_organizer_pass` (only the organizer tools) |
| Pro | `monthly`: $4.99 · `yearly`: $29.99 |
| Ultra | `monthly`: $9.99 · `yearly`: $59.99 (**proposed, not confirmed by the owner**) |
| Event Organizer Pass | $4.99 a month (**proposed**) |
| Offer | 7-day free trial on Pro and Ultra (new subscribers) |
| Pro adds | Doc Kairo (his room, his plans and answers, training together), Next Move and the pages of all 102 muscles (free: the 3D body, the names and the position of the week), history and form of Free Flow, unlimited camera-verified tests (free: 1 a week), Pro season track, no ads |
| Ultra adds | everything of Pro, the athlete report as a PDF, the organizer tools (one phone judges an event, a key for another judge, full match reports), Official Record Attempt |
| Always free | training, counting reps in every way, Free Flow, 7-test assessment, Elo ranking, matches with a judge on one phone, passport, events, skills, weekly challenge, clubs, free season track |

What a plan holds is in one place, `ProFeature.plan`. Nothing is on the list that the app cannot do.

The plans page (`Hub → Plans`) shows the price after the trial, says that renewal is automatic, explains how to cancel in Google Play, and has **Restore purchases**. Settings links to Google Play's subscription page.

### Code
- `core/domain/.../growth/Growth.kt`: `Entitlements`, `ProFeature` (pure Kotlin, unit-tested).
- `app/.../money/Store.kt`:
  - `PlayStore` (Play Billing 9.2.1): product details, launch the billing flow, acknowledge subscriptions, consume packs, restore with `queryPurchasesAsync`.
  - `FakeStore` is used in **debug builds**: no money, instant purchases, so the paywall can be tested on an emulator.
- `app/.../money/Money.kt`: the only place where purchases turn into entitlements, gems or items. It re-checks with the store at every app start, with 3 days of offline grace.

### Unlock codes, for selling outside Google Play
Google Play does not pay sellers in Morocco, so a plan can also come as a code, sold on a website.
- The seller makes a code with `tools/unlock/unlock.py` for one product, one passport number and 1 to 24 months. It is signed with a private key that only the seller has; the app holds the public half and checks it without internet. A code changed by one letter, or made for another passport, is refused.
- With `store=code` the app sells nothing: no price, no purchase, and no word about where codes come from, as Google Play's rule for "consumption-only" apps asks. Read the rule again before publishing.
- A code can also be made by our server after a payment on the website, and the app then renews it by itself (`server/supabase/functions/code`, `NextCode`, `docs/RELEASE.md` part 6). Not switched on yet.
- **Limits:** a code cannot be taken back before its end date, for example after a refund. Somebody who changes the app itself can open anything, as in every app without a server. Who deletes the app and makes a new athlete gets a new passport number and needs a new code.

### Before launch (Play Console)
1. Create the subscriptions `esf_pro`, `esf_ultra` and `esf_organizer_pass` (monthly only) with base plans `monthly` and `yearly` (auto-renewing). Add a free-trial offer (7 days, new customers only) to each.
2. Create the one-time products `pack_starter` ($1.99), `pack_legend_aura` ($2.99) and `gems_1200` ($4.99).
3. Add licence testers (Setup → License testing) to buy without being charged.
4. Recommended once there is a backend: verify purchase tokens server-side (Play Developer API) and handle Real-time Developer Notifications. Today the device trusts Google Play's answer.

## 2. Cosmetics (gems and one-time packs)

- Anime auras, card frames and titles: `Cosmetics` in domain.
- Gems are earned through season levels, the weekly challenge (first result: +30) and optional videos, or bought in packs.
- Pro-only cosmetics come from the Pro season track. They are never sold for gems.

## 3. Optional rewarded video (AdMob)

The owner chose **"optional rewarded video only"**:
- It plays only when the user taps "Watch a short video" in the Hub. There are no banners, no interstitials, and no ads during workouts or tests.
- Reward: +25 gems or +1 streak freeze (max 3 freezes). The cap is **3 videos a day**. Pro users never see the option.
- **Consent first:** Google UMP shows the GDPR / US-state privacy message where it is required. No ad is requested without consent. Settings → "Ad privacy choices" reopens the form.
- **Debug builds** use Google's public test ids (`ca-app-pub-3940256099942544~3347511713`, rewarded `…/5224354917`).
- **Release builds** keep ads **off** until the real ids are set in `keystore.properties`:
  ```
  admobAppId=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
  admobRewardedId=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
  ```
- `app-ads.txt` must go on the developer website listed in Play Console:
  `google.com, pub-XXXXXXXXXXXXXXXX, DIRECT, f08c47fec0942fa0`
- Data safety: the AdMob SDK collects the advertising ID, approximate location (IP), app interactions and diagnostics, used for advertising and analytics. It is shared with Google. Declare this in Play Console's Data safety form, and declare the `AD_ID` permission (the SDK adds it).

## 4. Official Record Attempt (Ultra)
This helps an athlete prepare the evidence for an application to a world-record organisation: one continuous uncut video, a clock visible in frame, two independent witnesses, a timekeeper and a time-stamped log. The pack is the video plus `evidence.pdf` (with signature lines) and `evidence.json` (with the video's SHA-256).

ESF is **not affiliated** with any record organisation and does not certify records. The UI says "Official Record Attempt" and never uses another organisation's name or logo. Docs may say it helps prepare an application to Guinness World Records.

## 5. Later (needs a backend)
- **Brand-sponsored challenges:** a sponsor funds prizes or cosmetics for a weekly challenge. It stays free to enter, with no wagering; it is marked "Sponsored".
- Coach marketplace (revenue share), and team / gym licences for crews.
