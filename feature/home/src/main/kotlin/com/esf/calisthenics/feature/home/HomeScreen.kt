package com.esf.calisthenics.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.avatar3d.MoveDemo
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.FillingAthlete
import com.esf.calisthenics.core.designsystem.appear
import com.esf.calisthenics.core.designsystem.pop
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.designsystem.shineOnce
import com.esf.calisthenics.core.designsystem.sink
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.SessionAdvice
import com.esf.calisthenics.core.domain.training.SessionEvaluator
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.training.recommendedMode
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val acknowledgeLook: com.esf.calisthenics.core.domain.usecase.AcknowledgeLookUseCase,
) : ViewModel() {
    val athlete: StateFlow<Athlete?> = observeAthlete()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun acknowledge(signature: String) {
        viewModelScope.launch { acknowledgeLook(signature) }
    }
}

/** The first screen: today's workout in one tap, the week, and what to go on with. Everything else is one tab away. */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    /** Today's workout in a mode, as Train makes it. */
    workoutOf: (Athlete, CircuitMode) -> Circuit,
    /** A workout was left open and can go on. */
    workoutOpen: Boolean,
    /** Starts the workout at once. */
    onStart: (CircuitMode) -> Unit,
    /** The kind of workout picked for today, or null for the one that fits the athlete. */
    picked: CircuitMode?,
    /** Goal, equipment and counting, in a sheet over this page (owned by the app module). The last argument closes it. */
    changeWorkout: @Composable (Athlete, CircuitMode, () -> Unit) -> Unit,
    /** The athlete's portrait at the top, a tap away from Me (owned by the app module). */
    portrait: @Composable () -> Unit,
    onVerify: () -> Unit,
    now: () -> Long,
    onEditAvatar: () -> Unit,
    /** The page to pause for an injury or an illness, and to come back. */
    onPause: () -> Unit,
    /** Daily quest, skill in progress and adventure (owned by the app module). */
    goOn: @Composable () -> Unit = {},
    /** False only in the emulator check, whose software GPU can't draw the athlete. */
    showAthlete: Boolean = true,
) {
    val athlete by viewModel.athlete.collectAsStateWithLifecycle()
    val a = athlete ?: return
    val spec = remember(a) { AvatarEngine.forAthlete(a) }
    // First look is acknowledged silently; any later change is announced once.
    val lookChanged = a.lookSignature != null && a.lookSignature != spec.signature
    LaunchedEffect(a.lookSignature == null) { if (a.lookSignature == null) viewModel.acknowledge(spec.signature) }
    val today = now() / 86_400_000L

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        val hello = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hello, color = EsfColors.TextMuted)
                Text(a.name, style = MaterialTheme.typography.headlineMedium)
            }
            if (a.streakDays > 0) Row(
                Modifier.clearAndSetSemantics { contentDescription = "Streak: ${a.streakDays} days" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = EsfColors.Accent, modifier = Modifier.pop())
                Spacer(Modifier.width(4.dp))
                Text("${a.streakDays}", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(14.dp))
            }
            portrait()
        }
        Spacer(Modifier.height(12.dp))
        val paused = Pauses.current(a) != null
        if (paused) PausedCard(a, onPause)
        else TodayCard(a, spec, picked ?: a.recommendedMode(), workoutOf, workoutOpen, a.lastWorkoutEpochDay == today, showAthlete, onStart, changeWorkout)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("This week", Modifier.weight(1f).padding(vertical = 14.dp), fontWeight = FontWeight.Bold)
            if (!paused) TextButton(onClick = onPause, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Need a break?") }
        }
        val trained = TrainingWeek.trained(a, today)
        WeekFill(trained)
        WeekRow(trained, TrainingWeek.dayOfWeek(today))
        SectionHeader("If you want more")
        Column(Modifier.appear(1)) { goOn() }
        Notices(a, now(), lookChanged, onVerify, onEditAvatar) { viewModel.acknowledge(spec.signature) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PausedCard(a: Athlete, onPause: () -> Unit) {
    val pause = Pauses.current(a) ?: return
    EsfCard(Modifier.fillMaxWidth()) {
        Text("Your training is paused", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
        Text(
            (if (pause.reason == PauseReason.INJURY) "Let it heal." else "Get well soon.") + " Your streaks are safe until you're back.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onPause, modifier = Modifier.fillMaxWidth()) { Text("Ready to come back?") }
    }
}

/** The one thing most people open the app for, in reach without scrolling. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayCard(
    a: Athlete, spec: AvatarSpec, mode: CircuitMode, workoutOf: (Athlete, CircuitMode) -> Circuit, workoutOpen: Boolean, done: Boolean, showAthlete: Boolean,
    onStart: (CircuitMode) -> Unit, changeWorkout: @Composable (Athlete, CircuitMode, () -> Unit) -> Unit,
) {
    var changing by rememberSaveable { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val workout = remember(a, mode) { workoutOf(a, mode) }
    val moves = remember(workout) { workout.blocks.flatMap { b -> b.items.map { it.exercise } } }
    // The athlete does the first move that can be shown.
    val first = moves.firstOrNull { MoveGuides.of(it.id) != null }
    @Composable
    fun Words() {
        Text(
            when { workoutOpen -> "Your workout is still open"; done -> "Today's training is done"; else -> "Your workout today" },
            color = EsfColors.TextMuted, fontWeight = FontWeight.Bold,
        )
        Text("${a.tier.displayName} ${mode.displayName}", fontWeight = FontWeight.Black, style = MaterialTheme.typography.headlineSmall)
        Text(
            if (done && !workoutOpen) "Rest counts too. Come back tomorrow, or go again if you feel fresh." else "about ${workout.estimatedMinutes} min · ${moves.size} exercises · ${GearFit.summary(a.gear)}",
            color = EsfColors.TextMuted,
        )
    }
    @Composable
    fun Buttons() {
        Spacer(Modifier.height(12.dp))
        if (done && !workoutOpen) OutlinedButton(onClick = { onStart(mode) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Train again") }
        else Button(onClick = { onStart(mode) }, modifier = Modifier.fillMaxWidth().sink(source).heightIn(min = 60.dp).shineOnce(), interactionSource = source) {
            Text(if (workoutOpen) "Continue" else "Start", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
        }
        // A workout under way keeps its exercises.
        if (!workoutOpen) TextButton(onClick = { changing = true }, modifier = Modifier.fillMaxWidth()) { Text("Change workout") }
    }
    EsfCard(Modifier.fillMaxWidth()) {
        val screen = LocalConfiguration.current
        // A phone on its side is not high enough for the athlete above the button: they stand side by side.
        if (screen.screenHeightDp < 480 && screen.screenWidthDp > screen.screenHeightDp) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showAthlete && first != null) MoveDemo(spec, first, Modifier.weight(1f).height(shareOfHeight(0.5f, 150.dp, 240.dp)))
            Column(Modifier.weight(1f)) { Words(); Buttons() }
        } else {
            // Start stays in sight: where there is little room, or large text, the athlete comes after it.
            val tight = screen.screenHeightDp / LocalDensity.current.fontScale < 600
            Words()
            if (tight) Buttons()
            if (showAthlete && first != null) MoveDemo(spec, first, Modifier.fillMaxWidth().padding(top = 10.dp).height(shareOfHeight(0.26f, 130.dp, 320.dp)))
            if (!tight) Buttons()
        }
    }
    if (changing) ModalBottomSheet(
        onDismissRequest = { changing = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = EsfColors.Background,
    ) { changeWorkout(a, mode) { changing = false } }
}

/** The athlete fills up with every training day: full after four, so that rest days cost nothing. */
@Composable
private fun WeekFill(trained: List<Boolean>) {
    EsfCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FillingAthlete(TrainingWeek.fullness(trained), Modifier.height(88.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("${trained.count { it }} of ${TrainingWeek.FULL_DAYS} days", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                Text(TrainingWeek.fullnessWords(trained), style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted)
            }
        }
    }
}

@Composable
private fun WeekRow(trained: List<Boolean>, today: Int) {
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "This week: trained on ${trained.count { it }} of 7 days" },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, day ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(day, fontSize = cappedSp(12f), color = if (i == today) EsfColors.OnBackground else EsfColors.TextMuted, fontWeight = if (i == today) FontWeight.Black else null)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (trained[i]) EsfColors.Win else EsfColors.Surface)
                        .border(if (i == today) 2.dp else 1.dp, if (i == today) EsfColors.Accent else EsfColors.TextMuted.copy(alpha = 0.3f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (trained[i]) Icon(Icons.Filled.Check, contentDescription = null, tint = EsfColors.Background, modifier = Modifier.pop(i).size(18.dp)) }
            }
        }
    }
}

/** Shown only when there is something to do. */
@Composable
private fun Notices(a: Athlete, now: Long, lookChanged: Boolean, onVerify: () -> Unit, onEditAvatar: () -> Unit, onSeen: () -> Unit) {
    if (!a.verified) {
        Spacer(Modifier.height(12.dp))
        EsfCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Verified, contentDescription = null, tint = EsfColors.TextMuted)
                Spacer(Modifier.width(8.dp))
                Text("Prove your level", fontWeight = FontWeight.Bold)
            }
            Text(
                "Your ${a.tier.displayName} level is what you told us. Do the live tests (about 25 min) to get your real Elo and to open the ranking, duels and tournaments.",
                style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onVerify, modifier = Modifier.fillMaxWidth()) { Text("Verify my level", fontWeight = FontWeight.Bold) }
        }
    }
    val advice = SessionEvaluator.advice(a.workouts)
    val canReverify = a.verified && Verification.canVerify(a, now)
    if (advice != null || canReverify) {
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
                if (advice == null) Text("Time to check your level again", fontWeight = FontWeight.Bold)
                Text(
                    "Every ${Verification.REVERIFY_DAYS} days you can test again and move up.",
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
                TextButton(onClick = onVerify) { Text("Re-verify now") }
            }
        }
    }
    if (a.body == null) {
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
    if (lookChanged) {
        Spacer(Modifier.height(12.dp))
        EsfCard(Modifier.fillMaxWidth().clickable(onClick = onSeen), brush = EsfColors.tierBrush(Tier.LEGEND)) {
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
}
