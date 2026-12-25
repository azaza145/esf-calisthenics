package com.esf.calisthenics.feature.training

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.training.Focus
import com.esf.calisthenics.core.domain.training.FocusPlan
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.designsystem.LineText
import androidx.compose.ui.unit.sp

/** Tendons, explosive power, coordination and freestyle. Tap one to see it, then load it into the plan. */
@Composable
fun FocusCard(plans: List<FocusPlan>, onLoad: (Circuit) -> Unit) {
    var open by rememberSaveable { mutableStateOf<Focus?>(null) }
    SectionHeader("Something special")
    EsfCard(Modifier.fillMaxWidth()) {
        Text("Train one thing. New exercises every Monday, and freestyle follows your own progress.", style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent)
        plans.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp), color = EsfColors.TextMuted.copy(alpha = 0.2f))
            val expanded = open == p.focus
            Column(Modifier.fillMaxWidth().clickable { open = if (expanded) null else p.focus }.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineText(p.focus.title, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when (p.restDaysLeft) {
                            0 -> "about ${p.workout.estimatedMinutes} min"
                            1 -> "ready tomorrow"
                            else -> "ready in ${p.restDaysLeft} days"
                        },
                        style = MaterialTheme.typography.bodySmall, color = if (p.restDaysLeft > 0) EsfColors.TextMuted else EsfColors.Accent,
                    )
                }
                Text(p.focus.why, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                if (expanded) FocusDetails(p, onLoad)
            }
        }
    }
}

@Composable
private fun FocusDetails(p: FocusPlan, onLoad: (Circuit) -> Unit) {
    Spacer(Modifier.height(8.dp))
    p.path?.let { path ->
        val current = path.current
        path.steps.forEach { s ->
            val u = s.exercise.unit.short
            Text(
                "${if (s.done) "✓" else if (s === current) "▶" else "○"}  ${s.exercise.name} · " + if (s.done) "done" else "${s.best ?: 0} / ${s.goal} $u",
                style = MaterialTheme.typography.bodySmall, fontWeight = if (s === current) FontWeight.Bold else null,
                color = if (s.done) EsfColors.Win else if (s === current) EsfColors.Accent else EsfColors.TextMuted,
            )
        }
        path.note?.let { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent) }
        Spacer(Modifier.height(8.dp))
    }
    p.workout.blocks.forEach { b ->
        Text("${b.rounds} sets, ${b.restSeconds} s rest", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        b.items.forEach {
            Text("${it.exercise.name} · ${it.target} ${it.exercise.unit.short}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        }
    }
    Spacer(Modifier.height(6.dp))
    // "Low bar, soft floor" makes no sense while the bar is missing.
    if (p.path?.note == null) {
        Text(p.focus.how, style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent)
        Spacer(Modifier.height(8.dp))
    }
    if (p.restDaysLeft > 0) {
        Text("Resting is part of this one. Train something else today.", style = MaterialTheme.typography.bodySmall)
    } else {
        Button(onClick = { onLoad(p.workout) }, Modifier.fillMaxWidth()) { Text("Load this session") }
    }
}
