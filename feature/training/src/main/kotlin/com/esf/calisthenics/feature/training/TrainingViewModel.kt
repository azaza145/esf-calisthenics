package com.esf.calisthenics.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.designsystem.challenge.LiveResult
import com.esf.calisthenics.core.domain.challenge.ChallengeRules
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.DraftStore
import com.esf.calisthenics.core.domain.repository.SessionStore
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.FocusPlan
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.training.SessionScore
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.training.recommendedMode
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.WorkoutOutcome
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.OpenSession
import com.esf.calisthenics.core.model.SessionRun
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Phase { PLAN, ACTIVE, REVIEW }

data class TrainingUiState(
    val athlete: Athlete? = null,
    /** How hard the session felt, 1 (easy) to 10 (max). Drives the conservative-start ramp. */
    val rpe: Int? = null,
    val tiers: List<Tier> = emptyList(),
    val tier: Tier? = null,
    val mode: CircuitMode = CircuitMode.STRENGTH,
    val circuit: Circuit? = null,
    val phase: Phase = Phase.PLAN,
    val run: SessionRun? = null,
    val submitting: Boolean = false,
    val outcome: WorkoutOutcome? = null,
    /** Tendons, explosive power, coordination and freestyle, for today. */
    val focus: List<FocusPlan> = emptyList(),
    /** The exercise being counted live, in place of the round. */
    val live: LiveSet? = null,
    /** What the last live count gave, shown on the round. */
    val liveNote: String? = null,
    /** "Abandon this workout?" is open. */
    val leaving: Boolean = false,
    /** How the workout is counted: chosen before it starts, for every exercise. */
    val countBy: CountBy = CountBy.AUTO,
) {
    val inSession: Boolean get() = phase != Phase.PLAN
}

class TrainingViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val generate: GenerateCircuitUseCase,
    private val complete: CompleteWorkoutUseCase,
    private val clock: Clock,
    private val sessions: SessionStore,
    private val drafts: DraftStore,
) : ViewModel() {
    private val _state = MutableStateFlow(TrainingUiState())
    val state: StateFlow<TrainingUiState> = _state

    /** Until the athlete picks a mode, the plan shows the same workout as the first screen. */
    private var modePicked = false

    fun now(): Long = clock.nowMillis()

    init {
        viewModelScope.launch {
            // First of all, so that no new circuit takes the place of the workout that was under way.
            drafts.current().countBy?.let { by -> _state.update { it.copy(countBy = CountBy.of(by)) } }
            resume(observeAthlete().first())
            launch { keepOnDisk() }
            observeAthlete().collect { a ->
                if (a == null) return@collect
                _state.update { s ->
                    val tiers = generate.selectableTiers(a)
                    val tier = s.tier?.takeIf { it in tiers } ?: a.tier
                    val mode = if (modePicked || s.inSession) s.mode else a.recommendedMode()
                    s.copy(
                        athlete = a,
                        focus = FocusTraining.all(a, now()),
                        tiers = tiers,
                        tier = tier,
                        mode = mode,
                        // Don't swap the circuit under an athlete who is mid-session.
                        // Don't swap a self-built circuit the athlete just loaded either.
                        circuit = if (s.inSession || s.circuit?.custom == true) s.circuit else generate(a, tier, mode),
                    )
                }
            }
        }
    }

    private suspend fun resume(athlete: Athlete?) {
        val open = sessions.load()?.takeIf { it.resumable(now(), athlete?.workouts?.maxOfOrNull { w -> w.atMillis }) } ?: return
        _state.update {
            it.copy(
                countBy = CountBy.of(open.run.countBy),
                circuit = open.circuit, mode = open.circuit.mode, run = open.run, rpe = open.rpe,
                phase = if (open.run.endedAt != null) Phase.REVIEW else Phase.ACTIVE,
            )
        }
    }

    /** Every change of the workout goes to disk at once: there may be no later moment, see [OpenSession]. */
    private suspend fun keepOnDisk() = _state
        .map { s -> s.run?.let { run -> s.circuit?.let { OpenSession(it, run, s.rpe) } } }
        .distinctUntilChanged()
        .conflate()
        .collect { if (it != null) sessions.save(it) else sessions.clear() }

    fun selectMode(mode: CircuitMode) {
        modePicked = true
        regenerate(mode = mode)
    }
    fun selectTier(tier: Tier) = regenerate(tier = tier)

    private fun regenerate(mode: CircuitMode = _state.value.mode, tier: Tier? = _state.value.tier) {
        if (_state.value.inSession) return
        // The athlete is still being read: remember the choice, the circuit follows with them.
        val a = _state.value.athlete ?: return _state.update { it.copy(mode = mode, tier = tier) }
        val t = tier ?: a.tier
        _state.update { it.copy(mode = mode, tier = t, circuit = generate(a, t, mode)) }
    }

    /** Loads a self-built circuit into the plan; picking a mode or tier goes back to the generated ones. */
    fun useCircuit(c: Circuit) {
        if (_state.value.inSession) return
        _state.update { it.copy(circuit = c) }
    }

    private fun targets(c: Circuit, block: Int) = c.blocks[block].items.map { it.target }

    // --- session --------------------------------------------------------------------------

    fun start() {
        val c = _state.value.circuit ?: return
        _state.update { it.copy(phase = Phase.ACTIVE, run = SessionRun(startedAt = now(), draft = targets(c, 0), countBy = it.countBy.name), outcome = null) }
    }

    /** One tap on the first screen: today's workout in [mode] at the athlete's own level, or the one that is still open. */
    fun startToday(mode: CircuitMode) {
        viewModelScope.launch {
            val s = _state.first { it.athlete != null || it.inSession }
            if (s.inSession) return@launch
            modePicked = true
            regenerate(mode = mode, tier = s.athlete?.tier)
            start()
        }
    }

    /** Starts the current block's clock (EMOM minute timer, AMRAP countdown, circuit time). */
    fun startBlock() = updateRun { r -> r.copy(blockStartedAt = r.blockStartedAt + (r.block to now())) }

    /** Shows another exercise of the round. Its number stays as it was left. */
    fun showItem(item: Int) {
        _state.update { it.copy(liveNote = null) }
        updateRun { it.copy(item = item) }
    }

    fun setDraft(item: Int, value: Int) = updateRun { r -> r.withDraft(item, value).copy(measured = r.measured - item) }

    private fun SessionRun.withDraft(item: Int, value: Int) = copy(draft = draft.mapIndexed { i, v -> if (i == item) value else v })

    // --- counting an exercise live ----------------------------------------------------------

    /** Only while the athlete counts by themself: what they used last when they asked the phone after all. */
    private var lastMode: SensorMode? = null

    /** The choice for every exercise, before the workout or during it. Remembered for the next one. */
    fun countBy(by: CountBy) {
        lastMode = null
        _state.update { it.copy(countBy = by, run = it.run?.copy(countBy = by.name)) }
        viewModelScope.launch { drafts.update { it.copy(countBy = by.name) } }
    }

    fun openLive(item: Int, cameraReady: Boolean) {
        val x = currentItem(item)?.exercise ?: return
        _state.update { it.copy(live = LiveSet(item, WorkoutCounting.modeFor(x, it.countBy, cameraReady) ?: WorkoutCounting.startMode(WorkoutCounting.plan(x), lastMode, cameraReady)), liveNote = null) }
    }

    fun setLiveMode(mode: SensorMode) {
        lastMode = mode
        _state.update { it.copy(live = it.live?.copy(mode = mode)) }
    }

    fun closeLive() = _state.update { it.copy(live = null) }

    fun liveDone(r: LiveResult) {
        val live = _state.value.live ?: return
        val item = currentItem(live.item) ?: return closeLive()
        val first = live.firstSide
        if (WorkoutCounting.plan(item.exercise).perSide && first == null && !r.stoppedForPain) {
            _state.update { it.copy(live = live.copy(firstSide = r)) }
            return
        }
        // One leg at a time: the weaker side is what counts, as in the level test. Stopped before the second side: that side has none.
        val weaker = if (first != null && first.value < r.value) first else r
        val value = weaker.value.toInt()
        val byPhone = r.mode.trusted && first?.mode?.trusted != false && !r.simulated && first?.simulated != true
        val noReps = (first?.events.orEmpty() + r.events).count { !it.counted }
        val note = buildString {
            append("${item.exercise.name}: $value ${item.exercise.unit.short} · ${r.mode.title}")
            if (r.simulated) append(" (simulated)")
            if (noReps > 0) append(" · $noReps not counted")
            if (r.stoppedForPain) append(". ${ChallengeRules.SAFETY}")
        }
        _state.update { s ->
            s.copy(
                live = null, liveNote = note,
                run = s.run?.let { run ->
                    run.withDraft(live.item, value)
                        .copy(measured = if (byPhone) run.measured + (live.item to r.mode.title) else run.measured - live.item)
                },
            )
        }
    }

    private fun currentItem(item: Int): CircuitItem? {
        val s = _state.value
        return s.run?.let { s.circuit?.blocks?.getOrNull(it.block)?.items?.getOrNull(item) }
    }

    fun logRound() {
        val c = _state.value.circuit ?: return
        val r = _state.value.run ?: return
        val b = r.block
        val block = c.blocks[b]
        val t = now()
        val start = r.blockStartedAt[b] ?: t
        val logs = r.logs + (b to (r.logs[b].orEmpty() + listOf(r.draft)))
        val round = logs.getValue(b).lastIndex
        val measured = if (r.measured.isEmpty()) r.measuredLogs else r.measuredLogs + (b to (r.measuredLogs[b].orEmpty() + (round to r.measured)))
        val logged = logs.getValue(b).size
        // EMOM: a round "ends" on its minute even if the reps were done early.
        val endedAt = if (block.format == BlockFormat.EMOM) maxOf(t, start + logged * 60_000L) else t
        var next = r.copy(logs = logs, measured = emptyMap(), measuredLogs = measured, blockEndedAt = r.blockEndedAt + (b to endedAt), draft = targets(c, b), item = 0)
        val blockDone = block.format != BlockFormat.AMRAP && logged >= block.rounds
        next = if (blockDone) {
            advance(c, next)
        } else {
            next.copy(
                restUntil = when (block.format) {
                    BlockFormat.EMOM -> (start + logged * 60_000L).takeIf { it > t }
                    BlockFormat.AMRAP -> null
                    else -> (t + block.restSeconds * 1000L).takeIf { block.restSeconds > 0 }
                },
            )
        }
        _state.update { it.copy(run = next, live = null, liveNote = null, phase = if (next.endedAt != null) Phase.REVIEW else Phase.ACTIVE) }
    }

    fun endRest() = updateRun { it.copy(restUntil = null) }
    fun addRest(seconds: Int) = updateRun { r -> r.copy(restUntil = r.restUntil?.plus(seconds * 1000L)) }

    /** AMRAP: the 12:00 ran out, or the athlete stops. */
    fun endAmrap() {
        val c = _state.value.circuit ?: return
        val r = _state.value.run ?: return
        val start = r.blockStartedAt[r.block] ?: now()
        val end = minOf(now(), start + SessionScoring.AMRAP_SECONDS * 1000L)
        val next = advance(c, r.copy(blockEndedAt = r.blockEndedAt + (r.block to end)))
        _state.update { it.copy(run = next, live = null, liveNote = null, phase = if (next.endedAt != null) Phase.REVIEW else Phase.ACTIVE) }
    }

    private fun advance(c: Circuit, r: SessionRun): SessionRun =
        if (r.block + 1 < c.blocks.size) r.copy(block = r.block + 1, draft = targets(c, r.block + 1), measured = emptyMap(), item = 0, restUntil = null)
        else r.copy(restUntil = null, endedAt = now())

    /** Stop now and review what has been logged (unlogged rounds count as 0). */
    fun finishEarly() {
        val r = _state.value.run ?: return
        _state.update { it.copy(phase = Phase.REVIEW, live = null, liveNote = null, leaving = false, run = r.copy(restUntil = null, endedAt = r.endedAt ?: now())) }
    }

    fun askToLeave(ask: Boolean) = _state.update { it.copy(leaving = ask) }
    fun cancel() = _state.update { it.copy(phase = Phase.PLAN, run = null, live = null, liveNote = null, leaving = false) }

    // --- review ---------------------------------------------------------------------------

    fun setLogged(block: Int, round: Int, item: Int, value: Int) = updateRun { r ->
        val rounds = r.logs[block] ?: return@updateRun r
        val edited = rounds.mapIndexed { ri, row -> if (ri == round) row.mapIndexed { ii, v -> if (ii == item) value else v } else row }
        r.copy(logs = r.logs + (block to edited)).unmeasure(block, round, item)
    }

    fun elapsedSeconds(r: SessionRun): Int = (((r.endedAt ?: now()) - r.startedAt) / 1000).toInt()

    fun blockResults(c: Circuit, r: SessionRun): List<BlockResult> = c.blocks.mapIndexed { b, block ->
        val rounds = r.logs[b].orEmpty()
        val start = r.blockStartedAt[b]
        val end = r.blockEndedAt[b]
        BlockResult(
            blockIndex = b,
            targetTotals = block.items.map { it.target * block.rounds },
            actualTotals = block.items.indices.map { i -> rounds.sumOf { it.getOrElse(i) { 0 } } },
            actualSeconds = if (start != null && end != null) ((end - start) / 1000).toInt() else null,
            bestRounds = block.items.indices.map { i -> rounds.maxOfOrNull { it.getOrElse(i) { 0 } } ?: 0 },
        )
    }

    /** Live preview of what the session will score, shown on the review screen. */
    fun preview(s: TrainingUiState): SessionScore? {
        val c = s.circuit ?: return null
        val r = s.run ?: return null
        return SessionScoring.score(c, blockResults(c, r), elapsedSeconds(r))
    }

    fun submit() {
        val s = _state.value
        val c = s.circuit ?: return
        val r = s.run ?: return
        if (s.submitting) return
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            val outcome = complete(c, blockResults(c, r), elapsedSeconds(r), s.rpe)
            _state.update { it.copy(phase = Phase.PLAN, run = null, submitting = false, rpe = null) }
            regenerate()
            _state.update { it.copy(outcome = outcome) }
        }
    }

    fun dismissOutcome() = _state.update { it.copy(outcome = null) }

    fun setRpe(v: Int) = _state.update { it.copy(rpe = v) }

    private fun updateRun(f: (SessionRun) -> SessionRun) = _state.update { s -> s.copy(run = s.run?.let(f)) }
}
