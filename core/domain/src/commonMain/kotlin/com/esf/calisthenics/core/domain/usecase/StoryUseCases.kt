package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.GrowthRepository
import com.esf.calisthenics.core.domain.story.CaseFiles
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.QuestMove
import com.esf.calisthenics.core.model.GrowthState

/** Daily Quest and Case Files. Both give XP and gems, never Elo. */
class StoryUseCases(
    private val athletes: AthleteRepository,
    private val growth: GrowthRepository,
    private val clock: Clock,
) {
    suspend fun logQuest(move: QuestMove, amount: Int) {
        val a = athletes.current() ?: return
        val today = clock.nowMillis() / DAY_MS
        payOnce(DailyQuest.XP, { it.story.questsCleared }) { DailyQuest.log(a, it, move, amount, today) }
    }

    suspend fun accuse(suspectId: String) {
        val a = athletes.current() ?: return
        val week = Weekly.weekIndex(clock.nowMillis() / DAY_MS)
        payOnce(null, { CaseFiles.progress(it, week).xp }) { CaseFiles.accuse(a, it, week, suspectId) }
    }

    /** Collects the gems of a cleared gate, once. */
    suspend fun claimGate(gateId: String) {
        val a = athletes.current() ?: return
        growth.update { com.esf.calisthenics.core.domain.story.Gates.claim(a, it, gateId) }
    }

    /**
     * Runs the atomic growth update and pays XP only if this very call raised [counter], so a double tap
     * cannot be paid twice. With [fixedXp] null, the increase itself is the XP.
     */
    private suspend fun payOnce(fixedXp: Int?, counter: (GrowthState) -> Int, change: (GrowthState) -> GrowthState) {
        var gained = 0
        growth.update { before -> change(before).also { gained = counter(it) - counter(before) } }
        if (gained <= 0) return
        val a = athletes.current() ?: return
        athletes.save(a.copy(totalXp = a.totalXp + (fixedXp ?: gained)))
    }
}
