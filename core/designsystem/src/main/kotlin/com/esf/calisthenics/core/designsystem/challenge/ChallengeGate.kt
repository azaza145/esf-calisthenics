package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.challenge.ChallengePictograms
import com.esf.calisthenics.core.domain.challenge.ChallengeRule
import com.esf.calisthenics.core.domain.challenge.ChallengeRules
import com.esf.calisthenics.core.domain.challenge.ChallengeType
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.Tempo

/** Silhouette moving between the start and end position, on a loop. */
@Composable
fun DemoLoop(demo: ChallengePictograms.Demo, modifier: Modifier = Modifier, label: String = "") {
    val tr = rememberInfiniteTransition(label = "demo")
    val t by tr.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "demoT",
    )
    Box(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFE9ECF2), Color(0xFFB9C1CF))))
            .semantics { contentDescription = "Demo: $label, start and end position" },
    ) {
        SkillSilhouette(ChallengePictograms.lerp(demo.start, demo.end, t), Modifier.matchParentSize().padding(10.dp))
    }
}

/** Tempos offered for dynamic tests. */
val TEMPOS = listOf(Tempo(2.0, 1.0, 1.0), Tempo(3.0, 1.0, 1.0), Tempo(2.0, 1.0, 2.0))

/**
 * Pre-challenge gate, shown before every test (~10 s): looping demo, the three rules, sensor mode,
 * warm-up step, safety note, then "I'm ready".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChallengeGate(
    title: String,
    variation: String?,
    rule: ChallengeRule,
    demo: ChallengePictograms.Demo?,
    mode: SensorMode,
    onMode: (SensorMode) -> Unit,
    tempo: Tempo,
    onTempo: (Tempo) -> Unit,
    cameraReady: Boolean,
    note: String?,
    warmUpDone: Boolean,
    onReady: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryAction: (@Composable () -> Unit)? = null,
) {
    var warm by remember(title, variation) { mutableStateOf(warmUpDone) }
    Column(modifier.fillMaxWidth()) {
        if (note != null) {
            EsfCard(Modifier.fillMaxWidth()) { Text(note, color = EsfColors.Accent, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (demo != null) DemoLoop(demo, Modifier.size(132.dp), title)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(rule.type.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                Text(variation ?: title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                rule.cap?.let {
                    val u = if (rule.type == ChallengeType.ISOMETRIC) "s" else "reps"
                    Text("Cap $it $u${if (rule.perSide) " per side" else ""}: reach it and you step up to the harder variation.",
                        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        rule.rules.forEachIndexed { i, (k, v) ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (i == 2) EsfColors.Loss else EsfColors.Accent), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = EsfColors.OnAccent, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.width(10.dp))
                Column { Text(k, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted); Text(v, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Measured by", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            rule.modes.forEach { m ->
                val enabled = m != SensorMode.CAMERA || cameraReady
                FilterChip(
                    selected = m == mode, enabled = enabled, onClick = { onMode(m) },
                    label = { Text(if (enabled) m.title else "${m.title} (model not installed)") },
                )
            }
        }
        Text(mode.howTo, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        if (mode == SensorMode.TOUCH_TO_SCORE) Text(ChallengeRules.SCREEN_PROTECTOR, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        if (!mode.trusted) Text("Tap mode isn't measured by the phone: big jumps get flagged until redone with a sensor.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFB74D))
        if (rule.tempo != null || rule.type == ChallengeType.DYNAMIC) {
            Spacer(Modifier.height(8.dp))
            Text("Tempo (down-pause-up, seconds)", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TEMPOS.forEach { tp -> FilterChip(selected = tp == tempo, onClick = { onTempo(tp) }, label = { Text(tp.label) }) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { warm = !warm }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = warm, onCheckedChange = { warm = it })
            Column {
                Text("Warm-up done", fontWeight = FontWeight.Bold)
                Text(rule.warmUp, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
        }
        Text("⚠ ${ChallengeRules.SAFETY}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(14.dp))
        Button(onClick = onReady, enabled = warm, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
            Text(if (warm) "I'm ready" else "Tick the warm-up first", fontWeight = FontWeight.Bold)
        }
        secondaryAction?.invoke()
    }
}

/** Post-set form checklist: yes/no per question; "Done" reports how many were answered "No". */
@Composable
fun FormChecklistPanel(questions: List<String>, result: String, onDone: (noCount: Int) -> Unit) {
    val answers = remember(questions) { mutableStateOf(List<Boolean?>(questions.size) { null }) }
    var tick by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth()) {
        Text("FORM CHECK", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Text(result, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        Text("Be honest: a \"No\" logs this set at the easier progression, so your plan stays right for you.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        Spacer(Modifier.height(12.dp))
        questions.forEachIndexed { i, q ->
            EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(q, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(true to "Yes", false to "No").forEach { (v, label) ->
                        FilterChip(
                            selected = answers.value[i] == v,
                            onClick = { answers.value = answers.value.toMutableList().also { it[i] = v }; tick++ },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val all = answers.value.all { it != null }
        val no = answers.value.count { it == false }
        Button(onClick = { onDone(no) }, enabled = all, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(
                when {
                    !all -> "Answer each question"
                    no == 0 -> "Count it"
                    else -> "Log at the easier progression"
                },
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Small "Pain / stop" button shown during every live test. */
@Composable
fun PainStopButton(onStop: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onStop, modifier = modifier) { Text("Pain / stop", color = EsfColors.Loss, fontWeight = FontWeight.Bold) }
}
