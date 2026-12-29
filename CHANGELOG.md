# Changelog

## Unreleased
- **The opponents of the Gates have a face** (`Boss`, `BossPicture`, `tools/gates/bosses.py`). Four original pictures: the Stone Warden, the Tide Colossus, the Ash Runner and the Chain Keeper, each in its own hall.
  - The Gates page opens on the opponent of the week. Below the gates, the four of them with the athlete's own record: times beaten, best rank, fastest clear, and in how many weeks each comes back. One that has not been met stays in the dark.
  - A cleared gate shows the beaten opponent on the result.
  - Read in the background and only as large as shown. A phone that can't read one keeps the words. Each picture has a description for a screen reader.
- The test scripts refuse to run on a real phone: they uninstall the app or clear its data on whatever device adb finds.
- **The hall behind the pages, and Mystery colours** (`Hall`, `HallTest`).
  - Every page stands in a great hall: pointed arches, lamps, a floor of light, and a round window that is a clock showing the real time. Original, drawn by formulas, no picture file.
  - Its light follows the colours of the hour. It is worked out once away from the main thread and again every five minutes; nothing moves. Every text colour keeps 4.5:1 on its darkest and brightest point, in every set, day and night.
  - New colour set "Mystery": midnight blue, brass and candlelight, by day old paper and ink. "With the day" uses it from 9 in the evening to 5 in the morning.
  - Cards are lit from above. Settings, "Behind the pages": the hall or plain.
- **History and form of Free Flow** (`FlowHistoryScreen`, `FlowForm`, `FlowHistory`). Each exercise from training to training: best set, last 30 days, every training. For the last training a bar for how far each rep went, the pace, and what to work on.
  - It says when reps get shorter, when one was short, how many half reps weren't counted, when the hips hang or rise in push-ups, and when a set was hard because the last reps were slow.
  - Reps are only compared inside one set: the camera never stands in the same place twice. Tried on public recordings of real people: 277 of 304 sets of 6 reps or more get "Every rep went as far as the others", the others name what was different.
  - Kept in `growth.json`: 600 sets, the measures of each rep for the newest 120. Holds and burpees have no measures.
  - It is the "History and form" of ESF Pro. Until Pro is sold it is open to everyone, and the sets are kept in any case.
- **Friends, without a server or an account** (`FriendsScreen`, `Friends`; `V36FriendsTest`). In the Hub.
  - "Send my news" makes a message with a link: name, tier, Elo, streak, this week's challenge, the last 8 trainings and skills. Never a photo, age, weight, sore joint or place. The friend opens or pastes it.
  - One feed of everyone's trainings and skills, this week's challenge between friends, and "Cheer". All on the phone, also offline.
  - Someone new is only followed after a yes. Newer news replaces older, never the other way. Nobody checks what a friend's phone says, the page says so, and it never touches the athlete's Elo, XP or ranks.
  - A friend's page: their level, their numbers next to yours, everything their news has said, and a challenge to send them.
- **Clubs that share one board** (`ClubScreen`, `Clubs`; `V39ClubsTest`). They replace the crews, which were a list on one phone; a crew becomes a club by itself.
  - The board travels as a message in the group's own chat. Whoever opens it gets everybody's latest line, adds their own and can send it on: the newer line wins, and one's own only comes from one's own phone. Up to 30 members.
  - This week's trainings together against a goal of 3 for each member who is around, and the ranking of the weekly challenge.
  - Joining needs a yes. A member can be taken off the board on one's own phone and stays off. Nobody checks the lines, and they never touch Elo or ranks.
- **A card for one achievement** (`AchievementsScreen`, `AchievementCard`, `Achievements`; `V40AchievementsTest`). From the athlete passport.
  - Skills, personal bests, a verified level, the training streak and the last milestone of workouts, each as a picture for a feed: the hall at night, the move or the athlete in the light of the window, and the clock at the time it was done.
  - The card says how it was counted: logged by the athlete, done live in the app, or checked in a live circuit. Never the photo, age or weight.
- **Sponsored events with open accounts** (`SponsorScreen`, `Sponsors`; `V37SponsorsTest`).
  - The organizer of an event writes down what each sponsor gave, money or goods, and what it was spent on. Everyone in the event reads it, and it can be shared as text. The event says "Sponsored by ...".
  - A line is never erased, only cancelled with a reason. The accounts travel whole with the organizer's invitation, or not at all; an athlete's message carries none.
  - No money passes through the app and nothing checks the accounts, which the page says. A sponsor changes nothing in the ranking.
- **An athlete's file for a sponsor** (`ProjectScreen`, `AthleteFilePdf`, `AthleteProjects`; `V41AthleteFileTest`). In the Hub.
  - A goal from Skills with its steps, the training of the last 4 weeks, the athlete's own words, what it costs, and open accounts with the same rules as an event's. Sent as a PDF or as text.
  - What comes from the phone is never typed, and the file says so. Never the age, height or weight. An athlete under 18 needs the yes of a parent or guardian first.
  - No money passes through the app and it is not a public appeal for donations, which the page says.
- **Live video of an event** (`OwnEvents.liveLink`). The organizer pastes a link from YouTube, Twitch, Instagram, TikTok, Facebook or Kick, and it travels with the invitation. Links to any other page are refused. The app itself streams and records nothing.
- **Doc Kairo, a companion who lives in the app** (`KairoScreen`, `KairoStage`, `core/domain/companion`; `docs/KAIRO.md`). On Home and in the Hub.
  - His own room, The Loft, in 3D, with the light of the hour. He has a day of his own: balance in the morning, the bar before lunch, legs, pushing, skills, and rest at night.
  - He shows any move of the library at the athlete's level, rep by rep. One clock moves his body and the number, and his last reps get slower.
  - He asks how the athlete feels and plans a workout that fits: XP, never Elo. He answers 16 questions and typed ones (English, some French) from the athlete's own log. Pain goes to rest and a doctor, an emergency or a crisis to real people.
  - "Trains with you": in a workout he shows the exercises, says one short line and does his own set in the athlete's break, as many reps as they just did.
  - His story has 6 chapters that open with workouts together, never with money.
  - His words are written rules: no server and no language model. With "Speaks out loud" the phone's own voice reads them.
  - Second on the list of ESF Pro. Until Pro is sold he is there for everyone.
- **Next Move: your training read like chess** (`NextMoveScreen`, `NextMove`; `docs/MUSCLES.md`). On Home, in the Hub and after each workout.
  - The body, front and back, coloured by the work of the last 7 days or by recovery, and one number for the week.
  - The 3 best moves from here, with sets, reps, rest and the reason. "Play this line" opens them as a workout: XP, never Elo. They fit the level, the equipment and sore joints, and never load a muscle that is still tired.
  - The last 5 workouts move by move, with the marks of chess: brilliant, great, good, inaccuracy, mistake, and an accuracy.
  - Push against pull and 4 other balances, exercises that stopped growing with what to do, the sets of 16 parts of the body, and a secret a day with its study.
  - The athlete chooses a goal (stronger, bigger, last longer, better control), up to 3 muscles and a skill.
- **Every muscle in 3D** (`MuscleAtlasScreen`, `Muscle3D`). 102 muscles to turn, zoom and touch, in 3 layers down to the bones, or to find by name.
  - For each one: what it does, what a strong one gives, what a weak one costs, how to feel it, how to stretch it, a fact, its limits, the athlete's own numbers, the best exercises for them and a workout with those.
  - "Wake it up": a guided drill of 2 minutes to feel the muscle work on its own.
  - It has its own small renderer, not the one of the athlete. A phone that can't draw it shows the flat body, which can be touched too.
  - The body comes from BodyParts3D (CC BY 4.0, credited in the app).
- Both are the first thing on the list of ESF Pro. Until Pro is sold they are open to everyone.
- **The organizer's phone judges an event** (`JudgeScreen`, Hub, Your events, "Judge everyone with this phone"). For athletes in one place: the phone stands on the floor, they come one after the other, and it counts each of them with the same rules. They don't need the app.
  - The organizer types the names once, or pastes a whole list. "Call" starts the camera, which waits for the whole body, counts down and beeps for each rep. Burpees, and any set the organizer prefers, are counted by tapping.
  - The phone counts, the organizer decides: it counts, do it again, or no result. The best try of each athlete stays. Who isn't there yet goes to the end of the list.
  - The ranking grows on the same page. The names waiting stay on the organizer's phone; the ranking sent to friends says "judged", and only the organizer's phone can say that.
  - An event keeps up to 300 results. A message carries the first 40.
  - Camera counting beeps for each rep everywhere, as in the pocket.
- **Free Flow: train without a plan** (Train, `FreeFlowScreen`, `docs/FREE_FLOW.md`). Put the phone down and move: the camera names the exercise and counts it. Nothing is chosen beforehand.
  - 18 movements and 7 holds by simple rules on the body points: what stays in place and what moves. One beep for each rep, another sound for a new set. The name and the count are large enough to read from 3 m.
  - Next starts a new set. So does another movement, or a pause of more than 9 seconds.
  - At the end every name and number can be corrected, then it is saved as a workout: XP by the time it took, streak and history, never Elo.
  - Every rep is written to `draft.json`: when Android closes the app, the sets are still there for 6 hours.
  - Checked on public recordings of real people: 305 of 311 sets named right, 294 counted within one rep, 2 wrong sets in 10 hours of rest. Bars, handstands and holds only with drawn figures (`V32FreeFlowTest`).
- **Counting with the phone in the pocket works now** (`PocketCounter`, `PocketPanel`; `docs/POCKET_COUNTING.md`). It said "Measured" without having felt anything.
  - Why: it started after 2 seconds, so putting the phone away was read as two bad reps, which ended the set at 0, and that 0 was saved as measured. And a squat was read as "swinging": the old detector counted none of 83 recorded sets of squats.
  - Now there are 5 seconds to put the phone away (less when the pocket is felt), it waits until you hold still, and buzzes when you can go. One beep and buzz for each rep, another one for a half rep. Before the first good rep nothing ends the set.
  - Each movement is felt in its own way: squats by the angle of the thigh, pull-ups and dips by the height of the body, burpees by lying down and standing up.
  - The screen goes dark in the pocket, as in a call, so that cloth can't press Stop, and the count goes on. New permission `WAKE_LOCK`, which Android gives without asking.
  - A sensor that felt nothing says "Nothing measured" and offers to try again, to count by taps or to enter 0. This also goes for the phone under the face and on the body. A 0 is never marked as measured.
  - Push-ups in the level test no longer offer the pocket: the hips turn too little.
  - Checked on public recordings of phones in trouser pockets: 82 of 83 sets of squats right within one rep, 75 exact. Pull-ups, dips and burpees with made-up signals only (`V31PocketCounterTest`).
- **Go easy on a sore wrist, elbow or shoulder** (`JointCare`, `SoreCard`): one tap on Home ("Sore, injured or ill?"), on the Train plan or in Settings, and training goes on around the joint. Another tap ends it.
  - Moves that load the joint are replaced in the circuits, special training, skill paths, Gates and the daily quest: by the closest move that spares it, or by work for the legs and the trunk. Never harder, always possible with the athlete's equipment, never a jump for those who avoid them. An easier move gets more repetitions. A sore wrist keeps push-ups with a straight wrist, on the fists or on handles.
  - What is gentle is listed move by move (`JointCare.spares`), so a new move counts as loading until someone adds it. Reasons and sources: `docs/MOVES_RESEARCH.md`.
  - A workout made easier this way gives XP and keeps the streak, but is not rated (`Circuit.easy`): the Elo can't fall because of a sore joint, or climb on easier moves. Overload and targets for healthy days stay as they were.
  - Not changed: level tests, duels, records and the athlete's own circuits. An own circuit that loads the joint says so, and so does the page of an exercise.
  - After two weeks the card says to ask a doctor or a physiotherapist. The choice stays with the profile on the phone.
- **World map: cities without internet, parks in groups.** The city search uses a list of 69,472 cities in the app (`cities.bin`, 2.4 MB, from GeoNames, made by `tools/cities/cities.py`), also with French, Arabic and other names, and "Paris, Texas". It failed on phones without Google's address service. Only a name that isn't in the list goes to that service, and the message says what went wrong. Parks close together are one circle with their number; a tap opens the group.
- **Training days** (`TrainingDays`, `hub_days`): choose the days you want to train, from "This week" on Home or from Settings. The others are rest days: they never break the training streak or the quest streak, and never add to one. Without a choice nothing changes.
  - **One tap moves a day.** "Not today? Move it to tomorrow" puts today's training off, and a day already missed can move too, up to 6 days late. A freeze spent on a day that moves comes back. Training on a rest day makes up for the last missed day by itself.
  - Home shows the week as seven dots (done, planned, missed), says when the next training day is, and the week's athlete is full after the days you chose. The widget says "Rest day". The daily quest is light on rest days.
  - A choice counts from the day it is made, so it can't repair a streak that is already lost.
  - The week shows only real workouts: a day covered by a streak freeze used to look like a day of training.
- **A first workout before the level test** (`QuickStart`): a new athlete can answer three questions (push-ups, pull-ups, plank) and train for about 2 minutes without equipment, two rounds of push-ups, squats and a plank. The first level is a guess, Intermediate at most, marked "Unverified": it never counts as a tested result in ranks, progress or the power profile. The workout gives XP, never Elo. Home keeps the level test ready.
- The level badge gets smaller instead of losing its last letters, and an unverified one has its own line on Home.
- **World map** (Hub, Near you): a map of the whole world inside the app, with workout parks, saved spots and your events. "Use my location" asks for the approximate location only when tapped; it is not saved. Any park can be saved, opened in Google Maps or used for an event. Free services, no key and no account: MapLibre with OpenFreeMap. The parks of the whole world are in the app (`parks.bin`, from OpenStreetMap, made by `tools/parks/parks.py`), so they appear at once and without internet. Places taken from the map keep their exact point. The library adds about 11 MB of native code per processor type.
- **Your workout stays with you outside the workout page.** One button does the next step everywhere: start the block, next exercise, round done, go on after a rest (`SessionSteps`, shared with the workout page). An old button or a second tap does nothing.
  - **Pill at the top:** while a workout is open, every other page shows the exercise and the time. A tap makes it bigger, with the next step and "Open the workout".
  - **Lock screen:** a silent notification with the exercise, the rest counting down and the next step (`OutsideViews`). A tap on it opens the workout. It stays when Android closes the app, leaves with the workout or after 6 hours, and has a switch in Settings. Android 13 and later ask first, from the pill or Settings.
  - **Home screen widget** (`TodayWidget`): today's workout with Start, the next step during a workout, and the week's athlete. Two layouts, from 2x1 cells up. "Add the widget" in Settings.
  - **An athlete that fills up over the week** on Home and in the widget: full after four training days, so that rest days cost nothing (`TrainingWeek.fullness`). It gives no XP and no Elo.
- **Fits every phone:** very small ones, long and narrow ones, folding phones open and closed, phones on their side, tablets, and large text.
  - Pages are at most 640 dp wide and centred (`page(...)`, `full = true` for the welcome, the map and the athlete). Pictures follow the height of the screen (`shareOfHeight`), so Start stays in sight. On its side, the athlete stands beside the words or the choices.
  - Buttons grow with their text instead of cutting it, rows of choices go on to the next line, and a number or a name gets a little smaller instead of breaking in two (`LineText`): "1200" could read "12", and the + for the reps was pushed off a small screen.
  - Titles on two lines no longer touch each other.
  - **Camera counting:** the picture has the shape of the camera's own picture and follows a phone that is turned. Joint angles are now measured in real proportions; before, they were computed as if the picture were square, which bent every angle that is not upright or level (`PoseMath.inProportion`, `V27PictureShapeTest`).
  - **Android 8:** "Continue" on the name page went nowhere, because Android 8 gives a cleared focus straight back to the text box (`closeKeyboard` in `Fit.kt`).
  - Tested on GitHub at every change: `walk.py phones` (7 sizes, registration with the keyboard and a workout) and `walk.py versions` (Android 8 and 16).
- **The app moves when you use it.** The pill in the bar and in the tabs of Compete glides and stretches to the tab you tap, its icon jumps and the phone gives a light tick. Tabs slide side by side, a page opened from another one comes over it from the right. Cards and the Start button sink under the finger, tiles rise one after the other, the days of the week pop in, folds open smoothly, XP and Elo roll up and a finished workout throws confetti (`Touch.kt`, `PageMotion.kt`, `GlideBar.kt`). Every animation ends by itself, and none plays when the phone's animations are off.
- Store texts, privacy policy and data safety answers checked against the code. They now say that Google's camera library (MediaPipe) sends Google numbers about its own use, never the video. README and roadmap brought up to date. GitHub also photographs the main screens on a 7-inch and a 10-inch tablet.
- **Pause for an injury or illness** (`Pauses`, `hub_pause`): opened from today's card on Home or from Settings, Your health. The training streak and the quest streak stand still, with no time limit and without using a freeze. It can start up to 7 days back, because people who are ill don't open the app first; freezes spent on those days come back. Paused days never add to a streak. The first daily quest after a pause is half size, the training personality leaves the paused days out, and finishing a workout ends the pause.
- **Camera privacy in plain sight:** the camera page says, before counting starts, that the video stays on the phone and is never saved or sent. Checked in the code: each picture goes to the pose model on the phone and is dropped. It also says, as Settings does, that Google's camera library (MediaPipe) sends Google numbers about its own speed and use, as Google's terms ask.
- Own photo: the app says when the face is too far away to be sharp. A realistic athlete's drawn portrait now has the same hair colour everywhere (it was mixed with the anime colour on the Hub, the profile and the card).
- **Your own photo** on the passport and the profile, if you want: the app looks for the face on the phone and places each picture around it (`PhotoFit`), close like a passport photo, wider for the profile. Drag, spread, closer or further, "Place it for me", and a switch for each place. The drawn portrait stays the default. Android's photo picker, so no permission; the copy in the app has no place or date and is left out of the cloud backup.
- **See every exercise before choosing it.** In the library and in the circuit builder, a tap on a move opens it: the 3D athlete performs it, with the steps and the key point, then "Choose this exercise". The + still adds a known move at once, and going back keeps the place in the list. In the workout plan, a tap on an exercise shows how it is done under its name.
- **Athlete passport** (`Passports`, `PassportCard`): a number for life, level, title, Elo and stamps for skills, verified levels, gates, duels, streaks and sessions. It is given after the level test, checked when the app opens (at most every 4 hours, a tap skips it) and kept in the Hub, where it can be shared. Age, height and weight are never on it.
- **Welcome music for every level**: four original 14-second themes, computed by `tools/welcome/music.py`. The music opens alone, then goes down under the voice. Off in the settings if not wanted.
- **A welcome voice for every level**: 24 stronger sentences, 18 for each level, spoken by four voices of the open model Kokoro-82M (Apache 2.0) and recorded by `tools/welcome/voices.py` (72 files, 2.9 MB, `assets/voice/<level>/<id>.mp3`). No account and no key. The recordings don't say the athlete's name; it stands on the passport.
- **The 3D athlete shows 52 more moves** (279 of the 285 drawn ones), with equipment that moves along: plates on a belt, back or chest, dumbbells, ankle weights, a barbell, bands, towels, a climbing rope, a jump rope, an ab wheel, wall bars, a table, and rings that open and close (`MoveGear`, `MoveMotion.carried`). Alley-oop, gienger, shrimp flip, shoulder flag, `swing_90` and `swing_270` stay drawings.
  - Arms stay straight in the crosses, forearms lie on the floor in the forearm stand, the chest turns in the Russian twist, and the bridge arches.
  - Corrected drawings: rope climb, table row, band planche (the band now hangs from a high bar), bridge push-up, tiger bend, weighted muscle-up (vest instead of belt).
- Gymnastics rings look round up close (20 pieces instead of 12).
- **The 3D athlete appears sooner.** Measured so far only on GitHub's emulator, which has no graphics chip and is many times slower than a phone: 10 to 12 s from the second start on instead of 83 to 96 s, and 16 to 17 s instead of 93 to 160 s right after the install (three rounds each, in turns on one machine). Not yet measured on a phone.
  - **Someone new sees their first athlete sooner.** The 3D engine starts and the athlete is painted while the name is typed. The next page comes to rest before the athlete is built, and until they can be seen their first pose stays and the lights behind them stand still. Before, a new pose came every 2.6 s, also while the first one was still loading, and each is an athlete of its own to build. On GitHub's emulator the athlete now comes 10 to 11 s after "Continue"; before, they had not come after 5 minutes (three tries each, in turns on one machine).
  - **New looks show sooner.** The skin under hair and beard is painted once, when "Edit look" opens, and every new haircut or beard goes on top of it (`SkinPainter.paintHair`, `paintFaceHair`). The model is put together without an object for every number in it (`Glb`), with the same result to the last byte. An athlete who is ready no longer waits while another one is being painted. In the same three tries a new haircut was ready after 1.4 s on average instead of 2.7 s; new clothes take about as long as before (0.8 and 0.9 s).
  - The app prepares the athlete as soon as it opens, before Home is built, and the 3D engine starts at the same time instead of afterwards.
  - The painted skin and the model are kept in the cache folder (`athlete3d.bin`, about 15 MB), so the next opening reads them. A new look is kept as soon as it has settled, an update paints it again, and "Delete my data" removes it.
  - A page that slides in comes to rest before the engine starts and the athlete is built. SceneView draws nothing before that anyway, and the slide keeps the main thread to itself.
  - Shaders are asked for two parts at a time, and up to four when the phone already has them (`Reveal`).
  - A baseline profile (`app/src/main/baseline-prof.txt`): Android compiles the start, Home and the 3D code when the app is installed from Google Play.
  - **"App isn't responding" at the start:** seen once in 4 starts on the PC emulator, on battery, before this change. SceneView made the app wait without an end for the graphics thread, which was slow but not stuck, as soon as the 3D surface got its size. Now the surface comes only when that thread has loaded the engine and the athlete, so neither the start nor leaving the page waits for it. A later change of size waits a tenth of a second at most (`QuickResize`). GitHub's emulator never froze, with the old version either, so the repair is not proven yet.
  - While Filament compiled a shader, every frame sent it all the joints of the athlete again. After about a second its queue was full, and the whole app waited for the shader, up to 4 seconds on GitHub's emulator. Now the athlete holds still until they can be seen.
  - The drawn athlete who stands in while the 3D loads no longer breathes. Every new picture of the page took time from the shaders: in turns on one machine of GitHub, the 3D athlete came after 13 s with a still stand-in and after about 100 s with a moving one.
  - A part of the athlete counts as drawn only after a frame that was really drawn (`WatchedRenderer`). SceneView leaves frames out while the graphics chip is busy, so parts could be asked for too early, and the drawn stand-in could go before the 3D athlete was complete.
  - Home follows the athlete while another page is open. Coming back from "Edit look", it painted the old look once more before it showed the new one.
  - **GitHub draws the 3D athlete at every change** (`athlete3d.py`): ten starts, three haircuts, pages left at any moment, quick changes between two pages and the first athlete of someone new, with pictures and times. It fails when the app freezes, stops or never shows the athlete, or when a new look is painted twice or not kept.
  - The guard that switches a phone to 2D after a crash no longer forgets a start when a second 3D screen opens within 12 seconds.
- **The bar is there from the first picture on, and the Home tab always opens Home.** The bar came one picture after the page, so a very early tap on a tab landed on the card behind it. The Home tab could bring back the last page that was opened from Home (training days, daily quest, pause) instead of Home. Both found by the new 3D test, now checked in `walk.py`.
- Leaving a page with the 3D athlete right after opening the app no longer waits for all the shaders: the first athlete is drawn one part at a time, so Android has no reason to close the app. The log shows how long each part took.
- **129 more moves** (289 in the library): parallel bars, parallettes, rings, pole, rope, wall bars, bands, belt or vest, barbell. Statics, dynamics and weighted lifts, each with a drawing, three steps and the key point. The 3D athlete performed 227 of the 285 drawn moves at first; moves whose equipment travels with the body stay drawn. Sources: `docs/MOVES_RESEARCH.md`.
- **What do you train with?** On the Train plan: pick your equipment, bodyweight or added weight. Circuits and Gates only use what you have (`GearFit`). Added weight starts after 10 pull-ups or 12 dips, from 18, and climbs by 2.5 kg once all sets are done. The weight used is saved with each set. A circuit without a bar is rated 50 Elo lower; added weight does not change Elo.
- **Skill paths and special training follow your equipment and added weight too.** A move you can't do is replaced by the closest one you can (`GearFit.standIn`), with more reps when it is easier. When a skill is possible with what you have, every step on the way is too; otherwise the path says what is missing. With "Added weight", supporting pull-ups and dips and the tendon hangs get weight once you are ready. No weights under 18, also on weighted paths. Without a choice nothing changes.
- **48 skills instead of 13**, with Static, Dynamic and Weighted filters, a training path for each and a new rarity, Elite. The 13 earlier ones are unchanged.
- Your own circuits: added weight per exercise. The phone counts weighted moves the way it counts the same move without weight.
- **Near you** (Hub): finds workout parks, pull-up bars, gyms, training groups and competitions by opening the search in the phone's map app or browser. No location permission, no map key, no server. Found places can be saved (typed, or pasted from Google Maps) and used for one of Your events.
- **Varied realistic athletes:** each one is put together from parts: 17 face shapes, 10 skin tones, 11 hair cuts in 12 colours, 6 beards, 12 pairs of brows, 7 eye colours and 20 garments in 16 colours. The face has its own close-up picture with pores, freckles, lips and single hairs, and the eyes shine.
  - "Edit look" has 24 ready-made athletes, "Surprise me", "New face, same style", "Undo", and a wardrobe: hoodies, T-shirts, tank tops, track jacket, sports top, shorts, joggers, track pants, leggings, skirt, headband, headscarf, trainers. The Look tab shows the face up close.
  - New athletes start realistic, with a face of their own. Rivals all look different, also in the 2D lists. Saved athletes keep their drawing style, skin tone and colour.
  - Long hair is tied up in a bun for exercises and for poses such as the handstand, so it never points at the sky. The bun can also be chosen.
  - Clothes stay visible in a handstand or lever: the engine now knows where they are when the body is not standing.
  - A new look is made in the background while the old one stays on screen, and changing clothes doesn't paint the skin again.
  - After the first look in the app: no more dark marks at the waist and armholes of shirts, waistbands and the skirt sit under every top, chests are smooth, and short hair has a softer, less even edge at the forehead without the shine.
  - Short hair (buzz cut, fade, and the edge of combed hair) now stands on the head as layers of small strands, with a rounded hairline, sideburns and a fade that thins out, instead of a painted cap. A headband no longer lets strands through at the front.
  - A hair colour someone chooses (colour, gallery or "Surprise me") stays as chosen. Only a colour nobody touched turns grey with age.
- Weight without a height now changes the body too. Greying hair no longer rebuilds the athlete for every step of the age slider.
- **Your 3D athlete shows every exercise in Train.** A round is done one exercise at a time: the athlete performs it on a loop with the bar, rings, bench or wall it needs, and Next goes to the next one. The same before a block and during rests. Under it: three steps, the key point, how the phone can count it and what is not a rep. The exercise you are at survives the app being closed.
  - `MoveMotion` (`core/domain`) turns the drawn guides into motion for the real skeleton: hands and feet that carry weight stay in place, palms lie flat or close around the bar, knees fold their own way, the trunk follows what holds it up. 81 exercises. `swing_90` and `swing_270` stay drawn, because their turn can't be shown truthfully yet.
  - Feet and hands no longer slide over the floor: they step, hop or stay. Turning jumps turn in the air, the toes stay put when a heel rises, and the cartwheel travels along a marked line, then back to the other side.
  - `Avatar3DView(move = ...)` plays it; the drawn figure stands in where 3D isn't possible. With reduced motion, the positions follow each other as still pictures.
  - Closer to real: thumbs close around the bar, the posts stand clear of the body and bar exercises are seen more from the front.
  - Hands grip for real: they roll around the bar, rail or ring with the forearm and stay closed around it from the hang to the support. Before, the bar slipped out of the hand near the top of a pull-up.
  - The body carries its weight: held by the hands alone, its centre of mass stays under the bar or above the hands. Planches lean forward, levers hang behind the bar, the chin goes over the bar, the chest meets it, a flag has straight arms. Muscle-up, swing 180 and the 360s are redrawn: the body turns about itself and goes over the bar instead of floating around it. Feet no longer sink into the floor.
  - Posture, compared with calisthenics tutorials (Andry Strong, Bruno Žgela; watched for technique only): push-ups, plank and planche lean are one straight line instead of sagging at the hips, the upper back rounds and the hips tuck under when straight arms push, dips and rings are done with straight legs, the dragon flag holds the edges of a real bench, the pike push-up has straight legs, and the archer pull-up and push-up go right over to one hand.
  - The Next button fits on the first page (one-line timer), the page stays in place from one exercise to the next, and the exercise row follows along. The drawn figure has the same dark ground as the 3D.
  - Hands stay on the bar while the body moves: the skin followed the joints one picture late. The bar touches the chest or the thighs instead of passing through them, and the chin clears it in a pull-up.
  - Home shows the skills as Train does: hands closed on the bar or the pole, or flat on the floor in the handstand and the planche, which now leans forward.
- **One counting method for the whole workout:** chosen on the plan before "Start session" (best for each exercise, camera, pocket, taps, or counting yourself), used for every exercise, remembered for next time and changeable at any moment. Where the method can't judge a movement, the card says so and the best other one is used.
- **Colours that fit the moment:** Settings has the theme (phone, light, dark, or by the hour) and colour sets, with an automatic one that follows the time of day. Every set passes the contrast test.
- **A welcome voice:** a few words when the app opens, chosen for the hour, the streak and the time away. At most every four hours; silent when the phone is, during music, a call or a screen reader. Recordings go in `assets/voice`; without one, the phone's own offline voice speaks. Can be turned off in Settings.
- Library search: results replace the filters while the keyboard is open.
- **Special training changes every Monday:** four different weeks of tendon, explosive and coordination sessions for each level, chosen by the date, without internet. Freestyle still climbs its ladder.
- Fixed: the app could close by itself right after being reopened, when Android had closed it in the background and showed the start screen without the logo.
- Fixed: leaving or changing the camera mode while a frame was being read could close the whole app. The pose model now closes after its last frame.
- **Your events** (Hub): make an event with a test, an end date, a place and a group chat link; invite friends by message; each event has its own ranking. Results travel in the messages, without a server. The organizer can ban an athlete and let them back in. The place opens in the phone's map app. Never changes Elo.
- **Count live in workouts:** every exercise of a round can be counted by the phone, as in the level test: camera, face touch, pocket motion, hold sensor, or taps. Each exercise offers only the modes that can judge it. The count goes into the round, the review shows which sets the phone measured, and moves done one leg at a time count both legs.
- **Age, height and weight** (optional): asked while creating the athlete, changed later in "Edit look" or Settings, in cm/kg or ft/lb.
  - The realistic 3D body has four new morph targets per sex, built with MakeHuman (heavier, lighter, less trained, older), mixed live while a slider moves. The strength tests decide how much of a high weight is drawn as muscle. Height sets the size and age greys the hair. The anime and 2D bodies follow with thicker or thinner limbs.
  - Workouts: tested reps are carried over to a changed body weight (Epley), jumps are replaced from 60 or a BMI of 30 below Advanced (or by choice), rests grow from 50 and 65, targets grow in smaller steps under 18 and from 65, and balance work is added from 65. The plan says what was changed and why, with bar height, hand width and kilos per rep. A circuit without its jumps is rated 50 Elo lower.
  - Three new exercises without a jump: step jack, march in place, step-back burpee.
- **Easier to use:** the athlete stays in view while you edit, choices are in three tabs, edits save themselves; "Train today" sits at the top of Home and "Start session" at the top of the plan; + and − repeat while held.
- Registration is kept from the first letter of the name (look and test answers too), and so is every finished test of the live verification, for up to 6 hours. Before, both were lost when Android closed the app.
- A workout under way survives the app being closed, which phones short of memory do seconds after you leave it. Opening the app goes straight back to it, for up to 6 hours.
- **ESF Open** (`:app:assembleOpen`): the owner's personal copy with every skill, shop item, season reward, duel, event and the elite look open. Own app id, so it sits next to the normal app; tier, Elo and results stay real. Not for Google Play.

## 0.9.0 · First Play version
- Free version: no ESF Pro, paid packs or ads; what Pro would add is included. Sales come back with `selling=true`.
- Health notice on the first screen and in Settings; privacy text and a link to the policy; "Delete my data" also removes sensor logs.
- Android backup keeps the profile and history, not the videos.
- CI also starts the shrunk release build on the emulator.
- Camera rep counting works in the shrunk release build (it failed to load the pose model there).
- Welcome screens: pages no longer show through each other, and the keyboard no longer covers what you type, here or on any other screen.
- A workout done in full never lowers Elo, also for a strong athlete on an easier circuit.

## v8 · 2026-12-23 · Launch-ready: anime athlete, growth, ESF Pro
### Added
- **Anime athlete:** custom Filament materials compiled with matc 1.56: 3-band cel shading with a tier-colour rim, inverted-hull ink outline, and a flickering ki-aura hull that follows the pose. A procedural anime face is painted on the body texture: mirror-symmetric big eyes with highlights, brows, mouth, blush, plus seeded one-sided marks (scar, stripes, beauty mark, bandage, star). Vivid archetype hair. "⚡ Power up" burst on tier up. Anime / Realistic toggle in Edit look.
- 5 original archetypes: Street Brawler, Sky Gymnast, Shadow Ninja, Iron Monk, Storm Runner, with seeded eyes, iris colour, brows, hair style, spikes and accessories (wraps, scarf, headband, gloves).
- 2D anime portrait (`AnimePortrait`) with aura flames and speed lines (Advanced / Legend).
- **Hub tab:**
  - anime trading card PNG and 9:16 MP4 clip (Media3 Transformer) through the share sheet;
  - "Challenge a friend" links `esf://challenge?...` (checksummed) with an inbox;
  - weekly global challenge (timer + tap counter, estimated percentile);
  - monthly season pass (20 levels, free + Pro tracks);
  - local crews;
  - shop (cosmetic auras, frames, titles; gems; streak freezes);
  - streak freeze applied automatically on app open.
- **ESF Pro:** Play Billing 9 subscription (monthly / yearly, 7-day trial), restore purchases, honest paywall. Free users get 1 camera-verified test a week. One-time cosmetic packs. Debug builds use a fake store.
- **Optional rewarded video** (AdMob + UMP consent): user-started only, 3 a day, never during sessions, hidden for Pro, test ids in debug, off in release until real ids are set.
- **Official Record Attempt** (Pro): uncut video via the camera app, full-screen timer for the frame, 2 witnesses + timekeeper, rep / no-rep log, evidence pack (video + PDF with signature lines + JSON with the video's SHA-256).
- Night / Day / Follow-phone themes with a new palette (navy-violet night, neon cyan, sakura pink, gold, electric lime). WCAG contrast unit test.
- Tablets and foldables: navigation rail at 600 dp and wider.
- Settings: theme, restore and manage subscription, ad privacy choices, delete my data.
- Kotlin Multiplatform: `core:model`, `core:domain` and `core:data` build for JVM/Android, iosArm64 and iosSimulatorArm64. okio file storage.
- Release: target/compile SDK 36, R8 + resource shrinking, signing from gitignored `keystore.properties`.
- Docs: MONETIZATION, GROWTH, IOS_PLAN, RELEASE.
### Changed
- AGP 8.13.2, Gradle 8.14.3, Kotlin 2.3.21, Compose BOM 2025.10.01, AndroidX updates. versionCode 8 / 0.8.0.
- Record source label is now "Official world record" (no third-party trademark in the UI).

## v7 — 2026-12-22 · Trustworthy assessment
### Added
- Rules table (`ChallengeRules`) for 4 challenge types (dynamic, strict pull/dip, isometric, single-side) plus conditioning: start position, what counts, no-rep, warm-up, cap, tempo, rest, checklist, allowed sensor modes.
- Progression tree (`ProgressionTree`): 6 patterns × 5–7 levels mapped onto the existing test anchors. Hitting the cap with clean reps steps up to the harder variation straight away; 0 clean reps steps down.
- Pre-test screen: looping demo, the 3 rules, mode picker, warm-up tick before "I'm ready", burn-vs-joint-pain message, Pain / stop always on screen, auto-end after 2 form breaks in a row.
- Form checklist after each set; any "No" logs the set at the easier progression.
- Rest 2–3 min between tests; skipping it flags the next test (not counted for verification).
- Tempo metronome (2-1-1, 3-1-1, 2-1-2) with beeps and vibration.
- Touch-to-Score (proximity, on the beat): Perfect / Good / Miss, combo, score, boss bar.
- Pocket mode (accelerometer): gravity filter, lobe rep detection, kip / swing / short-range (half rep) rejection, smoothness score.
- Hold sensor (tilt) for L-sit and hollow holds.
- Camera mode: MediaPipe Pose Landmarker (on-device) + CameraX, framing check, One-Euro smoothing, rep state machines and hold windows; "✓ Verified (camera)" badge.
- Anti-cheat: >150 % of recent best (tap mode) or >1 tier up within a day → flagged, hidden from leaderboard and events until redone with a sensor or camera.
- Conservative start: unverified athletes train at 65 % of the self-report, ramped by an RPE 1–10 prompt after each workout.
- 15 s proof clip (recorded with the phone camera, kept on the phone) replaces the video link for Iconic, Rare and Ultra Rare skills; rules shown on skill claims and mastery attempts.
- Opt-in sensor logging for a future rep AI (`docs/AI_PLAN.md`).
- Debug simulator (debug builds only): scripted sensor traces and pose replays through the real detectors; simulated circuits are labelled and never saved.
- Docs: `docs/TESTING_ON_PHONE.md`, `docs/AI_PLAN.md`; ROADMAP notes what needs a backend.
### Changed
- Debug APK carries native code for arm64, armv7 and x86_64 only (x86 dropped, −22 MB).
- 27 new unit tests (90 total).

## v6 — 2026-12-22
### Changed
- Skills page: every skill now shows a black silhouette of the movement itself (with its bar, pole, wall or floor) instead of a star. Locked skills are greyed with a lock badge, unlocked ones get a check badge, the hidden Legend skill stays "?". The detail sheet shows the silhouette large. Drawn as vectors (`SkillPictograms` + `SkillSilhouette`), with TalkBack labels. 3 new tests (63 total).

## v5 — 2026-12-22
### Added
- Lifelike 3D athlete: Quaternius "Universal Base Characters" (CC0) male and female bodies with a full humanoid skeleton.
- `HumanPoser`: poses the skeleton into the best skill (standing, muscle-up, front lever, human flag, planche, handstand) by aiming each bone at the rig, and reshapes it from scores (collarbones and chest from push, back taper from pull, limb thickness from arms/legs, leaner with endurance, small seeded variation in height and width). 4 new unit tests (60 total).
- Skin tone and outfit colour applied to the body texture; hair styles and hair colour from the look; beard on some male athletes (seeded); body chosen from presentation.
### Kept
- Lighting (IBL, warm key with soft shadows, tier rim light, Legend rainbow), floor and crowns; the shape-built figure is the fallback if the model fails to load.

## v4 — 2026-12-22
### Added
- Android 12 SplashScreen with an animated logo (ring draws, mark fades in) and a zoom-out exit; adaptive launcher icon.
- Onboarding: hero with parallax glow orbs and an athlete cycling through skills; "builds itself as you choose" page; "Honest by design" page; haptics on page and choice changes.
- `:core:avatar3d`: Filament/SceneView athlete with PBR skin/cloth/metal, IBL, sun key light with soft PCF shadows and contact shadows, tier-coloured rim light (rainbow for Legends), SSAO, bloom, breathing chest and floating crowns.
- My Athlete screen: drag to orbit, pinch to zoom, compare side by side with the #1 rival, 2D toggle, "built from your training" breakdown.
- Home hero shows the 3D athlete; returning-athlete greeting with today's session.
- `AvatarRig`: one skeleton for all 6 poses used by both renderers; 5 new unit tests (56 total).
### Changed
- 2D avatar re-shaded (gradients, rim light, AO outline, floor shadow) as the fallback.
- Look chosen in onboarding is saved right after the self-report test.

## v3 — 2026-12-16
- World records, mastery grades, avatar, Compete tab (Ranking | Events | World).
### Fixed
- Bottom navigation `popUpTo(home)`; avatar animation throttled to ~12 fps for slow devices.
