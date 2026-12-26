package com.esf.calisthenics.feature.assessment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.domain.assessment.QuickStart
import com.esf.calisthenics.core.domain.repository.DraftStore
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.SavePrefsUseCase
import com.esf.calisthenics.core.domain.usecase.SubmitAssessmentUseCase
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.QuickAnswers
import com.esf.calisthenics.core.model.SignupDraft
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssessmentUiState(
    /** 0 = intro, 1..7 = tests, then result. */
    val step: Int = 0,
    val name: String = "",
    val values: Map<AssessmentTest, Int> = AssessmentTest.entries.associateWith { 0 },
    val result: AssessmentResult? = null,
    val isRetake: Boolean = false,
    val submitting: Boolean = false,
    /** Nobody has registered yet: they may train first and do the test later. */
    val isNew: Boolean = false,
    /** The three quick questions, while they are open instead of the test. */
    val quick: QuickAnswers? = null,
) {
    val tests = AssessmentTest.entries
    val currentTest: AssessmentTest? get() = tests.getOrNull(step - 1)
    val showResult: Boolean get() = result != null
}

class AssessmentViewModel(
    private val submit: SubmitAssessmentUseCase,
    observeAthlete: ObserveAthleteUseCase,
    private val savePrefs: SavePrefsUseCase,
    /** Name and look from the welcome pages, and the answers given before the app was closed. */
    private val drafts: DraftStore,
) : ViewModel() {
    private val _state = MutableStateFlow(AssessmentUiState())
    val state: StateFlow<AssessmentUiState> = _state

    /** Keeps a new athlete's answers on the phone. A re-test is not kept: the athlete's file already has everything. */
    private var keeping: Job? = null

    init {
        viewModelScope.launch {
            val athlete = observeAthlete().first()
            if (athlete != null) _state.update { it.copy(name = it.name.ifBlank { athlete.name }, isRetake = athlete.isAssessed && athlete.assessment?.estimated != true) }
            else {
                _state.update { it.copy(isNew = true) }
                drafts.current().signup?.let { d ->
                    _state.update {
                        it.copy(name = d.name.trim().take(24), quick = d.quick, step = d.step.coerceIn(0, it.tests.size), values = it.values + d.values)
                    }
                }
                keeping = viewModelScope.launch {
                    _state.collect { s ->
                        drafts.update { it.copy(signup = (it.signup ?: SignupDraft()).copy(name = s.name, testing = true, step = s.step, values = s.values, quick = s.quick)) }
                    }
                }
            }
        }
    }

    fun setName(name: String) = _state.update { it.copy(name = name.take(24)) }
    fun setValue(test: AssessmentTest, v: Int) = _state.update { it.copy(values = it.values + (test to v)) }
    fun back() = _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }

    fun answer(answers: QuickAnswers?) = _state.update { it.copy(quick = answers) }

    /** Saves the athlete with a first guess of their level. [onReady] gets their first workout. */
    fun startQuick(onReady: (Circuit) -> Unit) {
        val s = _state.value
        val answers = s.quick?.takeIf { it.complete } ?: return
        if (s.submitting) return
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            register { submit.quick(s.name, answers) }
            onReady(QuickStart.firstWorkout(answers))
        }
    }

    /** Saves a new athlete with the look and body from the welcome pages, and clears the draft. */
    private suspend fun register(save: suspend () -> AssessmentResult): AssessmentResult {
        keeping?.cancelAndJoin()
        val result = save()
        drafts.current().signup?.let { d -> d.prefs?.let { savePrefs(it, d.body) } }
        drafts.update { it.copy(signup = null) }
        return result
    }

    fun next() {
        val s = _state.value
        if (s.step < s.tests.size) {
            _state.update { it.copy(step = it.step + 1) }
            return
        }
        if (s.submitting) return
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            val result = register { submit(s.name, s.values.mapValues { it.value.toDouble() }) }
            _state.update { it.copy(result = result, submitting = false) }
        }
    }
}
