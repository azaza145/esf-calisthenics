# Growth: what makes people share and come back

| Loop | What the user does | Why it spreads or retains | Where |
|---|---|---|---|
| **Anime trading card** | "Share card": a PNG with the anime portrait, archetype, Elo, tier, title, planet score and this week's result | Unique, collectible art made from your real stats. Every card carries a challenge link. | `hub/ShareCard.kt` |
| **9:16 clip** | "9:16 clip": a 5-second MP4 with a push-in zoom (Media3 Transformer), made for Reels / Shorts / TikTok | Vertical video is the native format of those feeds | `hub/ShareClip.kt` |
| **Challenge a friend** | The share text has `esf://challenge?from=…&elo=…&c=<challenge>&s=<score>&k=<checksum>`. Opening it puts the challenge in the friend's inbox and shows "X challenged you!" | Direct peer challenge. Edited links (changed score) are rejected. | `ChallengeLink`, `MainActivity.handleLink` |
| **Weekly global challenge** | One challenge for everyone each week (seeded by ISO week; rotates push-ups / squats / burpees / plank / pull-ups / dips). Timer + tap counter. | Shared weekly moment, estimated percentile, +30 gems for the first result | `Weekly`, `WeeklyScreen` |
| **Daily streak + freeze** | Missed days are covered by streak freezes (consumed automatically on app open, max 3) | Loss aversion without punishing one bad day | `StreakGuard` |
| **Season pass** | Monthly, 20 levels from workout XP. Free track (gems, freezes, title) and Pro track (exclusive auras and frames). | Monthly reset is a reason to return; the Pro track is a reason to upgrade | `Season`, `SeasonScreen` |
| **Club** | One board for up to 30 people that travels as a message in their own group chat; a weekly goal together and the challenge ranking | Every board sent is an invitation | `Clubs`, `ClubScreen` |
| **Power-up moment** | The 3D athlete flares its ki aura on tier up (and on "⚡ Power up" in Edit look) | A satisfying moment worth screen-recording | `Avatar3D.kt`, `HumanAthlete.powerUp` |

## Known limits (until there is a backend)
- `esf://` links open the app if it's installed. On the web (a WhatsApp preview, say) they aren't clickable. **Next:** a domain plus Android App Links (`https://<domain>/c/...` with `assetlinks.json`), with a fallback page that links to the Play Store.
- The weekly percentile is a modelled estimate, and the app says so. A global leaderboard needs the server described in `ROADMAP.md`.
- There's no QR code on the card yet; the link travels in the share text.

## Metrics to watch (Play Console + later analytics)
D1/D7/D30 retention, shares per weekly active user, challenge-link opens, weekly challenge participation, trial-to-paid conversion, ad videos per DAU (cap 3).
