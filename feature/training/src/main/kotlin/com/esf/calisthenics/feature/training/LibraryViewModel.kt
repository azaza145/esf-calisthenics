package com.esf.calisthenics.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.training.BlockDraft
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseFilter
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.usecase.LibraryUseCases
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SoreArea
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryPage { BROWSE, DETAIL, NEW_EXERCISE, BUILDER }

data class LibraryUiState(
    val athlete: Athlete? = null,
    /** Null = the library is closed and the Train screen shows. */
    val page: LibraryPage? = null,
    val filter: ExerciseFilter = ExerciseFilter(),
    val detail: Exercise? = null,
    /** Block of the builder the browser is picking an exercise for; null = plain browsing. */
    val pickFor: Int? = null,
    val draftId: String? = null,
    val draftName: String = "",
    val draftBlocks: List<BlockDraft> = listOf(BlockDraft()),
    val error: String? = null,
) {
    val all: List<Exercise> get() = ExerciseCatalog.all(athlete)
    val visible: List<Exercise> get() = ExerciseCatalog.filter(all, filter)
    val saved: List<Circuit> get() = athlete?.savedCircuits.orEmpty()
}

class LibraryViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val library: LibraryUseCases,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state

    init {
        viewModelScope.launch { observeAthlete().collect { a -> _state.update { it.copy(athlete = a) } } }
    }

    // --- navigation ----------------------------------------------------------------------------

    fun openLibrary() = _state.update { it.copy(page = LibraryPage.BROWSE, pickFor = null) }
    fun close() = _state.update { it.copy(page = null, pickFor = null, detail = null, error = null) }

    fun back() = _state.update {
        when (it.page) {
            LibraryPage.DETAIL, LibraryPage.NEW_EXERCISE -> it.copy(page = LibraryPage.BROWSE, detail = null)
            LibraryPage.BROWSE -> if (it.pickFor != null) it.copy(page = LibraryPage.BUILDER, pickFor = null) else it.copy(page = null)
            else -> it.copy(page = null, error = null)
        }
    }

    fun setFilter(f: ExerciseFilter) = _state.update { it.copy(filter = f) }
    fun showDetail(x: Exercise) = _state.update { it.copy(page = LibraryPage.DETAIL, detail = x) }
    fun newExercise() = _state.update { it.copy(page = LibraryPage.NEW_EXERCISE) }

    // --- own exercises -----------------------------------------------------------------------

    fun saveExercise(x: Exercise) {
        if (x.name.isBlank()) return
        viewModelScope.launch {
            library.saveExercise(x.copy(id = "my_${clock.nowMillis()}"))
            _state.update { it.copy(page = if (it.pickFor != null) LibraryPage.BROWSE else LibraryPage.BROWSE) }
        }
    }

    fun deleteExercise(id: String) = viewModelScope.launch {
        library.deleteExercise(id)
        _state.update { it.copy(page = LibraryPage.BROWSE, detail = null) }
    }

    /** A weighted move starts with the weight that comes next. */
    private fun ready(x: Exercise): Exercise = _state.value.athlete?.takeIf { x.weighted }?.let { GearFit.with(x, GearFit.nextLoad(it, x.id)) } ?: x

    // --- builder -------------------------------------------------------------------------------

    fun newCircuit(start: Exercise? = null) = _state.update {
        it.copy(
            page = LibraryPage.BUILDER, draftId = null, draftName = "", error = null, pickFor = null,
            draftBlocks = listOf(BlockDraft(items = listOfNotNull(start?.let { x -> ready(x) to defaultTarget(x) }))),
        )
    }

    fun editCircuit(c: Circuit) = _state.update {
        it.copy(page = LibraryPage.BUILDER, draftId = c.id, draftName = c.name, draftBlocks = CircuitBuilder.drafts(c), error = null)
    }

    fun setName(n: String) = _state.update { it.copy(draftName = n.take(40)) }
    fun addBlock() = _state.update { it.copy(draftBlocks = it.draftBlocks + BlockDraft()) }
    fun removeBlock(i: Int) = _state.update { it.copy(draftBlocks = it.draftBlocks.filterIndexed { j, _ -> j != i }.ifEmpty { listOf(BlockDraft()) }) }
    fun updateBlock(i: Int, f: (BlockDraft) -> BlockDraft) =
        _state.update { it.copy(draftBlocks = it.draftBlocks.mapIndexed { j, b -> if (j == i) f(b) else b }, error = null) }

    fun setTarget(block: Int, item: Int, v: Int) =
        updateBlock(block) { b -> b.copy(items = b.items.mapIndexed { j, p -> if (j == item) p.first to v.coerceAtLeast(1) else p }) }

    /** Added weight of one exercise, in kilos. */
    fun setLoad(block: Int, item: Int, kg: Double) =
        updateBlock(block) { b -> b.copy(items = b.items.mapIndexed { j, p -> if (j == item) GearFit.with(p.first, kg.coerceIn(0.0, 300.0)) to p.second else p }) }

    fun removeItem(block: Int, item: Int) = updateBlock(block) { b -> b.copy(items = b.items.filterIndexed { j, _ -> j != item }) }

    fun moveItem(block: Int, item: Int, by: Int) = updateBlock(block) { b ->
        val to = (item + by).coerceIn(0, b.items.lastIndex)
        val l = b.items.toMutableList(); val x = l.removeAt(item); l.add(to, x); b.copy(items = l)
    }

    /** Opens the picker with a clean search, so a filter left from browsing never hides moves. */
    fun pickFor(block: Int) = _state.update { it.copy(page = LibraryPage.BROWSE, pickFor = block, filter = ExerciseFilter()) }

    /** Browser tap while picking: add to the block and go back to the builder. */
    fun choose(x: Exercise) {
        val b = _state.value.pickFor ?: return
        updateBlock(b) { d -> if (d.items.size >= CircuitBuilder.MAX_ITEMS) d else d.copy(items = d.items + (ready(x) to defaultTarget(x))) }
        _state.update { it.copy(page = LibraryPage.BUILDER, pickFor = null) }
    }

    /** From an exercise page: add it to the circuit being built, or start a new one with it. */
    fun addToCircuit(x: Exercise) {
        val s = _state.value
        if (s.draftBlocks.any { it.items.isNotEmpty() } || s.draftId != null) {
            val full = s.draftBlocks.last().items.size >= CircuitBuilder.MAX_ITEMS
            if (full) addBlock()
            updateBlock(if (full) s.draftBlocks.size else s.draftBlocks.lastIndex) { d -> d.copy(items = d.items + (ready(x) to defaultTarget(x))) }
            _state.update { it.copy(page = LibraryPage.BUILDER) }
        } else newCircuit(x)
    }

    /** Saves the draft; returns the circuit so it can be started right away. */
    fun saveCircuit(onSaved: (Circuit) -> Unit = {}) {
        val s = _state.value
        val c = runCatching { CircuitBuilder.build(s.draftId ?: "custom_${clock.nowMillis()}", s.draftName, s.draftBlocks) }
            .getOrElse { _state.update { it.copy(error = "Add at least one exercise") }; return }
        viewModelScope.launch {
            library.saveCircuit(c)
            _state.update { it.copy(page = null, draftId = null, draftName = "", draftBlocks = listOf(BlockDraft()), error = null) }
            onSaved(c)
        }
    }

    fun setGear(gear: GearProfile) = viewModelScope.launch { library.saveGear(gear) }

    fun setSore(area: SoreArea, on: Boolean) = viewModelScope.launch { library.saveSore(area, on, clock.nowMillis() / DAY_MS) }

    fun deleteCircuit(id: String) = viewModelScope.launch { library.deleteCircuit(id) }

    companion object {
        fun defaultTarget(x: Exercise): Int = when {
            x.unit == MeasureUnit.SECONDS -> if (x.skill) 10 else 30
            x.skill -> 3
            else -> 10
        }
    }
}
