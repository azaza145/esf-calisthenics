# Release build and signing

Never commit keys. `keystore.properties`, `*.jks` and `*.keystore` are in `.gitignore`.

## 1. Create the upload key (once, by the owner)
```powershell
& "C:\Program Files\Java\jdk-17\bin\keytool.exe" -genkeypair -v -keystore C:\Users\HP\esf-upload.jks -alias esf-upload -keyalg RSA -keysize 4096 -validity 10000
```
Keep the `.jks` file and both passwords in a password manager, with a backup outside the PC. Use **Play App Signing**: Google keeps the app-signing key, and this key only uploads builds. If it's lost, Google can reset it.

## 2. keystore.properties (project root, not committed)
```
storeFile=C:/Users/HP/esf-upload.jks
storePassword=…
keyAlias=esf-upload
keyPassword=…
# Optional: ESF Pro and paid packs. Leave it out for the free version, which includes everything.
# selling=true
# Optional: no purchase in the app, plans open with codes only (see section 6)
# store=code
# unlockKey=…the public key that tools/unlock/unlock.py printed…
# Optional, turns on rewarded video in release (see MONETIZATION.md)
admobAppId=ca-app-pub-…~…
admobRewardedId=ca-app-pub-…/…
```

## 3. Build the bundle
```powershell
$env:JAVA_HOME="C:\Program Files\Java\jdk-17"; .\gradlew bundleRelease
```
The output is `app/build/outputs/bundle/release/app-release.aab`, shrunk with R8 and with shrunk resources. Without `keystore.properties` the bundle is unsigned: fine for checking, but Play won't accept it.

Without a password in any file: download `app-release-aab` (unsigned) from the newest green "Android CI" run on `main`, unpack it, and sign it. This is how 0.9.0 was made.
```powershell
& "C:\Program Files\Java\jdk-17\bin\jarsigner.exe" -keystore "$HOME\esf-upload.jks" "$HOME\esf-play\app-release.aab" esf-upload
```

## 4. Versions
`versionCode` must go up on every upload (`app/build.gradle.kts`). The first file on Play (internal test, 1 January 2027) was `versionCode 9`, `versionName 0.9.0`. Target SDK 36 (Android 16), min SDK 26 (Android 8.0).

## 5. Play Console facts for a new personal account
- One-time registration fee: $25, plus identity verification.
- New personal accounts must run a **closed test with at least 12 testers for 14 days** in a row before applying for production.
- The app is created in the Console only after Google has approved the ID and the phone number.
- Fill in Data safety, content rating, target audience, ads declaration ("contains ads": no for the free version, yes if AdMob ids are set), the privacy policy URL, and financial features (none).

## 6. Selling plans with unlock codes
Once, by the owner, on their own PC (Python 3 with `pip install cryptography`):
```powershell
python tools\unlock\unlock.py --key C:\Users\HP\esf-unlock.pem key
python tools\unlock\unlock.py --key C:\Users\HP\esf-unlock.pem code --plan ultra --months 1 --passport ESF-XXXX-XXXX --order 1042
```
The first line prints the public key for `unlockKey`. **Keep the `.pem` file secret, outside this folder, with a backup:** whoever has it can make codes, and without it no new code can be made for the apps already out. The second line makes a code for a buyer; the passport number is in the app under Hub, Athlete passport.

### Automatic codes with Paddle
How it works: the buyer types their licence number on the website and pays in Paddle's window. The page `code.html` then asks our Supabase function `code`, which asks Paddle about the order and signs a code. Nothing about the buyer is stored by us. The app asks for the next code by itself when a plan renews, with only the order number.

**The seller's key has to be a secret of Supabase for this.** Whoever gets into that Supabase account could make codes, so turn on two-step sign-in there. Without it, codes are made by hand as above.

First everything in Paddle's sandbox (a separate account, test card 4242 4242 4242 4242), then the same with the live account:
1. Paddle, My account, Settings, Authentication: make an API key with product.read, product.write, price.read, price.write. Run `python tools\unlock\paddle_plans.py` and paste it there. It prints the five price ids. Delete this key afterwards.
2. Same page: make a second API key with only transaction.read and subscription.read, and a client-side token.
3. Supabase, Edge Functions: a new function named `code` from `server/supabase/functions/code` (make.ts and index.ts in one file), with "Verify JWT" **off**, because a buyer has no account there. In our project its address ends in `smooth-responder` and the ranking in `quick-endpoint`: Supabase chose them at the first deploy, and a new name does not change the address (`app/build.gradle.kts`, `WorldServer.kt`, `site/build.py`).
4. Supabase, Edge Functions, Secrets: `PADDLE_API_KEY` (the second key) and `ESF_SELLER_KEY` (the whole text of the `.pem` file).
5. Paddle, Checkout, Checkout settings: `https://azaza145.github.io` as the default payment link.
6. The client-side token and the price ids are public: they go into `site/shop.json`. Build the site and publish it. With an empty token nothing can be bought.
7. In `keystore.properties`: `selling=true` and `store=code`. The public key is already in `app/build.gradle.kts`; `unlockKey=...` replaces it.

To try codes on a phone first: `.\gradlew :app:assembleCodes`, install `app/build/outputs/apk/codes/app-codes.apk` ("ESF Codes", next to the normal app), read the licence number in Hub, Athlete passport, buy with the test card for that number at https://azaza145.github.io/try/ and paste the code in Hub, Plans.

Done in the sandbox on 31 December 2026: a Pro plan bought with the test card gave a code, and its signature fits the public key. Paddle's window refused `test@example.com`; a real address worked. "Failed to decode base64" in the function's log means that `ESF_SELLER_KEY` is not the whole `.pem` text.

A code made with a sandbox key works for one day, so test cards are worth nothing.

**Before the live token goes in:** an app version with `store=code` is out, the privacy policy and the Data safety answers name the order number that is sent, and somebody bought and refunded one real plan.

### Selling in Morocco by bank transfer
For buyers in Morocco, without Paddle. The page is `site/pages/maroc.html`, prices in `site/maroc.json`. With `"open": false` it isn't published; `python3 site/build.py OUT --maroc` shows it.

For each sale, on the owner's PC:
```powershell
python tools\unlock\sell.py
```
1. An order arrives by e-mail: choose 1, send the message it prints. The first time it asks to fill in `esf-ventes\rib.txt` (name, address, bank details). That file and the sales book `ventes.csv` stay on the PC, never in Git.
2. The money is on the account, seen in the bank's own app and not on a screenshot from the buyer: choose 2. It makes the code, prints the message and writes the sale down.

Hand-made codes have order numbers `MA-...`, so the app never asks the server for a next one: the plan just ends.

**Before `"open": true`:**
- an app version with `selling=true` and `store=code` is public, otherwise a code opens nothing;
- the owner has confirmed the prices, the 14 days, the 48 hours and 7 days for the transfer to arrive (done on 1 January 2027);
- the seller's status is settled. Read on the web on 1 January 2027, to check with the tax office: an auto-entrepreneur pays 1 % of services sold up to 200,000 DH a year and declares every month or quarter ([Le Matin](https://lematin.ma/economie/auto-entrepreneur-ce-que-prevoit-le-regime-fiscal-en-2026/361537)). Law 31-08 on distance selling ([text](https://adala.justice.gov.ma/api/uploads/2024/03/01/protection%20de%20consommateur-1709283839988.pdf)) asks for the seller's name, contact and address in the offer (art. 29), 7 days to withdraw (art. 36) and the money back within 15 days (art. 37). The page gives the legal name and address only in the answer to an order, not on the page: a lawyer should say if that is enough.
