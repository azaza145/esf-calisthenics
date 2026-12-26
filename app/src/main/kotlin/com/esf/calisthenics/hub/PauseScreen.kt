package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.feature.training.SoreCard
import kotlinx.coroutines.launch

/** What to do with a sore joint, an injury or an illness: train around it, or take a break. Opened from Home (today's card) and from Settings (Your health). */
@Composable
fun PauseScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    val today = c.clock.nowMillis() / DAY_MS
    PauseContent(
        athlete, today, onBack,
        onStart = { reason, daysAgo ->
            scope.launch {
                val a = c.athleteRepo.current() ?: return@launch
                var paused = a
                c.growth.update { g -> Pauses.start(a, g, reason, daysAgo, today).also { paused = it.athlete }.growth }
                c.athleteRepo.save(paused)
            }
        },
        onSore = { area, on -> scope.launch { c.athleteRepo.current()?.let { c.athleteRepo.save(JointCare.set(it, area, on, today)) } } },
        onEnd = {
            scope.launch {
                c.athleteRepo.current()?.let { c.athleteRepo.save(Pauses.end(it, today)) }
                onBack()
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PauseContent(a: Athlete, today: Long, onBack: () -> Unit, onStart: (PauseReason, Int) -> Unit, onSore: (SoreArea, Boolean) -> Unit, onEnd: () -> Unit) {
    val pause = Pauses.current(a)
    Screen(if (pause == null) "Sore, injured or ill?" else "You're on a pause", if (pause == null) "Your health" else "Injured or ill", onBack) {
        if (pause != null) {
            val day = today - pause.fromDay + 1
            EsfCard(Modifier.fillMaxWidth()) {
                Text(if (pause.reason == PauseReason.INJURY) "Healing an injury · day $day" else "Getting well · day $day", fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text("Your streaks are safe, for as long as you need. Nothing is lost while you rest.", color = EsfColors.TextMuted)
            }
            SectionHeader("Coming back")
            Text("Start when everyday movement feels normal again. Your first daily quest will be half size. In a workout, do less than you could, and stop if it hurts.", color = EsfColors.TextMuted)
            Button(onClick = onEnd, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("I'm ready to train again", fontWeight = FontWeight.Bold) }
            SectionHeader("Still sore somewhere?")
            SoreCard(a, today, onSore)
        } else {
            SectionHeader("Sore wrist, elbow or shoulder")
            SoreCard(a, today, onSore)
            SectionHeader("Too much to train? Take a pause")
            var reason by rememberSaveable { mutableStateOf(PauseReason.INJURY) }
            var daysAgo by rememberSaveable { mutableIntStateOf(0) }
            Text("Rest without losing anything. Your training streak and your quest streak wait for you, with no time limit.", color = EsfColors.TextMuted)
            SectionHeader("What happened?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(reason == PauseReason.INJURY, { reason = PauseReason.INJURY }, label = { Text("I'm injured") })
                FilterChip(reason == PauseReason.ILLNESS, { reason = PauseReason.ILLNESS }, label = { Text("I'm ill") })
            }
            SectionHeader("Since when?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Today", 1 to "Yesterday", 3 to "3 days ago", 5 to "5 days ago", Pauses.MAX_BACK to "A week ago").forEach { (days, label) ->
                    FilterChip(daysAgo == days, { daysAgo = days }, label = { Text(label) })
                }
            }
            Button(onClick = { onStart(reason, daysAgo) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Start my pause", fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(16.dp))
        Text("ESF can't judge an injury or an illness. If it is strong, gets worse or doesn't go away, see a doctor. This stays with your profile on this phone.", fontSize = 12.sp, color = EsfColors.TextMuted)
    }
}
