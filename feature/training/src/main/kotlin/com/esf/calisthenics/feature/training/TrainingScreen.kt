@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.feature.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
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
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.TierBadge
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.rememberTicker
import com.esf.calisthenics.core.designsystem.rolling
import com.esf.calisthenics.core.designsystem.shineOnce
import com.esf.calisthenics.core.designsystem.sink
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.companion.Kairo
import com.esf.calisthenics.core.domain.companion.KairoCoach
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.story.Gates
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.WorkoutOutcome
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SessionRun
import com.esf.calisthenics.core.model.SoreArea

private fun pct(x: Double) = "${(x * 100).toInt()}%"
private fun stepFor(unit: MeasureUnit) = if (unit == MeasureUnit.SECONDS) 5 else 1

@Composable
fun TrainingScreen(
    viewModel: TrainingViewModel,
    initialMode: CircuitMode?,
    library: LibraryViewModel,
    /** A circuit picked elsewhere (a gate): loaded once, then [onLoaded]. */
    initialCircuit: Circuit? = null,
    onLoaded: () -> Unit = {},
    camera: CameraCounter,
    /** Starts [initialMode] or [initialCircuit] at once: "Start" on the home screen widget, the first workout. */
    startNow: Boolean = false,
    onFreeFlow: () -> Unit = {},
    /** Opens the analysis of the workout that was just saved. */
    onAnalyse: () -> Unit = {},
    /** Kairo trains along in this circuit: he shows the exercises and does his own set in the breaks. */
    kairo: (Circuit) -> Boolean = { false },
    /** His corrections also use the angles and the two sides (ESF Ultra). */
    joints: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lib by library.state.collectAsStateWithLifecycle()
    // Before the library check, so that a gate or a skill opens its circuit even if the library was left open here.
    LaunchedEffect(initialMode, initialCircuit) {
        if (initialMode == null && initialCircuit == null) return@LaunchedEffect
        library.close()
        if (startNow && initialMode != null) viewModel.startToday(initialMode) else viewModel.preselect(initialMode)
        if (initialCircuit != null) { if (startNow) viewModel.startCircuit(initialCircuit) else viewModel.useCircuit(initialCircuit) }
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
                PlanContent(state, circuit, viewModel, library::setGear, library::setSore, camera.ready, onFreeFlow)
                FocusCard(state.focus) { viewModel.useCircuit(it) }
                MyCircuitsCard(lib, library) { viewModel.useCircuit(it) }
            }
            state.phase == Phase.ACTIVE -> ActiveContent(state, circuit, run, viewModel, camera, kairo(circuit), joints)
            else -> ReviewContent(state, circuit, run, viewModel)
        }
    }

    state.outcome?.let { OutcomeDialog(it, listOfNotNull(state.rest?.text, state.energy?.text), kairo(circuit), KairoCoach.watched(state.filmed, 0, joints), { viewModel.dismissOutcome(); onAnalyse() }, viewModel::dismissOutcome) }
    if (state.leaving) AlertDialog(
        onDismissRequest = { viewModel.askToLeave(false) },
        title = { Text("Abandon this workout?") },
        text = { Text("The rounds you logged won't be saved. To keep them, go back and choose Finish & review.") },
        confirmButton = { Button(onClick = { viewModel.askToLeave(false) }) { Text("Keep training") } },
        dismissButton = { TextButton(onClick = viewModel::cancel) { Text("Abandon", color = EsfColors.Loss) } },
    )
}

// --- plan -----------------------------------------------------------------------------------

@Composable
private fun StartButton(onStart: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Button(onClick = onStart, Modifier.fillMaxWidth().sink(source).heightIn(min = 52.dp).shineOnce(), interactionSource = source) { Text("Start session", fontWeight = FontWeight.Bold) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PlanContent(state: TrainingUiState, circuit: Circuit, vm: TrainingViewModel, onGear: (GearProfile) -> Unit, onSore: (SoreArea, Boolean) -> Unit, cameraReady: Boolean, onFreeFlow: () -> Unit) {
    Text("TRAIN", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text(circuit.name, style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(12.dp))
    // A gate or a self-built circuit has its own level, so no generated mode or tier is highlighted.
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        CircuitMode.entries.forEachIndexed { i, mode ->
            SegmentedButton(
                selected = !circuit.custom && state.mode == mode,
                onClick = { vm.selectMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(i, CircuitMode.entries.size),
            ) { LineText(mode.displayName, fontSize = cappedSp(14f, 1.1f)) }
        }
    }
    Spacer(Modifier.height(8.dp))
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

    if (Gates.isGate(circuit.id)) {
        Text(
            "Hit every target within ${Gates.TIME_LIMIT_SECONDS / 60} minutes to clear the gate. Pick a mode above to leave it.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent,
        )
    } else if (circuit.custom) {
        Text(
            "Your circuit · earns XP and tracks progress, Elo unchanged. Pick a mode above to go back to rated circuits.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent,
        )
    }
    state.athlete?.takeIf { it.sore.isNotEmpty() }?.let { a ->
        val care = remember(a) { JointCare.of(a) }
        val hard = circuit.blocks.flatMap { it.items }.map { it.exercise }.filterNot { it.custom || care.easy(it) }.map { it.name }.distinct()
        // Only a circuit of their own can hold such a move: it stays as they built it. A move of their own is unknown.
        Text(
            if (hard.isEmpty()) "Going easy on your ${JointCare.words(a)}." else "Careful, this loads your ${JointCare.words(a)}: ${hard.joinToString()}.",
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = if (hard.isEmpty()) EsfColors.Win else EsfColors.Loss,
        )
    }
    CircuitSummary(circuit)
    Spacer(Modifier.height(12.dp))
    CountCard(state.countBy, circuit.blocks.flatMap { b -> b.items.map { it.exercise } }, cameraReady, vm::countBy)
    Spacer(Modifier.height(12.dp))
    StartButton(vm::start)
    if (cameraReady) EsfCard(Modifier.fillMaxWidth().padding(top = 12.dp).clickable(onClick = onFreeFlow)) {
        Text("🌊 Free Flow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
        Text("No plan today? Just move: the camera sees which exercise you do and counts it.", color = EsfColors.TextMuted)
    }
    val fit = remember(state.athlete) { state.athlete?.let { BodyFit.of(it) } }
    if (fit != null && fit.notes.isNotEmpty() && !circuit.custom) {
        SectionHeader("Fitted to your body")
        EsfCard(Modifier.fillMaxWidth()) {
            fit.notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
    state.athlete?.let {
        SectionHeader("Something sore?")
        SoreCard(it, vm.now() / DAY_MS, onSore)
        GearCard(it, onGear)
    }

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
    Spacer(Modifier.height(24.dp))
    StartButton(vm::start)
}

private fun blockRule(block: CircuitBlock): String = when (block.format) {
    BlockFormat.EMOM -> "${block.rounds} minutes on the clock. Do one round at the top of every minute, rest the remainder."
    BlockFormat.AMRAP -> "12:00 countdown. Target ${block.rounds} rounds, keep going if you have more. Time counts."
    BlockFormat.CIRCUIT -> "${block.rounds} rounds · rest ${block.restSeconds}s between rounds. Time counts."
    BlockFormat.SETS -> "${block.rounds} rounds · rest ${block.restSeconds}s. Rest is recovery: time doesn't count here."
}

@Composable
private fun CircuitSummary(c: Circuit) {
    Spacer(Modifier.height(16.dp))
    EsfCard(Modifier.fillMaxWidth(), brush = EsfColors.tierCardBrush(c.tier)) {
      CompositionLocalProvider(LocalContentColor provides androidx.compose.ui.graphics.Color.White) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TierBadge(c.tier)
            Spacer(Modifier.width(8.dp))
            LineText("~${c.estimatedMinutes} min", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold, style = LocalTextStyle.current.copy(textAlign = androidx.compose.ui.text.style.TextAlign.End))
        }
        Spacer(Modifier.height(8.dp))
        if (c.custom) {
            Text("Unrated · up to ${(c.baseXp * 1.75).toInt()} XP", fontWeight = FontWeight.SemiBold)
            Text(
                (if (Gates.isGate(c.id)) "Gates give XP and gems; your Elo doesn't move. " else "Your own circuit: XP and per-exercise progress only, your Elo doesn't move. ") +
                    "Circuit, EMOM and AMRAP blocks are scored ×0.8–×1.2 on time.",
                style = MaterialTheme.typography.bodySmall,
            )
        } else if (c.easy) {
            Text("Unrated · up to ${(c.baseXp * 1.75).toInt()} XP", fontWeight = FontWeight.SemiBold)
            Text("Made easier for a sore joint: XP and streak as usual, and your Elo stays where it is.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Circuit rating ${c.rating} · up to ${(c.baseXp * 1.75).toInt()} XP", fontWeight = FontWeight.SemiBold)
            Text(
                "Hit 100% of the targets on time to draw against this circuit, 150% to beat it. " +
                    "Circuit, EMOM and AMRAP blocks are scored ×0.8–×1.2 on time.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
      }
    }
}

// --- active session ---------------------------------------------------------------------------

@Composable
private fun ActiveContent(state: TrainingUiState, c: Circuit, run: SessionRun, vm: TrainingViewModel, camera: CameraCounter, kairo: Boolean, joints: Boolean) {
    val block = c.blocks[run.block]
    val live = state.live
    val liveItem = live?.let { block.items.getOrNull(it.item) }
    if (live != null && liveItem != null) return LiveSetContent(liveItem, live, state.countBy, run.roundsLogged(run.block) + 1, camera, vm)
    val t = rememberTicker(vm::now)
    val estimated = SessionScoring.estimatedSeconds(c)
    val athlete = remember(state.athlete, kairo) { if (kairo) Kairo.spec else state.athlete?.let { AvatarEngine.forAthlete(it) } }

    Text("SESSION IN PROGRESS", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text("${formatClock((t - run.startedAt) / 1000)} total · plan ~${formatClock(estimated.toLong())}", color = EsfColors.TextMuted)
    Text(c.name, style = MaterialTheme.typography.titleMedium)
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
    SectionHeader("Block ${run.block + 1} of ${c.blocks.size} · ${block.name}")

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
        if (kairo) block.items.first().let { KairoSays(KairoCoach.ready(it.exercise, it.target), Modifier.padding(top = 12.dp)) }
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
        val round = run.logs[run.block].orEmpty().lastOrNull()
        if (kairo && round != null) KairoTurn(block.items, round, logged, left.toInt(), remember(state.filmed, joints) { KairoCoach.watched(state.filmed, logged, joints) }) else MovesPreview("COMING NEXT", moves, athlete)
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

    if (kairo) KairoSays(KairoCoach.work(logged + 1, block.rounds), Modifier.padding(top = 12.dp))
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
        // A long name takes the line to itself, or it would be cut in the middle of a word.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(item.exercise.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${item.target} ${item.exercise.unit.short}", style = MaterialTheme.typography.titleLarge, color = EsfColors.Accent, fontWeight = FontWeight.Black)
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

@Composable
private fun SessionFooter(vm: TrainingViewModel) {
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { vm.askToLeave(true) }, Modifier.weight(1f)) { Text("Abandon") }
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
private fun OutcomeDialog(o: WorkoutOutcome, measured: List<String>, kairo: Boolean, /** What he saw in the last filmed round. */ saw: String?, onAnalyse: () -> Unit, onDismiss: () -> Unit) {
    val delta = o.ratingAfter - o.ratingBefore
    val s = o.score
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = onDismiss) { Text("Nice") } },
        dismissButton = { TextButton(onClick = onAnalyse) { Text("♟ Next Move") } },
        title = { Text("+${rolling(o.xp.total)} XP") },
        text = {
            Box {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (kairo) KairoSays(KairoCoach.end(s.completion, if (o.personalRecord) 1 else 0), Modifier.padding(bottom = 10.dp))
                if (kairo && saw != null) KairoSays(saw, Modifier.padding(bottom = 10.dp))
                Text(o.message.fact, color = EsfColors.Cyan, fontWeight = FontWeight.Bold)
                Text(
                    "“${o.message.quote}”", style = MaterialTheme.typography.titleMedium,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                o.gateCleared?.let {
                    // Beaten: its picture is the trophy. Not beaten: the words are enough.
                    if (it) o.boss?.let { boss ->
                        com.esf.calisthenics.core.designsystem.BossPicture(
                            boss, Modifier.fillMaxWidth().height(com.esf.calisthenics.core.designsystem.shareOfHeight(0.24f, 110.dp, 240.dp)).clip(RoundedCornerShape(16.dp)),
                        )
                        Text("${boss.title} is beaten", fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 8.dp))
                    }
                    Text(
                        if (it) "Gate cleared! Collect your gems on the Gates page."
                        else "The gate stays closed. Hit every target within ${Gates.TIME_LIMIT_SECONDS / 60} minutes and try again.",
                        color = if (it) EsfColors.Win else EsfColors.Loss, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Text("Completion ${pct(s.completion)} × time ${"%.2f".format(s.timeFactor)} = ${pct(s.effectiveCompletion)} effective")
                Text("Time ${formatClock(s.elapsedSeconds.toLong())} (plan ${formatClock(s.estimatedSeconds.toLong())})", color = EsfColors.TextMuted)
                measured.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted) }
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
