@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.FillingAthlete
import com.esf.calisthenics.core.designsystem.isNarrow
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.designsystem.shineOnce
import com.esf.calisthenics.core.designsystem.sink
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.StatTile
import com.esf.calisthenics.core.designsystem.TierBadge
import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.training.SessionAdvice
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.SessionEvaluator
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.designsystem.formatClock
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.xp.XpEngine
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import com.esf.calisthenics.core.designsystem.avatar.AvatarView
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.domain.records.Ladder
import com.esf.calisthenics.core.domain.records.LadderLevel
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.AutoAwesome

class HomeViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val acknowledgeLook: com.esf.calisthenics.core.domain.usecase.AcknowledgeLookUseCase,
) : ViewModel() {
    /** Followed while another page is open too: Home would come back with the old look and paint it once more. */
    val athlete: StateFlow<Athlete?> = observeAthlete().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun acknowledge(signature: String) {
        viewModelScope.launch { acknowledgeLook(signature) }
    }
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onTrain: (CircuitMode) -> Unit,
    onRetest: () -> Unit,
    onVerify: () -> Unit,
    now: () -> Long,
    onEditAvatar: () -> Unit = {},
    onWorld: () -> Unit = {},
    onMyAthlete: () -> Unit = {},
    /** The page to pause for an injury or an illness, and to come back. */
    onPause: () -> Unit = {},
    /** The page to choose training days. */
    onDays: () -> Unit = {},
    /** Moves a training day (epoch day) to the next rest day. */
    onMoveDay: (Long) -> Unit = {},
    /** The analysis of the training so far (owned by the app module). */
    analysis: @Composable () -> Unit = {},
    /** Daily quest and case of the week (owned by the app module). */
    story: @Composable () -> Unit = {},
    /** False only in the emulator check, whose software GPU can't draw the athlete. */
    showAthlete: Boolean = true,
) {
    val athlete by viewModel.athlete.collectAsStateWithLifecycle()
    val a = athlete ?: return
    val level = XpEngine.progress(a.totalXp)
    val title = EloTitle.of(a.rating)
    val spec = remember(a) { AvatarEngine.forAthlete(a) }
    val planet = remember(a) { Ladder.planetScore(a) }
    // First look is acknowledged silently; any later change is announced once.
    val lookChanged = a.lookSignature != null && a.lookSignature != spec.signature
    androidx.compose.runtime.LaunchedEffect(a.lookSignature == null) { if (a.lookSignature == null) viewModel.acknowledge(spec.signature) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
    ) {
        item {
            EsfCard(Modifier.fillMaxWidth(), brush = EsfColors.tierBrush(a.tier)) {
                val screen = LocalConfiguration.current
                val hero = @Composable {
                    val narrow = isNarrow()
                    val buttons = @Composable {
                        TextButton(onClick = onMyAthlete) { Text("My athlete →", color = Color.White, fontWeight = FontWeight.Bold) }
                        TextButton(onClick = onEditAvatar) { Text("Edit look", color = Color.White) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                            Text("${title.displayName} · Level ${level.level}", color = Color.White.copy(alpha = 0.85f))
                            if (a.verified) TierBadge(a.tier, Modifier.padding(top = 8.dp))
                        }
                        if (!narrow) Column(horizontalAlignment = Alignment.End) { buttons() }
                    }
                    // Longer than beside the buttons on a small phone.
                    if (!a.verified) TierBadge(a.tier, unverified = true)
                    if (narrow) FlowRow { buttons() }
                    Spacer(Modifier.height(if (narrow) 4.dp else 16.dp))
                    // White on the coloured card, by day and by night.
                    ProgressBar(level.fraction, height = 12.dp, brush = androidx.compose.ui.graphics.SolidColor(Color.White), track = Color.White.copy(alpha = 0.25f))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${level.xpIntoLevel} / ${level.xpForNextLevel} XP to level ${level.level + 1}",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f),
                    )
                }
                // On a phone on its side the athlete stands next to the name, so that "Train today" stays near.
                if (showAthlete && screen.screenHeightDp < 480 && screen.screenWidthDp > screen.screenHeightDp) Row(verticalAlignment = Alignment.CenterVertically) {
                    AthleteStage(spec, Modifier.weight(1f).height(shareOfHeight(0.45f, 140.dp, 220.dp)))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1.4f)) { hero() }
                } else {
                    if (showAthlete) AthleteStage(spec, Modifier.fillMaxWidth().height(shareOfHeight(0.36f, 170.dp, 460.dp)))
                    Spacer(Modifier.height(12.dp))
                    hero()
                }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            TodayCard(a, now() / 86_400_000L, onTrain, onPause, onMoveDay)
        }
        item { analysis() }
        item {
            Spacer(Modifier.height(12.dp))
            WeekCard(a, now() / 86_400_000L, onDays)
        }
        if (a.body == null) item {
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth().clickable(onClick = onEditAvatar)) {
                Text("Make your athlete look like you", fontWeight = FontWeight.Bold)
                Text(
                    "Add your age, height and weight. Your 3D athlete takes your build and your workouts fit your body.",
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
                Text("Add them →", color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    "Elo", a.rating.toString(), Modifier.weight(1f),
                    sub = if (a.verified) "Peak ${a.peakRating}" else "provisional", accent = EsfColors.Accent,
                )
                StatTile("Streak", "${a.streakDays}d", Modifier.weight(1f), sub = if (Pauses.current(a) != null) "safe" else "+${(a.streakDays.coerceAtMost(10) * 5)}% XP")
                StatTile("XP", a.totalXp.toString(), Modifier.weight(1f), sub = "${a.workouts.size} workouts")
            }
        }
        item { story() }
        if (!a.verified && a.assessment?.estimated == true) item {
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                Text("Find your real level", fontWeight = FontWeight.Bold)
                Text(
                    "${a.tier.displayName} is a first guess from your three answers. The level test has seven exercises and takes about 30 minutes. " +
                        "Your workouts then fit you better, and you get your passport.",
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = onRetest, modifier = Modifier.fillMaxWidth()) { Text("Take the level test", fontWeight = FontWeight.Bold) }
            }
        } else if (!a.verified) item {
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = EsfColors.TextMuted)
                    Spacer(Modifier.width(8.dp))
                    Text("Unverified athlete", fontWeight = FontWeight.Bold)
                }
                Text(
                    "Your ${a.tier.displayName} tier is self-reported. Do the live verification circuit (~25 min) " +
                        "to get your real Elo and unlock the leaderboard, duels, battle events and playing up a tier.",
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = onVerify, modifier = Modifier.fillMaxWidth()) { Text("Verify my level", fontWeight = FontWeight.Bold) }
            }
        }
        val advice = SessionEvaluator.advice(a.workouts)
        val canReverify = a.verified && Verification.canVerify(a, now())
        if (advice != null || canReverify) item {
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                if (advice != null) {
                    Text(
                        if (advice == SessionAdvice.READY_TO_REVERIFY) "Ready to move up?" else "Too hard right now?",
                        fontWeight = FontWeight.Bold,
                        color = if (advice == SessionAdvice.READY_TO_REVERIFY) EsfColors.Accent else EsfColors.Loss,
                    )
                    Text(advice.message, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
                if (canReverify) {
                    if (advice == null) Text("Re-verification available", fontWeight = FontWeight.Bold)
                    Text(
                        "Re-verify every ${Verification.REVERIFY_DAYS} days to move your tier.",
                        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                    )
                    TextButton(onClick = onVerify) { Text("Re-verify now") }
                }
            }
        }
        if (lookChanged) item {
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth().clickable { viewModel.acknowledge(spec.signature) }, brush = EsfColors.tierBrush(com.esf.calisthenics.core.model.Tier.LEGEND)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.Black)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Level up your look!", color = Color.Black, fontWeight = FontWeight.Black)
                        Text(
                            "Your training changed your athlete: new pose, build or gear. Tap to dismiss.",
                            color = Color.Black, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            val lvl = planet?.let { LadderLevel.of(it) }
            EsfCard(Modifier.fillMaxWidth().clickable(onClick = onWorld)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = EsfColors.Accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("PLANET SCORE", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
                        Text(
                            planet?.let { "%.1f%% of world records".format(it) } ?: "Attempt a world record",
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            lvl?.let { "Ladder: ${it.displayName}" } ?: "See how you compare with the best on the planet",
                            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                        )
                    }
                    Text("World →", color = EsfColors.Accent)
                }
            }
        }
        if (a.badges.isNotEmpty()) item {
            SectionHeader("Badges")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                a.badges.forEach { b ->
                    EsfCard(brush = EsfColors.tierBrush(com.esf.calisthenics.core.model.Tier.LEGEND)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Color.Black)
                            Spacer(Modifier.width(6.dp))
                            Text(b, color = Color.Black, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item { SectionHeader("Train now") }
        items(CircuitMode.entries) { mode ->
            EsfCard(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clickable { onTrain(mode) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (mode == CircuitMode.HYBRID) Icons.Filled.Bolt else Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (mode == CircuitMode.HYBRID) EsfColors.Accent else EsfColors.tier(a.tier),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${a.tier.displayName} ${mode.displayName}", fontWeight = FontWeight.Bold)
                        Text(mode.tagline, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                    }
                    val recommended = a.prefs?.goal?.mode?.let { it == mode } ?: (mode == CircuitMode.HYBRID && a.assessment?.recommendHybrid == true)
                    if (recommended) {
                        Text("RECOMMENDED", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                    }
                }
            }
        }
        if (a.workouts.isNotEmpty() || a.duels.isNotEmpty()) item { SectionHeader("Recent") }
        items(a.workouts.take(5)) { w ->
            val delta = w.ratingAfter - w.ratingBefore
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(w.circuitName, fontWeight = FontWeight.SemiBold)
                    Text(
                        buildString {
                            append("${(w.effective * 100).toInt()}% effective")
                            if (w.elapsedSeconds > 0) append(" · ${formatClock(w.elapsedSeconds.toLong())}")
                            if (w.suspicious) append(" · flagged: too fast")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (w.suspicious) EsfColors.Loss else EsfColors.TextMuted,
                    )
                }
                Text("+${w.xpGained} XP", color = EsfColors.Accent)
                Spacer(Modifier.width(12.dp))
                Text(
                    (if (delta >= 0) "+" else "") + delta,
                    color = if (delta >= 0) EsfColors.Win else EsfColors.Loss, fontWeight = FontWeight.Bold,
                )
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            if (!a.verified) TextButton(onClick = onRetest) { Text("Re-take the self-assessment") }
        }
    }
}

/** The athlete fills up with every training day: full after the days they chose, or after four, so that rest days cost nothing. */
@Composable
private fun WeekCard(a: Athlete, today: Long, onDays: () -> Unit) {
    val trained = TrainingWeek.trained(a, today)
    val goal = TrainingDays.perWeek(a)
    val chosen = TrainingDays.days(a).isNotEmpty()
    EsfCard(Modifier.fillMaxWidth().clickable(onClick = onDays)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FillingAthlete(TrainingWeek.fullness(trained, goal), Modifier.height(88.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("This week: ${trained.count { it }} of $goal days", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                Text(TrainingWeek.fullnessWords(trained, goal), style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val monday = today - TrainingWeek.dayOfWeek(today)
            trained.forEachIndexed { i, done -> DayDot(i, done, chosen && TrainingDays.planned(a, monday + i), monday + i < today, monday + i == today) }
        }
        Text(
            if (chosen) "Change your training days →" else "Choose your training days →",
            color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** One day of the week: filled when trained, a ring when it is a training day, a plain letter on a rest day. */
@Composable
private fun DayDot(day: Int, trained: Boolean, planned: Boolean, past: Boolean, today: Boolean) {
    val name = TrainingWeek.name(day)
    val said = name + (if (today) ", today" else "") + (if (trained) ": trained" else if (planned) (if (past) ": not trained" else ": training day") else "")
    Box(
        Modifier.size(32.dp).clip(CircleShape)
            .then(if (trained) Modifier.background(EsfColors.Accent) else if (planned) Modifier.border(2.dp, if (past) EsfColors.TextMuted.copy(alpha = 0.5f) else EsfColors.Accent, CircleShape) else Modifier)
            .clearAndSetSemantics { contentDescription = said },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1), fontSize = cappedSp(13f, 1.1f), lineHeight = cappedSp(16f, 1.1f), fontWeight = if (today || trained) FontWeight.Black else FontWeight.Medium,
            color = if (trained) EsfColors.OnAccent else if (today) EsfColors.OnBackground else EsfColors.TextMuted,
        )
    }
}

/** The one thing most people open the app for, in reach without scrolling. */
@Composable
private fun TodayCard(a: Athlete, today: Long, onTrain: (CircuitMode) -> Unit, onPause: () -> Unit, onMoveDay: (Long) -> Unit) {
    Pauses.current(a)?.let { pause ->
        EsfCard(Modifier.fillMaxWidth()) {
            Text("Your training is paused", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
            Text(
                (if (pause.reason == PauseReason.INJURY) "Let it heal." else "Get well soon.") + " Your streaks are safe until you're back.",
                style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
            )
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.OutlinedButton(onClick = onPause, modifier = Modifier.fillMaxWidth()) { Text("Ready to come back?") }
        }
        return
    }
    val mode = a.prefs?.goal?.mode ?: if (a.assessment?.recommendHybrid == true) CircuitMode.HYBRID else CircuitMode.STRENGTH
    val done = a.lastWorkoutEpochDay == today
    val hello = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
    val workout = "${a.tier.displayName} ${mode.displayName}"
    val next = TrainingDays.next(a, today)?.let { TrainingWeek.say(it, today) }
    val trainingDay = TrainingDays.planned(a, today)
    val missed = if (done) null else TrainingDays.missed(a, today)
    val missedTo = missed?.let { TrainingDays.freeDay(a, it, today) }
    // Said only when it is true: more than one missed day can't be made up for by one workout.
    val saved = missed != null && CompleteWorkoutUseCase.nextStreak(TrainingDays.settle(a, today), today) > 1
    EsfCard(Modifier.fillMaxWidth()) {
        val title: String
        val text: String
        when {
            done -> { title = "Today's training is done"; text = "Rest counts too. " + if (next == null) "Come back tomorrow, or go again if you feel fresh." else "Your next training day is $next." }
            trainingDay -> { title = "$hello, ${a.name}"; text = "Recommended today: $workout" }
            missedTo == today -> { title = "Missed ${TrainingWeek.say(missed, today)}? Do it today"; text = if (saved) "One workout and your streak goes on: $workout." else "Today is free for it: $workout." }
            else -> { title = "Rest day"; text = "Your muscles grow while you rest." + if (next == null) "" else " Your next training day is $next." }
        }
        Text(title, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        Spacer(Modifier.height(10.dp))
        if (done || (!trainingDay && missedTo != today)) androidx.compose.material3.OutlinedButton(onClick = { onTrain(mode) }, modifier = Modifier.fillMaxWidth()) { Text(if (done) "Train again" else "Train anyway") }
        else {
            val source = remember { MutableInteractionSource() }
            Button(
                onClick = { if (!trainingDay && missed != null) onMoveDay(missed); onTrain(mode) },
                modifier = Modifier.fillMaxWidth().sink(source).heightIn(min = 52.dp).shineOnce(), interactionSource = source,
            ) { Text("Train today", fontWeight = FontWeight.Black) }
        }
        // One tap moves a training day. A missed one comes first: today's can still be done.
        val moving = if (done || !trainingDay) null else missed ?: today.takeIf { TrainingDays.days(a).isNotEmpty() }
        val to = moving?.let { TrainingDays.freeDay(a, it, today) }
        if (moving != null && to != null) TextButton(onClick = { onMoveDay(moving) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            val day = TrainingWeek.say(to, today)
            Text(if (moving == today) "Not today? Move it to $day" else "You missed ${TrainingWeek.say(moving, today)}. Move it to $day", textAlign = TextAlign.Center)
        }
        TextButton(onClick = onPause, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(JointCare.words(a)?.let { "Going easy on your $it. Better now?" } ?: "Sore, injured or ill?", color = EsfColors.TextMuted, textAlign = TextAlign.Center) }
    }
}
