package com.esf.calisthenics.feature.ranking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.domain.elo.EloEngine
import com.esf.calisthenics.core.domain.usecase.ChallengeRivalUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveLeaderboardUseCase
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.DuelRecord
import com.esf.calisthenics.core.model.LeaderboardEntry
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DuelDraft(
    val rival: LeaderboardEntry,
    val test: AssessmentTest = AssessmentTest.PULL_UPS,
    val yourResult: Int = 0,
    val expectedWin: Double,
)

data class RankingUiState(
    val entries: List<LeaderboardEntry> = emptyList(),
    val filter: Tier? = null,
    val me: Athlete? = null,
    val draft: DuelDraft? = null,
    val lastDuel: DuelRecord? = null,
    /** A result is being scored: a second tap must not play a second rated game. */
    val fighting: Boolean = false,
) {
    val visible: List<LeaderboardEntry> get() = entries.filter { filter == null || it.tier == filter || it.isYou }
}

class RankingViewModel(
    observeLeaderboard: ObserveLeaderboardUseCase,
    observeAthlete: ObserveAthleteUseCase,
    private val challenge: ChallengeRivalUseCase,
) : ViewModel() {
    private val local = MutableStateFlow(RankingUiState())

    val state: StateFlow<RankingUiState> =
        combine(local, observeLeaderboard(), observeAthlete()) { l, entries, me -> l.copy(entries = entries, me = me) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RankingUiState())

    fun setFilter(tier: Tier?) = local.update { it.copy(filter = tier) }

    fun openDuel(entry: LeaderboardEntry) {
        val me = state.value.me ?: return
        if (entry.isYou) return
        local.update { it.copy(draft = DuelDraft(entry, expectedWin = EloEngine.expectedScore(me.rating, entry.rating))) }
    }

    fun setTest(test: AssessmentTest) = local.update { it.copy(draft = it.draft?.copy(test = test)) }
    fun setResult(v: Int) = local.update { it.copy(draft = it.draft?.copy(yourResult = v)) }
    fun closeDuel() = local.update { it.copy(draft = null) }
    fun dismissResult() = local.update { it.copy(lastDuel = null) }

    fun fight() {
        val d = local.value.draft ?: return
        if (local.value.fighting || d.yourResult <= 0) return
        local.update { it.copy(fighting = true) }
        viewModelScope.launch {
            val record = challenge(d.rival.id, d.test, d.yourResult.toDouble())
            local.update { it.copy(draft = null, lastDuel = record, fighting = false) }
        }
    }
}
