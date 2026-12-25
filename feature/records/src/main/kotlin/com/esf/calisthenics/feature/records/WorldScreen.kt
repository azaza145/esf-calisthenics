@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.feature.records

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LiveCounterPanel
import com.esf.calisthenics.core.designsystem.NumberStepper
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.domain.records.LadderLevel
import com.esf.calisthenics.core.domain.records.LadderRow
import com.esf.calisthenics.core.domain.records.RecordFormat
import com.esf.calisthenics.core.domain.records.WorldRecord
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.usecase.RecordAttemptOutcome
import com.esf.calisthenics.core.model.MeasureUnit
import java.text.DateFormat
import java.util.Date

fun levelColor(l: LadderLevel?): Color = if (l == null) EsfColors.TextMuted else EsfColors.readable(when (l) {
    LadderLevel.ROOKIE -> Color(0xFF9E9E9E)
    LadderLevel.STREET -> Color(0xFF8BC34A)
    LadderLevel.CITY -> Color(0xFF29B6F6)
    LadderLevel.NATIONAL -> Color(0xFF5C6BC0)
    LadderLevel.CONTINENTAL -> Color(0xFFAB47BC)
    LadderLevel.WORLD_CLASS -> Color(0xFFFF7043)
    LadderLevel.WORLD_RECORD -> Color(0xFFFFD54F)
})

private fun fmt(v: Double, unit: MeasureUnit): String =
    if (unit == MeasureUnit.SECONDS && v >= 60) formatClock(v.toLong()) else "${v.toInt()} ${unit.short}"

private fun formatLabel(r: WorldRecord) = when (r.format) {
    RecordFormat.MAX_REPS_IN_TIME -> "Reps in ${formatDuration(r.durationSeconds ?: 0)}"
    RecordFormat.MAX_CONSECUTIVE_REPS -> "Consecutive reps"
    RecordFormat.MAX_HOLD_SECONDS -> "Hold"
}

private fun formatDuration(s: Int) = when {
    s >= 3600 -> "${s / 3600} h"
    s >= 60 -> "${s / 60} min"
    else -> "$s s"
}

@Composable
fun WorldScreen(
    viewModel: WorldViewModel, modifier: Modifier = Modifier,
    /** Under the planet score: the way to an official attempt (owned by the app module). */
    official: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state.athlete ?: return
    BackHandler(enabled = state.selectedId != null) { if (state.attempting) viewModel.cancelAttempt() else viewModel.open(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(state.selectedId, state.attempting) { scroll.scrollTo(0) }
    Column(modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
        val sel = state.selected
        when {
            sel == null -> Board(state, viewModel, official)
            state.attempting -> Attempt(state, sel, viewModel)
            else -> Detail(sel, viewModel)
        }
        Spacer(Modifier.height(20.dp))
        Text(WorldRecords.FOOTER, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    }
    state.outcome?.let { OutcomeDialog(it, viewModel::dismissOutcome) }
}

@Composable
private fun Board(state: WorldUiState, vm: WorldViewModel, official: @Composable () -> Unit) {
    val score = state.planetScore
    val level = score?.let { LadderLevel.of(it) }
    EsfCard(Modifier.fillMaxWidth()) {
        Text("PLANET SCORE", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(score?.let { "%.1f%%".format(it) } ?: "–", fontSize = 44.sp, fontWeight = FontWeight.Black, color = levelColor(level))
            Spacer(Modifier.width(10.dp))
            Text(level?.displayName ?: "No attempts yet", color = levelColor(level), fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
        }
        Text(
            "Average % of the world record across every record you have a result on. " +
                "Verification, events, workouts, skill holds and record attempts all count.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
        )
    }
    Spacer(Modifier.height(8.dp))
    official()
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RecordFilter.entries.forEach { f -> FilterChip(state.filter == f, { vm.setFilter(f) }, label = { Text(f.label) }) }
    }
    state.rows.forEach { row -> RecordRow(row) { vm.open(row.record.id) } }
}

@Composable
private fun RecordRow(row: LadderRow, onClick: () -> Unit) {
    val r = row.record
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(EsfColors.Surface)
            .clickable(onClick = onClick).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.title, fontWeight = FontWeight.Bold)
                Text(
                    "WR ${fmt(r.value, r.unit)} · ${r.flag} ${r.holder}${r.year?.let { " · $it" } ?: ""}",
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
            }
            SourceChip(r)
        }
        Spacer(Modifier.height(8.dp))
        val best = row.best
        if (best == null) {
            Text("No result yet · tap to attempt", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("You ${fmt(best.value, r.unit)}", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${"%.1f".format(row.percent)}% · ${row.level?.displayName}", color = levelColor(row.level), fontWeight = FontWeight.Bold)
            }
            ProgressBar((row.percent / 100).toFloat(), Modifier.padding(top = 6.dp), height = 6.dp)
            row.toNext?.let { (lvl, n) ->
                Text("+$n ${r.unit.short} to reach ${lvl.displayName}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun SourceChip(r: WorldRecord) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp))
            .background(if (r.official) Color(0xFFFFD54F) else Color(0xFF3A3A48)).padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(if (r.official) "OFFICIAL" else "UNOFFICIAL", style = MaterialTheme.typography.labelSmall, color = if (r.official) Color.Black else Color.White)
    }
}

@Composable
private fun Detail(row: LadderRow, vm: WorldViewModel) {
    val r = row.record
    val uri = LocalUriHandler.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { vm.open(null) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Text(r.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
    }
    EsfCard(Modifier.fillMaxWidth(), brush = androidx.compose.ui.graphics.Brush.linearGradient(listOf(EsfColors.Gold.copy(alpha = 0.22f).compositeOver(EsfColors.Surface), EsfColors.Surface))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("WORLD RECORD", style = MaterialTheme.typography.labelSmall, color = EsfColors.Gold)
            Spacer(Modifier.weight(1f)); SourceChip(r)
        }
        Text(fmt(r.value, r.unit), fontSize = 40.sp, fontWeight = FontWeight.Black)
        Text("${r.flag} ${r.holder}${r.country?.let { " ($it)" } ?: ""}${r.year?.let { " · $it" } ?: ""}", fontWeight = FontWeight.SemiBold)
        Text("${formatLabel(r)} · ${r.source.displayName}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        TextButton(onClick = { uri.openUri(r.sourceUrl) }) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            Spacer(Modifier.width(6.dp)); Text("Open source")
        }
    }
    SectionHeader("You")
    val best = row.best
    EsfCard(Modifier.fillMaxWidth()) {
        if (best == null) {
            Text("No result yet.", fontWeight = FontWeight.Bold)
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(fmt(best.value, r.unit), fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(10.dp))
                Text("${"%.1f".format(row.percent)}% of WR", color = levelColor(row.level), modifier = Modifier.padding(bottom = 8.dp))
            }
            Text(row.level?.displayName ?: "", color = levelColor(row.level), fontWeight = FontWeight.Black)
            LadderBar(row.percent)
            row.toNext?.let { (lvl, n) -> Text("+$n ${r.unit.short} to reach ${lvl.displayName}", color = EsfColors.Accent) }
            Text(
                "Best on ${DateFormat.getDateInstance().format(Date(best.atMillis))}" +
                    (if (best.selfReported) " · self-reported" else " · measured live") + " · ${best.attempts} results",
                style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
            )
            if (best.progression.size >= 2) {
                SectionHeader("Progression")
                ProgressChart(best.progression.map { it.value }, r.value)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = vm::startAttempt, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(if (r.liveAttempt) "Attempt it live" else "Log a result (self-reported)", fontWeight = FontWeight.Bold)
    }
}

/** The 7 ladder levels as a segmented bar with your position. */
@Composable
private fun LadderBar(percent: Double) {
    Canvas(Modifier.fillMaxWidth().height(22.dp).padding(vertical = 6.dp)) {
        val levels = LadderLevel.entries
        levels.forEachIndexed { i, l ->
            val x0 = size.width * (l.minPercent / 100f).toFloat()
            val x1 = size.width * ((levels.getOrNull(i + 1)?.minPercent ?: 100.0) / 100f).toFloat()
            if (x1 > x0) drawRect(levelColor(l).copy(alpha = 0.6f), Offset(x0, 0f), androidx.compose.ui.geometry.Size(x1 - x0 - 2f, size.height))
        }
        val x = (size.width * (percent / 100).coerceIn(0.0, 1.0)).toFloat()
        drawLine(EsfColors.OnBackground, Offset(x, -6f), Offset(x, size.height + 6f), 5f)
    }
}

@Composable
private fun ProgressChart(values: List<Double>, record: Double) {
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val max = maxOf(values.max(), 1.0) * 1.15
        val step = size.width / (values.size - 1).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val pt = Offset(i * step, size.height - (v / max * size.height).toFloat())
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            drawCircle(EsfColors.Accent, 6f, pt)
        }
        drawPath(path, EsfColors.Accent, style = Stroke(4f))
        if (record <= max) {
            val y = size.height - (record / max * size.height).toFloat()
            drawLine(EsfColors.Gold, Offset(0f, y), Offset(size.width, y), 2f)
        }
    }
    Text("${values.size} personal bests · ${values.first().toInt()} → ${values.last().toInt()}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
}

@Composable
private fun Attempt(state: WorldUiState, row: LadderRow, vm: WorldViewModel) {
    val r = row.record
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = vm::cancelAttempt) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Column {
            Text("RECORD ATTEMPT", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
            Text(r.title, style = MaterialTheme.typography.headlineSmall)
        }
    }
    Text("World record: ${fmt(r.value, r.unit)} by ${r.flag} ${r.holder}", color = EsfColors.TextMuted)
    row.best?.let { Text("Your best: ${fmt(it.value, r.unit)}", color = EsfColors.TextMuted) }
    Spacer(Modifier.height(16.dp))
    if (r.liveAttempt) {
        LiveCounterPanel(
            key = r.id,
            isHold = r.format == RecordFormat.MAX_HOLD_SECONDS,
            unitShort = r.unit.short,
            now = vm::now,
            onConfirm = vm::submit,
            countdownSeconds = if (r.format == RecordFormat.MAX_REPS_IN_TIME) r.durationSeconds else null,
            hint = row.toNext?.let { (l, n) -> "Beat ${fmt((row.best?.value ?: 0.0) + n, r.unit)} to reach ${l.displayName}" },
        )
    } else {
        EsfCard(Modifier.fillMaxWidth()) {
            Text("This record lasts ${formatDuration(r.durationSeconds ?: 0)}", fontWeight = FontWeight.Bold)
            Text(
                "Too long to keep the app counting, so enter your total. It will be marked self-reported.",
                style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
            )
            Spacer(Modifier.height(12.dp))
            NumberStepper(state.manualValue, vm::setManual, r.unit.short, step = 10)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.submit(state.manualValue.toDouble()) }, enabled = state.manualValue > 0, modifier = Modifier.fillMaxWidth()) {
                Text("Save result")
            }
        }
    }
}

@Composable
private fun OutcomeDialog(o: RecordAttemptOutcome, onDismiss: () -> Unit) {
    val r = WorldRecords.byId(o.recordId)
    val before = o.levelBefore
    val levelUp = before != null && o.levelAfter > before
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = onDismiss) { Text("OK") } },
        title = { Text(if (o.newBest) "New personal best!" else "Logged", color = if (o.newBest) EsfColors.Win else EsfColors.OnBackground) },
        text = {
            Column {
                Text("${r.title}: ${fmt(o.value, r.unit)}", fontWeight = FontWeight.Bold)
                o.previousBest?.let { Text("Previous best ${fmt(it, r.unit)}", color = EsfColors.TextMuted) }
                Text("${"%.1f".format(o.percent)}% of the world record", color = levelColor(o.levelAfter))
                Text(
                    if (levelUp) "${o.levelBefore?.displayName} → ${o.levelAfter.displayName}!" else "Level: ${o.levelAfter.displayName}",
                    color = levelColor(o.levelAfter), fontWeight = FontWeight.Black,
                )
            }
        },
    )
}
