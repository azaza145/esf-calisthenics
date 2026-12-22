package com.esf.calisthenics.feature.records

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.domain.records.Ladder
import com.esf.calisthenics.core.domain.records.LadderRow
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.RecordAttemptOutcome
import com.esf.calisthenics.core.domain.usecase.RecordAttemptUseCase
import com.esf.calisthenics.core.model.Athlete
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RecordFilter(val label: String, val officialOnly: Boolean?) {
    ALL("All", null), OFFICIAL("Official", true), UNOFFICIAL("Unofficial", false)
}

data class WorldUiState(
    val athlete: Athlete? = null,
    val filter: RecordFilter = RecordFilter.ALL,
    val selectedId: String? = null,
    /** Attempt screen open for [selectedId]. */
    val attempting: Boolean = false,
    /** Manual entry for 1 h+ formats. */
    val manualValue: Int = 0,
    val outcome: RecordAttemptOutcome? = null,
) {
    val rows: List<LadderRow> get() = athlete?.let { Ladder.rows(it, filter.officialOnly) }.orEmpty()
    val selected: LadderRow? get() = athlete?.let { a -> Ladder.rows(a).firstOrNull { it.record.id == selectedId } }
    val planetScore: Double? get() = athlete?.let(Ladder::planetScore)
}

class WorldViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val attempt: RecordAttemptUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(WorldUiState())
    val state: StateFlow<WorldUiState> = _state

    fun now() = clock.nowMillis()

    init {
        viewModelScope.launch { observeAthlete().collect { a -> _state.update { it.copy(athlete = a) } } }
    }

    fun setFilter(f: RecordFilter) = _state.update { it.copy(filter = f) }
    fun open(id: String?) = _state.update { it.copy(selectedId = id, attempting = false, manualValue = 0) }
    fun startAttempt() = _state.update { it.copy(attempting = true, manualValue = 0) }
    fun cancelAttempt() = _state.update { it.copy(attempting = false) }
    fun setManual(v: Int) = _state.update { it.copy(manualValue = v) }

    fun submit(value: Double) {
        val id = _state.value.selectedId ?: return
        val record = WorldRecords.byId(id)
        viewModelScope.launch {
            val out = attempt(id, value, record.durationSeconds, selfReported = !record.liveAttempt)
            _state.update { it.copy(attempting = false, outcome = out) }
        }
    }

    fun dismissOutcome() = _state.update { it.copy(outcome = null) }
}
