package com.esf.calisthenics.feature.skills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillEngine
import com.esf.calisthenics.core.domain.skills.SkillStatus
import com.esf.calisthenics.core.domain.usecase.ClaimSkillUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.LogSkillAttemptUseCase
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.skills.SkillMastery
import com.esf.calisthenics.core.domain.skills.SkillMasteryState
import com.esf.calisthenics.core.domain.skills.SkillPath
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.MovementMastery
import com.esf.calisthenics.core.domain.training.MovementTotals
import com.esf.calisthenics.core.model.Skill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SkillRow(val skill: Skill, val status: SkillStatus, val mastery: SkillMasteryState, val path: SkillPath)

data class SkillsUiState(
    val rows: List<SkillRow> = emptyList(),
    val totals: MovementTotals? = null,
    val selected: SkillRow? = null,
    val claimValue: Int = 0,
    val proof: String = "",
    val message: String? = null,
    /** Live attempt panel open in the sheet. */
    val attempting: Boolean = false,
) {
    val unlockedCount: Int get() = rows.count { it.status == SkillStatus.Unlocked }
}

class SkillsViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val claim: ClaimSkillUseCase,
    private val logAttempt: LogSkillAttemptUseCase,
    private val clock: Clock,
) : ViewModel() {
    fun now() = clock.nowMillis()

    private val local = MutableStateFlow(SkillsUiState())

    val state: StateFlow<SkillsUiState> = combine(local, observeAthlete().filterNotNull()) { l, a ->
        val rows = SkillCatalog.skills.map { SkillRow(it, SkillEngine.status(it, a), SkillMastery.state(it, a), SkillPaths.of(a, it.id, clock.nowMillis())) }
        l.copy(rows = rows, totals = MovementMastery.of(a), selected = l.selected?.let { sel -> rows.first { it.skill.id == sel.skill.id } })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SkillsUiState())

    fun select(row: SkillRow?) = local.update { it.copy(selected = row, claimValue = 0, proof = "", message = null, attempting = false) }
    fun startAttempt() = local.update { it.copy(attempting = true, message = null) }
    fun cancelAttempt() = local.update { it.copy(attempting = false) }

    fun submitAttempt(value: Double) {
        val skill = local.value.selected?.skill ?: return
        viewModelScope.launch {
            val r = logAttempt(skill.id, value.toInt())
            val msg = buildString {
                append("${value.toInt()} ${skill.unit.short} logged")
                if (value.toInt() > r.previousBest) append(" · new best!")
                if (r.gradeAfter > r.gradeBefore) append("\n${r.gradeBefore.displayName} → ${r.gradeAfter.displayName}! +${r.xp} XP")
            }
            local.update { it.copy(attempting = false, message = msg) }
        }
    }
    fun setValue(v: Int) = local.update { it.copy(claimValue = v) }
    fun setProof(p: String) = local.update { it.copy(proof = p) }

    fun claimSelected() {
        val s = local.value
        val skill = s.selected?.skill ?: return
        viewModelScope.launch {
            val msg = when (val r = claim(skill.id, s.claimValue, s.proof.ifBlank { null })) {
                is SkillEngine.ClaimResult.Success -> "${skill.name} unlocked! +${r.xp} XP"
                is SkillEngine.ClaimResult.Rejected -> r.reason
            }
            local.update { it.copy(message = msg) }
        }
    }
}
