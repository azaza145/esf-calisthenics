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

## 4. Versions
`versionCode` must go up on every upload (`app/build.gradle.kts`). The first Play version is `versionCode 9`, `versionName 0.9.0`. Target SDK 36 (Android 16), min SDK 26 (Android 8.0).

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
