package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.challenge.CountBook
import com.esf.calisthenics.core.domain.challenge.CountProof
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.CountCheck

@Composable
fun AccuracyScreen(c: AppContainer, onBack: () -> Unit) {
    val a = athleteOf(c)
    Screen("How well the phone counts", "Nothing hidden", onBack) { AccuracyContent(growthOf(c).counts) { id -> ExerciseCatalog.find(id, a)?.name } }
}

/** What was tried on people, what this athlete made of it, and what nobody has proved. */
@Composable
internal fun AccuracyContent(book: List<CountCheck>, name: (String) -> String?) {
    SectionHeader("With you")
    val own = CountBook.own(book).mapNotNull { o -> name(o.exerciseId)?.let { it to o } }
    EsfCard(Modifier.fillMaxWidth()) {
        if (own.isEmpty()) Text("Nothing yet. Let the phone count a set in a workout, count along in your head, and put the number right before you save. The phone learns how long your reps take, and tells you when a count looks wrong.")
        own.take(12).forEachIndexed { i, (exercise, o) ->
            Column(Modifier.padding(top = if (i == 0) 0.dp else 10.dp)) {
                Text("$exercise · ${o.mode.title}", fontWeight = FontWeight.Bold)
                Text("${o.same} of ${o.sets} ${if (o.sets == 1) "set" else "sets"} saved as counted" + if (o.near > o.same) ", ${o.near} within one rep" else "", color = EsfColors.TextMuted)
                CountBook.usualRep(book, o.exerciseId, o.mode)?.let { Text("Your usual rep: ${(it + 50) / 1000}.${(it + 50) / 100 % 10} s", color = EsfColors.TextMuted) }
            }
        }
    }
    SectionHeader("With other people")
    EsfCard(Modifier.fillMaxWidth()) {
        Text("Sets counted right within one rep", color = EsfColors.TextMuted)
        CountProof.rows.forEach { r ->
            Text(r.what, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Shares(listOf("Pocket" to r.pocket, "Camera" to r.camera))
        }
        Text(CountProof.HOW, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 12.dp))
    }
    SectionHeader("Not proved")
    EsfCard(Modifier.fillMaxWidth()) {
        CountProof.unproven.forEachIndexed { i, t -> Text(t, modifier = Modifier.padding(top = if (i == 0) 0.dp else 8.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shares(of: List<Pair<String, Pair<Int, Int>?>>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
    of.forEach { (how, n) -> Text(if (n == null) "$how: not tried" else "$how: ${n.first} of ${n.second}", color = if (n == null) EsfColors.TextMuted else EsfColors.Accent) }
}
