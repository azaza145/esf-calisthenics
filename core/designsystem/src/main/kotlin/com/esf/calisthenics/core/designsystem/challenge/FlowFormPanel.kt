package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.isNarrow
import com.esf.calisthenics.core.domain.challenge.Fault
import com.esf.calisthenics.core.domain.challenge.FlowForm
import com.esf.calisthenics.core.domain.challenge.JointRead
import com.esf.calisthenics.core.domain.challenge.FlowHistory
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.domain.challenge.RepWhy
import com.esf.calisthenics.core.model.FlowLog
import com.esf.calisthenics.core.model.SetForm
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private fun day(at: Long) = DAY.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
private fun amount(m: FlowMove, n: Int) = if (m.hold) formatClock(n.toLong()) else "$n"

/** Bars from one baseline, with [under] just as wide. [marked]: the ones to look at. Read aloud as [spoken]. */
@Composable
private fun Bars(values: List<Int>, marked: Set<Int>, spoken: String, height: Int, under: @Composable RowScope.() -> Unit) = Column(Modifier.widthIn(max = (values.size * 30).dp.coerceAtLeast(150.dp)).fillMaxWidth()) {
    val top = values.max().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(height.dp).clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Box(
                Modifier.weight(1f).fillMaxHeight((v / top.toFloat()).coerceAtLeast(0.03f))
                    .background(if (i in marked) EsfColors.Gold else EsfColors.Accent, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(EsfColors.TextMuted.copy(alpha = 0.4f)))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, content = under)
}

/** How [move] goes on over the trainings: the best set of each one, the last 30 days, and every training as numbers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowProgress(move: FlowMove, days: List<FlowHistory.Day>, months: Pair<Int, Int>) {
    if (days.isEmpty()) return
    val best = days.maxBy { it.best }
    val narrow = isNarrow()
    EsfCard(Modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Number(amount(move, best.best), "Best set · ${day(best.atMillis)}")
            Number(amount(move, months.first), "Last 30 days" + if (months.second > 0) " · ${amount(move, months.second)} before" else "")
        }
        if (days.size > 1) {
            val shown = days.takeLast(12)
            Text("Best set of each training", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            Bars(shown.map { it.best }, emptySet(), shown.joinToString(", ", "Best set of each training: ") { "${day(it.atMillis)} ${amount(move, it.best)}" }, 72) {
                Small(day(shown.first().atMillis)); Small(day(shown.last().atMillis))
            }
        }
        Column(Modifier.padding(top = 8.dp)) {
            days.takeLast(6).reversed().forEach { d ->
                val sets = d.sets.joinToString(" + ") { amount(move, it.count) }
                if (narrow) Column(Modifier.padding(vertical = 3.dp)) { Text(day(d.atMillis), color = EsfColors.TextMuted); Text(sets, fontWeight = FontWeight.Bold) }
                else Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(day(d.atMillis), Modifier.widthIn(min = 64.dp), color = EsfColors.TextMuted)
                    Text(sets, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** The marks of a kept set with their reasons. */
@Composable
internal fun SetNotes(f: SetForm, heightCm: Int?, modifier: Modifier = Modifier, open: Int? = null) {
    val why = remember(f) { f.why.map(RepWhy::read) }
    NoteGrid(f.notes, why, remember(f, heightCm) { RepJudge.longest(f.depth.map { it / 1000.0 }, heightCm) }, modifier, open)
}

/** The marks of the set, what cost the most, and what nobody could see. */
@Composable
private fun Marks(f: SetForm, heightCm: Int?) {
    val average = RepJudge.average(f) ?: return
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LineText(RepJudge.words(average), fontSize = 34.sp, fontWeight = FontWeight.Black, color = noteColor(average))
        Text("out of 10, on average", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(bottom = 6.dp))
    }
    // The weakest rep is open at once: that is the one people ask about.
    SetNotes(f, heightCm, Modifier.padding(vertical = 6.dp), open = f.notes.indices.minByOrNull { f.notes[it] }?.takeIf { f.notes[it] < 95 })
    val all = f.lost.values.sum()
    if (all > 0) {
        Text("Where the points of the whole set went", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
        f.lost.entries.sortedByDescending { it.value }.forEach { (n, v) ->
            Fault.entries.firstOrNull { it.name == n }?.let { Text("${RepWhy.minus(v)}  ${RepWhy.title(it)} · ${(v * 100f / all).roundToInt()}%") }
        }
    }
    RepJudge.worst(f)?.let { Text("Cost you the most: ${it.title.replaceFirstChar(Char::lowercase)}. ${it.cue}", fontWeight = FontWeight.Bold) }
    RepJudge.slower(f)?.takeIf { it >= 10 }?.let { Text("Speed on the way up: $it% slower at the end than at the start.") }
    val unseen = f.unseen.mapNotNull { n -> Fault.entries.firstOrNull { it.name == n }?.unseen }
    if (unseen.isNotEmpty()) Small("Not judged, because the camera could not see it from there: ${unseen.joinToString(", ")}.")
    Box(Modifier.height(8.dp))
}

@Composable
private fun Small(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)

@Composable
private fun Number(value: String, label: String) = Column {
    LineText(value, fontSize = 34.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
    Text(label, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
}

/** One set: a bar for how far each rep went, the pace, and what to work on. */
@Composable
fun SetFormCard(name: String, move: FlowMove, set: FlowLog, /** Angles, left and right. */ joints: Boolean = true, heightCm: Int? = null) {
    EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("$name · ${amount(move, set.count)}${if (move.hold) "" else " reps"}", fontWeight = FontWeight.Bold)
        val f = set.form
        if (f == null || f.depth.size < 2) {
            Text(if (move.hold) "A hold: only its time is kept." else "No measures of the reps.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            return@EsfCard
        }
        Marks(f, heightCm)
        val short = FlowForm.shortReps(f).map { it - 1 }.toSet()
        val top = f.depth.max()
        Text("How far each rep went" + if (short.isEmpty()) "" else ". Golden: clearly shorter.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
        Bars(f.depth, short, f.depth.withIndex().joinToString(", ", "How far each rep went, compared with the longest: ") { (i, d) -> "rep ${i + 1} ${d * 100 / top} percent" }, 56) {
            Small("1")
            FlowForm.pace(f)?.let { Text("${"%.1f".format(Locale.ENGLISH, it)} s a rep", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold) }
            Small("${f.depth.size}")
        }
        val seen = f.joints?.takeIf { joints }
        seen?.let { j ->
            JointRead.angles(j)?.let {
                Text(it, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Small("Read by one camera. Next to laboratory cameras, such angles are often 15 to 30° off.")
            }
        }
        (seen?.let { JointRead.notes(move, it) }.orEmpty() + FlowForm.notes(move, f)).forEach { n ->
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (n.good) "✓" else "!", fontWeight = FontWeight.Black, color = if (n.good) EsfColors.Win else EsfColors.Gold)
                Text(n.text)
            }
        }
        seen?.let { JointRead.place(move, it) }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp)) }
    }
}
