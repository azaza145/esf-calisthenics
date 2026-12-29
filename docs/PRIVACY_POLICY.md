# ESF Calisthenics: Privacy Policy (draft)

_Last updated: 25 December 2026. Replace [CONTACT EMAIL] and [DEVELOPER NAME] before publishing, host this page at a public URL, and put that URL in `PRIVACY_URL` in `app/build.gradle.kts`._

ESF Calisthenics ("the app") is made by [DEVELOPER NAME]. This policy explains what the app does with your information.

## The short version
- We have no servers. Your profile, photo, training data, scores and videos **stay on your phone** unless you share them or your phone's own backup is on, and we can't see them.
- The camera is only used while you use camera mode or record a proof clip. Images are analysed on the phone and never sent.
- Google's camera-counting library sends Google numbers about how it runs, never your images. Details below.
- The world map gets its pictures from a map service, which sees the area you look at. Your approximate location is only read if you tap the button for it. Details below.
- The app shows no ads, sells nothing and does not track you.

## What the app stores on your phone
- Profile: athlete name, avatar choices (style, colours, skin tone, hair), tier, Elo, XP, streaks.
- Body, only if you enter it: birth year, height and weight. They shape your 3D athlete and your workouts. They are not on the share card or in challenge links.
- Your photo, only if you choose one for your passport and profile: a smaller copy without its place and date. The app can only read the photo you pick, and looks for the face on the phone to place it. It is not used to recognise you. If you tap “OK, read the colours”, the app also reads the colour of the skin and the hair from it, on the phone, as a first guess for your 3D athlete. Only the colours you then choose are kept.
- Training: assessment results, workouts, reps, times, skill attempts, record attempts, events and duels against simulated rivals.
- Names of other athletes, only if you organise an event and type them, with the result your phone counted for each. They leave your phone only in an invitation or a ranking you send. Ask the athletes first.
- Places, only if you enter them: the city you search in and the training spots you save.
- Proof clips and record-attempt evidence that you record.
- Optional sensor logs (off by default): motion readings during sets. You turn them on or off on the "Verify your level" screen.

You can delete all of it at any time in **Hub → Settings → Delete my data**, or by uninstalling the app.

## Your own backup file
In Settings you can save your profile, training history, events and saved spots, with the names other people gave you for an event or as witnesses, to a file. You choose where it goes and the password that locks it. We never receive the file or the password, and can't open it. Your photo and videos are not in it. "Delete my data" doesn't delete files you saved yourself.

## Android backup
If backup is turned on in your phone's settings, Android saves a copy of your profile, training history and saved spots to your own Google account, so you can get it back on a new phone. Your photo, videos, evidence packs and sensor logs are not in that copy. We have no access to it. You can turn it off, or delete the backup, in your phone's settings.

## Finding places and groups
When you tap a search in **Near you**, the words shown there and your city, if you typed one, open in your phone's map app or browser (for example Google Maps). That app may use your location under its own settings and policy. We don't see the search or its results.

## World map and your approximate location
The world map works without your location. If you tap **Use my location** and allow it, the app reads your **approximate** location (never the exact one), only while the map is open, to move the map there and show distances. The app does not save it and we never receive it. You can take the permission back in your phone's settings at any time.

The workout parks are in the app itself, so finding them tells nobody anything. To draw the map, your phone contacts these services over the internet. Like any website, they see your IP address and the area of the map you look at, which is around you after you use your location. They do not get your name, profile or training:
- [OpenFreeMap](https://openfreemap.org) for the map pictures.
- Your phone's own address service (usually Google), only when the city you type on the map isn't in the app's own list. It then gets that name.

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors. Cities © [GeoNames](https://www.geonames.org), CC BY 4.0.

## Camera, motion and proximity sensors
- **Camera:** used to count reps, in Free Flow also to recognise the exercise (on-device pose detection with Google MediaPipe), for proof clips, and to read the QR codes of matches. Frames are processed in memory on the phone and are not sent to anyone. For each set of Free Flow the app keeps, with your training history, the marks of the reps and a drawing made of joint angles and a stick figure (your "movement print"), never a picture of you. It leaves the phone only if you share it, or in the backups described above. When an organizer's phone judges an event, the app asks each athlete before it uses the camera; without a yes it counts by tapping.
- **Motion and proximity sensors:** used to count reps and check holds while a test is running. Readings are processed on the phone.

### What Google's camera library sends
**Match codes:** when you show or send your passport code, it holds your name, passport number, level, Elo and judged matches, signed by your phone. A result code holds your name, sets, points and rank. Only the people you show or send them to get them; nothing goes to a server. The organizer's phone keeps the names and results of a match until the match is deleted there.

Camera counting uses Google MediaPipe. Your images are not sent to Google, but the library sends Google technical data about its own use: how often it starts and runs, how fast it is, the kind of input it gets (such as the image size), the app's identifier, and the system and version of your phone. Google uses it to measure, debug and improve MediaPipe, under the [Google Privacy Policy](https://policies.google.com/privacy) (see the [MediaPipe notice](https://developers.google.com/edge/mediapipe/legal/tos)). We don't receive it. If you don't want this, don't use camera mode: every exercise can also be counted another way.

## Workout on the lock screen and the widget
During a workout the app can show a silent notification with the exercise, the rest and a button for the next step, so anyone who looks at your locked phone can read it. Android asks you first on newer phones, and you can turn it off in **Hub → Settings**. The home screen widget, if you add it, shows today's workout and how many days you trained this week. Both are made on the phone and send nothing.

## Welcome voice
The welcome is a recording in the app, or your phone's own speech with a voice that works offline. When it says your name, that happens on the phone. You can turn it off in **Hub → Settings**.

## Children
The app is intended for people aged 13 and over and is not directed at children.

## Health information
The app records exercise performance and, if you enter them, your age, height and weight. It uses them on the phone to choose exercises, targets and rests. If you pause your training, it keeps the dates and whether you chose injury or illness, only to protect your streaks. If you tell it that a wrist, an elbow or a shoulder is sore, it keeps that and the day you said so, only to choose other exercises, until you turn it off. It is not a medical device and does not give medical advice. Stop exercising if you feel pain.

## Sharing you start yourself
When you share an athlete card, an achievement card, your passport (with your photo, if you put it there), a clip, an evidence pack or a challenge link, it goes to the app you choose (for example WhatsApp or TikTok). A challenge link contains your athlete name, tier, Elo and score. "Send my news" contains your athlete name, tier, Elo, streak, result in this week's challenge, your last 8 trainings and skills with their times, and a random-looking code that tells your friends' phones it is you again. A club's board contains the club's name and, for you and each other member, the athlete name, tier, Elo, number of trainings and result in the challenge of the week, the time, and the same random-looking code. Whoever gets it can send it on. An event invitation contains the event's name, place and group link if you typed them, and the names and results in its ranking. If you wrote down sponsors, the organizer's invitation also contains their names, the amounts and what they were for. If you added a live video, it contains that link. The athlete file for a sponsor contains your name, level, Elo, number of workouts and skills, your goal and its steps, and what you typed: your words, the costs and the accounts. It never contains your age, height or weight. What happens then is covered by that app's policy.

## Changes and contact
We'll update this page before the app starts collecting anything more, for example if a later version adds online accounts, purchases or ads. Questions: [CONTACT EMAIL].

---

## Data safety answers (for Play Console, internal use)
For the free version (`selling` and the AdMob ids not set in `keystore.properties`):

| Question | Answer |
|---|---|
| Does the app collect or share user data? | **Yes**, because Google also counts what a library sends. Only the rows below. Shares the user starts, Android backup to the user's own account and what stays on the phone (profile, photo, body numbers, health pause, sore joints, training, videos) are not collection. |
| Approximate location | Collected and shared: the map area sent to the map service can be around the user. Optional. Purpose: App functionality. Not for ads or tracking. |
| App activity: app interactions | Collected and shared (Google MediaPipe, camera mode). Optional. Purpose: Analytics. |
| App info and performance: diagnostics | Same as above. |
| Device or other IDs | **Check before sending.** Google's MediaPipe notice names the app's identifier but no device identifier. Its sister library ML Kit does send one per installation. Declaring it is the cautious answer. |
| Encrypted in transit? | Yes for what the app sends itself. Google's MediaPipe notice doesn't say; ML Kit's says HTTPS. |
| Contains ads | No |
| Uses an advertising ID | No (the permission is removed in `app/src/free/AndroidManifest.xml`) |
| In-app purchases | None |
| Can users ask for deletion of collected data? | No: the data above goes straight to Google and we can't reach it. What is on the phone is deleted with Hub → Settings → Delete my data, or by uninstalling. No account exists. |
| Health apps declaration | "Activity and Fitness". Not a medical device. Google asks it of every app, also in a closed test. |

Sources, read on 25 December 2026: [Data safety form](https://support.google.com/googleplay/android-developer/answer/10787469), [Health apps declaration](https://support.google.com/googleplay/android-developer/answer/14738291), [MediaPipe terms](https://developers.google.com/edge/mediapipe/legal/tos), [ML Kit's data list](https://developers.google.com/ml-kit/android-data-disclosure).

Before turning on ads or sales, go through this table and the policy again: AdMob collects device IDs, app interactions and approximate location, and that must be declared first.
