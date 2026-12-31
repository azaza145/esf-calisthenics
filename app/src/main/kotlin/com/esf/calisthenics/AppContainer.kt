package com.esf.calisthenics

import android.content.Context
import com.esf.calisthenics.core.data.FileAthleteRepository
import com.esf.calisthenics.core.data.FileRivalRepository
import com.esf.calisthenics.core.data.FileSessionStore
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.usecase.ChallengeRivalUseCase
import com.esf.calisthenics.core.domain.usecase.ClaimSkillUseCase
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.EnterEventUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveLeaderboardUseCase
import com.esf.calisthenics.core.domain.usecase.PlayEventMatchUseCase
import com.esf.calisthenics.core.domain.usecase.SubmitAssessmentUseCase
import com.esf.calisthenics.core.domain.usecase.VerifyLevelUseCase
import com.esf.calisthenics.core.domain.usecase.WeeklyEventsUseCase
import com.esf.calisthenics.core.domain.usecase.AcknowledgeLookUseCase
import com.esf.calisthenics.core.domain.usecase.LogSkillAttemptUseCase
import com.esf.calisthenics.core.domain.usecase.RecordAttemptUseCase
import com.esf.calisthenics.core.domain.usecase.SavePrefsUseCase

/**
 * App clock. Real time in normal use; debuggable builds can speed it up (`adb shell am start ... --ef timescale 10`)
 * so that timed sessions, rests and the 3:00 burpee test can be tested on an emulator in seconds.
 */
class AppClock : Clock {
    private var anchorReal = System.currentTimeMillis()
    private var anchorApp = anchorReal
    @Volatile var scale: Double = 1.0
        private set

    @Synchronized
    fun setScale(s: Double) {
        val now = nowMillis()
        anchorReal = System.currentTimeMillis()
        anchorApp = now
        scale = s.coerceIn(1.0, 60.0)
    }

    @Synchronized
    override fun nowMillis(): Long = anchorApp + ((System.currentTimeMillis() - anchorReal) * scale).toLong()
}

/** Manual dependency graph. Swap for Hilt when the app grows (as Now in Android does). */
class AppContainer(context: Context) {
    val clock = AppClock()
    private val athletes = FileAthleteRepository(context.filesDir)
    private val rivals = FileRivalRepository(context.filesDir)
    /** The workout under way: on disk, in the pill, on the lock screen and in the widget. */
    val sessions = com.esf.calisthenics.live.LiveSessions(FileSessionStore(context.filesDir), clock::nowMillis)
    val outside = com.esf.calisthenics.live.OutsideViews(context, this)
    val drafts: com.esf.calisthenics.core.domain.repository.DraftStore = com.esf.calisthenics.core.data.FileDraftStore(context.filesDir)

    val voice = WelcomeVoice(context)
    val photos = PhotoStore(context)
    val backups = BackupFiles(context, this)

    val observeAthlete = ObserveAthleteUseCase(athletes)
    val submitAssessment = SubmitAssessmentUseCase(athletes, clock)
    val verifyLevel = VerifyLevelUseCase(athletes, clock)
    val generateCircuit = GenerateCircuitUseCase()
    val completeWorkout = CompleteWorkoutUseCase(athletes, clock)
    val observeLeaderboard = ObserveLeaderboardUseCase(athletes, rivals)
    val challengeRival = ChallengeRivalUseCase(athletes, rivals, clock)
    val claimSkill = ClaimSkillUseCase(athletes, clock)
    val weeklyEvents = WeeklyEventsUseCase(clock)
    val enterEvent = EnterEventUseCase(athletes, clock)
    val playEventMatch = PlayEventMatchUseCase(athletes, clock = clock)
    val recordAttempt = RecordAttemptUseCase(athletes, clock)
    val logSkillAttempt = LogSkillAttemptUseCase(athletes, clock)
    val savePrefs = SavePrefsUseCase(athletes)
    val acknowledgeLook = AcknowledgeLookUseCase(athletes)

    // v8: growth (gems, freezes, season, crews, challenges) and money (Pro, packs, rewarded video).
    val athleteRepo: com.esf.calisthenics.core.domain.repository.AthleteRepository get() = athletes
    val rivalRepo: com.esf.calisthenics.core.domain.repository.RivalRepository get() = rivals
    val growth = com.esf.calisthenics.core.data.FileGrowthRepository(context.filesDir)
    val story = com.esf.calisthenics.core.domain.usecase.StoryUseCases(athletes, growth, clock)
    /** Signs this athlete's passport and the results judged on this phone. Made at first use, never on the thread that draws. */
    val phoneKey = com.esf.calisthenics.hub.PhoneKey()
    val seals = com.esf.calisthenics.core.domain.arena.Seals(phoneKey)
    /** Signs what athletes send each other, with the same key. */
    val links = com.esf.calisthenics.core.domain.growth.LinkSeal(phoneKey)
    /** The worldwide board. Off while WORLD_URL is empty. */
    val world = com.esf.calisthenics.hub.WorldServer(BuildConfig.WORLD_URL, BuildConfig.WORLD_KEY, java.io.File(context.noBackupFilesDir, "world.json"), seals, clock::nowMillis)
    val money = com.esf.calisthenics.money.Money(
        store = when {
            // Debug builds can show the paid version without being built again: a file named try_selling.
            !BuildConfig.SELLING && !(BuildConfig.DEBUG && java.io.File(context.filesDir, "try_selling").exists()) -> com.esf.calisthenics.money.NoStore
            BuildConfig.FAKE_STORE -> com.esf.calisthenics.money.FakeStore(clock::nowMillis)
            BuildConfig.CODE_ONLY -> com.esf.calisthenics.money.CodeStore
            else -> com.esf.calisthenics.money.PlayStore(context)
        },
        growth = growth,
        ads = com.esf.calisthenics.money.RewardedAds(context),
        clock = clock,
        codes = BuildConfig.UNLOCK_KEY.takeIf { it.isNotEmpty() }?.let { com.esf.calisthenics.core.domain.growth.UnlockCode(it, phoneKey::verify) },
        passport = { athletes.current()?.let { com.esf.calisthenics.core.domain.story.Passports.number(it.id) } },
        nextCode = com.esf.calisthenics.money.NextCode(BuildConfig.CODES_URL)::invoke,
    )
    /** A challenge link that opened the app, shown once on Home. */
    /** Id of an event whose link was just opened, already saved in growth. */
    val incomingEvent = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** A friend's news that opened the app. Only followed after a yes. */
    val incomingFriend = kotlinx.coroutines.flow.MutableStateFlow<com.esf.calisthenics.core.model.Friend?>(null)
    /** The board of a club that opened the app. Another club than one's own is only joined after a yes. */
    val incomingClub = kotlinx.coroutines.flow.MutableStateFlow<com.esf.calisthenics.core.model.Crew?>(null)
    /** "Follow ...?", until it is answered. Not on the page: a page that is opened again would forget the question. */
    val askedFriend = kotlinx.coroutines.flow.MutableStateFlow<com.esf.calisthenics.core.model.Friend?>(null)
    /** A club's code, and a member whose line came from another phone than before. */
    val askedMember = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, com.esf.calisthenics.core.model.CrewMember>?>(null)
    /** A link opened the app and is being read: no welcome over what it brings. */
    @Volatile var readingLink = false
    /** Why nothing was taken from a link, until it is read. */
    val linkNote = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** A result for an event from another phone than the athlete's first one, until the organizer has answered. */
    val askedEvent = kotlinx.coroutines.flow.MutableStateFlow<com.esf.calisthenics.hub.LinkSays.Event?>(null)
    /** "Join ...?", kept for the same reason. */
    val askedClub = kotlinx.coroutines.flow.MutableStateFlow<com.esf.calisthenics.core.model.Crew?>(null)
    /** A saved spot the athlete wants to make an event at, until Your events has read it. */
    val newEventPlace = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** The muscle the 3D body should open on, from another page. */
    val atlasMuscle = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** What Kairo said last and when he was last visited, so that a talk goes on after a look at another page. */
    val kairoLine = kotlinx.coroutines.flow.MutableStateFlow<com.esf.calisthenics.core.domain.companion.KairoLine?>(null)
    var kairoAt = 0L
    /** "Start" on the widget opened the app. */
    val startToday = kotlinx.coroutines.flow.MutableStateFlow(false)
    val incomingChallenge = kotlinx.coroutines.flow.MutableStateFlow<com.esf.calisthenics.core.domain.growth.ChallengeLink.Payload?>(null)
}
