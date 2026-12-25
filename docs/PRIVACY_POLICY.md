# ESF Calisthenics: Privacy Policy (draft)

_Last updated: 25 December 2026. Replace [CONTACT EMAIL] and [DEVELOPER NAME] before publishing, host this page at a public URL, and put that URL in `PRIVACY_URL` in `app/build.gradle.kts`._

ESF Calisthenics ("the app") is made by [DEVELOPER NAME]. This policy explains what the app does with your information.

## The short version
- We have no servers. Your training data, scores, avatar and videos **stay on your phone**, and we can't see them.
- The camera is only used while you use camera mode or record a proof clip. Images are analysed on the phone.
- The app shows no ads, sells nothing and does not track you.

## What the app stores on your phone
- Profile: athlete name, avatar choices (style, colours, skin tone, hair), tier, Elo, XP, streaks.
- Body, only if you enter it: birth year, height and weight. They shape your 3D athlete and your workouts. They are not on the share card or in challenge links.
- Your photo, only if you choose one for your passport and profile: a smaller copy without its place and date. The app can only read the photo you pick, and looks for the face on the phone to place it. It is not used to recognise you.
- Training: assessment results, workouts, reps, times, skill attempts, record attempts, events and duels against simulated rivals.
- Places, only if you enter them: the city you search in and the training spots you save.
- Proof clips and record-attempt evidence that you record.
- Optional sensor logs (off by default): motion readings during sets. You turn them on or off on the "Verify your level" screen.

You can delete all of it at any time in **Hub → Settings → Delete my data**, or by uninstalling the app.

## Android backup
If backup is turned on in your phone's settings, Android saves a copy of your profile, training history and saved spots to your own Google account, so you can get it back on a new phone. Your photo, videos, evidence packs and sensor logs are not in that copy. We have no access to it. You can turn it off, or delete the backup, in your phone's settings.

## Finding places and groups
When you tap a search in **Near you**, the words shown there and your city, if you typed one, open in your phone's map app or browser (for example Google Maps). That app may use your location under its own settings and policy. We don't see the search or its results.

## World map and your approximate location
The world map works without your location. If you tap **Use my location** and allow it, the app reads your **approximate** location (never the exact one), only while the map is open, to move the map there and show distances. The app does not save it and we never receive it. You can take the permission back in your phone's settings at any time.

To draw the map and find parks, your phone contacts these services over the internet. Like any website, they see your IP address and the area of the map you look at, which is around you after you use your location. They do not get your name, profile or training:
- [OpenFreeMap](https://openfreemap.org) for the map pictures.
- [private.coffee](https://private.coffee), a public OpenStreetMap server, for the workout parks. It gets the area rounded to about 5 km.
- Your phone's own address service (usually Google), which gets the city you type on the map.

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.

## Camera, motion and proximity sensors
- **Camera:** used to count reps (on-device pose detection with Google MediaPipe) and for proof clips. Frames are processed in memory on the phone and are not sent to us.
- **Motion and proximity sensors:** used to count reps and check holds while a test is running. Readings are processed on the phone.

## Welcome voice
The welcome is a recording in the app, or your phone's own speech with a voice that works offline. When it says your name, that happens on the phone. You can turn it off in **Hub → Settings**.

## Children
The app is intended for people aged 13 and over and is not directed at children.

## Health information
The app records exercise performance and, if you enter them, your age, height and weight. It uses them on the phone to choose exercises, targets and rests. If you pause your training, it keeps the dates and whether you chose injury or illness, only to protect your streaks. It is not a medical device and does not give medical advice. Stop exercising if you feel pain.

## Sharing you start yourself
When you share an athlete card, your passport (with your photo, if you put it there), a clip, an evidence pack or a challenge link, it goes to the app you choose (for example WhatsApp or TikTok). A challenge link contains your athlete name, tier, Elo and score. What happens then is covered by that app's policy.

## Changes and contact
We'll update this page before the app starts collecting anything, for example if a later version adds online accounts, purchases or ads. Questions: [CONTACT EMAIL].

---

## Data safety answers (for Play Console, internal use)
For the free version (`selling` and the AdMob ids not set in `keystore.properties`):

| Question | Answer |
|---|---|
| Does the app collect or share user data? | **Yes: approximate location only.** The map area sent to the map services can be around the user, so declare "Approximate location": collected and shared, optional, purpose "App functionality", encrypted in transit, not used for ads or tracking. Nothing else: Google counts data as collected only when it leaves the device for the developer or a third party. Shares the user starts and Android backup to the user's own account are not collection by the developer. |
| Contains ads | No |
| Uses an advertising ID | No (the permission is removed in `app/src/free/AndroidManifest.xml`) |
| In-app purchases | None |
| Can users delete their data? | Yes: Hub → Settings → Delete my data, or uninstall. No account exists. |
| Health apps declaration | Activity and fitness. Not a medical device. |

Before turning on ads or sales, go through this table and the policy again: AdMob collects device IDs, app interactions and approximate location, and that must be declared first.
