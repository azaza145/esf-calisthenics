package com.esf.calisthenics.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.SessionStore
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.FocusPlan
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.training.SessionScore
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.WorkoutOutcome
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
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
    /** "Abandon this workout?" is open. */
    val leaving: Boolean = false,
) {
    val inSession: Boolean get() = phase != Phase.PLAN
}

class TrainingViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val generate: GenerateCircuitUseCase,
    private val complete: CompleteWorkoutUseCase,
    private val clock: Clock,
    private val sessions: SessionStore,
) : ViewModel() {
    private val _state = MutableStateFlow(TrainingUiState())
    val state: StateFlow<TrainingUiState> = _state

    fun now(): Long = clock.nowMillis()

    init {
        viewModelScope.launch {
            // First of all, so that no new circuit takes the place of the workout that was under way.
            resume(observeAthlete().first())
            launch { keepOnDisk() }
            observeAthlete().collect { a ->
                if (a == null) return@collect
                _state.update { s ->
                    val tiers = generate.selectableTiers(a)
                    val tier = s.tier?.takeIf { it in tiers } ?: a.tier
                    s.copy(
                        athlete = a,
                        focus = FocusTraining.all(a, now()),
                        tiers = tiers,
                        tier = tier,
                        // Don't swap the circuit under an athlete who is mid-session.
                        // Don't swap a self-built circuit the athlete just loaded either.
                        circuit = if (s.inSession || s.circuit?.custom == true) s.circuit else generate(a, tier, s.mode),
                    )
                }
            }
        }
    }

    private suspend fun resume(athlete: Athlete?) {
        val open = sessions.load()?.takeIf { it.resumable(now(), athlete?.workouts?.maxOfOrNull { w -> w.atMillis }) } ?: return
        _state.update {
            it.copy(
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

    fun selectMode(mode: CircuitMode) = regenerate(mode = mode)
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

    fun preselect(mode: CircuitMode?) {
        if (mode != null && mode != _state.value.mode) regenerate(mode = mode)
    }

    private fun targets(c: Circuit, block: Int) = c.blocks[block].items.map { it.target }

    // --- session --------------------------------------------------------------------------

    fun start() {
        val c = _state.value.circuit ?: return
        _state.update { it.copy(phase = Phase.ACTIVE, run = SessionRun(startedAt = now(), draft = targets(c, 0)), outcome = null) }
    }

    /** Starts the current block's clock (EMOM minute timer, AMRAP countdown, circuit time). */
    fun startBlock() = updateRun { r -> r.copy(blockStartedAt = r.blockStartedAt + (r.block to now())) }

    fun setDraft(item: Int, value: Int) = updateRun { r -> r.copy(draft = r.draft.mapIndexed { i, v -> if (i == item) value else v }) }

    fun logRound() {
        val c = _state.value.circuit ?: return
        val r = _state.value.run ?: return
        val b = r.block
        val block = c.blocks[b]
        val t = now()
        val start = r.blockStartedAt[b] ?: t
        val logs = r.logs + (b to (r.logs[b].orEmpty() + listOf(r.draft)))
        val logged = logs.getValue(b).size
        // EMOM: a round "ends" on its minute even if the reps were done early.
        val endedAt = if (block.format == BlockFormat.EMOM) maxOf(t, start + logged * 60_000L) else t
        var next = r.copy(logs = logs, blockEndedAt = r.blockEndedAt + (b to endedAt), draft = targets(c, b))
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
        _state.update { it.copy(run = next, phase = if (next.endedAt != null) Phase.REVIEW else Phase.ACTIVE) }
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
        _state.update { it.copy(run = next, phase = if (next.endedAt != null) Phase.REVIEW else Phase.ACTIVE) }
    }

    private fun advance(c: Circuit, r: SessionRun): SessionRun =
        if (r.block + 1 < c.blocks.size) r.copy(block = r.block + 1, draft = targets(c, r.block + 1), restUntil = null)
        else r.copy(restUntil = null, endedAt = now())

    /** Stop now and review what has been logged (unlogged rounds count as 0). */
    fun finishEarly() {
        val r = _state.value.run ?: return
        _state.update { it.copy(phase = Phase.REVIEW, run = r.copy(restUntil = null, endedAt = r.endedAt ?: now())) }
    }

    fun askToLeave(ask: Boolean) = _state.update { it.copy(leaving = ask) }
    fun cancel() = _state.update { it.copy(phase = Phase.PLAN, run = null, leaving = false) }

    // --- review ---------------------------------------------------------------------------

    fun setLogged(block: Int, round: Int, item: Int, value: Int) = updateRun { r ->
        val rounds = r.logs[block] ?: return@updateRun r
        val edited = rounds.mapIndexed { ri, row -> if (ri == round) row.mapIndexed { ii, v -> if (ii == item) value else v } else row }
        r.copy(logs = r.logs + (block to edited))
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
