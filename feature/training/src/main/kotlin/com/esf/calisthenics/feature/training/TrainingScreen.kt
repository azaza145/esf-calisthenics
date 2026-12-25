@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.feature.training

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.avatar3d.MoveDemo
import com.esf.calisthenics.core.designsystem.CompactStepper
import com.esf.calisthenics.core.designsystem.Confetti
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.Motion
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.pop
import com.esf.calisthenics.core.designsystem.rememberTicker
import com.esf.calisthenics.core.designsystem.rolling
import com.esf.calisthenics.core.designsystem.shineOnce
import com.esf.calisthenics.core.designsystem.sink
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.story.Gates
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.usecase.WorkoutOutcome
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SessionRun

private fun pct(x: Double) = "${(x * 100).toInt()}%"
private fun stepFor(unit: MeasureUnit) = if (unit == MeasureUnit.SECONDS) 5 else 1

/** What another screen asks of Train: a [mode], a [circuit] (a gate, a skill), to [start] at once, or to show the [options]. */
data class TrainRequest(
    val mode: CircuitMode? = null, val circuit: Circuit? = null, val start: Boolean = false, val options: Boolean = false,
    /** Chosen on the first screen; null leaves the counting as it is. */
    val countBy: CountBy? = null,
)

@Composable
fun TrainingScreen(
    viewModel: TrainingViewModel,
    library: LibraryViewModel,
    camera: CameraCounter,
    /** Done once, then [onLoaded]. */
    request: TrainRequest? = null,
    onLoaded: () -> Unit = {},
    /** Under the special training: the way to the Adventure pages (owned by the app module). */
    adventure: @Composable () -> Unit = {},
    /** After a finished workout: back to the first screen, or the page to share the result. */
    onToday: () -> Unit = {},
    onShare: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lib by library.state.collectAsStateWithLifecycle()
    var options by rememberSaveable { mutableStateOf(false) }
    // Before the library check, so that a gate or a skill opens its circuit even if the builder was left open here.
    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        library.close()
        options = request.options
        request.countBy?.let(viewModel::countBy)
        when {
            request.circuit != null -> viewModel.useCircuit(request.circuit)
            request.mode != null -> if (request.start) viewModel.startToday(request.mode) else viewModel.selectMode(request.mode)
        }
        onLoaded()
    }
    if (lib.page != null && state.phase == Phase.PLAN) {
        BackHandler { library.back() }
        LibraryContent(lib, library) { viewModel.useCircuit(it) }
        return
    }
    // Leaving by accident would throw the whole workout away.
    BackHandler(enabled = state.inSession) { viewModel.askToLeave(true) }
    if (state.phase == Phase.ACTIVE) KeepScreenOn()
    val circuit = state.circuit ?: return
    val run = state.run
    val scroll = rememberScrollState()
    // Always open (and move between steps) at the top of the page. From one exercise of a round to the next the page
    // stays where it is, with the athlete and the Next button in view.
    LaunchedEffect(Unit) { scroll.scrollTo(0) }
    LaunchedEffect(state.phase, circuit.id, run?.block, run?.blockStarted(run.block), run?.roundsLogged(run.block), run?.restUntil == null, state.live) {
        scroll.scrollTo(0)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(20.dp)) {
        when {
            state.phase == Phase.PLAN || run == null -> {
                PlanContent(state, circuit, viewModel, library::setGear, camera.ready, options) { options = it }
                FocusCard(state.focus) { viewModel.useCircuit(it) }
                adventure()
                MyCircuitsCard(lib, library) { viewModel.useCircuit(it) }
            }
            state.phase == Phase.ACTIVE -> ActiveContent(state, circuit, run, viewModel, camera)
            else -> ReviewContent(state, circuit, run, viewModel)
        }
    }

    state.outcome?.let { o ->
        val days = state.athlete?.let { a -> TrainingWeek.trained(a, viewModel.now() / 86_400_000L).count { it } } ?: 0
        OutcomeDialog(
            o, days, viewModel::dismissOutcome,
            onToday = { viewModel.dismissOutcome(); onToday() }, onShare = { viewModel.dismissOutcome(); onShare() },
        )
    }
    if (state.leaving) AlertDialog(
        onDismissRequest = { viewModel.askToLeave(false) },
        title = { Text("Stop this workout?") },
        text = { Text("Finish now to keep the rounds you logged. Abandon it and nothing is saved.") },
        confirmButton = { Button(onClick = { viewModel.askToLeave(false) }) { Text("Keep training") } },
        dismissButton = {
            // One more tap for a workout that can still count: it goes to the review, not into the bin.
            if (state.phase == Phase.ACTIVE) TextButton(onClick = viewModel::finishEarly) { Text("Finish now") }
            TextButton(onClick = viewModel::cancel) { Text("Abandon", color = EsfColors.Loss) }
        },
    )
}

// --- plan -----------------------------------------------------------------------------------

@Composable
private fun PlanContent(
    state: TrainingUiState, circuit: Circuit, vm: TrainingViewModel, onGear: (GearProfile) -> Unit, cameraReady: Boolean,
    options: Boolean, onOptions: (Boolean) -> Unit,
) {
    val moves = circuit.blocks.sumOf { it.items.size }
    // A gate or a self-built circuit has its own level, so none of the three is the chosen one.
    if (circuit.custom) PlanCard(circuit, circuit.name, "about ${circuit.estimatedMinutes} min · $moves exercises", vm::start)
    if (circuit.custom) {
        Text(
            if (Gates.isGate(circuit.id)) "Hit every target within ${Gates.TIME_LIMIT_SECONDS / 60} minutes to clear the gate. Pick Strength, Endurance or Hybrid to leave it."
            else "This one gives XP and never changes your Elo. Pick Strength, Endurance or Hybrid to go back to your usual workouts.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent, modifier = Modifier.padding(top = 8.dp),
        )
    }
    SectionHeader("Pick a workout")
    CircuitMode.entries.forEach { mode ->
        if (!circuit.custom && state.mode == mode) PlanCard(circuit, mode.displayName, "${mode.plain} · about ${circuit.estimatedMinutes} min · $moves exercises", vm::start)
        else ModeRow(mode, onShow = { vm.selectMode(mode) }, onStart = { vm.selectMode(mode); vm.start() })
        Spacer(Modifier.height(8.dp))
    }
    Fold("Change workout", "Level, counting and equipment", options, onOptions)
    if (options) {
        SectionHeader("Level")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.tiers.forEach { t ->
                val label = when {
                    t == state.athlete?.tier -> t.displayName
                    t.ordinal > (state.athlete?.tier?.ordinal ?: 0) -> "${t.displayName} ↑"
                    else -> "${t.displayName} ↓"
                }
                FilterChip(selected = !circuit.custom && state.tier == t, onClick = { vm.selectTier(t) }, label = { Text(label) })
            }
        }
        if (state.athlete?.verified == false) {
            Text("Verify your level to play up a tier.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        }
        Spacer(Modifier.height(12.dp))
        CountCard(state.countBy, circuit.blocks.flatMap { b -> b.items.map { it.exercise } }, cameraReady, vm::countBy)
        state.athlete?.let { GearCard(it, onGear) }
        Spacer(Modifier.height(12.dp))
    }
    var list by rememberSaveable { mutableStateOf(false) }
    Fold("See the exercises", "$moves moves, and how to do each one", list) { list = it }
    AnimatedVisibility(list) { ExerciseList(state, circuit) }
    val fit = remember(state.athlete) { state.athlete?.let { BodyFit.of(it) } }
    if (fit != null && fit.notes.isNotEmpty() && !circuit.custom) {
        SectionHeader("Fitted to your body")
        EsfCard(Modifier.fillMaxWidth()) {
            fit.notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

/** The workout that is chosen, ready to start. */
@Composable
private fun PlanCard(circuit: Circuit, title: String, sub: String, onStart: () -> Unit) {
    EsfCard(Modifier.fillMaxWidth().pop(from = 0.94f), brush = EsfColors.tierCardBrush(circuit.tier)) {
        CompositionLocalProvider(LocalContentColor provides androidx.compose.ui.graphics.Color.White) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
            Text(sub, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        val source = remember { MutableInteractionSource() }
        Button(onClick = onStart, Modifier.fillMaxWidth().sink(source).heightIn(min = 56.dp).shineOnce(), interactionSource = source) { Text("Start workout", fontWeight = FontWeight.Black) }
    }
}

/** Another kind of workout: a tap shows it, the button starts it at once. */
@Composable
private fun ModeRow(mode: CircuitMode, onShow: () -> Unit, onStart: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    EsfCard(Modifier.fillMaxWidth().sink(source).clickable(source, LocalIndication.current, onClickLabel = "Show this workout", onClick = onShow)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(mode.displayName, fontWeight = FontWeight.Bold)
                Text(mode.plain, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
            OutlinedButton(onClick = onStart, modifier = Modifier.semantics { contentDescription = "Start ${mode.displayName}" }) { Text("Start") }
        }
    }
}

/** A row that opens or closes the part under it. */
@Composable
private fun Fold(title: String, sub: String, open: Boolean, onOpen: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val turn = animateFloatAsState(if (open) 180f else 0f, if (LocalReducedMotion.current) tween(0) else Motion.bouncy(), label = "arrow")
    EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp).sink(source).clickable(source, LocalIndication.current, onClickLabel = if (open) "Close" else "Open") { onOpen(!open) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = EsfColors.Accent, modifier = Modifier.graphicsLayer { rotationZ = turn.value })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExerciseList(state: TrainingUiState, circuit: Circuit) {
    // One move at a time shows how it is done, right under its name.
    var shown by rememberSaveable(circuit.id) { mutableStateOf<String?>(null) }
    val look = remember(state.athlete) { state.athlete?.let { AvatarEngine.forAthlete(it) } }
    Text("Tap an exercise to see how it is done.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 12.dp))
    circuit.blocks.forEachIndexed { b, block ->
        SectionHeader("${block.name} · ${block.format.displayName}")
        EsfCard(Modifier.fillMaxWidth()) {
            Text(blockRule(block), style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            block.items.forEachIndexed { i, item ->
                val key = "$b:$i:${item.exercise.id}"
                val open = shown == key
                val view = remember { BringIntoViewRequester() }
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Hide how it is done" else "See how it is done") { shown = if (open) null else key }.padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.priority) {
                        Icon(Icons.Filled.PriorityHigh, contentDescription = "Focus area", tint = EsfColors.Accent)
                        Spacer(Modifier.width(4.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.exercise.name, fontWeight = FontWeight.SemiBold)
                        Text(item.exercise.cue, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                        state.athlete?.let { BodyFit.tip(item.exercise.id, it) }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = EsfColors.Cyan)
                        }
                    }
                    Text("${item.target} ${item.exercise.unit.short}", style = MaterialTheme.typography.titleMedium)
                    Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = EsfColors.Accent)
                }
                if (open) Column(Modifier.bringIntoViewRequester(view)) {
                    // The lower exercises would open below the edge of the screen.
                    LaunchedEffect(Unit) { withFrameNanos { }; view.bringIntoView() }  // after its first layout
                    if (MoveGuides.of(item.exercise.id) != null) MoveDemo(look, item.exercise, Modifier.fillMaxWidth().height(DEMO_HEIGHT))
                    Steps(item.exercise)
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        (if (circuit.custom) "Worth up to ${(circuit.baseXp * 1.75).toInt()} XP. "
        else "Worth up to ${(circuit.baseXp * 1.75).toInt()} XP. Reach every target on time and your Elo holds against this workout (${circuit.rating}). Do more and it can go up. ") +
            "Blocks with a clock count a little more when you are fast, a little less when you are slow.",
        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
    )
    Spacer(Modifier.height(8.dp))
}

private fun blockRule(block: CircuitBlock): String = when (block.format) {
    BlockFormat.EMOM -> "${block.rounds} minutes on the clock. Do one round at the top of every minute, rest the remainder."
    BlockFormat.AMRAP -> "12:00 countdown. Target ${block.rounds} rounds, keep going if you have more. Time counts."
    BlockFormat.CIRCUIT -> "${block.rounds} rounds · rest ${block.restSeconds}s between rounds. Time counts."
    BlockFormat.SETS -> "${block.rounds} rounds · rest ${block.restSeconds}s. Rest is recovery: time doesn't count here."
}

// --- active session ---------------------------------------------------------------------------

@Composable
private fun ActiveContent(state: TrainingUiState, c: Circuit, run: SessionRun, vm: TrainingViewModel, camera: CameraCounter) {
    val block = c.blocks[run.block]
    val live = state.live
    val liveItem = live?.let { block.items.getOrNull(it.item) }
    if (live != null && liveItem != null) return LiveSetContent(liveItem, live, state.countBy, run.roundsLogged(run.block) + 1, camera, vm)
    val t = rememberTicker(vm::now)
    val estimated = SessionScoring.estimatedSeconds(c)
    val athlete = remember(state.athlete) { state.athlete?.let { AvatarEngine.forAthlete(it) } }

    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { vm.askToLeave(true) }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Stop", fontWeight = FontWeight.Bold) }
        Text(
            "${formatClock((t - run.startedAt) / 1000)} of about ${formatClock(estimated.toLong())}",
            Modifier.weight(1f), color = EsfColors.TextMuted, textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
    // One piece per block, filled round by round: how far the workout is, at a glance.
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        c.blocks.forEachIndexed { b, it ->
            val part = if (b < run.block) 1f else run.roundsLogged(b).toFloat() / it.rounds.coerceAtLeast(1)
            com.esf.calisthenics.core.designsystem.ProgressBar(part, Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(EsfColors.Accent), height = 6.dp)
        }
    }
    Text("Block ${run.block + 1} of ${c.blocks.size} · ${block.name}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
    Text(c.name, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(bottom = 10.dp))
    if (Gates.isGate(c.id)) {
        val left = Gates.TIME_LIMIT_SECONDS - (t - run.startedAt) / 1000
        Text(
            if (left >= 0) "The gate closes in ${formatClock(left)}" else "The gate has closed. You still earn XP for finishing.",
            color = if (left >= 0) EsfColors.Cyan else EsfColors.Loss, fontWeight = FontWeight.Bold,
        )
        if (run.block == c.blocks.lastIndex) {
            val hp = block.rounds - run.roundsLogged(run.block)
            Text("Boss health $hp / ${block.rounds}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            com.esf.calisthenics.core.designsystem.ProgressBar(
                hp.toFloat() / block.rounds, Modifier.padding(top = 4.dp),
                brush = androidx.compose.ui.graphics.SolidColor(EsfColors.Loss), height = 14.dp,
            )
        }
    }
    val moves = remember(block) { block.items.map { it.exercise }.distinctBy { it.id } }
    val start = run.blockStartedAt[run.block]
    if (start == null) {
        EsfCard(Modifier.fillMaxWidth()) {
            Text(block.format.displayName, fontWeight = FontWeight.Bold)
            Text(blockRule(block), style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = vm::startBlock, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(
                    when (block.format) {
                        BlockFormat.EMOM -> "Start the minute clock"
                        BlockFormat.AMRAP -> "Start 12:00 countdown"
                        else -> "Start ${block.name}"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        CountCard(state.countBy, moves, camera.ready, vm::countBy)
        Spacer(Modifier.height(12.dp))
        MovesPreview("GET READY", moves, athlete)
        SessionFooter(vm)
        return
    }

    val logged = run.roundsLogged(run.block)
    val restUntil = run.restUntil
    if (restUntil != null) {
        val left = (restUntil - t + 999) / 1000
        LaunchedEffect(left <= 0) { if (left <= 0) vm.endRest() }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (block.format == BlockFormat.EMOM) "NEXT MINUTE IN" else "REST", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
            Text(formatClock(left), fontSize = 72.sp, fontWeight = FontWeight.Black)
            Text("Round $logged of ${block.rounds} logged · next: round ${logged + 1}", color = EsfColors.TextMuted)
            Spacer(Modifier.height(16.dp))
            if (block.format != BlockFormat.EMOM) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { vm.addRest(30) }, modifier = Modifier.weight(1f)) { Text("+30 s") }
                    OutlinedButton(onClick = vm::endRest, modifier = Modifier.weight(1f)) { Text("Skip rest") }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MovesPreview("COMING NEXT", moves, athlete)
        SessionFooter(vm)
        return
    }

    val blockElapsed = (t - start) / 1000
    when (block.format) {
        BlockFormat.EMOM -> {
            val minuteEnd = start + (logged + 1) * 60_000L
            val left = (minuteEnd - t) / 1000
            BigTimer(
                label = "MINUTE ${logged + 1} OF ${block.rounds}",
                value = if (left >= 0) formatClock(left) else "+${formatClock(-left)}",
                sub = if (left >= 0) "left in this minute" else "late: this round is eating the next minute",
                late = left < 0,
            )
        }
        BlockFormat.AMRAP -> {
            val left = SessionScoring.AMRAP_SECONDS - blockElapsed
            LaunchedEffect(left <= 0) { if (left <= 0) vm.endAmrap() }
            BigTimer("AMRAP · ROUND ${logged + 1} (TARGET ${block.rounds})", formatClock(left), "left of 12:00")
        }
        BlockFormat.CIRCUIT -> BigTimer(
            "ROUND ${logged + 1} OF ${block.rounds}",
            formatClock(blockElapsed),
            "block time · plan ${formatClock(SessionScoring.estimatedSeconds(block).toLong())}",
        )
        BlockFormat.SETS -> BigTimer("SET ${logged + 1} OF ${block.rounds}", formatClock(blockElapsed), "block time (not scored)")
    }

    Spacer(Modifier.height(12.dp))
    val at = run.item.coerceIn(0, block.items.lastIndex)
    val item = block.items[at]
    val following = block.items.getOrNull(at + 1)
    val counted = WorkoutCounting.modeFor(item.exercise, state.countBy, camera.ready)
    EsfCard(Modifier.fillMaxWidth()) {
        state.liveNote?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp)) }
        if (block.items.size > 1) {
            Text("EXERCISE ${at + 1} OF ${block.items.size}", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
            MoveChips(block.items.map { it.exercise.name }, at, vm::showItem)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.exercise.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${item.target} ${item.exercise.unit.short}", style = MaterialTheme.typography.headlineMedium, color = EsfColors.Accent, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(8.dp))
        MoveDemo(athlete, item.exercise, Modifier.fillMaxWidth().height(DEMO_HEIGHT))
        Spacer(Modifier.height(8.dp))
        // Under each other on a narrow phone, or the + would be pushed off the screen.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val described = Modifier.semantics { contentDescription = "Count live, ${item.exercise.name}" }
            // The way chosen for the whole workout is one tap away; someone who counts by themself can still ask the phone.
            if (counted == null || run.measured[at] != null) OutlinedButton(onClick = { vm.openLive(at, camera.ready) }, modifier = described) { Text("Count live") }
            else Button(
                onClick = { vm.openLive(at, camera.ready) }, modifier = described,
                colors = ButtonDefaults.buttonColors(containerColor = EsfColors.Cyan, contentColor = EsfColors.Background),
            ) { Text("Count live", fontWeight = FontWeight.Bold) }
            CompactStepper(
                value = run.draft.getOrElse(at) { 0 },
                onValueChange = { vm.setDraft(at, it) },
                unit = item.exercise.unit.short,
                step = stepFor(item.exercise.unit),
            )
        }
        val measured = run.measured[at]
        if (measured != null) Text("✓ Measured · $measured", style = MaterialTheme.typography.bodySmall, color = EsfColors.Win)
        else if (counted != null) Text("Counted by: ${counted.title}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    }
    Spacer(Modifier.height(16.dp))
    // One exercise after the other; the round is logged after the last one.
    if (following != null) {
        Button(onClick = { vm.showItem(at + 1) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Next: ${following.exercise.name}", fontWeight = FontWeight.Bold, maxLines = 1)
        }
    } else Button(onClick = vm::logRound, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(
            when {
                block.format == BlockFormat.AMRAP -> "Log round ${logged + 1}"
                logged + 1 == block.rounds && run.block + 1 == c.blocks.size -> "Log last round & review"
                logged + 1 == block.rounds -> "Log round & next block"
                else -> "Log round ${logged + 1}"
            },
            fontWeight = FontWeight.Bold,
        )
    }
    CountingButton(state.countBy, moves, camera.ready, vm::countBy)
    if (block.format == BlockFormat.AMRAP) {
        OutlinedButton(onClick = vm::endAmrap, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("End AMRAP now") }
    }
    Spacer(Modifier.height(12.dp))
    HowToCard(item.exercise)
    SessionFooter(vm)
}

@Composable
private fun BigTimer(label: String, value: String, sub: String, late: Boolean = false) {
    EsfCard(Modifier.fillMaxWidth()) {
        // One line, so that the athlete and the Next button fit under it.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
            Text(value, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Black, maxLines = 1, color = if (late) EsfColors.Loss else EsfColors.OnBackground)
        }
    }
}

/** How the exercises are counted, one tap away from changing it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountingButton(by: CountBy, moves: List<Exercise>, cameraReady: Boolean, onChoose: (CountBy) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("Counting: ${by.title}") }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, containerColor = EsfColors.Background) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            CountCard(by, moves, cameraReady, onChoose)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { open = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Done", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun SessionFooter(vm: TrainingViewModel) {
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = vm::finishEarly, Modifier.weight(1f)) { Text("Finish & review") }
    }
}

// --- review -----------------------------------------------------------------------------------

@Composable
private fun ReviewContent(state: TrainingUiState, c: Circuit, run: SessionRun, vm: TrainingViewModel) {
    val score = vm.preview(state) ?: return
    Text("REVIEW BEFORE SUBMITTING", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text(c.name, style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(12.dp))
    EsfCard(Modifier.fillMaxWidth()) {
        Row {
            Column(Modifier.weight(1f)) {
                Text("TIME", style = MaterialTheme.typography.labelSmall, fontSize = cappedSp(10f, 1f), maxLines = 1, softWrap = false, color = EsfColors.TextMuted)
                Text(formatClock(score.elapsedSeconds.toLong()), style = MaterialTheme.typography.headlineSmall)
                Text("plan ${formatClock(score.estimatedSeconds.toLong())}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
            Column(Modifier.weight(1f)) {
                Text("COMPLETION", style = MaterialTheme.typography.labelSmall, fontSize = cappedSp(10f, 1f), maxLines = 1, softWrap = false, color = EsfColors.TextMuted)
                Text(pct(score.completion), style = MaterialTheme.typography.headlineSmall)
                Text("time ×${"%.2f".format(score.timeFactor)}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
            Column(Modifier.weight(1f)) {
                Text("EFFECTIVE", style = MaterialTheme.typography.labelSmall, fontSize = cappedSp(10f, 1f), maxLines = 1, softWrap = false, color = EsfColors.TextMuted)
                Text(pct(score.effectiveCompletion), style = MaterialTheme.typography.headlineSmall, color = EsfColors.Accent)
                Text("drives XP & Elo", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
        }
        if (score.suspicious) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Under half the planned time with every target hit. This will be flagged: no Elo change and XP halved. " +
                    "Fix the numbers below if you mis-logged.",
                color = EsfColors.Loss, style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    c.blocks.forEachIndexed { b, block ->
        val rounds = run.logs[b].orEmpty()
        SectionHeader("${block.name} · ${rounds.size}/${block.rounds} rounds logged")
        EsfCard(Modifier.fillMaxWidth()) {
            if (rounds.isEmpty()) Text("Nothing logged: counts as 0%.", color = EsfColors.TextMuted)
            block.items.forEachIndexed { i, item ->
                val total = rounds.sumOf { it.getOrElse(i) { 0 } }
                Text(
                    "${item.exercise.name}  ·  $total / ${item.target * block.rounds} ${item.exercise.unit.short}",
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp),
                )
                rounds.forEachIndexed { r, row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Round ${r + 1}" + run.measuredIn(b, r)[i]?.let { " · ✓ $it" }.orEmpty(),
                            Modifier.weight(1f), color = EsfColors.TextMuted,
                        )
                        CompactStepper(row.getOrElse(i) { 0 }, { vm.setLogged(b, r, i, it) }, item.exercise.unit.short, step = stepFor(item.exercise.unit))
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    // RPE: how hard it felt. Unverified athletes start at 65% and ramp up fast when sessions feel easy.
    Text("How hard was it? (RPE)", fontWeight = FontWeight.Bold)
    Text("1 = very easy · 10 = all-out", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..10).forEach { v ->
            androidx.compose.material3.FilterChip(selected = state.rpe == v, onClick = { vm.setRpe(v) }, label = { Text("$v") })
        }
    }
    state.athlete?.takeIf { !it.verified && it.startFactor < 1.0 }?.let {
        Text("Conservative start: targets at ${(it.startFactor * 100).toInt()}% of your self-report until sessions feel easy.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = vm::cancel, Modifier.weight(1f)) { Text("Discard") }
        Button(onClick = vm::submit, enabled = !state.submitting, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
            Text("Submit session", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OutcomeDialog(o: WorkoutOutcome, daysThisWeek: Int, onDismiss: () -> Unit, onToday: () -> Unit, onShare: () -> Unit) {
    val delta = o.ratingAfter - o.ratingBefore
    val s = o.score
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = onToday) { Text("Back to Today") } },
        dismissButton = { TextButton(onClick = onShare) { Text("Share my result") } },
        title = { Text("Workout done") },
        text = {
            Box {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text("+${rolling(o.xp.total)} XP", style = MaterialTheme.typography.headlineSmall, color = EsfColors.Accent, fontWeight = FontWeight.Black)
                    if (delta != 0) Text(
                        "${if (delta > 0) "+" else ""}${rolling(delta)} Elo", style = MaterialTheme.typography.headlineSmall,
                        color = if (delta > 0) EsfColors.Win else EsfColors.Loss, fontWeight = FontWeight.Black,
                    )
                }
                if (daysThisWeek > 0) Text("That is $daysThisWeek day${if (daysThisWeek == 1) "" else "s"} this week.", color = EsfColors.TextMuted)
                Spacer(Modifier.height(10.dp))
                Text(o.message.fact, color = EsfColors.Cyan, fontWeight = FontWeight.Bold)
                Text(
                    "“${o.message.quote}”", style = MaterialTheme.typography.titleMedium,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                o.gateCleared?.let {
                    Text(
                        if (it) "Gate cleared! Collect your gems on the Gates page."
                        else "The gate stays closed. Hit every target within ${Gates.TIME_LIMIT_SECONDS / 60} minutes and try again.",
                        color = if (it) EsfColors.Win else EsfColors.Loss, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Text("Completion ${pct(s.completion)} × time ${"%.2f".format(s.timeFactor)} = ${pct(s.effectiveCompletion)} effective")
                Text("Time ${formatClock(s.elapsedSeconds.toLong())} (plan ${formatClock(s.estimatedSeconds.toLong())})", color = EsfColors.TextMuted)
                Text("Performance ${o.xp.performance} · Completion bonus ${o.xp.completionBonus}")
                Text("Streak (${o.streakDays}d) ${o.xp.streakBonus}" + if (o.personalRecord) " · Personal record +${o.xp.personalRecordBonus}" else "")
                if (s.suspicious) {
                    Text(
                        "Flagged: under 50% of the planned time. XP halved (${o.xp.suspiciousPenalty}), no Elo change.",
                        color = EsfColors.Loss,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Elo ${o.ratingBefore} → ${o.ratingAfter} (${if (delta >= 0) "+" else ""}$delta)",
                    color = if (delta >= 0) EsfColors.Win else EsfColors.Loss, fontWeight = FontWeight.Bold,
                )
                Text("Next ${"%.0f".format(o.nextMultiplier * 100)}% targets on this circuit (auto-regulated)", color = EsfColors.TextMuted)
                if (o.levelAfter > o.levelBefore) Text("LEVEL UP! You are level ${o.levelAfter}", color = EsfColors.Accent, fontWeight = FontWeight.Black)
                o.advice?.let { Text(it.message, color = EsfColors.Accent) }
                if (o.readyForReassessment) Text("Your rating has caught up with the next tier. Re-verify to move up.", color = EsfColors.Accent)
            }
            // Not for a workout that was cut short or lost points.
            if (delta >= 0 && !s.suspicious && s.completion >= 0.85) Confetti(Modifier.matchParentSize())
            }
        },
    )
}
