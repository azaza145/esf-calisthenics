package com.esf.calisthenics.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.designsystem.challenge.LiveResult
import com.esf.calisthenics.core.designsystem.challenge.sensorNow
import com.esf.calisthenics.core.domain.challenge.ChallengeRules
import com.esf.calisthenics.core.domain.challenge.CountBook
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.domain.challenge.CountTrust
import com.esf.calisthenics.core.domain.challenge.SetPace
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.DraftStore
import com.esf.calisthenics.core.domain.repository.SessionStore
import com.esf.calisthenics.core.domain.training.EnergyUsed
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.FocusPlan
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.training.RealRest
import com.esf.calisthenics.core.domain.training.SessionScore
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.training.SessionSteps
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.WorkoutOutcome
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.CountCheck
import com.esf.calisthenics.core.model.OpenSession
import com.esf.calisthenics.core.model.PhoneCount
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
    /** With [outcome], for athletes who gave their weight. */
    val energy: EnergyUsed? = null,
    val rest: RealRest? = null,
    /** Tendons, explosive power, coordination and freestyle, for today. */
    val focus: List<FocusPlan> = emptyList(),
    /** The exercise being counted live, in place of the round. */
    val live: LiveSet? = null,
    /** What the last live count gave, shown on the round. */
    val liveNote: String? = null,
    /** The form of the sets filmed in this round, by exercise, and those of the round that was logged last. */
    val filming: Map<Int, com.esf.calisthenics.core.model.FlowEntry> = emptyMap(),
    val filmed: List<com.esf.calisthenics.core.model.FlowEntry> = emptyList(),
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
    /** The sets counted so far, and where the new ones go. */
    private val book: suspend () -> List<CountCheck> = { emptyList() },
    private val onCounted: suspend (List<CountCheck>) -> Unit = {},
) : ViewModel() {
    private val _state = MutableStateFlow(TrainingUiState())
    val state: StateFlow<TrainingUiState> = _state

    fun now(): Long = clock.nowMillis()

    init {
        viewModelScope.launch {
            // First of all, so that no new circuit takes the place of the workout that was under way.
            drafts.current().countBy?.let { by -> _state.update { it.copy(countBy = CountBy.of(by)) } }
            resume(observeAthlete().first())
            launch { keepOnDisk() }
            launch { sessions.outside.collect(::follow) }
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
                countBy = CountBy.of(open.run.countBy),
                circuit = open.circuit, mode = open.circuit.mode, run = open.run, rpe = open.rpe,
                phase = if (open.run.endedAt != null) Phase.REVIEW else Phase.ACTIVE,
            )
        }
    }

    /** A step taken on the lock screen, in the widget or in the pill at the top. */
    private fun follow(open: OpenSession) = _state.update { s ->
        if (s.run?.startedAt != open.run.startedAt) s
        else s.copy(run = open.run, live = null, liveNote = null, phase = if (open.run.endedAt != null) Phase.REVIEW else Phase.ACTIVE)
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
        _state.update { it.copy(phase = Phase.ACTIVE, run = SessionRun(startedAt = now(), draft = targets(c, 0), countBy = it.countBy.name), outcome = null) }
    }

    /** One tap on the widget: today's workout in [mode] at the athlete's own level, or the one that is still open. */
    fun startToday(mode: CircuitMode) {
        viewModelScope.launch {
            val s = _state.first { it.athlete != null || it.inSession }
            if (s.inSession) return@launch
            regenerate(mode = mode, tier = s.athlete?.tier)
            start()
        }
    }

    /** Starts [circuit] at once, unless a workout is still open. */
    fun startCircuit(circuit: Circuit) {
        viewModelScope.launch {
            if (_state.first { it.athlete != null || it.inSession }.inSession) return@launch
            useCircuit(circuit)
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
        _state.update { it.copy(live = LiveSet(item, WorkoutCounting.modeFor(x, it.countBy, cameraReady) ?: WorkoutCounting.startMode(WorkoutCounting.plan(x), lastMode, cameraReady), openedAt = now()), liveNote = null) }
    }

    fun setLiveMode(mode: SensorMode) {
        lastMode = mode
        _state.update { it.copy(live = it.live?.copy(mode = mode)) }
    }

    fun closeLive() = _state.update { it.copy(live = null) }

    fun liveDone(r: LiveResult) {
        val now = sensorNow()
        viewModelScope.launch { counted(r, now, book()) }
    }

    private fun counted(r: LiveResult, at: Long, book: List<CountCheck>) {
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
        // A sensor or a camera that counted nothing has not measured a 0.
        val times = weaker.events.filter { it.counted }.map { it.atMs }.sorted()
        val repMs = times.zipWithNext { a, b -> b - a }.filter { it > 0 }.takeIf { it.size >= 3 }?.sorted()?.let { it[it.size / 2] }
        val doubt = if (r.mode.trusted && value > 0 && !r.simulated) CountBook.doubt(book, item.exercise.id, r.mode, repMs) else null
        val byPhone = doubt == null && value > 0 && r.mode.trusted && first?.mode?.trusted != false && !r.simulated && first?.simulated != true &&
            weaker.trust != CountTrust.CHECK
        val noReps = (first?.events.orEmpty() + r.events).count { !it.counted }
        val note = buildString {
            append("${item.exercise.name}: $value ${item.exercise.unit.short} · ${r.mode.title}")
            if (r.simulated) append(" (simulated)")
            if (noReps > 0) append(" · $noReps not counted")
            (doubt ?: weaker.trust.note)?.takeIf { value > 0 }?.let { append(" · $it") }
            if (weaker.mode.trusted) SetPace.of(weaker.events)?.let { append(". ${it.text}") }
            if (r.stoppedForPain) append(". ${ChallengeRules.SAFETY}")
        }
        // The events have the time of the sensors, the workout has the time of the app.
        val all = (first?.events.orEmpty() + r.events).map { it.atMs }
        val from = if (all.isEmpty()) live.openedAt else now() - (at - all.min()) - (repMs ?: 0)
        val to = if (all.isEmpty()) now() else now() - (at - all.max())
        val count = PhoneCount(r.mode.name, value, from, to, repMs).takeIf { value > 0 && !r.simulated && first?.simulated != true }
        _state.update { s ->
            s.copy(
                live = null, liveNote = note,
                filming = if (weaker.form != null) s.filming + (live.item to weaker.form!!) else s.filming - live.item,
                run = s.run?.let { run ->
                    run.withDraft(live.item, value)
                        .copy(counted = if (count != null) run.counted + (live.item to count) else run.counted - live.item, measured = if (byPhone) run.measured + (live.item to r.mode.title) else run.measured - live.item)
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
        val next = SessionSteps.logRound(c, r, now())
        _state.update { it.copy(run = next, live = null, liveNote = null, filmed = it.filming.toSortedMap().values.toList(), filming = emptyMap(), phase = if (next.endedAt != null) Phase.REVIEW else Phase.ACTIVE) }
    }

    fun endRest() = updateRun { it.copy(restUntil = null) }
    fun addRest(seconds: Int) = updateRun { r -> r.copy(restUntil = r.restUntil?.plus(seconds * 1000L)) }

    /** AMRAP: the 12:00 ran out, or the athlete stops. */
    fun endAmrap() {
        val c = _state.value.circuit ?: return
        val r = _state.value.run ?: return
        val next = SessionSteps.endAmrap(c, r, now())
        _state.update { it.copy(run = next, live = null, liveNote = null, filmed = it.filming.toSortedMap().values.toList(), filming = emptyMap(), phase = if (next.endedAt != null) Phase.REVIEW else Phase.ACTIVE) }
    }

    /** Stop now and review what has been logged (unlogged rounds count as 0). */
    fun finishEarly() {
        val r = _state.value.run ?: return
        _state.update { it.copy(phase = Phase.REVIEW, live = null, liveNote = null, run = r.copy(restUntil = null, endedAt = r.endedAt ?: now())) }
    }

    fun askToLeave(ask: Boolean) = _state.update { it.copy(leaving = ask) }
    fun cancel() = _state.update { it.copy(phase = Phase.PLAN, run = null, live = null, liveNote = null, filming = emptyMap(), filmed = emptyList(), leaving = false) }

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
            val rest = RealRest.of(c, r)
            onCounted(CountBook.checks(c, r, now()))
            val outcome = complete(c, blockResults(c, r), elapsedSeconds(r), s.rpe, rest)
            _state.update { it.copy(phase = Phase.PLAN, run = null, submitting = false, rpe = null) }
            regenerate()
            _state.update { it.copy(outcome = outcome, rest = rest, energy = EnergyUsed.of(s.athlete?.body?.weightKg, elapsedSeconds(r), s.rpe)) }
        }
    }

    fun dismissOutcome() = _state.update { it.copy(outcome = null, energy = null, rest = null) }

    fun setRpe(v: Int) = _state.update { it.copy(rpe = v) }

    private fun updateRun(f: (SessionRun) -> SessionRun) = _state.update { s -> s.copy(run = s.run?.let(f)) }
}
