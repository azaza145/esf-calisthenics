package com.esf.calisthenics.feature.assessment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.ScoreRow
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.TierBadge
import com.esf.calisthenics.core.designsystem.challenge.ChallengeGate
import com.esf.calisthenics.core.designsystem.challenge.FormChecklistPanel
import com.esf.calisthenics.core.designsystem.challenge.LiveChallengePanel
import com.esf.calisthenics.core.designsystem.challenge.LiveResult
import com.esf.calisthenics.core.designsystem.challenge.SensorLogger
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.rememberTicker
import com.esf.calisthenics.core.domain.challenge.ChallengePictograms
import com.esf.calisthenics.core.domain.challenge.ChallengeRules
import com.esf.calisthenics.core.domain.challenge.FormChecklist
import com.esf.calisthenics.core.domain.challenge.ProgressionTree
import com.esf.calisthenics.core.domain.challenge.ReviewFlag
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.Tempo
import com.esf.calisthenics.core.domain.challenge.TreeRun
import com.esf.calisthenics.core.domain.challenge.TreeStep
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.DraftStore
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.TestEvidence
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.domain.usecase.VerifyLevelUseCase
import com.esf.calisthenics.core.domain.usecase.VerifyOutcome
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.VerificationDraft
import com.esf.calisthenics.core.model.VerifiedTest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TestPhase { GATE, LIVE, CHECKLIST }

data class VerificationUiState(
    val athlete: Athlete? = null,
    /** 0 = intro, 1..7 = live tests. */
    val step: Int = 0,
    val phase: TestPhase = TestPhase.GATE,
    /** Rest countdown end (app clock) after a test, null when not resting. */
    val restUntil: Long? = null,
    val results: Map<AssessmentTest, Double> = emptyMap(),
    val evidence: Map<AssessmentTest, TestEvidence> = emptyMap(),
    val outcome: VerifyOutcome? = null,
    val submitting: Boolean = false,
    val mode: SensorMode = SensorMode.TAP,
    val tempo: Tempo = Tempo(),
    /** Where the current test is in its progression tree (null for hollow hold and burpees). */
    val run: TreeRun? = null,
    /** Set just measured, waiting for the form checklist. */
    val pending: LiveResult? = null,
    /** Single-side tests: the first side's result while the second side is tested. */
    val firstSide: LiveResult? = null,
    /** Shown on the gate: "Cap reached: step up", "0 reps: step down"… */
    val note: String? = null,
    val warmedUp: Boolean = false,
    val restSkipped: Boolean = false,
    val flags: List<ReviewFlag> = emptyList(),
) {
    val tests = AssessmentTest.entries
    val provisionalTier: Tier get() = athlete?.tier ?: Tier.BEGINNER
    val test: AssessmentTest? get() = tests.getOrNull(step - 1)
}

class VerificationViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val verify: VerifyLevelUseCase,
    private val clock: Clock,
    private val drafts: DraftStore,
) : ViewModel() {
    private val _state = MutableStateFlow(VerificationUiState())
    val state: StateFlow<VerificationUiState> = _state

    init {
        viewModelScope.launch {
            drafts.current().verification?.takeIf { it.resumable(now()) }?.let(::resume)
            observeAthlete().collect { a -> _state.update { it.copy(athlete = a) } }
        }
    }

    /** The app was closed during the tests: go on after the last one that was recorded, with what is left of its rest. */
    private fun resume(d: VerificationDraft) = _state.update { s ->
        s.copy(
            step = d.tests.size,
            results = d.tests.associate { it.test to it.value },
            evidence = d.tests.associate { t ->
                t.test to TestEvidence(SensorMode.valueOf(t.mode), t.flags.map { ReviewFlag.valueOf(it) })
            },
            restUntil = d.restUntil,
        )
    }

    private suspend fun forget() = drafts.update { it.copy(verification = null) }

    /** The athlete stops the circuit: the tests done so far are dropped. */
    fun stop(then: () -> Unit) {
        viewModelScope.launch { forget(); then() }
    }

    fun now(): Long = clock.nowMillis()
    fun canStart(a: Athlete): Boolean = Verification.canVerify(a, now())

    fun begin() {
        _state.update { it.copy(step = 1, results = emptyMap(), evidence = emptyMap(), outcome = null, restSkipped = false) }
        startTest()
    }

    private fun startTest() = _state.update { s ->
        val test = s.test ?: return@update s
        s.copy(
            phase = TestPhase.GATE, run = ProgressionTree.forTest(test)?.start(), pending = null, firstSide = null,
            note = null, warmedUp = false, flags = if (s.restSkipped) listOf(ReviewFlag.REST_SKIPPED) else emptyList(),
            mode = ChallengeRules.forTest(test).defaultMode,
        )
    }

    fun setMode(m: SensorMode) = _state.update { it.copy(mode = m) }
    fun setTempo(t: Tempo) = _state.update { it.copy(tempo = t) }
    fun ready() = _state.update { it.copy(phase = TestPhase.LIVE, warmedUp = true) }
    fun backToGate() = _state.update { it.copy(phase = TestPhase.GATE) }

    fun liveDone(r: LiveResult) = _state.update { s ->
        val rule = s.test?.let { ChallengeRules.forTest(it) }
        val first = s.firstSide
        when {
            // Single-side tests: test the other side, keep the weaker one.
            rule?.perSide == true && first == null && !r.stoppedForPain ->
                s.copy(firstSide = r, note = "Left side: ${r.value.toInt()}. Now the right side.")
            rule?.perSide == true && first != null -> {
                val weaker = if (r.value <= first.value) r else first
                s.copy(
                    pending = weaker.copy(capReached = r.capReached && first.capReached, stoppedForPain = r.stoppedForPain || first.stoppedForPain),
                    phase = TestPhase.CHECKLIST, firstSide = null, note = null,
                )
            }
            else -> s.copy(pending = r, phase = TestPhase.CHECKLIST)
        }
    }

    fun checklistDone(no: Int) {
        val s = _state.value
        val test = s.test ?: return
        val r = s.pending ?: return
        val flags = (s.flags + listOfNotNull(
            ReviewFlag.FORM_NOT_CONFIRMED.takeIf { no > 0 },
            ReviewFlag.STOPPED_PAIN.takeIf { r.stoppedForPain },
            ReviewFlag.SIMULATED.takeIf { r.simulated },
        )).distinct()
        val run = s.run
        if (run != null && no == 0 && !r.stoppedForPain) {
            when (val step = run.record(r.value)) {
                is TreeStep.Next -> {
                    val note = if (step.up) "Cap reached on ${run.progression.name}! Step up: ${step.run.progression.name}. Shake it out for a minute, then go."
                    else "0 clean reps on ${run.progression.name}. Step down: ${step.run.progression.name}."
                    _state.update { it.copy(run = step.run, phase = TestPhase.GATE, pending = null, note = note, flags = flags) }
                    return
                }
                is TreeStep.Done -> return record(test, step.equivalent, TestEvidence(r.mode, flags))
            }
        }
        // Checklist "No" or pain stop: log what was done, at the easier progression for a "No".
        val value = if (run != null) {
            val best = run.sets.maxOfOrNull { (l, v) -> run.tree.equivalent(l, v) } ?: 0.0
            maxOf(best, if (no > 0) FormChecklist.apply(r.value, no, run) else run.tree.equivalent(run.level, r.value))
        } else FormChecklist.apply(r.value, no, null)
        record(test, value, TestEvidence(r.mode, flags))
    }

    private fun record(test: AssessmentTest, value: Double, evidence: TestEvidence) {
        val s = _state.value
        val results = s.results + (test to value)
        val ev = s.evidence + (test to evidence)
        if (s.step >= s.tests.size) {
            _state.update { it.copy(results = results, evidence = ev, submitting = true) }
            viewModelScope.launch {
                val outcome = verify(results, ev)
                forget()
                _state.update { it.copy(outcome = outcome, submitting = false) }
            }
        } else {
            val next = s.tests[s.step]
            val rest = ChallengeRules.restBefore(next, test)
            val now = now()
            val restUntil = now + rest * 1000L
            _state.update { it.copy(results = results, evidence = ev, restUntil = restUntil, restSkipped = false) }
            val tests = s.tests.take(s.step).map { t ->
                VerifiedTest(t, results.getValue(t), ev.getValue(t).mode.name, ev.getValue(t).flags.map { it.name })
            }
            viewModelScope.launch { drafts.update { it.copy(verification = VerificationDraft(now, tests, restUntil)) } }
        }
    }

    fun endRest(skipped: Boolean) {
        _state.update { it.copy(restUntil = null, step = it.step + 1, restSkipped = skipped) }
        startTest()
    }
}

@Composable
fun VerificationScreen(viewModel: VerificationViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val athlete = state.athlete ?: return
    val testing = state.step > 0 && state.outcome == null
    var leaving by remember { mutableStateOf(false) }
    // Seven tests take a while: neither the Back button nor a dark screen may end them by accident.
    androidx.activity.compose.BackHandler(enabled = testing) { leaving = true }
    if (testing) com.esf.calisthenics.core.designsystem.KeepScreenOn()
    if (testing && leaving) androidx.compose.material3.AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Stop the verification?") },
        text = { Text("The tests you have done so far won't be saved.") },
        confirmButton = { Button(onClick = { leaving = false }) { Text("Keep going") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { viewModel.stop(onDone) }) { Text("Stop", color = EsfColors.Loss) } },
    )
    val scroll = rememberScrollState()
    LaunchedEffect(state.step, state.restUntil == null, state.phase, state.run?.level, state.firstSide == null) { scroll.scrollTo(0) }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(20.dp)) {
        val outcome = state.outcome
        val test = state.test
        when {
            outcome != null -> VerifiedContent(outcome, onDone)
            state.step == 0 || test == null -> Intro(athlete, viewModel.canStart(athlete), viewModel::begin, onDone)
            state.restUntil != null -> Rest(state, viewModel)
            else -> TestStep(state, test, viewModel)
        }
    }
}

@Composable
private fun TestStep(state: VerificationUiState, test: AssessmentTest, vm: VerificationViewModel) {
    val context = LocalContext.current
    val rule = ChallengeRules.forTest(test)
    val run = state.run
    val variation = run?.progression?.name
    Text("VERIFICATION · TEST ${state.step} OF ${state.tests.size}", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    ProgressBar(state.step / state.tests.size.toFloat(), Modifier.padding(vertical = 8.dp))
    Text(test.title, style = MaterialTheme.typography.headlineMedium)
    if (run != null && run.level != run.tree.baseline) {
        Text("Testing: $variation", color = EsfColors.Accent, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(10.dp))
    val isHold = test.unit == MeasureUnit.SECONDS
    val unit = test.unit.short
    when (state.phase) {
        TestPhase.GATE -> Column {
          ChallengeGate(
            title = test.title, variation = variation, rule = rule, demo = ChallengePictograms.demo(test),
            mode = state.mode, onMode = vm::setMode, tempo = state.tempo, onTempo = vm::setTempo,
            cameraReady = remember { PoseModel.installed(context) }, note = state.note,
            warmUpDone = state.warmedUp, onReady = vm::ready,
        )
          com.esf.calisthenics.core.designsystem.challenge.SimulatorPanel(state.mode, Modifier.padding(top = 12.dp))
        }
        TestPhase.LIVE -> {
            val side = if (rule.perSide) (if (state.firstSide == null) "Left side" else "Right side") else null
            state.note?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold) }
            side?.let { Text(it.uppercase(), style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent) }
            Text("${state.mode.title} · ${variation ?: test.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val target = Verification.confirmTarget(test, state.provisionalTier)
            val hint = if (target > 0 && run == null) "To confirm ${state.provisionalTier.displayName}: $target $unit" else null
            val cap = run?.tree?.cap ?: rule.cap
            val countdown = if (test == AssessmentTest.BURPEES_3MIN) Verification.BURPEE_SECONDS else null
            val key = "${test.name}-${run?.level}-$side-${state.mode}"
            if (state.mode == SensorMode.CAMERA) {
                CameraVerifiedPanel(key, poseExerciseFor(test), cap, countdown, vm::liveDone, onCancel = vm::backToGate)
            } else {
                val logger = remember(key) { if (SensorLogger.enabled(context) && com.esf.calisthenics.core.designsystem.challenge.SensorSimulator.scriptFor(state.mode) == null) SensorLogger(context, test.name) else null }
                LiveChallengePanel(
                    key = key, rule = rule, mode = state.mode, tempo = state.tempo, isHold = isHold, unitShort = unit,
                    cap = cap, countdownSeconds = countdown, hint = hint, logger = logger, onDone = vm::liveDone,
                    idleEndSeconds = Verification.IDLE_END_SECONDS, onCancel = vm::backToGate, onMode = vm::setMode,
                )
            }
        }
        TestPhase.CHECKLIST -> {
            val r = state.pending ?: return
            Column {
                if (r.simulated) com.esf.calisthenics.core.designsystem.challenge.SimulatedBanner("this set came from the debug simulator, so it is flagged and won't verify")
                if (r.stoppedForPain) EsfCard(Modifier.fillMaxWidth()) {
                    Text("Stopped for pain", fontWeight = FontWeight.Bold, color = EsfColors.Loss)
                    Text(ChallengeRules.SAFETY, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
                if (r.formStopped) Text("Ended after ${ChallengeRules.FORM_BREAK_LIMIT} form breaks in a row.", color = EsfColors.Loss)
                if (r.capReached) Text("Cap reached: if your form was clean, you step up to the harder variation.", color = EsfColors.Accent)
                r.smoothness?.let { Text("Smoothness $it / 100", color = EsfColors.TextMuted) }
                if (r.mode == SensorMode.TOUCH_TO_SCORE) Text("Best combo ×${r.bestCombo} · Score ${r.score}", color = EsfColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                FormChecklistPanel(rule.checklist, "${r.value.toInt()} $unit · ${variation ?: test.title}", vm::checklistDone)
            }
        }
    }
}

@Composable
private fun Intro(a: Athlete, canStart: Boolean, onBegin: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var logging by remember { mutableStateOf(SensorLogger.enabled(context)) }
    Text(if (a.verified) "RE-VERIFICATION" else "VERIFY YOUR LEVEL", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text("Prove it, live", style = MaterialTheme.typography.displaySmall)
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Your self-reported level: ", color = EsfColors.TextMuted)
        TierBadge(a.tier, unverified = !a.verified)
    }
    Spacer(Modifier.height(12.dp))
    Text(
        "Self-reported numbers can't be checked, so they only give a provisional tier, Elo 1000 and 0 XP. " +
            "Do the 7 tests now with the phone measuring: Touch-to-Score for push-ups, pocket motion for pulls, dips and squats, " +
            "the hold sensor for holds, or camera mode for any of them. Before each test you see the rules and warm up; after it, a quick form check.",
        style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted,
    )
    if (a.underReview) {
        Spacer(Modifier.height(8.dp))
        EsfCard(Modifier.fillMaxWidth()) {
            Text("Under review", fontWeight = FontWeight.Bold, color = EsfColors.Gold)
            Text("A result needs redoing in a sensor or camera mode. Until then you're off the leaderboard and events.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        }
    }
    SectionHeader("How tests run")
    Text("• Start at the standard movement. Hit the cap with clean reps → the harder variation is tested straight away.")
    Text("• 0 clean reps → the easier variation is tested instead.")
    Text("• Rest 2–3 min between tests. Skipping a rest means that test isn't counted for verification.")
    Text("• Pain / stop is always on screen. Two form breaks in a row end a set.")
    SectionHeader("The circuit")
    AssessmentTest.entries.forEachIndexed { i, t ->
        val target = Verification.confirmTarget(t, a.tier)
        val r = ChallengeRules.forTest(t)
        Text("${i + 1}. ${t.title} · ${r.defaultMode.title}" + if (target > 0) " · confirm $target ${t.unit.short}" else "", style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Help train the rep AI", fontWeight = FontWeight.Bold)
            Text("Save anonymous sensor logs of your sets on this phone (no name, no video). Off by default.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        }
        Switch(checked = logging, onCheckedChange = { logging = it; SensorLogger.setEnabled(context, it) })
    }
    Spacer(Modifier.height(20.dp))
    if (canStart) {
        Button(onClick = onBegin, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start the verification circuit", fontWeight = FontWeight.Bold) }
    } else {
        val next = Verification.nextAllowedAtMillis(a) ?: 0L
        Text("You can re-verify on ${java.text.DateFormat.getDateInstance().format(java.util.Date(next))}.", color = EsfColors.TextMuted)
    }
    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Later") }
}

@Composable
private fun Rest(state: VerificationUiState, vm: VerificationViewModel) {
    val until = state.restUntil ?: return
    val t = rememberTicker(vm::now)
    val left = (until - t) / 1000
    var confirmSkip by remember { mutableStateOf(false) }
    LaunchedEffect(left <= 0) { if (left <= 0) vm.endRest(skipped = false) }
    val next = state.tests[state.step]
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(40.dp))
        Text("REST", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Text(formatClock(left), fontSize = 72.sp, fontWeight = FontWeight.Black)
        val last = state.tests[state.step - 1]
        Text("${last.title}: ${state.results[last]?.let { "%.1f".format(it).removeSuffix(".0") }} ${last.unit.short} recorded", color = EsfColors.TextMuted)
        state.evidence[last]?.let { ev -> Text("Measured by ${ev.mode.title}", color = EsfColors.TextMuted) }
        Spacer(Modifier.height(24.dp))
        Text("Next: ${next.title}", style = MaterialTheme.typography.titleMedium)
        Text("Tired muscles skew the next score: rest is part of the test.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = { confirmSkip = true }, modifier = Modifier.fillMaxWidth()) { Text("Skip rest") }
    }
    if (confirmSkip) AlertDialog(
        onDismissRequest = { confirmSkip = false },
        title = { Text("Skip the rest?") },
        text = { Text("Then ${next.title} won't count for verification: it stays flagged until you redo it after a proper rest.") },
        confirmButton = { TextButton(onClick = { confirmSkip = false; vm.endRest(skipped = true) }) { Text("Skip anyway") } },
        dismissButton = { TextButton(onClick = { confirmSkip = false }) { Text("Keep resting") } },
    )
}

@Composable
private fun VerifiedContent(outcome: VerifyOutcome, onDone: () -> Unit) {
    when (outcome) {
        is VerifyOutcome.TooSoon -> {
            Text("Too soon to re-verify.", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onDone) { Text("Back") }
        }
        is VerifyOutcome.Verified -> Column {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(24.dp))
                Text("VERIFIED CATEGORY", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
                Spacer(Modifier.height(12.dp))
                TierBadge(outcome.result.tier, large = true)
                Spacer(Modifier.height(12.dp))
                Text("${outcome.result.composite.toInt()} / 100", style = MaterialTheme.typography.displaySmall)
                Text(
                    if (outcome.wasVerified) "Elo stays ${outcome.ratingAfter} (earned in games)"
                    else "Elo ${outcome.ratingBefore} (provisional) → ${outcome.ratingAfter}",
                    color = EsfColors.Accent, style = MaterialTheme.typography.titleMedium,
                )
                val change = when {
                    outcome.result.tier > outcome.previousTier -> "Up from ${outcome.previousTier.displayName}."
                    outcome.result.tier < outcome.previousTier -> "Your self-report said ${outcome.previousTier.displayName}; the live tests place you lower."
                    else -> "${outcome.previousTier.displayName} confirmed."
                }
                Text(change, color = EsfColors.TextMuted)
                Text("XP is earned in workouts and events, not here.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
            if (outcome.result.scores.any { ReviewFlag.SIMULATED.name in it.flags }) {
                com.esf.calisthenics.core.designsystem.challenge.SimulatedBanner("simulator circuit: shown only, nothing was saved to your profile")
            }
            SectionHeader("Live results")
            outcome.result.scores.forEach { s ->
                val mode = s.mode?.let { runCatching { SensorMode.valueOf(it) }.getOrNull() }
                ScoreRow(s.test.title, "${"%.1f".format(s.raw).removeSuffix(".0")} ${s.test.unit.short}", s.score)
                val sim = ReviewFlag.SIMULATED.name in s.flags
                Text(
                    if (sim) "⚙ Simulated (${mode?.title}): not verified" else if (mode?.trusted == true) "✓ Verified (${mode.title})" else "Tap mode (not phone-measured)",
                    style = MaterialTheme.typography.bodySmall, color = if (mode?.trusted == true) EsfColors.Win else EsfColors.TextMuted,
                )
                s.flags.mapNotNull { f -> runCatching { ReviewFlag.valueOf(f) }.getOrNull() }.forEach {
                    Text("⚑ ${it.message}", style = MaterialTheme.typography.bodySmall, color = if (it.blocksRanking) EsfColors.Gold else EsfColors.TextMuted)
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDone, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Go to Home", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
