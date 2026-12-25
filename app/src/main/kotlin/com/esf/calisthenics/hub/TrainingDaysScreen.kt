package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.training.TrainingWeek
import kotlinx.coroutines.launch

/** Moves the training day [day] to the next rest day, and gives back the freeze it cost. */
suspend fun AppContainer.moveTrainingDay(day: Long) {
    val a = athleteRepo.current() ?: return
    var moved = a
    growth.update { g -> TrainingDays.move(a, g, day, clock.nowMillis() / DAY_MS).also { moved = it.athlete }.growth }
    athleteRepo.save(moved)
}

/** The days to train on. Opened from Home (This week) and from Settings. Every tap is kept at once. */
@Composable
fun TrainingDaysScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    TrainingDaysContent(TrainingDays.days(athlete), onBack) { days ->
        scope.launch { c.athleteRepo.current()?.let { c.athleteRepo.save(TrainingDays.choose(it, days, c.clock.nowMillis() / DAY_MS)) } }
    }
}

private val PICKS = listOf(setOf(0, 3), setOf(0, 2, 4), setOf(0, 1, 3, 4))

private fun short(days: Set<Int>) = days.sorted().joinToString(", ") { TrainingWeek.name(it).take(3) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainingDaysContent(days: Set<Int>, onBack: () -> Unit, onChoose: (Set<Int>) -> Unit) {
    Screen("Your training days", "Your week", onBack) {
        Text("Choose the days you want to train. All the others are rest days, and rest never breaks your streak.", color = EsfColors.TextMuted)
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in 0..6) FilterChip(d in days, { onChoose(if (d in days) days - d else days + d) }, label = { Text(TrainingWeek.name(d)) }, modifier = Modifier.heightIn(min = 48.dp))
        }
        SectionHeader("Not sure?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PICKS.forEach { p -> FilterChip(days == p, { onChoose(p) }, label = { Text("${p.size} days: ${short(p)}", modifier = Modifier.padding(vertical = 6.dp)) }, modifier = Modifier.heightIn(min = 48.dp)) }
        }
        EsfCard(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text(
                when (days.size) {
                    0 -> "Any day"
                    1 -> "1 training day a week"
                    else -> "${days.size} training days a week"
                },
                fontWeight = FontWeight.Black,
            )
            Text(
                when (days.size) {
                    0 -> "You have not chosen yet, so every day counts for your streak."
                    1 -> "A good start. From two days a week on, most people get stronger."
                    in 2..5 -> "Enough to get stronger, with time to recover."
                    else -> "That is a lot. Muscles and tendons grow while you rest, so keep some of these days light."
                },
                color = EsfColors.TextMuted,
            )
        }
        SectionHeader("When life gets in the way")
        Text("Home moves a training day to your next rest day with one tap, before or after you missed it. You can also just train on a rest day: it counts for the last day you missed.", color = EsfColors.TextMuted)
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Done", fontWeight = FontWeight.Bold) }
        if (days.isNotEmpty()) TextButton(onClick = { onChoose(emptySet()) }, modifier = Modifier.fillMaxWidth()) { Text("Go back to any day", color = EsfColors.TextMuted) }
    }
}
