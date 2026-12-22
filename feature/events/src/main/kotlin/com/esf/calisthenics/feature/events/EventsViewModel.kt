package com.esf.calisthenics.feature.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.domain.events.EventBoardEntry
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.usecase.EnterEventUseCase
import com.esf.calisthenics.core.domain.usecase.EventMatchOutcome
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.PlayEventMatchUseCase
import com.esf.calisthenics.core.domain.usecase.WeeklyEventsUseCase
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.EventKind
import com.esf.calisthenics.core.model.EventRun
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EventsUiState(
    val athlete: Athlete? = null,
    val board: List<EventBoardEntry> = emptyList(),
    val selectedKey: String? = null,
    /** Live test of the current match in progress; index into the event's tests. */
    val testIndex: Int? = null,
    val raws: Map<AssessmentTest, Double> = emptyMap(),
    val submitting: Boolean = false,
    val outcome: EventMatchOutcome? = null,
) {
    val selected: EventRun? get() = athlete?.events?.firstOrNull { it.key == selectedKey }
    /** Runs from earlier weeks (or other divisions). */
    val history: List<EventRun> get() = athlete?.events.orEmpty().filter { r -> board.none { it.key == r.key } }
}

class EventsViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val weekly: WeeklyEventsUseCase,
    private val enter: EnterEventUseCase,
    private val play: PlayEventMatchUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(EventsUiState())
    val state: StateFlow<EventsUiState> = _state

    fun now(): Long = clock.nowMillis()

    init {
        viewModelScope.launch {
            observeAthlete().collect { a ->
                _state.update { it.copy(athlete = a, board = a?.let(weekly::invoke).orEmpty()) }
            }
        }
    }

    fun enter(kind: EventKind) {
        viewModelScope.launch {
            val key = enter.invoke(kind)
            _state.update { it.copy(selectedKey = key) }
        }
    }

    fun open(key: String) = _state.update { it.copy(selectedKey = key, testIndex = null, raws = emptyMap()) }
    fun back() = _state.update { it.copy(selectedKey = null, testIndex = null, raws = emptyMap()) }

    fun startMatch() = _state.update { it.copy(testIndex = 0, raws = emptyMap()) }
    fun abortMatch() = _state.update { it.copy(testIndex = null, raws = emptyMap()) }

    fun record(test: AssessmentTest, value: Double) {
        val s = _state.value
        val run = s.selected ?: return
        val idx = s.testIndex ?: return
        val raws = s.raws + (test to value)
        if (idx + 1 < run.kind.tests.size) {
            _state.update { it.copy(raws = raws, testIndex = idx + 1) }
            return
        }
        if (s.submitting) return
        _state.update { it.copy(raws = raws, submitting = true) }
        viewModelScope.launch {
            val outcome = play(run.key, raws)
            _state.update { it.copy(outcome = outcome, testIndex = null, raws = emptyMap(), submitting = false) }
        }
    }

    fun dismissOutcome() = _state.update { it.copy(outcome = null) }
}
